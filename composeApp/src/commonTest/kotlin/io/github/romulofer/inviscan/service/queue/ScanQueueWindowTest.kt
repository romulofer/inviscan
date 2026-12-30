package io.github.romulofer.inviscan.service.queue

import io.github.romulofer.inviscan.i18n.StringsPt
import io.github.romulofer.inviscan.model.MaintenanceWindow
import io.github.romulofer.inviscan.model.ProgramProfile
import io.github.romulofer.inviscan.model.ScanPreset
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.model.ScanStatus
import io.github.romulofer.inviscan.model.WindowOverride
import io.github.romulofer.inviscan.platform.InMemoryKeyValueStore
import io.github.romulofer.inviscan.repository.ProfileRepository
import io.github.romulofer.inviscan.repository.QueueRepository
import io.github.romulofer.inviscan.repository.ScanHistoryRepository
import io.github.romulofer.inviscan.service.ScanRequest
import io.github.romulofer.inviscan.service.ScanRunner
import io.github.romulofer.inviscan.service.ScanService
import io.github.romulofer.inviscan.service.ToolInstaller
import io.github.romulofer.inviscan.service.audit.AuditRead
import io.github.romulofer.inviscan.service.audit.AuditStore
import io.github.romulofer.inviscan.service.window.ScanWindows
import io.github.romulofer.inviscan.support.FakeEnv
import io.github.romulofer.inviscan.support.FakeFileSystem
import io.github.romulofer.inviscan.support.OfflineTools
import io.github.romulofer.inviscan.support.ScriptedRunners
import io.github.romulofer.inviscan.util.Binaries
import io.github.romulofer.inviscan.util.TimeSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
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

