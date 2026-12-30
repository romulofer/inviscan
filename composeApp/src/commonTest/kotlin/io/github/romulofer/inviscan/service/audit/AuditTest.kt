package io.github.romulofer.inviscan.service.audit

import io.github.romulofer.inviscan.service.takeover.TakeoverRules
import io.github.romulofer.inviscan.model.DnsInfo
import io.github.romulofer.inviscan.model.AuditRules
import io.github.romulofer.inviscan.AppInfo
import io.github.romulofer.inviscan.i18n.StringsEn
import io.github.romulofer.inviscan.i18n.StringsPt
import io.github.romulofer.inviscan.model.AuthorizationAck
import io.github.romulofer.inviscan.model.HttpHeader
import io.github.romulofer.inviscan.model.ProgramProfile
import io.github.romulofer.inviscan.model.RateLimit
import io.github.romulofer.inviscan.model.ScanPreset
import io.github.romulofer.inviscan.model.ScanRecord
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.model.ScopeRules
import io.github.romulofer.inviscan.platform.InMemoryKeyValueStore
import io.github.romulofer.inviscan.platform.ToolPlatform
import io.github.romulofer.inviscan.repository.ProfileRepository
import io.github.romulofer.inviscan.repository.ScanHistoryRepository
import io.github.romulofer.inviscan.service.DefaultStageRunners
import io.github.romulofer.inviscan.service.ScanRequest
import io.github.romulofer.inviscan.service.ScanRunOutcome
import io.github.romulofer.inviscan.service.ScanRunner
import io.github.romulofer.inviscan.service.ScanService
import io.github.romulofer.inviscan.service.ToolInstaller
import io.github.romulofer.inviscan.service.scan.CommandKeys
import io.github.romulofer.inviscan.service.nuclei.TemplateStore
import io.github.romulofer.inviscan.service.scan.CrtshStage
import io.github.romulofer.inviscan.service.scan.IsolatedTools
import io.github.romulofer.inviscan.service.scan.SubprocessStages
import io.github.romulofer.inviscan.service.source.PassiveSources
import io.github.romulofer.inviscan.support.FakeDnsResolver
import io.github.romulofer.inviscan.support.FakeEnv
import io.github.romulofer.inviscan.support.FakeFileSystem
import io.github.romulofer.inviscan.support.FakeHttpTransport
import io.github.romulofer.inviscan.support.FakeProcessRunner
import io.github.romulofer.inviscan.support.response
import io.github.romulofer.inviscan.ui.differenceLine
import io.github.romulofer.inviscan.ui.verdictLines
import io.github.romulofer.inviscan.ui.verdictTitle
import io.github.romulofer.inviscan.util.ArchiveType
import io.github.romulofer.inviscan.util.Binaries
import io.github.romulofer.inviscan.util.TimeSource
import io.github.romulofer.inviscan.util.ToolAsset
import io.github.romulofer.inviscan.util.toolManifest
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private object OfflinePlatform : ToolPlatform {
    override fun sha256Hex(bytes: ByteArray) = "ok"
    override fun extract(type: ArchiveType, bytes: ByteArray, wanted: String?) = bytes
    override suspend fun download(url: String, maxBytes: Long, timeoutMs: Long, onProgress: (Long, Long) -> Unit): ByteArray =
        throw java.io.IOException("sem rede")
}

/** Scans completos com processos, rede e disco falsos: só o `audit.json` e quem o lê estão em teste. */
class AuditTest {
    private val fs = FakeFileSystem()
    private val env = FakeEnv()
    private val prefs = InMemoryKeyValueStore()
    private val binaries = Binaries(env, fs)
    private val installer = ToolInstaller(env, fs, OfflinePlatform, binaries).apply { registerBinDir() }
    private val history = ScanHistoryRepository(env, fs)
    private val profiles = ProfileRepository(prefs)
    private val processes = FakeProcessRunner().apply {
        responder = { call ->
            when {
                "ffuf" in call.exec -> {
                    fs.writeText("/tmp/ffuf_output.json", """{"results":[{"url":"http://admin.example.com/"}]}""")
                    FakeProcessRunner.Response()
                }
                "gowitness" in call.exec -> {
                    fs.writeText("${call.workingDir}/gowitness/a.png", "png")
                    FakeProcessRunner.Response()
                }
                else -> FakeProcessRunner.Response(stdout = listOf("www.example.com"))
            }
        }
    }
    private val http = FakeHttpTransport().apply {
        responder = { if ("crt.sh" in it.url) response(body = """[{"name_value":"dev.example.com"}]""") else response() }
    }

