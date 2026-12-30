package io.github.romulofer.inviscan.service.queue

import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.i18n.openingLabel
import io.github.romulofer.inviscan.model.AuditPreset
import io.github.romulofer.inviscan.model.WindowOverride
import io.github.romulofer.inviscan.repository.QueueRepository
import io.github.romulofer.inviscan.service.ScanRequest
import io.github.romulofer.inviscan.service.ScanRunOutcome
import io.github.romulofer.inviscan.service.ScanRunner
import io.github.romulofer.inviscan.service.window.ScanWindows
import io.github.romulofer.inviscan.util.TimeSource
import io.github.romulofer.inviscan.util.newId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Acompanha os scans da fila. As chamadas vêm da corrotina de [ScanQueue.drain], que espera por elas. */
interface QueueListener {
    fun onStart(job: ScanJob) {}
    fun onLog(line: String) {}
    fun onProbeProgress(fraction: Float?) {}

    /** [outcome] é nulo se o scan foi cancelado. */
    suspend fun onFinish(job: ScanJob, outcome: ScanRunOutcome?) {}
}

/**
 * Fila de scans, um por vez, na ordem em que foram pedidos. Sobrevive ao fechamento do app: o que
 * estava pendente volta parado ([JobStatus.Held]), porque abrir o app não pode, sozinho, gerar
 * tráfego num alvo. Os pedidos de monitores são descartados: o monitor os refaz.
 * Um pedido fora da janela espera ([JobStatus.Waiting]) sem segurar os outros, e o scan em andamento
 * para quando ela fecha e continua na próxima. Ver [watchWindows].
 * Bloqueante: chame fora da thread de UI.
 */
