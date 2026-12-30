package io.github.romulofer.inviscan.service.queue

import io.github.romulofer.inviscan.i18n.StringsPt
import io.github.romulofer.inviscan.model.ProgramProfile
import io.github.romulofer.inviscan.model.ScanPreset
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.model.ScanStatus
import io.github.romulofer.inviscan.model.ScopeRules
import io.github.romulofer.inviscan.platform.InMemoryKeyValueStore
import io.github.romulofer.inviscan.repository.ProfileRepository
import io.github.romulofer.inviscan.repository.QueueRepository
import io.github.romulofer.inviscan.repository.ScanHistoryRepository
import io.github.romulofer.inviscan.service.ScanRequest
import io.github.romulofer.inviscan.service.ScanRunOutcome
import io.github.romulofer.inviscan.service.ScanRunner
import io.github.romulofer.inviscan.service.ScanService
import io.github.romulofer.inviscan.service.ToolInstaller
import io.github.romulofer.inviscan.service.window.ScanWindows
import io.github.romulofer.inviscan.support.FakeEnv
import io.github.romulofer.inviscan.support.FakeFileSystem
import io.github.romulofer.inviscan.support.OfflineTools
import io.github.romulofer.inviscan.support.ScriptedRunners
import io.github.romulofer.inviscan.util.Binaries
import io.github.romulofer.inviscan.util.TimeSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ScanQueueTest {
    private class App(val fs: FakeFileSystem = FakeFileSystem()) {
        val env = FakeEnv()
        val runners = ScriptedRunners()
        val history = ScanHistoryRepository(env, fs)
        val profiles = ProfileRepository(InMemoryKeyValueStore())
        private val time = TimeSource { LocalDateTime(2026, 1, 2, 3, 4) }
        private val service = ScanService(env, fs, runners, ToolInstaller(env, fs, OfflineTools, Binaries(env, fs)), history, time)
        val queue = ScanQueue(QueueRepository(env, fs), ScanRunner(service, profiles) { emptyList() }, ScanWindows(profiles), time)
        val finished = mutableListOf<Pair<String, ScanRunOutcome?>>()

        init {
            queue.addListener(object : QueueListener {
                override suspend fun onFinish(job: ScanJob, outcome: ScanRunOutcome?) { finished += job.domain to outcome }
            })
        }

        suspend fun drain() = queue.drain({ StringsPt })
        val statuses get() = queue.jobs.value.associate { it.domain to it.status }
    }

    private val passive = ScanPreset.custom(setOf(ScanStage.Crtsh, ScanStage.Subfinder))
    private fun request(domain: String, profileId: String? = null) = ScanRequest(domain, passive, profileId)

    /** Segura a etapa crt.sh de cada scan até [gate] terminar. */
    private fun App.holdAtCrtsh(gate: CompletableDeferred<Unit>) {
        runners.before = { if (it == "crtsh") gate.await() }
    }

    @Test
    fun rodaUmPorVezNaOrdemMesmoComVariasChamadas() = runTest {
        val app = App()
        val gate = CompletableDeferred<Unit>()
        app.holdAtCrtsh(gate)
        for (domain in listOf("a.com", "b.com", "c.com")) launch { app.queue.add(request(domain)); app.drain() }
        runCurrent()
        assertEquals(listOf("subfinder a.com", "crtsh a.com"), app.runners.ran)
        assertEquals(mapOf("a.com" to JobStatus.Running, "b.com" to JobStatus.Queued, "c.com" to JobStatus.Queued), app.statuses)
        gate.complete(Unit)
        testScheduler.advanceUntilIdle()
        assertEquals(listOf("a.com", "b.com", "c.com").flatMap { listOf("subfinder $it", "crtsh $it") }, app.runners.ran)
        assertTrue(app.statuses.values.all { it == JobStatus.Done })
        assertEquals(app.queue.jobs.value.map { it.id }.toSet(), app.history.getAll().map { it.id }.toSet())

        // Depois de esvaziar, a fila aceita outro.
        app.queue.add(request("d.com"))
        app.drain()
        assertEquals(JobStatus.Done, app.statuses["d.com"])
    }

    @Test
    fun cancelarInterrompeSoAqueleScanEEleEContinuado() = runTest {
        val app = App()
        val gate = CompletableDeferred<Unit>()
        app.holdAtCrtsh(gate)
        val first = app.queue.add(request("example.com"))
        val waiting = app.queue.add(request("b.com"))
        app.queue.add(request("c.com"))
        val worker = launch { app.drain() }
        runCurrent()
        app.queue.cancel(waiting.id)
        app.queue.cancel(first.id)
        gate.complete(Unit)
        worker.join()
        assertEquals(mapOf("example.com" to JobStatus.Cancelled, "b.com" to JobStatus.Cancelled, "c.com" to JobStatus.Done), app.statuses)
        assertEquals(listOf("example.com" to true, "c.com" to false), app.finished.map { (domain, outcome) -> domain to (outcome == null) })
        assertEquals(ScanStatus.INTERRUPTED, app.history.getAll().single { it.id == first.id }.status)

        app.runners.ran.clear()
        app.queue.resume(first.id, request("example.com"))
        app.drain()
        assertEquals(listOf("crtsh example.com"), app.runners.ran)
        assertEquals(ScanStatus.SUCCESS, app.history.getAll().single { it.id == first.id }.status)
        assertEquals(JobStatus.Done, app.statuses["example.com"])
    }

    @Test
    fun falhasNaoParamAFila() = runTest {
        val app = App()
        app.profiles.save(ProgramProfile("p", "Prog", scope = ScopeRules(include = listOf("*.outro.org"))))
        app.runners.before = { if (it == "crtsh" && app.runners.ran.last().endsWith(" a.com")) error("quebrou") }
        app.queue.add(request("a.com"))
        app.queue.add(request("b.com", "p"))
        app.queue.add(request("c.com", "apagado"))
        app.queue.add(request("d.com"))
        app.drain()
        assertEquals(
            mapOf("a.com" to JobStatus.Failed, "b.com" to JobStatus.Failed, "c.com" to JobStatus.Failed, "d.com" to JobStatus.Done), app.statuses,
        )
        val messages = app.queue.jobs.value.map { it.message }
        assertTrue("quebrou" in messages[0].orEmpty())
        assertEquals(listOf(StringsPt.jobScopeBlocked, StringsPt.scanProfileNotFound("apagado"), null), messages.drop(1))
    }

    /** O app fecha com um scan em andamento e outro na fila. */
    private suspend fun TestScope.reopened(): App {
        val old = App()
        old.holdAtCrtsh(CompletableDeferred())
        old.queue.add(request("example.com"))
        old.queue.add(request("b.com"))
        val worker = launch { old.drain() }
        runCurrent()
        val disk = FakeFileSystem()
        old.fs.files.forEach { (path, bytes) -> disk.writeBytes(path, bytes) }
        worker.cancelAndJoin()
        return App(disk)
    }

    @Test
    fun filaSobreviveAoFechamentoMasEsperaOUsuario() = runTest {
        val app = reopened()
        app.queue.restore()
        assertEquals(mapOf("example.com" to JobStatus.Held, "b.com" to JobStatus.Held), app.statuses)
        assertEquals(listOf(true, false), app.queue.jobs.value.map { it.resume })
        assertEquals(ScanStatus.INTERRUPTED, app.history.getAll().single().status)
        app.drain()
        assertTrue(app.runners.ran.isEmpty())

        // Um pedido novo não espera os parados.
        app.queue.add(request("novo.com"))
        app.drain()
        assertEquals(listOf("subfinder novo.com", "crtsh novo.com"), app.runners.ran)

        app.runners.ran.clear()
        app.queue.releaseHeld()
        app.drain()
        assertEquals(listOf("crtsh example.com", "subfinder b.com", "crtsh b.com"), app.runners.ran)
        assertTrue(app.statuses.values.all { it == JobStatus.Done })
        assertEquals(3, app.history.getAll().size)
    }

    @Test
    fun pedidoNovoAntesDeLerAFilaGravadaNaoAApaga() = runTest {
        val app = reopened()
        app.queue.add(request("novo.com"))
        assertEquals(listOf("example.com", "b.com", "novo.com"), app.queue.jobs.value.map { it.domain })
    }

    @Test
    fun filaCorrompidaComecaVaziaELimparTerminadosMantemOsPendentes() = runTest {
        val app = App()
        app.fs.writeText("/support/scan_queue.json", "{")
        app.queue.restore()
        assertTrue(app.queue.jobs.value.isEmpty())
        app.queue.add(request("a.com"))
        app.drain()
        app.queue.add(request("b.com"))
        app.queue.clearFinished()
        assertEquals(mapOf("b.com" to JobStatus.Queued), app.statuses)
    }
}