    /** Avança a cada scan: a pasta de cada um leva a hora no nome. */
    private var hour = 0
    private val apiKeys = listOf("api-key-123")
    private val customCommands = { CommandKeys.customized(prefs) }
    private val passiveSources = PassiveSources(http, keyOf = { apiKeys.single() })
    private var enabledSources = emptySet<ScanStage>()
    private var rules = TakeoverRules.bundled
    private val service = ScanService(
        env, fs,
        DefaultStageRunners(SubprocessStages(env, fs, RecordingProcessRunner(processes), prefs, binaries), IsolatedTools(env, fs, RecordingProcessRunner(processes), prefs, binaries, TemplateStore(env, fs, OfflinePlatform)), CrtshStage(http, prefs), http, passiveSources, rules = { rules }) {
            FakeDnsResolver(otherwise = DnsInfo(true, listOf("192.0.2.1")))
        },
        installer, history, TimeSource { LocalDateTime(2026, 1, 2, hour, 0) }, { apiKeys }, customCommands,
        enabledSources = { enabledSources },
    )
    private val runner = ScanRunner(service, profiles) { apiKeys }
    private val store = AuditStore(fs)
    private var prefersHttprobe = false
    private val replayer = ScanReplayer(fs, installer, profiles, customCommands, { apiKeys }, { prefersHttprobe }, { enabledSources }, { rules })

    private val passive = ScanPreset.custom(setOf(ScanStage.Crtsh))
    private val profile = ProgramProfile(
        id = "p1", name = "Programa",
        headers = listOf(HttpHeader("X-Bug-Bounty", "meu-handle"), HttpHeader("Authorization", "token-secreto", sensitive = true)),
        scope = ScopeRules(include = listOf("*.example.com", "example.com")),
        rateLimit = RateLimit(requestsPerSecond = 1000, concurrency = 3),
    )

    private fun installTools(content: String = "v1") = toolManifest.keys.forEach { install(it, content) }

    private fun install(tool: String, content: String) =
        installer.installFromBytes(tool, ToolAsset(tool, ArchiveType.Raw, "ok"), "$tool $content".encodeToByteArray())

    private suspend fun scan(request: ScanRequest = ScanRequest("example.com", passive)): ScanRecord {
        hour++
        return assertNotNull(assertIs<ScanRunOutcome.Completed>(runner.run(request, StringsPt)).result.record)
    }

    private fun auditPath(scan: ScanRecord) = "${scan.outputDir}/audit.json"

    private fun auditOf(scan: ScanRecord) = assertIs<AuditRead.Valid>(store.read(scan)).audit

    private suspend fun check(scan: ScanRecord) = assertIs<AuditVerdict.Checked>(store.verify(scan)).check

    private fun append(path: String) = fs.writeText(path, fs.readText(path) + " ")

    @Test
    fun registroDescreveOScanSemSegredos() = runTest {
        installTools()
        profiles.save(profile)
        prefs.putString(CommandKeys.SUBFINDER, "subfinder -d DOMAIN -silent -H 'Cookie: digitado-no-comando' -k api-key-123")
        val ack = AuthorizationAck(StringsPt.authDialogCheckbox, LocalDateTime(2026, 1, 2, 0, 30))
        val scan = scan(ScanRequest("example.com", ScanPreset.Complete, "p1", ack))

        val text = fs.readText(auditPath(scan))
        for (secret in listOf("token-secreto", "meu-handle", "digitado-no-comando", "api-key-123")) assertFalse(secret in text, secret)

        assertTrue("\"formatVersion\": 1" in text && "\"textVersion\": 1" in text, text)

        val audit = auditOf(scan)
        assertEquals(scan.id, audit.scanId)
        assertEquals(AppInfo.VERSION, audit.appVersion)
        assertEquals(ScanPreset.Complete.stages.sorted().map { it.storedName }, audit.preset.stages)
        assertEquals(ack, audit.authorization)
        assertEquals(listOf("X-Bug-Bounty", "Authorization"), audit.profile?.headerNames)
        assertEquals(profile.scope, audit.profile?.scope)
        assertEquals(profile.rateLimit, audit.profile?.rateLimit)
        assertTrue(audit.usedNativeProber)
        assertEquals(listOf("subfinder", "assetfinder", "crtsh", "ffuf", "dns", "candidates", "httprobe", "takeover", "favicon", "gowitness"), audit.stages.map { it.id })

        // O prober nativo substitui o httprobe: nenhum comando para essa etapa.
        assertEquals(listOf("subfinder", "assetfinder", "crtsh", "ffuf", "gowitness"), audit.commands.map { it.stage })
        assertEquals("GET", audit.commands[2].command.first())
        val ffuf = audit.commands[3].command
        assertEquals("/support/binaries/${env.abi}/ffuf", ffuf.first())
        assertTrue("Authorization: ****" in ffuf && "http://FUZZ.example.com" in ffuf, ffuf.toString())
        assertEquals(setOf("subfinder"), audit.customCommands.keys)
        assertEquals(
            listOf("subfinder", "assetfinder", "ffuf", "gowitness").map { it to toolManifest.getValue(it).tag },
            audit.tools.map { it.name to it.version },
        )
        assertEquals(fs.sha256("/support/binaries/${env.abi}/ffuf"), audit.tools[2].sha256)

        val files = audit.files.map { it.path }
        assertTrue("gowitness/a.png" in files && "hosts.json" in files && "meta.json" in files, files.toString())
        assertFalse("audit.json" in files)
    }

