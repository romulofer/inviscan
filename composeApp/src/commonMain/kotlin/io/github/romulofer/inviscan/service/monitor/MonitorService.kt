package io.github.romulofer.inviscan.service.monitor

import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.i18n.changesSummary
import io.github.romulofer.inviscan.model.Monitor
import io.github.romulofer.inviscan.model.MonitorRun
import io.github.romulofer.inviscan.model.MonitorRunStatus
import io.github.romulofer.inviscan.model.ScanStatus
import io.github.romulofer.inviscan.model.WindowOverride
import io.github.romulofer.inviscan.platform.FileSystem
import io.github.romulofer.inviscan.platform.Notifier
import io.github.romulofer.inviscan.platform.ScanNotice
import io.github.romulofer.inviscan.repository.HostStore
import io.github.romulofer.inviscan.repository.MonitorRepository
import io.github.romulofer.inviscan.repository.ProfileRepository
import io.github.romulofer.inviscan.repository.ScanHistoryRepository
import io.github.romulofer.inviscan.service.ScanRequest
import io.github.romulofer.inviscan.service.ScanRunOutcome
import io.github.romulofer.inviscan.service.ScanRunner
import io.github.romulofer.inviscan.service.checkpoint.toPreset
import io.github.romulofer.inviscan.service.queue.JobStatus
import io.github.romulofer.inviscan.service.queue.QueueListener
import io.github.romulofer.inviscan.service.queue.ScanJob
import io.github.romulofer.inviscan.service.queue.ScanQueue
import io.github.romulofer.inviscan.service.window.ScanWindows
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * Pede os scans dos monitores quando chega a hora, compara cada um com o anterior e avisa. Não
 * conta o tempo sozinho: a tela aberta ([watch]), a linha de comando e o Android chamam [tick].
 * Bloqueante: chame fora da thread de UI.
 */
