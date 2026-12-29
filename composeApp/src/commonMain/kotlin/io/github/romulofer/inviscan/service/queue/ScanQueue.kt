package io.github.romulofer.inviscan.service.queue

import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.model.AuditPreset
import io.github.romulofer.inviscan.repository.QueueRepository
import io.github.romulofer.inviscan.service.ScanRequest
import io.github.romulofer.inviscan.service.ScanRunOutcome
import io.github.romulofer.inviscan.service.ScanRunner
import io.github.romulofer.inviscan.util.TimeSource
import io.github.romulofer.inviscan.util.newId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Acompanha o scan em andamento. As chamadas vêm da corrotina de [ScanQueue.drain]. */
interface QueueListener {
    fun onStart(job: ScanJob) {}
    fun onLog(line: String) {}
    fun onProbeProgress(fraction: Float?) {}

    /** [outcome] é nulo se o scan foi cancelado. */
    fun onFinish(job: ScanJob, outcome: ScanRunOutcome?) {}
}

/**
 * Fila de scans, um por vez, na ordem em que foram pedidos. Sobrevive ao fechamento do app: o que
 * estava pendente volta parado ([JobStatus.Held]), porque abrir o app não pode, sozinho, gerar
 * tráfego num alvo. Bloqueante: chame fora da thread de UI.
 */
class ScanQueue(
    private val repository: QueueRepository,
    private val runner: ScanRunner,
    private val time: TimeSource = TimeSource.System,
) {
    private val _jobs = MutableStateFlow<List<ScanJob>>(emptyList())
    val jobs: StateFlow<List<ScanJob>> get() = _jobs

    /** Protege tudo abaixo e as mudanças em [jobs]. */
    private val changes = Mutex()
    private var loaded = false
    private var draining = false
    private var current: Deferred<ScanRunOutcome>? = null

    /** Lê a fila gravada e marca como interrompidos os scans que o fechamento do app cortou. */
    suspend fun restore() = change { it }

    suspend fun add(request: ScanRequest): ScanJob {
        val job = jobOf(newId(), request, resume = false)
        change { it + job }
        return job
    }

    /** Põe na fila a continuação do scan [scanId]. Sem efeito se ele já está rodando. */
    suspend fun resume(scanId: String, request: ScanRequest) = change { jobs ->
        if (jobs.any { it.id == scanId && it.status == JobStatus.Running }) jobs
        else jobs.filterNot { it.id == scanId } + jobOf(scanId, request, resume = true)
    }

    /** Tira da fila um pedido pendente, ou interrompe o scan em andamento, que pode ser retomado depois. */
    suspend fun cancel(id: String) = change { jobs ->
        if (jobs.any { it.id == id && it.status == JobStatus.Running }) current?.cancel()
        jobs.map { if (it.id == id && !it.status.isFinished && it.status != JobStatus.Running) it.copy(status = JobStatus.Cancelled) else it }
    }

    /** Libera os pedidos que sobraram da última vez. Chame [drain] em seguida. */
    suspend fun releaseHeld() = change { jobs -> jobs.map { if (it.status == JobStatus.Held) it.copy(status = JobStatus.Queued) else it } }

    suspend fun clearFinished() = change { jobs -> jobs.filterNot { it.status.isFinished } }

    /** Roda os pedidos até a fila esvaziar. Volta logo se outra chamada já faz isso: ela também rodará os novos. */
    suspend fun drain(strings: () -> Strings, listener: QueueListener = object : QueueListener {}) {
        var first = false
        change { jobs ->
            first = !draining
            draining = true
            jobs
        }
        if (!first) return
        try {
            while (runNext(strings(), listener)) Unit
        } catch (e: Throwable) {
            // Só ao falhar: no fim normal, runNext já liberou a vez, e outra chamada pode tê-la tomado.
            draining = false
            throw e
        }
    }

    private suspend fun runNext(strings: Strings, listener: QueueListener): Boolean = coroutineScope {
        lateinit var job: ScanJob
        // Só começa depois de aparecer como em andamento: assim um cancelamento nunca se perde.
        val scan = async(start = CoroutineStart.LAZY) { run(job, strings, listener) }
        var found = false
        change { jobs ->
            val next = jobs.firstOrNull { it.status == JobStatus.Queued }
            if (next == null) {
                draining = false
                return@change jobs
            }
            found = true
            job = next.copy(status = JobStatus.Running)
            current = scan
            jobs.map { if (it.id == next.id) job else it }
        }
        if (!found) {
            scan.cancel()
            return@coroutineScope false
        }
        listener.onStart(job)
        val outcome = try {
            scan.await()
        } catch (_: CancellationException) {
            // Se foi a fila inteira que parou, o pedido continua gravado como em andamento e volta em [restore].
            currentCoroutineContext().ensureActive()
            null
        }
        change { jobs ->
            current = null
            jobs.map { if (it.id == job.id) finished(it, outcome, strings) else it }
        }
        listener.onFinish(job, outcome)
        true
    }

    private suspend fun run(job: ScanJob, strings: Strings, listener: QueueListener): ScanRunOutcome {
        val request = job.toRequest() ?: return ScanRunOutcome.Failed(strings.scanCannotResume).also { listener.onLog(it.message) }
        return runner.run(request, strings, listener::onLog, listener::onProbeProgress, job.id, job.resume)
    }

    private fun finished(job: ScanJob, outcome: ScanRunOutcome?, strings: Strings): ScanJob = when (outcome) {
        null -> job.copy(status = JobStatus.Cancelled)
        is ScanRunOutcome.Failed -> job.copy(status = JobStatus.Failed, message = outcome.message)
        is ScanRunOutcome.Completed ->
            if (outcome.result.record == null) job.copy(status = JobStatus.Failed, message = strings.jobScopeBlocked)
            else job.copy(status = JobStatus.Done)
    }

    private fun jobOf(id: String, request: ScanRequest, resume: Boolean) =
        ScanJob(id, request.domain, AuditPreset.of(request.preset), request.profileId, request.authorization, time.now(), resume = resume)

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
        return repository.load().map {
            when (it.status) {
                JobStatus.Queued -> it.copy(status = JobStatus.Held)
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
    }
}