    @Test
    fun scanRecemTerminadoPassaNaVerificacao() = runTest {
        val first = scan()
        val check = check(first)
        assertTrue(check.isComplete, check.toString())
        assertEquals(AuditChain.Intact(0), check.chain)
        assertEquals(AuditChain.Intact(1), check(scan()).chain)
        assertEquals(AuditChain.Intact(2), check(scan()).chain)
        // O primeiro não é afetado pelos seguintes.
        assertTrue(check(first).isComplete)
    }

    @Test
    fun arquivoEditadoOuApagadoReprova() = runTest {
        val scan = scan()
        append("${scan.outputDir}/subdominios_unicos.txt")
        fs.delete("${scan.outputDir}/hosts.json")
        val check = check(scan)
        assertTrue(check.isAltered)
        assertEquals(listOf("subdominios_unicos.txt"), check.altered)
        assertEquals(listOf("hosts.json"), check.missing)
    }

    @Test
    fun arquivoNovoNaPastaESoInformado() = runTest {
        val scan = scan()
        fs.writeText("${scan.outputDir}/notas/minhas.txt", "x")
        val check = check(scan)
        assertEquals(listOf("notas/minhas.txt"), check.added)
        assertTrue(check.isComplete)
    }

    @Test
    fun registroEditadoReprovaMesmoComHashesRefeitos() = runTest {
        val scan = scan()
        val list = "${scan.outputDir}/subdominios_unicos.txt"
        val before = fs.sha256(list)
        append(list)
        fs.writeText(auditPath(scan), fs.readText(auditPath(scan)).replace(before, fs.sha256(list)))
        assertEquals(AuditRead.Altered, assertIs<AuditVerdict.Unusable>(store.verify(scan)).reason)
        fs.delete(auditPath(scan))
        assertEquals(AuditRead.Missing, assertIs<AuditVerdict.Unusable>(store.verify(scan)).reason)
    }

    @Test
    fun registroDeVersaoMaisNovaNaoEAcusadoDeAlterado() = runTest {
        val scan = scan()
        fs.writeText(auditPath(scan), fs.readText(auditPath(scan)).replace("\"formatVersion\": 1", "\"formatVersion\": 2"))
        val newer = scan.copy(auditSha256 = fs.sha256(auditPath(scan)))
        assertEquals(AuditRead.Unsupported, assertIs<AuditVerdict.Unusable>(store.verify(newer)).reason)
        assertIs<ReplayPlan.Unreadable>(replayer.plan(newer))
    }

    @Test
    fun registroAnteriorEditadoReprovaOsSeguintes() = runTest {
        val scans = List(3) { scan() }
        append(auditPath(scans[0]))
        val folder = scans[0].outputDir!!.substringAfterLast('/')
        for (later in scans.drop(1)) {
            val check = check(later)
            assertEquals(AuditChain.Altered(folder), check.chain)
            assertTrue(check.isAltered && check.altered.isEmpty())
        }
    }

    @Test
    fun registroAnteriorEditadoAntesDoProximoScanContinuaDetectado() = runTest {
        val first = scan()
        append(auditPath(first))
        assertIs<AuditChain.Altered>(check(scan()).chain)
    }

    @Test
    fun pastaAnteriorApagadaDeixaAVerificacaoIncompleta() = runTest {
        val first = scan()
        val second = scan()
        fs.delete(first.outputDir!!)
        val check = check(second)
        assertIs<AuditChain.Unverifiable>(check.chain)
        assertFalse(check.isAltered)
        assertFalse(check.isComplete)
    }

    @Test
    fun cadeiaEPorDominio() = runTest {
        scan()
        assertNull(auditOf(scan(ScanRequest("other.com", passive))).previous)
    }