class MonitorService(
    private val repository: MonitorRepository,
    private val queue: ScanQueue,
    private val runner: ScanRunner,
    private val profiles: ProfileRepository,
    private val history: ScanHistoryRepository,
    private val windows: ScanWindows,
    fs: FileSystem,
    private val notifier: Notifier,
    private val strings: () -> Strings,
    /** Faz a fila andar, sem esperar por ela. */
    private val startQueue: () -> Unit,
    private val clock: Clock = Clock.System,
) : QueueListener {
    private val hostStore = HostStore(fs)
    private val _monitors = MutableStateFlow<List<Monitor>>(emptyList())
    val monitors: StateFlow<List<Monitor>> get() = _monitors

    /** Protege [loaded] e as mudanças em [monitors]. */
    private val changes = Mutex()
    private var loaded = false

    /** Lê os monitores gravados. Não pede nenhum scan. */
    suspend fun restore() = change { it }

    suspend fun add(monitor: Monitor) = change { it + monitor }

    /** Pausar também tira da fila o scan que espera a vez ou a janela. */
    suspend fun setEnabled(id: String, enabled: Boolean) {
        change { all -> all.map { if (it.id == id) it.copy(enabled = enabled) else it } }
        if (!enabled) queue.jobs.value.filter { it.monitorId == id && (it.status == JobStatus.Queued || it.status == JobStatus.Waiting) }.forEach { cancelJob(it) }
    }

    /** Também cancela o scan dele que estiver na fila ou em andamento. Os scans já feitos ficam no histórico. */
    suspend fun remove(id: String) {
        change { all ->
            runCatching { repository.deleteState(id) }
            all.filterNot { it.id == id }
        }
        queue.jobs.value.filter { it.monitorId == id && !it.status.isFinished }.forEach { queue.cancel(it.id) }
    }

    private suspend fun cancelJob(job: ScanJob) {
        queue.cancel(job.id)
        settle()
    }

    /** Roda [id] agora, mesmo pausado, e conta o próximo intervalo a partir daqui. Sem efeito se ele já está na fila. */
    suspend fun runNow(id: String, windowOverride: WindowOverride? = null) = advance { monitor, now ->
        if (monitor.id == id && monitor.lastRun?.status != MonitorRunStatus.Running) start(monitor, now, windowOverride) else monitor
    }

    /** Pede os scans que estão na hora e dentro da janela, e continua os que foram cortados. */
    suspend fun tick() = advance { monitor, now ->
        if (monitor.enabled && monitor.lastRun?.status != MonitorRunStatus.Running && monitor.isDue(now) && isOpen(monitor, now)) start(monitor, now)
        else monitor
    }

    private fun isOpen(monitor: Monitor, now: Instant) = windows.closed(monitor.profileId, monitor.window, now) == null

    /** Como [tick], mas espera os scans pedidos terminarem ou pararem porque a janela fechou. */
    suspend fun runDue() {
        tick()
        queue.jobs.first { jobs -> jobs.none { it.monitorId != null && (it.status == JobStatus.Queued || it.status == JobStatus.Running) } }
        settle()
    }

    /** Chama [tick] a cada [period] até ser cancelada. */
    suspend fun watch(period: Duration = 1.minutes) {
        while (true) {
            try {
                tick()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Disco cheio ou histórico ilegível: tenta de novo na próxima.
            }
            delay(period)
        }
    }

    override suspend fun onFinish(job: ScanJob, outcome: ScanRunOutcome?) {
        if (job.monitorId == null) return
        try {
            settle()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Não pode parar a fila. O próximo [tick] tenta de novo.
        }
    }

    /** Conclui as execuções cujo scan já terminou. */
    private suspend fun settle() = change { all -> all.map { settled(it) } }

    private suspend fun advance(step: suspend (Monitor, now: Instant) -> Monitor) {
        // Antes de tudo, para os scans cortados aparecerem como interrompidos.
        queue.restore()
        change { all -> all.map { step(continued(settled(it)), clock.now()) } }
        // Já, e não quando a fila andar: [runDue] precisa saber quais vão rodar.
        queue.checkWindows()
        startQueue()
    }

    private suspend fun start(monitor: Monitor, now: Instant, windowOverride: WindowOverride? = null): Monitor {
        val run = when (val planned = plan(monitor)) {
            is Plan.Blocked -> MonitorRun(startedAt = now, status = MonitorRunStatus.Failed, message = planned.reason)
            is Plan.Ready -> MonitorRun(queue.add(planned.request.copy(windowOverride = windowOverride), monitor.id).id, now)
        }
        return monitor.copy(runs = (listOf(run) + monitor.runs).take(MAX_RUNS))
    }

    private sealed interface Plan {
        class Ready(val request: ScanRequest) : Plan
        class Blocked(val reason: String) : Plan
    }

    /** Confere o que ninguém está olhando para conferir. O perfil apagado e o escopo ficam com o [ScanRunner]. */
    private fun plan(monitor: Monitor): Plan {
        val s = strings()
        val preset = monitor.preset.toPreset() ?: return Plan.Blocked(s.monitorUnknownPreset)
        if (!preset.isPassiveOnly) {
            if (monitor.authorization == null) return Plan.Blocked(s.monitorNoAuthorization)
            // Os valores sigilosos só existem enquanto o app está aberto. Sem eles, o programa não reconheceria o tráfego.
            val missing = monitor.profileId?.let(profiles::getById)?.headers.orEmpty().filter { it.sensitive && it.value.isEmpty() }
            if (missing.isNotEmpty()) return Plan.Blocked(s.monitorMissingHeaders(missing.joinToString(", ") { it.name }))
        }
        return Plan.Ready(ScanRequest(monitor.domain, preset, monitor.profileId, monitor.authorization, monitor.window))
    }

    /** Conclui a última execução, se o scan dela terminou. */
    private fun settled(monitor: Monitor): Monitor {
        val run = monitor.lastRun?.takeIf { it.status == MonitorRunStatus.Running } ?: return monitor
        val job = jobOf(run)
        return when {
            job?.status == JobStatus.Failed -> monitor.withLast(run.copy(status = MonitorRunStatus.Failed, message = job.message))
            job?.status == JobStatus.Cancelled -> monitor.withLast(run.copy(status = MonitorRunStatus.Cancelled))
            job != null && job.status != JobStatus.Done -> monitor
            job != null -> compared(monitor, run) ?: monitor.withLast(run.copy(status = MonitorRunStatus.Failed, message = strings().monitorResultMissing))
            // Sem o pedido na fila, o app pode ter fechado logo depois do fim do scan.
            else -> compared(monitor, run) ?: monitor
        }
    }

    /** Nulo se o resultado do scan não está no histórico. */
    private fun compared(monitor: Monitor, run: MonitorRun): Monitor? {
        val record = history.getAll().firstOrNull { it.id == run.scanId && it.status == ScanStatus.SUCCESS } ?: return null
        val scanDir = record.outputDir ?: return null
        val saved = repository.loadState(monitor.id)
        // Se o app fechou entre gravar o estado e a execução, a comparação já foi feita: repeti-la não acharia nada.
        val state = saved?.takeIf { it.scanId == record.id }
            ?: MonitorState.compare(saved, record.id, record.startedAt, hostStore.load(scanDir, record.startedAt))
            ?: return monitor.withLast(run.copy(status = MonitorRunStatus.Failed, message = strings().monitorNothingFound))
        if (state !== saved) repository.saveState(monitor.id, state)
        val changes = state.changes
        if (changes != null && monitor.notify.matches(changes)) {
            val s = strings()
            runCatching { notifier.notify(ScanNotice(record.id, s.monitorNoticeTitle(monitor.domain), changesSummary(s, changes))) }
        }
        return monitor.withLast(run.copy(status = MonitorRunStatus.Done, hosts = state.hosts.values.count { it.present }, changes = changes))
    }

    /** Põe de volta na fila a execução que o fechamento do app cortou. */
    private suspend fun continued(monitor: Monitor): Monitor {
        val run = monitor.lastRun?.takeIf { it.status == MonitorRunStatus.Running } ?: return monitor
        if (jobOf(run) != null) return monitor
        val scanId = run.scanId
        // O scan nem chegou a começar, ou o usuário o apagou: vale como se nunca tivesse sido pedido.
        val done = scanId?.let(runner::stagesDone) ?: return monitor.copy(runs = monitor.runs.drop(1))
        val stalls = if (done > run.stagesDone) 0 else run.stalls + 1
        fun failed(reason: String) = monitor.withLast(run.copy(status = MonitorRunStatus.Failed, message = reason))
        if (!monitor.enabled) return failed(strings().scanStatusInterrupted)
        if (!isOpen(monitor, clock.now())) return monitor
        // Uma etapa mais longa do que o sistema deixa o app rodar nunca terminaria.
        if (stalls > MAX_STALLS) return failed(strings().monitorStalled)
        return when (val planned = plan(monitor)) {
            is Plan.Blocked -> failed(planned.reason)
            is Plan.Ready -> {
                queue.resume(scanId, planned.request, monitor.id)
                monitor.withLast(run.copy(stalls = stalls, stagesDone = done))
            }
        }
    }

    /** O pedido desta execução. Um parado ([JobStatus.Held]) não conta: ele esperaria o usuário. */
    private fun jobOf(run: MonitorRun): ScanJob? = queue.jobs.value.firstOrNull { it.id == run.scanId && it.status != JobStatus.Held }

    private fun Monitor.withLast(run: MonitorRun) = copy(runs = listOf(run) + runs.drop(1))

    private suspend fun change(edit: suspend (List<Monitor>) -> List<Monitor>) = changes.withLock {
        val before = if (loaded) _monitors.value else repository.load().also { loaded = true }
        val after = edit(before)
        if (after == _monitors.value) return@withLock
        _monitors.value = after
        // Sem disco, os monitores continuam valendo até o app fechar.
        if (after != before) runCatching { repository.save(after) }
    }

    private companion object {
        const val MAX_RUNS = 30
        const val MAX_STALLS = 3
    }
}
