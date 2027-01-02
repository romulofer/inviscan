package io.github.romulofer.inviscan.service.checkpoint

import io.github.romulofer.inviscan.i18n.StringsPt
import io.github.romulofer.inviscan.model.AuthorizationAck
import io.github.romulofer.inviscan.model.HttpHeader
import io.github.romulofer.inviscan.model.ProgramProfile
import io.github.romulofer.inviscan.model.ScanPreset
import io.github.romulofer.inviscan.model.ScanRecord
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.model.ScanStatus
import io.github.romulofer.inviscan.model.ScopeRules
import io.github.romulofer.inviscan.platform.InMemoryKeyValueStore
import io.github.romulofer.inviscan.repository.ProfileRepository
import io.github.romulofer.inviscan.repository.ScanHistoryRepository
import io.github.romulofer.inviscan.service.ScanService
import io.github.romulofer.inviscan.service.ToolInstaller
import io.github.romulofer.inviscan.service.audit.AuditRead
import io.github.romulofer.inviscan.service.audit.AuditStore
import io.github.romulofer.inviscan.service.audit.AuditVerdict
import io.github.romulofer.inviscan.support.FakeEnv
import io.github.romulofer.inviscan.support.FakeFileSystem
import io.github.romulofer.inviscan.support.OfflineTools
import io.github.romulofer.inviscan.support.ScriptedRunners
import io.github.romulofer.inviscan.util.Binaries
import io.github.romulofer.inviscan.util.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScanResumeTest {
    /** Um app: disco, histórico e etapas próprios. */
    private inner class App(val fs: FakeFileSystem = FakeFileSystem()) {
        val env = FakeEnv()
        val runners = ScriptedRunners()
        val history = ScanHistoryRepository(env, fs)
        val checkpoints = CheckpointStore(env, fs)
        var minute = 5
        var sources = setOf(ScanStage.Wayback)
        val service = ScanService(
            env, fs, runners, ToolInstaller(env, fs, OfflineTools, Binaries(env, fs)), history, TimeSource { at(minute) },
            secrets = { listOf("segredo-123") }, enabledSources = { sources },
        )

        suspend fun scan(preset: ScanPreset = ScanPreset.Complete, profile: ProgramProfile? = null, id: String = ID) =
            service.scanDomainWithProgress("example.com", StringsPt, preset, profile, scanId = id)

        suspend fun resume(profile: ProgramProfile? = null, ack: AuthorizationAck? = null) = service.resume(ID, StringsPt, profile, ack)

        suspend fun interruptAt(stage: String, profile: ProgramProfile? = null, preset: ScanPreset = ScanPreset.Complete, error: () -> Throwable = { CancellationException("cancelado") }) {
            runners.before = { if (it == stage) throw error() }
            assertFailsWith<Exception> { scan(preset, profile) }
            runners.before = {}
            runners.ran.clear()
        }

        fun record() = history.getAll().single()
        fun file(name: String) = fs.readText("${record().outputDir}/$name")
        fun audit() = assertIs<AuditRead.Valid>(AuditStore(fs).read(record())).audit
    }

    private fun at(minute: Int) = LocalDateTime(2026, 1, 2, 3, minute)

    private val stages = listOf("subfinder", "assetfinder", "crtsh", "wayback", "ffuf", "dns", "prober", "pages", "favicons", "gowitness")

    @Test
    fun retomarDeQualquerEtapaDaOMesmoResultadoDeUmScanInteiro() = runTest {
        val whole = App().apply { scan() }
        assertTrue(whole.runners.ran.map { it.substringBefore(' ') }.toSet().containsAll(stages), "${whole.runners.ran}")
        for (stage in stages) {
            val app = App()
            app.interruptAt(stage)
            assertEquals(ScanStatus.INTERRUPTED, app.record().status, stage)
            val outcome = assertNotNull(app.resume(), stage)

            for (name in listOf("hosts.json", "subdominios_unicos.txt", "subdominios_unicos_ativos.txt", "probe.json", "meta.json")) {
                assertEquals(whole.file(name), app.file(name), "$stage: $name")
            }
            assertEquals(ScanStatus.SUCCESS, app.record().status, stage)
            assertEquals(whole.record().copy(auditSha256 = null), outcome.record?.copy(auditSha256 = null), stage)
            assertEquals(whole.runners.iconTargets, app.runners.iconTargets, stage)
            assertEquals(1, app.fs.list("/docs/inviscan").size, stage)
            assertNull(app.checkpoints.load(ID), stage)
            assertTrue(assertIs<AuditVerdict.Checked>(AuditStore(app.fs).verify(app.record())).check.isComplete, stage)
        }
    }

    @Test
    fun retomarNasFerramentasExtrasDaOMesmoResultado() = runTest {
        val preset = ScanPreset.custom(ScanStage.entries.filter { !it.isSource }.toSet())
        val whole = App().apply { scan(preset) }
        for (stage in listOf("vhosts", "naabu", "httpx", "nuclei", "gowitness")) {
            val app = App()
            app.interruptAt(stage, preset = preset)
            assertNotNull(app.resume(), stage)
            for (name in listOf("hosts.json", "subdominios_unicos_ativos.txt", "probe.json", "naabu.jsonl", "httpx.jsonl", "nuclei.jsonl")) {
                assertEquals(whole.file(name), app.file(name), "$stage: $name")
            }
        }
    }

    @Test
    fun soRodaOQueFaltava() = runTest {
        val app = App()
        app.interruptAt("prober")
        app.resume()
        assertEquals(listOf("prober", "pages", "favicons", "gowitness"), app.runners.ran)
    }

    @Test
    fun falhaDeUmaEtapaTambemPodeSerRetomada() = runTest {
        val app = App()
        app.interruptAt("ffuf") { IllegalStateException("quebrou") }
        app.resume()
        assertEquals("ffuf example.com", app.runners.ran.first())
    }

    /** Sem chance de reagir: só vale o que já estava no disco. */
    @Test
    fun appMortoNoMeioDoScanEMarcadoERetomado() = runTest {
        val whole = App().apply { scan() }
        for (stage in stages) {
            val disk = FakeFileSystem()
            val killed = App()
            killed.runners.before = { if (it == stage) killed.fs.files.forEach { (path, bytes) -> disk.writeBytes(path, bytes) } }
            killed.scan()

            val app = App(disk)
            assertEquals(ScanStatus.RUNNING, app.record().status, stage)
            app.service.recoverInterrupted()
            assertEquals(ScanStatus.INTERRUPTED, app.record().status, stage)
            app.resume()
            assertEquals(whole.file("hosts.json"), app.file("hosts.json"), stage)
        }
    }

    @Test
    fun auditoriaRegistraARetomadaETodosOsComandosSemSegredos() = runTest {
        val app = App()
        val ack = AuthorizationAck("sim", at(1))
        app.interruptAt("prober")
        assertTrue(app.fs.files.values.none { "segredo-123" in it.decodeToString() })
        app.resume(ack = ack)
        val audit = app.audit()
        val resumption = audit.resumptions.single()
        assertEquals(ack, resumption.authorization)
        assertEquals(listOf("subfinder", "assetfinder", "crtsh", "wayback", "ffuf", "dns", "candidates"), resumption.completedStages)
        // O prober rodou duas vezes, e a primeira também chegou ao alvo.
        assertEquals(2, audit.commands.count { it.command.first() == "prober" })
        assertTrue(app.fs.files.values.none { "segredo-123" in it.decodeToString() })
    }

    @Test
    fun auditoriaSeguinteApontaParaOScanRetomado() = runTest {
        val app = App()
        app.interruptAt("prober")
        app.minute = 6
        app.scan(id = "scan-2")
        app.minute = 7
        app.resume()
        app.minute = 8
        val last = assertNotNull(app.scan(id = "scan-3").record)
        assertEquals(ID, assertIs<AuditRead.Valid>(AuditStore(app.fs).read(last)).audit.previous?.scanId)
        assertEquals(listOf("scan-3", "scan-2", ID), app.history.getAll().map { it.id })
    }

    @Test
    fun valeOEscopoAtualDoPerfil() = runTest {
        fun profile(vararg exclude: String) = ProgramProfile(
            "p", "Prog", headers = listOf(HttpHeader("X-Token", "token-secreto", sensitive = true)),
            scope = ScopeRules(include = listOf("*.example.com", "example.com"), exclude = exclude.toList()),
        )
        val app = App()
        app.interruptAt("favicons", profile())
        app.runners.iconTargets.clear()
        app.resume(profile("dev.example.com"))
        assertTrue(app.runners.iconTargets.isNotEmpty() && app.runners.iconTargets.none { it.host == "dev.example.com" })
        assertEquals(emptyList(), app.audit().profile?.scope?.exclude)
        assertEquals(listOf("dev.example.com"), app.audit().resumptions.single().profile?.scope?.exclude)
        assertTrue(app.fs.files.values.none { "token-secreto" in it.decodeToString() })

        val blocked = App()
        blocked.interruptAt("prober", profile())
        val outcome = blocked.resume(profile("example.com"))
        assertNull(assertNotNull(outcome).record)
        assertTrue(blocked.runners.ran.isEmpty())
        assertEquals(ScanStatus.INTERRUPTED, blocked.record().status)
    }

    @Test
    fun fonteDesligadaDepoisNaoEConsultada() = runTest {
        val app = App()
        app.interruptAt("crtsh")
        app.sources = setOf(ScanStage.CertSpotter)
        app.resume()
        assertTrue(app.runners.ran.none { it.startsWith("wayback") || it.startsWith("certspotter") })
    }

    @Test
    fun planoDizOQueFalta() = runTest {
        val app = App()
        val prefs = InMemoryKeyValueStore()
        val profiles = ProfileRepository(prefs)
        val profile = ProgramProfile("p", "Prog", scope = ScopeRules(include = listOf("*.example.com", "example.com")))
        profiles.save(profile)
        app.interruptAt("pages", profile)
        val planner = ResumePlanner(app.checkpoints, profiles)

        val plan = assertIs<ResumePlan.Ready>(planner.plan(app.record()))
        assertEquals(listOf(ScanStage.Takeover, ScanStage.Favicon, ScanStage.Gowitness), plan.remaining)
        assertEquals("p", plan.request.profileId)
        assertNull(plan.request.authorization)
        assertFalse(plan.profileChanged)

        profiles.save(profile.copy(scope = ScopeRules(include = listOf("a.example.com"))))
        assertTrue(assertIs<ResumePlan.Ready>(planner.plan(app.record())).profileChanged)
        profiles.delete("p")
        assertEquals("Prog", assertIs<ResumePlan.ProfileMissing>(planner.plan(app.record())).name)
        app.checkpoints.delete(ID)
        assertIs<ResumePlan.Unavailable>(planner.plan(app.record()))
    }

    @Test
    fun progressoCorrompidoOuDeOutraVersaoNaoERetomado() = runTest {
        val app = App()
        app.interruptAt("prober")
        val path = "/support/checkpoints/$ID.json"
        val good = app.fs.readText(path)
        for (bad in listOf("{", good.replace("\"formatVersion\":1", "\"formatVersion\":99"), good.replace("\"scanId\":\"$ID\"", "\"scanId\":\"outro\""))) {
            app.fs.writeText(path, bad)
            assertNull(app.resume())
        }
        assertNull(app.checkpoints.load("../checkpoints/$ID"))
    }

    @Test
    fun recuperacaoApagaProgressoDeScansForaDoHistorico() = runTest {
        val app = App()
        app.interruptAt("prober")
        app.service.recoverInterrupted()
        assertNotNull(app.checkpoints.load(ID))
        app.history.clear()
        app.history.append(ScanRecord("outro", "example.com", at(0)))
        app.service.recoverInterrupted()
        assertNull(app.checkpoints.load(ID))
        assertEquals(ScanStatus.SUCCESS, app.record().status)
    }

    private companion object {
        const val ID = "scan-1"
    }
}