/** Janela de 02:30 às 05:00 em Nova York, na véspera e no dia em que o horário de verão começa (2026-03-08). */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ScanQueueWindowTest {
    private val window = MaintenanceWindow(DayOfWeek.entries.toSet(), LocalTime(2, 30), LocalTime(5, 0), "America/New_York")
    private val override = WindowOverride("Posso escanear agora.", LocalDateTime(2026, 3, 7, 0, 0))
    private val passive = ScanPreset.custom(setOf(ScanStage.Crtsh, ScanStage.Subfinder))

    private inner class App(val test: TestScope, val fs: FakeFileSystem = FakeFileSystem()) {
        val epoch = Instant.parse("2026-03-07T00:00:00Z")
        val clock = object : Clock {
            override fun now() = epoch + test.testScheduler.currentTime.milliseconds
        }
        val env = FakeEnv()
        val runners = ScriptedRunners()
        val history = ScanHistoryRepository(env, fs)
        val profiles = ProfileRepository(InMemoryKeyValueStore()).also { it.save(ProgramProfile("p", "Prog", window = window)) }
        private val time = TimeSource { clock.now().toLocalDateTime(TimeZone.UTC) }
        private val service = ScanService(env, fs, runners, ToolInstaller(env, fs, OfflineTools, Binaries(env, fs)), history, time)
        val queue = ScanQueue(QueueRepository(env, fs), ScanRunner(service, profiles) { emptyList() }, ScanWindows(profiles, clock), time)

        /** `hora UTC, etapa e domínio`. */
        val starts = mutableListOf<String>()
        val logs = mutableListOf<String>()

        init {
            queue.addListener(object : QueueListener {
                override fun onLog(line: String) { logs += line }
            })
        }

        fun start() {
            test.backgroundScope.launch { queue.drain({ StringsPt }) }
        }

        /** Como o app aberto. */
        fun open() {
            test.backgroundScope.launch { queue.watchWindows(::start) }
        }

        fun onStage(stage: String, action: suspend () -> Unit = {}) {
            runners.before = {
                starts += "${clock.now()} ${runners.ran.last()}"
                if (it == stage) action()
            }
        }

        fun advanceTo(instant: String) {
            test.advanceTimeBy(Instant.parse(instant) - clock.now())
            test.runCurrent()
        }

        val job get() = queue.jobs.value.single()
        suspend fun audit() = (AuditStore(fs).read(history.getAll().single { it.status == ScanStatus.SUCCESS }) as AuditRead.Valid).audit
    }

    private fun request(domain: String = "example.com", profileId: String? = "p") = ScanRequest(domain, passive, profileId)

    @Test
    fun comecaPausaEContinuaNosLimitesDaJanela() = runTest {
        val app = App(this)
        app.onStage("crtsh") { delay(3.hours) }
        app.open()
        app.queue.add(request())
        app.start()
        runCurrent()
        assertEquals(JobStatus.Waiting, app.job.status)
        assertEquals(Instant.parse("2026-03-07T07:30:00Z"), app.job.opensAt)

        // Véspera, UTC-5: abre às 07:30 e fecha às 10:00 UTC.
        app.advanceTo("2026-03-07T07:29:59.999Z")
        assertTrue(app.starts.isEmpty())
        app.advanceTo("2026-03-07T09:59:59.999Z")
        assertEquals(JobStatus.Running, app.job.status)
        app.advanceTo("2026-03-07T10:00:00Z")
        assertEquals(JobStatus.Waiting, app.job.status)
        assertEquals(ScanStatus.INTERRUPTED, app.history.getAll().single().status)
        assertTrue(app.logs.last().startsWith("[!] A janela de testes fechou"), app.logs.last())

        // No dia do salto 02:30 não existe: abre às 03:00 (UTC-4), 07:00 UTC, e fecha às 09:00 UTC.
        assertEquals(Instant.parse("2026-03-08T07:00:00Z"), app.job.opensAt)
        app.onStage("crtsh") { delay(30.minutes) }
        app.advanceTo("2026-03-08T12:00:00Z")
        assertEquals(JobStatus.Done, app.job.status)
        assertEquals(
            listOf("2026-03-07T07:30:00Z subfinder example.com", "2026-03-07T07:30:00Z crtsh example.com", "2026-03-08T07:00:00Z crtsh example.com"),
            app.starts,
        )
        val audit = app.audit()
        assertEquals(window, audit.profile?.window)
        assertNull(audit.window)
        assertEquals(LocalDateTime(2026, 3, 8, 7, 0), audit.resumptions.single().resumedAt)
    }

    @Test
    fun quemEsperaNaoSeguraOsOutros() = runTest {
        val app = App(this)
        app.queue.add(request("fora.com"))
        app.queue.add(request("livre.com", profileId = null))
        // Volta em vez de esperar a janela.
        app.queue.drain({ StringsPt })
        assertEquals(mapOf("fora.com" to JobStatus.Waiting, "livre.com" to JobStatus.Done), app.queue.jobs.value.associate { it.domain to it.status })
        assertEquals(0, testScheduler.currentTime)
        app.queue.cancel(app.queue.jobs.value.first().id)
        assertEquals(JobStatus.Cancelled, app.queue.jobs.value.first().status)
    }

    @Test
    fun liberarForaDaJanelaRodaJaNaoPausaEFicaNaAuditoria() = runTest {
        val app = App(this)
        app.onStage("crtsh") { delay(48.hours) }
        app.queue.add(request())
        app.queue.drain({ StringsPt })
        app.queue.overrideWindow(app.job.id, override)
        app.queue.drain({ StringsPt })
        assertEquals(JobStatus.Done, app.job.status)
        assertTrue(app.starts.all { it.startsWith("2026-03-07T00:00:00Z") })
        assertEquals(override, app.audit().window?.override)
    }

    @Test
    fun mudarAJanelaDoPerfilValeParaQuemEsperaEParaQuemRoda() = runTest {
        val app = App(this)
        app.onStage("crtsh") { delay(3.hours) }
        app.queue.add(request())
        app.start()
        runCurrent()
        app.profiles.save(ProgramProfile("p", "Prog"))
        app.start()
        runCurrent()
        assertEquals(JobStatus.Running, app.job.status)
        app.profiles.save(ProgramProfile("p", "Prog", window = window))
        advanceTimeBy(1.minutes)
        assertEquals(JobStatus.Waiting, app.job.status)
    }

    @Test
    fun cancelarEnquantoAJanelaFechaNaoVoltaSozinho() = runTest {
        val app = App(this)
        val closing = CompletableDeferred<Unit>()
        app.onStage("crtsh") {
            try {
                awaitCancellation()
            } finally {
                // A ferramenta externa demora a morrer.
                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { closing.await() }
            }
        }
        app.open()
        app.queue.add(request())
        app.start()
        app.advanceTo("2026-03-07T10:00:00Z")
        app.queue.cancel(app.job.id)
        closing.complete(Unit)
        runCurrent()
        assertEquals(JobStatus.Cancelled, app.job.status)
    }

    @Test
    fun desisteDeUmaEtapaMaiorDoQueAJanela() = runTest {
        val app = App(this)
        app.onStage("subfinder") { awaitCancellation() }
        app.open()
        app.queue.add(request())
        app.start()
        app.advanceTo("2026-03-20T00:00:00Z")
        assertEquals(JobStatus.Failed, app.job.status)
        assertEquals(StringsPt.jobWindowTooShort, app.job.message)
        assertEquals(3, app.runners.ran.size)
    }

    @Test
    fun reabrirOAppEsqueceALiberacaoEEsperaOUsuario() = runTest {
        val old = App(this)
        old.queue.add(request("fora.com"))
        old.queue.add(request("liberado.com").copy(windowOverride = override))
        old.queue.checkWindows()
        assertEquals(listOf(JobStatus.Waiting, JobStatus.Queued), old.queue.jobs.value.map { it.status })
        val app = App(this, old.fs)
        app.queue.restore()
        assertTrue(app.queue.jobs.value.all { it.status == JobStatus.Held && it.windowOverride == null })
        app.queue.releaseHeld()
        app.queue.drain({ StringsPt })
        assertTrue(app.queue.jobs.value.all { it.status == JobStatus.Waiting })
        assertTrue(app.runners.ran.isEmpty())
    }
}
