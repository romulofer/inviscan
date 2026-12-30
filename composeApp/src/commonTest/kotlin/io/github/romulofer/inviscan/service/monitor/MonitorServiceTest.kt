package io.github.romulofer.inviscan.service.monitor

import io.github.romulofer.inviscan.i18n.StringsPt
import io.github.romulofer.inviscan.model.AuditPreset
import io.github.romulofer.inviscan.model.AuthorizationAck
import io.github.romulofer.inviscan.model.HttpHeader
import io.github.romulofer.inviscan.model.MaintenanceWindow
import io.github.romulofer.inviscan.model.Monitor
import io.github.romulofer.inviscan.model.MonitorRunStatus
import io.github.romulofer.inviscan.model.NotifyRule
import io.github.romulofer.inviscan.model.ProgramProfile
import io.github.romulofer.inviscan.model.ScanPreset
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.model.ScanStatus
import io.github.romulofer.inviscan.model.WindowOverride
import io.github.romulofer.inviscan.platform.InMemoryKeyValueStore
import io.github.romulofer.inviscan.platform.KeyValueStore
import io.github.romulofer.inviscan.platform.ScanNotice
import io.github.romulofer.inviscan.repository.MonitorRepository
import io.github.romulofer.inviscan.repository.ProfileRepository
import io.github.romulofer.inviscan.repository.QueueRepository
import io.github.romulofer.inviscan.repository.ScanHistoryRepository
import io.github.romulofer.inviscan.service.ScanRequest
import io.github.romulofer.inviscan.service.ScanRunner
import io.github.romulofer.inviscan.service.ScanService
import io.github.romulofer.inviscan.service.ToolInstaller
import io.github.romulofer.inviscan.service.audit.AuditRead
import io.github.romulofer.inviscan.service.audit.AuditStore
import io.github.romulofer.inviscan.service.queue.JobStatus
import io.github.romulofer.inviscan.service.queue.ScanQueue
import io.github.romulofer.inviscan.service.window.ScanWindows
import io.github.romulofer.inviscan.support.FakeEnv
import io.github.romulofer.inviscan.support.FakeFileSystem
import io.github.romulofer.inviscan.support.OfflineTools
import io.github.romulofer.inviscan.support.ScriptedRunners
import io.github.romulofer.inviscan.util.Binaries
import io.github.romulofer.inviscan.util.TimeSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class MonitorServiceTest {
    private val epoch = Instant.parse("2026-01-02T03:04:00Z")

    /** Tudo o que existe enquanto o app está aberto. [fs] é o que sobra quando ele fecha. */
    private inner class App(test: TestScope, val fs: FakeFileSystem = FakeFileSystem(), prefs: KeyValueStore = InMemoryKeyValueStore()) {
        private val clock = object : Clock {
            override fun now() = epoch + test.testScheduler.currentTime.let { kotlin.time.Duration.parse("${it}ms") }
        }
        private val time = TimeSource { clock.now().toLocalDateTime(TimeZone.UTC) }
        val scope = CoroutineScope(test.coroutineContext + kotlinx.coroutines.SupervisorJob(test.coroutineContext.job))
        val runners = ScriptedRunners()
        val notices = mutableListOf<ScanNotice>()
        val profiles = ProfileRepository(prefs)
        private val windows = ScanWindows(profiles, clock)
        private val env = FakeEnv()
        val history = ScanHistoryRepository(env, fs)
        private val runner = ScanRunner(ScanService(env, fs, runners, ToolInstaller(env, fs, OfflineTools, Binaries(env, fs)), history, time), profiles) { emptyList() }
        val queue = ScanQueue(QueueRepository(env, fs), runner, windows, time)
        val service: MonitorService = MonitorService(
            MonitorRepository(env, fs), queue, runner, profiles, history, windows, fs, { notices += it }, { StringsPt },
            { scope.launch { queue.drain({ StringsPt }) } }, clock,
        ).also(queue::addListener)

        val only get() = service.monitors.value.single()
        val crtshRuns get() = runners.ran.count { it.startsWith("crtsh") }

        /** O app morre: nada mais é gravado em [fs], nem o que o cancelamento grava. */
        suspend fun kill(): FakeFileSystem {
            val disk = FakeFileSystem()
            fs.files.forEach { (path, bytes) -> disk.writeBytes(path, bytes) }
            close()
            return disk
        }

        suspend fun close() = scope.coroutineContext.job.cancelAndJoin()
    }

    private val passive = ScanPreset.custom(setOf(ScanStage.Crtsh, ScanStage.Subfinder))
    private val active = ScanPreset.custom(setOf(ScanStage.Crtsh, ScanStage.Httprobe))
    private val ack = AuthorizationAck("Tenho autorização.", LocalDateTime(2026, 1, 1, 0, 0))

    private fun monitor(
        preset: ScanPreset = passive, notify: NotifyRule = NotifyRule.NewHost, profileId: String? = null, authorization: AuthorizationAck? = null,
        id: String = "m1", domain: String = "example.com",
    ) = Monitor(id, domain, AuditPreset.of(preset), profileId, intervalHours = 6, notify, authorization)

    /** Faz o crt.sh achar também [hosts], a partir de agora. */
    private fun App.alsoFinds(vararg hosts: String) {
        runners.extra = hosts.toSet()
    }

    private fun app(test: suspend TestScope.(App) -> Unit) = runTest {
        val app = App(this)
        test(app)
        app.close()
    }

    @Test
    fun rodaUmaVezPorIntervalo() = app { app ->
        app.service.add(monitor())
        val watcher = app.scope.launch { app.service.watch() }
        runCurrent()
        assertEquals(1, app.crtshRuns)
        advanceTimeBy(6.hours - 1.minutes)
        assertEquals(1, app.crtshRuns)
        advanceTimeBy(2.minutes)
        assertEquals(2, app.crtshRuns)
        advanceTimeBy(24.hours)
        assertEquals(6, app.crtshRuns)
        assertEquals(6, app.only.runs.size)
        assertTrue(app.only.runs.all { it.status == MonitorRunStatus.Done && it.hosts == 3 })
        watcher.cancel()
    }

    @Test
    fun naoSeSobrepoeASiMesmo() = app { app ->
        val gate = CompletableDeferred<Unit>()
        app.runners.before = { if (it == "crtsh") gate.await() }
        app.service.add(monitor())
        val watcher = app.scope.launch { app.service.watch() }
        advanceTimeBy(20.hours)
        app.service.runNow("m1")
        runCurrent()
        assertEquals(1, app.crtshRuns)
        assertEquals(1, app.queue.jobs.value.size)
        gate.complete(Unit)
        // Os intervalos perdidos não se acumulam.
        advanceTimeBy(5.minutes)
        assertEquals(2, app.crtshRuns)
        watcher.cancel()
    }

    @Test
    fun avisaSoDosHostsNovos() = app { app ->
        app.service.add(monitor())
        app.service.runDue()
        assertNull(app.only.lastRun!!.changes)
        advanceTimeBy(6.hours)
        app.service.runDue()
        assertTrue(app.only.lastRun!!.changes!!.isEmpty)
        assertTrue(app.notices.isEmpty())

        app.alsoFinds("novo.example.com", "outro.example.com")
        advanceTimeBy(6.hours)
        app.service.runDue()
        assertEquals(listOf("novo.example.com", "outro.example.com"), app.only.lastRun!!.changes!!.newHosts.hosts)
        val notice = app.notices.single()
        assertEquals(app.only.lastRun!!.scanId, notice.scanId)
        assertEquals(StringsPt.changeNewHosts(2), notice.text)

        // Some por falha de uma fonte e volta: não é novo de novo.
        app.alsoFinds()
        advanceTimeBy(6.hours)
        app.service.runDue()
        assertEquals(2, app.only.lastRun!!.changes!!.goneHosts.count)
        app.alsoFinds("novo.example.com")
        advanceTimeBy(6.hours)
        app.service.runDue()
        assertTrue(app.only.lastRun!!.changes!!.isEmpty)
        assertEquals(1, app.notices.size)
    }

    @Test
    fun hostJaVistoNumScanManualNaoENovoEApagarOHistoricoNaoOsRenova() = app { app ->
        app.service.add(monitor())
        app.service.runDue()
        app.alsoFinds("novo.example.com")
        advanceTimeBy(1.hours)
        app.queue.add(ScanRequest("example.com", passive))
        app.queue.drain({ StringsPt })
        advanceTimeBy(5.hours)
        app.service.runDue()
        assertTrue(app.only.lastRun!!.changes!!.newHosts.isEmpty)
        app.history.clear()
        advanceTimeBy(6.hours)
        app.service.runDue()
        assertTrue(app.only.lastRun!!.changes!!.newHosts.isEmpty)
        assertTrue(app.notices.isEmpty())
    }

    @Test
    fun continuaDepoisDeOAppSerMorto() = runTest {
        val old = App(this)
        old.runners.before = { if (it == "crtsh") awaitCancellation() }
        old.service.add(monitor())
        old.service.tick()
        runCurrent()
        val scanId = old.only.lastRun!!.scanId
        val app = App(this, old.kill())
        app.service.restore()
        assertEquals(MonitorRunStatus.Running, app.only.lastRun!!.status)

        app.service.runDue()
        assertEquals(listOf("crtsh example.com"), app.runners.ran)
        assertEquals(scanId, app.only.lastRun!!.scanId)
        assertEquals(MonitorRunStatus.Done, app.only.lastRun!!.status)
        assertEquals(ScanStatus.SUCCESS, app.history.getAll().single().status)
        // Não ficou nada esperando o usuário.
        assertTrue(app.queue.jobs.value.all { it.status == JobStatus.Done })
        app.close()
    }

    @Test
    fun comparaOScanQueTerminouLogoAntesDeOAppMorrer() = runTest {
        val old = App(this)
        old.service.add(monitor())
        old.service.runDue()
        old.alsoFinds("novo.example.com")
        advanceTimeBy(6.hours)
        val monitorsBefore = old.fs.files.getValue("/support/monitors/m1.json")
        old.service.runDue()
        val disk = old.kill()
        // Como se nada depois do fim do scan tivesse sido gravado.
        val run = """"status":"done","hosts":4"""
        val saved = disk.readText("/support/monitors.json")
        assertTrue(run in saved, saved)
        disk.writeText("/support/monitors.json", saved.replaceFirst(run, """"status":"running","hosts":0"""))
        disk.writeBytes("/support/monitors/m1.json", monitorsBefore)
        disk.delete("/support/scan_queue.json")

        val app = App(this, disk)
        app.service.runDue()
        assertTrue(app.runners.ran.isEmpty())
        assertEquals(listOf("novo.example.com"), app.only.lastRun!!.changes!!.newHosts.hosts)
        assertEquals(1, app.notices.size)
        app.close()
    }

    @Test
    fun desisteDeUmaEtapaQueNuncaTermina() = runTest {
        var app = App(this)
        app.service.add(monitor())
        var openings = 0
        while (app.service.monitors.value.singleOrNull()?.lastRun?.status != MonitorRunStatus.Failed) {
            assertTrue(++openings < 10)
            app.runners.before = { if (it == "crtsh") awaitCancellation() }
            app.service.tick()
            runCurrent()
            app = App(this, app.kill())
            app.service.restore()
            app.service.tick()
        }
        assertEquals(StringsPt.monitorStalled, app.only.lastRun!!.message)
        assertEquals(ScanStatus.INTERRUPTED, app.history.getAll().single().status)
        app.close()
    }

    @Test
    fun oSistemaParaOsMonitoresSemCancelarOsScansDoUsuario() = app { app ->
        val gate = CompletableDeferred<Unit>()
        app.runners.before = { if (it == "crtsh") gate.await() }
        app.service.add(monitor())
        app.service.tick()
        runCurrent()
        app.queue.add(ScanRequest("manual.com", passive))
        app.queue.suspendMonitors()
        gate.complete(Unit)
        testScheduler.advanceUntilIdle()
        assertEquals(mapOf("manual.com" to JobStatus.Done), app.queue.jobs.value.associate { it.domain to it.status })
        assertEquals(MonitorRunStatus.Running, app.only.lastRun!!.status)
        app.runners.ran.clear()
        app.service.runDue()
        assertEquals(listOf("crtsh example.com"), app.runners.ran)
        assertEquals(MonitorRunStatus.Done, app.only.lastRun!!.status)
    }

    @Test
    fun cancelarContaComoExecucaoEPausarParaDeRodar() = app { app ->
        app.runners.before = { if (it == "crtsh") awaitCancellation() }
        app.service.add(monitor())
        app.service.tick()
        runCurrent()
        app.queue.cancel(app.only.lastRun!!.scanId!!)
        runCurrent()
        assertEquals(MonitorRunStatus.Cancelled, app.only.lastRun!!.status)
        app.service.tick()
        runCurrent()
        assertEquals(1, app.crtshRuns)

        app.runners.before = {}
        app.service.setEnabled("m1", false)
        advanceTimeBy(24.hours)
        app.service.runDue()
        assertEquals(1, app.crtshRuns)
        app.service.runNow("m1")
        runCurrent()
        assertEquals(2, app.crtshRuns)
        app.service.setEnabled("m1", true)
        app.service.runDue()
        assertEquals(2, app.crtshRuns)
    }

    @Test
    fun pausarTiraDaFilaEApagarCancelaOQueRoda() = app { app ->
        app.runners.before = { if (it == "crtsh") awaitCancellation() }
        app.service.add(monitor())
        app.service.add(monitor(id = "m2", domain = "b.com"))
        app.service.tick()
        runCurrent()
        app.service.setEnabled("m2", false)
        assertEquals(MonitorRunStatus.Cancelled, app.service.monitors.value.single { it.id == "m2" }.lastRun!!.status)
        app.service.remove("m1")
        runCurrent()
        assertEquals(listOf("m2"), app.service.monitors.value.map { it.id })
        assertTrue(app.queue.jobs.value.all { it.status == JobStatus.Cancelled })
        assertEquals(listOf("subfinder example.com", "crtsh example.com"), app.runners.ran)
    }

    @Test
    fun etapasAtivasUsamAAutorizacaoGravadaNoMonitor() = app { app ->
        app.service.add(monitor(active, authorization = ack))
        app.service.runDue()
        assertEquals(MonitorRunStatus.Done, app.only.lastRun!!.status)
        val record = app.history.getAll().single()
        val audit = app.fs.readText(record.outputDir + "/audit.json")
        assertTrue("Tenho autorização." in audit)
        assertTrue(app.fs.files.keys.any { it == "/support/monitors.json" })
        assertEquals(AuditStore(app.fs).verify(record)?.let { it::class.simpleName }, "Checked")
    }

    @Test
    fun recusaSemGerarTrafego() = app { app ->
        app.profiles.save(ProgramProfile("p", "Prog", headers = listOf(HttpHeader("X-Bounty", "", sensitive = true))))
        app.service.add(monitor(active, id = "sem-ack"))
        app.service.add(monitor(active, id = "sem-valor", profileId = "p", authorization = ack))
        app.service.add(monitor(passive, id = "sem-perfil", profileId = "apagado"))
        app.service.add(monitor(id = "outra-versao").copy(preset = AuditPreset("custom", listOf("crtsh", "futuro"))))
        app.service.runDue()
        assertTrue(app.runners.ran.isEmpty())
        val last = app.service.monitors.value.associate { it.id to it.lastRun!! }
        assertTrue(last.values.all { it.status == MonitorRunStatus.Failed })
        assertEquals(StringsPt.monitorNoAuthorization, last.getValue("sem-ack").message)
        assertEquals(StringsPt.monitorMissingHeaders("X-Bounty"), last.getValue("sem-valor").message)
        assertEquals(StringsPt.scanProfileNotFound("apagado"), last.getValue("sem-perfil").message)
        assertEquals(StringsPt.monitorUnknownPreset, last.getValue("outra-versao").message)
        // Tenta de novo só no próximo intervalo.
        app.service.runDue()
        assertTrue(app.service.monitors.value.all { it.runs.size == 1 })
    }

    /** 05:00 a 07:00 UTC; os testes começam às 03:04. */
    private val window = MaintenanceWindow(DayOfWeek.entries.toSet(), LocalTime(5, 0), LocalTime(7, 0), "UTC")

    @Test
    fun soRodaDentroDaJanelaEContinuaNaProxima() = app { app ->
        val gate = CompletableDeferred<Unit>()
        app.runners.before = { if (it == "crtsh") gate.await() }
        app.service.add(monitor().copy(window = window, intervalHours = 26))
        val watcher = app.scope.launch { app.service.watch() }
        advanceTimeBy(1.hours + 55.minutes)
        assertTrue(app.runners.ran.isEmpty())
        assertNull(app.only.lastRun)
        advanceTimeBy(2.minutes)
        assertEquals(listOf("subfinder example.com", "crtsh example.com"), app.runners.ran)

        // A janela fecha no meio do scan. Do lado de fora, nada roda.
        advanceTimeBy(2.hours)
        gate.complete(Unit)
        assertEquals(ScanStatus.INTERRUPTED, app.history.getAll().single().status)
        advanceTimeBy(21.hours)
        assertEquals(2, app.runners.ran.size)
        assertEquals(MonitorRunStatus.Running, app.only.lastRun!!.status)
        advanceTimeBy(1.hours + 2.minutes)
        assertEquals("crtsh example.com", app.runners.ran.last())
        assertEquals(3, app.runners.ran.size)
        assertEquals(MonitorRunStatus.Done, app.only.lastRun!!.status)
        // A próxima fica na hora quando a janela já fechou: só roda no outro dia.
        advanceTimeBy(23.hours)
        assertEquals(1, app.only.runs.size)
        advanceTimeBy(1.hours + 1.minutes)
        assertEquals(2, app.only.runs.size)
        watcher.cancel()
    }

    @Test
    fun conferenciaAgendadaNaoFicaEsperandoAJanela() = runTest {
        val prefs = InMemoryKeyValueStore()
        val old = App(this, prefs = prefs)
        old.profiles.save(ProgramProfile("p", "Prog", window = window))
        old.runners.before = { if (it == "crtsh") awaitCancellation() }
        old.service.add(monitor(profileId = "p"))
        old.service.runDue()
        assertTrue(old.runners.ran.isEmpty())
        advanceTimeBy(3.hours)
        // Volta quando a janela fecha, com o scan pela metade.
        old.service.runDue()
        assertEquals(MonitorRunStatus.Running, old.only.lastRun!!.status)
        assertEquals(Instant.parse("2026-01-02T07:00:00Z"), epoch + testScheduler.currentTime.milliseconds)

        val app = App(this, old.kill(), prefs)
        app.service.runDue()
        assertTrue(app.runners.ran.isEmpty())
        advanceTimeBy(22.hours)
        app.service.runDue()
        assertEquals(listOf("crtsh example.com"), app.runners.ran)
        assertEquals(MonitorRunStatus.Done, app.only.lastRun!!.status)
        app.close()
    }

    @Test
    fun rodarAgoraForaDaJanelaFicaNaAuditoria() = app { app ->
        app.service.add(monitor().copy(window = window))
        app.service.runNow("m1", WindowOverride("Posso escanear agora.", LocalDateTime(2026, 1, 2, 3, 4)))
        runCurrent()
        assertEquals(MonitorRunStatus.Done, app.only.lastRun!!.status)
        val audit = (AuditStore(app.fs).read(app.history.getAll().single()) as AuditRead.Valid).audit
        assertEquals("Posso escanear agora.", audit.window?.override?.text)
        assertEquals(window, audit.window?.monitor)
        // Vale só para aquele scan.
        advanceTimeBy(24.hours)
        app.service.runDue()
        assertEquals(1, app.only.runs.size)
    }

    @Test
    fun scanVazioNaoContaComoTudoSumiu() = app { app ->
        app.service.add(monitor(notify = NotifyRule.AnyChange))
        app.service.runDue()
        app.runners.offline = true
        advanceTimeBy(6.hours)
        app.service.runDue()
        assertEquals(StringsPt.monitorNothingFound, app.only.lastRun!!.message)
        app.runners.offline = false
        advanceTimeBy(6.hours)
        app.service.runDue()
        assertTrue(app.only.lastRun!!.changes!!.isEmpty)
        assertTrue(app.notices.isEmpty())
    }

    @Test
    fun arquivoCorrompidoOuComIdPerigosoNaoImpedeOUso() = app { app ->
        app.fs.writeText("/support/monitors.json", "[{")
        app.service.restore()
        assertTrue(app.service.monitors.value.isEmpty())
        val repository = MonitorRepository(FakeEnv(), app.fs)
        repository.save(listOf(monitor(id = "../../x"), monitor(id = "ok")))
        assertEquals(listOf("ok"), repository.load().map { it.id })
    }
}