    @Test
    fun scanAnteriorAAuditoriaNaoTemOQueVerificar() = runTest {
        val old = ScanRecord("1", "example.com", LocalDateTime(2025, 1, 2, 3, 4), outputDir = "/x")
        assertNull(store.verify(old))
        history.append(old)
        assertNull(auditOf(scan()).previous)
    }

    @Test
    fun falhaAoGravarORegistroNaoDerrubaOScan() = runTest {
        val broken = object : io.github.romulofer.inviscan.platform.FileSystem by fs {
            override fun sha256(path: String): String = throw java.io.IOException("disco")
        }
        val logs = mutableListOf<String>()
        val outcome = ScanService(
            env, broken, DefaultStageRunners(SubprocessStages(env, fs, processes, prefs, binaries), IsolatedTools(env, fs, processes, prefs, binaries, TemplateStore(env, fs, OfflinePlatform)), CrtshStage(http, prefs), http, passiveSources) { FakeDnsResolver() },
            installer, history,
        ).scanDomainWithProgress("example.com", StringsPt, passive, onLog = { logs += it })
        assertNull(assertNotNull(outcome.record).auditSha256)
        assertTrue(logs.any { "auditoria" in it && "disco" in it }, logs.toString())
    }

    private fun ready(scan: ScanRecord) = assertIs<ReplayPlan.Ready>(replayer.plan(scan))

    @Test
    fun repeticaoRemontaAMesmaConfiguracao() = runTest {
        installTools()
        profiles.save(profile)
        prefs.putString(CommandKeys.FFUF, "ffuf -w lista.txt -u http://FUZZ.DOMAIN -mc 200,403")
        val requests = listOf(
            ScanRequest("example.com", ScanPreset.Complete, "p1"),
            ScanRequest("example.com", ScanPreset.Discreet),
            ScanRequest("example.com", ScanPreset.custom(setOf(ScanStage.Ffuf, ScanStage.Crtsh)), "p1"),
        )
        for (request in requests) {
            val plan = ready(scan(request))
            assertEquals(request, plan.request)
            assertEquals(emptyList(), plan.differences)
        }
    }

    @Test
    fun repeticaoAvisaOQueMudou() = runTest {
        installTools()
        profiles.save(profile)
        val scan = scan(ScanRequest("example.com", ScanPreset.Complete, "p1"))
        install("ffuf", "v2")
        fs.writeText("/support/binaries/${env.abi}/assetfinder", "trocado à mão")
        prefs.putString(CommandKeys.CRTSH, "https://crt.sh/?q=DOMAIN&exclude=expired")
        profiles.save(profile.copy(name = "Programa novo", scope = ScopeRules(include = listOf("www.example.com"))))

        val plan = ready(scan)
        val tag = toolManifest.mapValues { it.value.tag }
        assertEquals(
            listOf(
                ReplayDifference.Tool("assetfinder", tag["assetfinder"], null),
                ReplayDifference.Tool("ffuf", tag["ffuf"], tag["ffuf"]),
                ReplayDifference.Profile("Programa novo"),
                ReplayDifference.Command(ScanStage.Crtsh),
            ),
            plan.differences,
        )
        val lines = plan.differences.map { differenceLine(StringsPt, it) }
        assertEquals("assetfinder: ${tag["assetfinder"]}, agora versão desconhecida", lines[0])
        assertEquals("ffuf: executável diferente (${tag["ffuf"]})", lines[1])
    }

    @Test
    fun repeticaoUsaAsFontesLigadasAgoraEAvisaSeMudaram() = runTest {
        installTools()
        enabledSources = setOf(ScanStage.Wayback, ScanStage.Shodan)
        val quick = scan(ScanRequest("example.com", ScanPreset.Quick))
        val custom = scan(ScanRequest("example.com", ScanPreset.custom(setOf(ScanStage.Crtsh, ScanStage.Wayback))))
        assertEquals(emptyList(), ready(quick).differences)
        assertEquals(ScanPreset.Quick, ready(quick).request.preset)
        assertEquals(emptyList(), ready(custom).differences)

        enabledSources = setOf(ScanStage.Shodan)
        val changed = ReplayDifference.Sources(listOf(ScanStage.Wayback, ScanStage.Shodan), listOf(ScanStage.Shodan))
        assertEquals(listOf<ReplayDifference>(changed), ready(quick).differences)
        assertEquals("Fontes extras: antes Wayback Machine, Shodan; agora Shodan", differenceLine(StringsPt, changed))
        assertEquals(listOf<ReplayDifference>(ReplayDifference.Sources(listOf(ScanStage.Wayback), emptyList())), ready(custom).differences)
    }