class ScanQueue(
    private val repository: QueueRepository,
    private val runner: ScanRunner,
    private val windows: ScanWindows,
    private val time: TimeSource = TimeSource.System,
) {
    private val _jobs = MutableStateFlow<List<ScanJob>>(emptyList())
    val jobs: StateFlow<List<ScanJob>> get() = _jobs

    /** Protege tudo abaixo e as mudanças em [jobs]. */
    private val changes = Mutex()
    private var loaded = false
    private var draining = false
    private var current: Deferred<ScanRunOutcome>? = null

    /** Por que o scan [current] está sendo interrompido. Nulo se não está. */
    private var stop: Stop? = null

    private enum class Stop { User, System, Window }

    private fun stopCurrent(reason: Stop) {
        // A ordem do usuário vence: o scan não pode voltar sozinho.
        if (stop == null || reason == Stop.User) stop = reason
        current?.cancel()
    }

    private val listeners = MutableStateFlow<List<QueueListener>>(emptyList())

    /** Avisa [listener] de tudo o que rodar daqui em diante, na ordem em que foram acrescentados. */
    fun addListener(listener: QueueListener) = listeners.update { it + listener }

    /** Lê a fila gravada e marca como interrompidos os scans que o fechamento do app cortou. */
    suspend fun restore() = change { it }

    suspend fun add(request: ScanRequest, monitorId: String? = null): ScanJob {
        val job = jobOf(newId(), request, resume = false, monitorId)
        change { it + job }
        return job
    }

    /** Põe na fila a continuação do scan [scanId]. Sem efeito se ele já está rodando. */
    suspend fun resume(scanId: String, request: ScanRequest, monitorId: String? = null) = change { jobs ->
        if (jobs.any { it.id == scanId && it.status == JobStatus.Running }) jobs
        else jobs.filterNot { it.id == scanId } + jobOf(scanId, request, resume = true, monitorId)
    }

    /** Tira da fila um pedido pendente, ou interrompe o scan em andamento, que pode ser retomado depois. */
    suspend fun cancel(id: String) = change { jobs ->
        if (jobs.any { it.id == id && it.status == JobStatus.Running }) stopCurrent(Stop.User)
        jobs.map { if (it.id == id && !it.status.isFinished && it.status != JobStatus.Running) it.copy(status = JobStatus.Cancelled) else it }
    }

    /**
     * Para os scans de monitores porque o sistema mandou, não o usuário: saem da fila, e o monitor
     * os continua depois. Os pedidos do usuário ficam como estão.
     */
    suspend fun suspendMonitors() = change { jobs ->
        if (jobs.any { it.monitorId != null && it.status == JobStatus.Running }) stopCurrent(Stop.System)
        jobs.filterNot { it.monitorId != null && (it.status == JobStatus.Queued || it.status == JobStatus.Waiting) }
    }

    /** Deixa o pedido [id], que espera a janela, rodar fora dela. Chame [drain] em seguida. */
    suspend fun overrideWindow(id: String, override: WindowOverride) = change { jobs ->
        jobs.map { if (it.id == id && it.status == JobStatus.Waiting) it.copy(windowOverride = override).placed() else it }
    }

    /** Confere de novo quais pedidos pendentes podem rodar agora. */
    suspend fun checkWindows() = change { jobs -> jobs.map { it.placed() } }

    /** Chama [start], que deve chamar [drain], sempre que a janela de um pedido à espera abre. Não termina. */
    suspend fun watchWindows(start: () -> Unit) {
        jobs.map { all -> all.filter { it.status == JobStatus.Waiting }.mapNotNull { it.opensAt }.minOrNull() }
            .distinctUntilChanged()
            .collectLatest { opensAt ->
                if (opensAt == null) return@collectLatest
                windows.sleepUntil(opensAt)
                start()
            }
    }

    private fun ScanJob.placed(): ScanJob {
        if (status != JobStatus.Queued && status != JobStatus.Waiting) return this
        val closed = if (windowOverride == null) windows.closed(profileId, window) else null
        return copy(status = if (closed == null) JobStatus.Queued else JobStatus.Waiting, opensAt = closed?.opensAt)
    }

    /** Libera os pedidos que sobraram da última vez. Chame [drain] em seguida. */
    suspend fun releaseHeld() = change { jobs -> jobs.map { if (it.status == JobStatus.Held) it.copy(status = JobStatus.Queued) else it } }

    suspend fun clearFinished() = change { jobs -> jobs.filterNot { it.status.isFinished } }

    /** Roda os pedidos até só sobrarem os que não podem rodar agora. Volta logo se outra chamada já faz isso: ela também rodará os novos. */
    suspend fun drain(strings: () -> Strings) {
        var first = false
        change { jobs ->
            first = !draining
            draining = true
            // Se outra chamada já roda a fila, ela só conferiria no fim do scan em andamento.
            jobs.map { it.placed() }
        }
        if (!first) return
        try {
            while (runNext(strings())) Unit
        } catch (e: Throwable) {
            // Só ao falhar: no fim normal, runNext já liberou a vez, e outra chamada pode tê-la tomado.
            draining = false
            throw e
        }
    }

    private suspend fun runNext(strings: Strings): Boolean = coroutineScope {
        lateinit var job: ScanJob
        // Só começa depois de aparecer como em andamento: assim um cancelamento nunca se perde.
        val scan = async(start = CoroutineStart.LAZY) { run(job, strings) }
        var found = false
        change { all ->
            val jobs = all.map { it.placed() }
            val next = jobs.firstOrNull { it.status == JobStatus.Queued }
            if (next == null) {
                draining = false
                return@change jobs
            }
            found = true
            job = next.copy(status = JobStatus.Running)
            current = scan
            stop = null
            jobs.map { if (it.id == next.id) job else it }
        }
        if (!found) {
            scan.cancel()
            return@coroutineScope false
        }
        val listeners = listeners.value
        listeners.forEach { it.onStart(job) }
        val guard = if (job.windowOverride != null) null else launch {
            windows.awaitClose(job.profileId, job.window)
            change { stopCurrent(Stop.Window); it }
        }
        val outcome = try {
            scan.await()
        } catch (_: CancellationException) {
            // Se foi a fila inteira que parou, o pedido continua gravado como em andamento e volta em [restore].
            currentCoroutineContext().ensureActive()
            null
        }
        guard?.cancelAndJoin()
        change { jobs ->
            val reason = stop.takeIf { outcome == null }
            current = null
            if (reason == Stop.System) return@change jobs.filterNot { it.id == job.id }
            val after = if (reason == Stop.Window) paused(job, strings) else finished(job, outcome, strings)
            if (reason == Stop.Window) listeners.forEach { it.onLog(after.message ?: strings.logWindowClosed(openingLabel(strings, after.opensAt))) }
            jobs.map { if (it.id == job.id) after else it }
        }
        listeners.forEach { it.onFinish(job, outcome) }
        true
    }

    private suspend fun run(job: ScanJob, strings: Strings): ScanRunOutcome {
        val listeners = listeners.value
        fun log(line: String) = listeners.forEach { it.onLog(line) }
        val request = job.toRequest() ?: return ScanRunOutcome.Failed(strings.scanCannotResume).also { log(it.message) }
        return runner.run(request, strings, ::log, { fraction -> listeners.forEach { it.onProbeProgress(fraction) } }, job.id, job.resume)
    }

    private fun finished(job: ScanJob, outcome: ScanRunOutcome?, strings: Strings): ScanJob = when (outcome) {
        null -> job.copy(status = JobStatus.Cancelled)
        is ScanRunOutcome.Failed -> job.copy(status = JobStatus.Failed, message = outcome.message)
        is ScanRunOutcome.Completed ->
            if (outcome.result.record == null) job.copy(status = JobStatus.Failed, message = strings.jobScopeBlocked)
            else job.copy(status = JobStatus.Done)
    }

    /** A janela fechou no meio de [job]. */
    private fun paused(job: ScanJob, strings: Strings): ScanJob {
        val saved = runner.stagesDone(job.id)
        val done = saved ?: 0
        val stalls = if (done > job.stagesDone) 0 else job.stalls + 1
        // Uma etapa mais longa do que a janela seria repetida para sempre.
        if (stalls >= MAX_STALLS) return job.copy(status = JobStatus.Failed, message = strings.jobWindowTooShort)
        return job.copy(
            status = JobStatus.Waiting, resume = saved != null, opensAt = windows.closed(job.profileId, job.window)?.opensAt,
            stalls = stalls, stagesDone = done,
        )
    }

    private fun jobOf(id: String, request: ScanRequest, resume: Boolean, monitorId: String?) = ScanJob(
        id, request.domain, AuditPreset.of(request.preset), request.profileId, request.authorization, time.now(), resume = resume, monitorId = monitorId,
        window = request.window, windowOverride = request.windowOverride,
    )

    private suspend fun change(edit: (List<ScanJob>) -> List<ScanJob>) = changes.withLock {
        val before = if (loaded) _jobs.value else load()
        val after = dropOldFinished(edit(before))
        if (after == _jobs.value) return@withLock
        _jobs.value = after
        // Sem disco, a fila continua valendo até o app fechar.
        runCatching { repository.save(after) }
    }

    private suspend fun load(): List<ScanJob> {
        runner.recover()
        loaded = true
        // Quem deixou rodar fora da janela decidia por aquele momento.
        return repository.load().filterNot { it.monitorId != null && !it.status.isFinished }.map { it.copy(windowOverride = null, opensAt = null) }.map {
            when (it.status) {
                JobStatus.Queued, JobStatus.Waiting -> it.copy(status = JobStatus.Held)
                JobStatus.Running -> it.copy(status = JobStatus.Held, resume = runner.canResume(it.id))
                else -> it
            }
        }
    }

    private fun dropOldFinished(jobs: List<ScanJob>): List<ScanJob> {
        val excess = jobs.count { it.status.isFinished } - MAX_FINISHED
        if (excess <= 0) return jobs
        val old = jobs.filter { it.status.isFinished }.take(excess).mapTo(hashSetOf()) { it.id }
        return jobs.filterNot { it.id in old }
    }

    private companion object {
        const val MAX_FINISHED = 50
        const val MAX_STALLS = 3
    }
}
