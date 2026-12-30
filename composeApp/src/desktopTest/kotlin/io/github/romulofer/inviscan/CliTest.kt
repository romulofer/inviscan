package io.github.romulofer.inviscan

import io.github.romulofer.inviscan.i18n.StringsPt
import io.github.romulofer.inviscan.model.AuditPreset
import io.github.romulofer.inviscan.model.MaintenanceWindow
import io.github.romulofer.inviscan.model.Monitor
import io.github.romulofer.inviscan.model.NotifyRule
import io.github.romulofer.inviscan.model.ProgramProfile
import io.github.romulofer.inviscan.model.ScanPreset
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.model.ScopeRules
import io.github.romulofer.inviscan.platform.InMemoryKeyValueStore
import io.github.romulofer.inviscan.platform.JvmAesGcmCipher
import io.github.romulofer.inviscan.platform.Os
import io.github.romulofer.inviscan.service.audit.AuditRead
import io.github.romulofer.inviscan.service.audit.AuditStore
import io.github.romulofer.inviscan.support.FakeDnsResolver
import io.github.romulofer.inviscan.support.FakeEnv
import io.github.romulofer.inviscan.support.FakeFileSystem
import io.github.romulofer.inviscan.support.FakeHttpTransport
import io.github.romulofer.inviscan.support.FakeProcessRunner
import io.github.romulofer.inviscan.support.OfflineTools
import io.github.romulofer.inviscan.support.response
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

class CliTest {
    private val dir: File = Files.createTempDirectory("inviscan-cli").toFile()
    private val lock = InstanceLock(dir.path)
    private val http = FakeHttpTransport().apply {
        responder = { response(body = """[{"name_value":"www.example.com\ndev.example.com"}]""") }
    }
    private val container = AppContainer(
        FakeEnv(), FakeFileSystem(), FakeProcessRunner(), http, OfflineTools, InMemoryKeyValueStore(), FakeDnsResolver(), JvmAesGcmCipher(),
    )
    private val lines = mutableListOf<String>()
    private suspend fun run(vararg args: String) = Cli(container, lock, DesktopNotifier(Os.Linux), lines::add).run(parseCli(args.toList(), StringsPt))

    @AfterTest
    fun cleanUp() {
        lock.release()
        dir.deleteRecursively()
    }

    @Test
    fun entendeOsArgumentos() {
        fun parse(line: String) = parseCli(line.split(' '), StringsPt)
        assertEquals(CliCommand.Scan("a.com", null, ScanPreset.Passive, false), parse("--scan a.com"))
        assertEquals(CliCommand.Scan("a.com", "p", ScanPreset.Quick, true), parse("--scan a.com --authorized --preset quick --profile p"))
        assertEquals(CliCommand.Monitors, parse("--monitors"))
        assertEquals(CliCommand.Help, parse("--help"))
        for (bad in listOf("--scan", "--scan --profile p", "--scan a.com --profile", "--scan a.com --profile --authorized", "--scan a.com b.com", "--scan a.com --preset x", "--monitors x", "a.com")) {
            assertIs<CliCommand.Invalid>(parse(bad), bad)
        }
    }

    @Test
    fun recusaAntesDeEscanear() = runTest {
        container.profiles.save(ProgramProfile("p1", "Prog", scope = ScopeRules(include = listOf("*.outro.org"))))
        container.profiles.save(ProgramProfile("p2", "Igual"))
        container.profiles.save(ProgramProfile("p3", "Igual"))
        assertEquals(ExitCode.USAGE, run("--scan", "example.com", "--preset", "quick"))
        assertTrue(StringsPt.cliNeedsAuthorization in lines)
        assertEquals(ExitCode.USAGE, run("--scan", "exemplo ruim"))
        assertEquals(ExitCode.USAGE, run("--scan", "example.com", "--profile", "Prog"))
        assertEquals(ExitCode.USAGE, run("--scan", "example.com", "--profile", "Igual"))
        assertEquals(ExitCode.USAGE, run("--scan", "example.com", "--profile", "nenhum"))
        assertTrue(http.requests.isEmpty())
        assertTrue(container.history.getAll().isEmpty())
    }

    @Test
    fun escaneiaEGravaNoHistorico() = runTest {
        assertEquals(ExitCode.OK, run("--scan", "example.com"))
        assertEquals("example.com", container.history.getAll().single().domain)
        assertTrue(lines.any { "dev.example.com" in it || "example.com" in it })
    }

    @Test
    fun respeitaAJanelaDoPerfil() = runTest {
        // Só no dia em que não estamos, em qualquer fuso.
        val today = kotlin.time.Clock.System.now().toLocalDateTime(TimeZone.UTC).dayOfWeek
        val window = MaintenanceWindow(setOf(DayOfWeek.entries[(today.ordinal + 3) % 7]), LocalTime(1, 0), LocalTime(5, 0), "UTC")
        container.profiles.save(ProgramProfile("p", "Prog", window = window))
        assertEquals(ExitCode.OUTSIDE_WINDOW, run("--scan", "example.com", "--profile", "p"))
        assertTrue(http.requests.isEmpty())
        assertTrue("--outside-window" in lines.single())
        assertEquals(ExitCode.OK, run("--scan", "example.com", "--profile", "p", "--outside-window"))
        val audit = (AuditStore(container.fs).read(container.history.getAll().single()) as AuditRead.Valid).audit
        assertEquals("--outside-window", audit.window?.override?.text)
        assertEquals(window, audit.profile?.window)

        container.monitors.add(Monitor("m", "example.com", AuditPreset.of(ScanPreset.custom(setOf(ScanStage.Crtsh))), "p", 24, NotifyRule.NewHost))
        assertEquals(ExitCode.OK, run("--monitors"))
        assertEquals(StringsPt.cliNoMonitorsDue, lines.last())
    }

    @Test
    fun rodaOsMonitoresNaHora() = runTest {
        container.monitors.add(Monitor("m", "example.com", AuditPreset.of(ScanPreset.custom(setOf(ScanStage.Crtsh))), intervalHours = 24, notify = NotifyRule.NewHost))
        assertEquals(ExitCode.OK, run("--monitors"))
        assertEquals(StringsPt.cliMonitorResult("example.com", StringsPt.jobDone, StringsPt.monitorFirstRun), lines.last())
        assertEquals(ExitCode.OK, run("--monitors"))
        assertEquals(StringsPt.cliNoMonitorsDue, lines.last())
        assertEquals(1, container.history.getAll().size)
    }

    @Test
    fun naoRodaComOutroAberto() = runTest {
        // Outro processo: no mesmo, a JVM recusa a trava de outro jeito, tratado igual.
        val other = InstanceLock(dir.path)
        assertTrue(other.tryAcquire())
        assertFalse(lock.tryAcquire())
        assertEquals(ExitCode.BUSY, run("--scan", "example.com"))
        assertEquals(ExitCode.OK, run("--monitors"))
        assertTrue(container.history.getAll().isEmpty())
        other.release()
        assertTrue(lock.tryAcquire())
    }
}