    @Test
    fun auditoriaMascaraAChaveQueVaiNaUrl() = runTest {
        enabledSources = setOf(ScanStage.Shodan)
        val scan = scan(ScanRequest("example.com", passive.copy(id = "passive")))
        val audit = fs.readText("${scan.outputDir}/audit.json")
        assertTrue("https://api.shodan.io/dns/domain/example.com?key=****" in audit, audit)
        assertTrue("api-key-123" !in audit)
    }

    @Test
    fun repeticaoAvisaQueOVerificadorDeAtivosMudou() = runTest {
        installTools()
        profiles.save(profile)
        val free = scan(ScanRequest("example.com", ScanPreset.Quick))
        val withHeaders = scan(ScanRequest("example.com", ScanPreset.Quick, "p1"))
        prefersHttprobe = true
        assertEquals(listOf(ReplayDifference.Liveness(wasNative = true)), ready(free).differences)
        // Com cabeçalhos no perfil, a preferência não muda nada.
        assertEquals(emptyList(), ready(withHeaders).differences)
    }

    @Test
    fun ferramentaAusenteContaComoAVersaoQueSeraBaixada() = runTest {
        installTools()
        val scan = scan(ScanRequest("example.com", ScanPreset.Passive))
        fs.delete("/support/binaries/${env.abi}")
        assertEquals(emptyList(), ready(scan).differences)
    }

    @Test
    fun executavelEscolhidoPeloUsuarioEComparadoComEleMesmo() = runTest {
        installTools()
        fs.writeText("/meu/finder", "a")
        prefs.putString(CommandKeys.SUBFINDER, "/meu/finder DOMAIN")
        val scan = scan(ScanRequest("example.com", ScanPreset.Passive))
        assertEquals(emptyList(), ready(scan).differences)
        fs.writeText("/meu/finder", "b")
        assertEquals(listOf(ReplayDifference.Tool("subfinder", null, null)), ready(scan).differences)
    }

    @Test
    fun repeticaoRecusaPerfilApagadoERegistroAlterado() = runTest {
        profiles.save(profile)
        val scan = scan(ScanRequest("example.com", passive, "p1"))
        profiles.delete("p1")
        assertEquals("Programa", assertIs<ReplayPlan.ProfileMissing>(replayer.plan(scan)).name)
        append(auditPath(scan))
        assertIs<ReplayPlan.Unreadable>(replayer.plan(scan))
    }

    @Test
    fun textoDaVerificacaoSegueOResultado() = runTest {
        val first = scan()
        val second = scan()
        val intact = assertNotNull(store.verify(second))
        assertEquals(StringsPt.auditVerifiedTitle, verdictTitle(StringsPt, intact))
        assertEquals(StringsPt.auditChainIntact(1), verdictLines(StringsPt, intact).last())

        append("${second.outputDir}/hosts.json")
        val altered = assertNotNull(store.verify(second))
        assertEquals(StringsPt.auditAlteredTitle, verdictTitle(StringsPt, altered))
        assertTrue(StringsPt.auditFilesAltered("hosts.json") in verdictLines(StringsPt, altered))

        fs.delete(first.outputDir!!)
        fs.delete(second.outputDir!!)
        assertEquals(StringsPt.auditIncompleteTitle, verdictTitle(StringsPt, assertNotNull(store.verify(second))))
    }

    /** Mudou a frase? Aumente [AuthorizationAck.TEXT_VERSION] e atualize este teste. */
    @Test
    fun fraseDeAutorizacaoTemVersao() {
        assertContentEquals(
            listOf("Tenho autorização para testar este alvo", "I have authorization to test this target"),
            listOf(StringsPt.authDialogCheckbox, StringsEn.authDialogCheckbox),
        )
        assertEquals(1, AuthorizationAck.TEXT_VERSION)
    }

    @Test
    fun registraAsRegrasDeSubdominioAbandonadoEAvisaQueMudaram() = runTest {
        assertNull(auditOf(scan()).takeoverRules)
        val withDns = scan(ScanRequest("example.com", ScanPreset.custom(setOf(ScanStage.Crtsh, ScanStage.Dns))))
        val before = AuditRules(TakeoverRules.bundled.version)
        assertEquals(before, auditOf(withDns).takeoverRules)
        assertEquals(emptyList(), ready(withDns).differences)
        rules = TakeoverRules.parse("""{"version": "2", "providers": [{"name": "X", "cname": ["x"], "dangling": true}]}""", sha256 = "abc")
        assertEquals(listOf<ReplayDifference>(ReplayDifference.Rules(before, AuditRules("2", "abc"))), ready(withDns).differences)
    }
}
