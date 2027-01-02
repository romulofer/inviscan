package io.github.romulofer.inviscan.service

import io.github.romulofer.inviscan.model.Severity
import kotlin.test.assertNotNull
import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.i18n.StringsPt
import io.github.romulofer.inviscan.model.DnsInfo
import io.github.romulofer.inviscan.model.HttpHeader
import io.github.romulofer.inviscan.model.ProgramProfile
import io.github.romulofer.inviscan.model.RateLimit
import io.github.romulofer.inviscan.model.ScanPreset
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.model.ScopeRules
import io.github.romulofer.inviscan.platform.ToolPlatform
import io.github.romulofer.inviscan.repository.HostStore
import io.github.romulofer.inviscan.repository.ScanHistoryRepository
import io.github.romulofer.inviscan.service.probe.ProbeResult
import io.github.romulofer.inviscan.service.related.IconTarget
import io.github.romulofer.inviscan.service.scan.LogSink
import io.github.romulofer.inviscan.service.scan.NucleiResult
import io.github.romulofer.inviscan.service.scan.OpenPort
import io.github.romulofer.inviscan.service.scan.ToolOutput
import io.github.romulofer.inviscan.service.takeover.TakeoverRules
import io.github.romulofer.inviscan.support.FakeDnsResolver
import io.github.romulofer.inviscan.support.FakeEnv
import io.github.romulofer.inviscan.support.FakeFileSystem
import io.github.romulofer.inviscan.util.ArchiveType
import io.github.romulofer.inviscan.util.Binaries
import io.github.romulofer.inviscan.util.ScopeMatcher
import io.github.romulofer.inviscan.util.TimeSource
import io.github.romulofer.inviscan.util.ToolExtras
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private class NoNetworkPlatform : ToolPlatform {
    override fun sha256Hex(bytes: ByteArray) = ""
    override fun extract(type: ArchiveType, bytes: ByteArray, wanted: String?) = bytes
    override suspend fun download(url: String, maxBytes: Long, timeoutMs: Long, onProgress: (Long, Long) -> Unit): ByteArray =
        throw java.io.IOException("sem rede")
}

private class FakeRunners : StageRunners {
    val ran = mutableListOf<String>()
    var sub = setOf("a.example.com", "dev.example.com", "x.other.com")
    var active = setOf("https://dev.example.com")
    var proberHeaders: List<HttpHeader>? = null
    var proberHosts: List<String>? = null
    var proberConcurrency: Int? = null
    var ffufCalled = false
    var assetfinderLog: String? = null
    var dns = FakeDnsResolver()
    var page = ""

    override suspend fun subfinder(domain: String, accumulator: MutableSet<String>, strings: Strings, extras: ToolExtras, onLog: LogSink): Int {
        ran += "subfinder"; accumulator += sub; return sub.size
    }

    override suspend fun assetfinder(domain: String, accumulator: MutableSet<String>, strings: Strings, onLog: LogSink): Int {
        ran += "assetfinder"; assetfinderLog?.let(onLog); return 0
    }
    override suspend fun crtsh(domain: String, accumulator: MutableSet<String>, strings: Strings, onLog: LogSink): Int { ran += "crtsh"; return 0 }
    override suspend fun source(stage: ScanStage, domain: String, accumulator: MutableSet<String>, strings: Strings, onLog: LogSink): Int {
        ran += stage.storedName; accumulator += "${stage.storedName}.example.com"; return 1
    }
    override suspend fun ffuf(domain: String, strings: Strings, extras: ToolExtras, onLog: LogSink): Set<String> { ffufCalled = true; return emptySet() }
    override suspend fun virtualHosts(
        urls: List<String>, names: List<String>, domain: String, strings: Strings, extras: ToolExtras, onLog: LogSink,
    ) = emptyMap<String, List<String>>()
    override suspend fun newDnsResolver() = dns
    override val asnLookupEnabled = false
    override suspend fun httprobe(
        subdomains: Set<String>, strings: Strings, concurrency: Int?, onLog: LogSink,
        onStart: () -> Unit, onProgress: (Int, Int) -> Unit, onEnd: () -> Unit,
    ): Set<String> { ran += "httprobe"; proberHosts = subdomains.toList(); return active }

    override suspend fun prober(
        hosts: Collection<String>, headers: List<HttpHeader>, userAgent: String?, scope: ScopeMatcher?,
        concurrency: Int, requestsPerSecond: Int?, onProgress: (Int, Int) -> Unit,
    ): List<ProbeResult> {
        ran += "prober"; proberHeaders = headers; proberHosts = hosts.toList(); proberConcurrency = concurrency
        return hosts.map { ProbeResult(host = it, url = "https://$it", statusCode = 200, finalUrl = "https://$it") }
    }

    override fun takeoverRules() = TakeoverRules.bundled

    override suspend fun pages(
        urls: Collection<String>, headers: List<HttpHeader>, userAgent: String?, concurrency: Int, requestsPerSecond: Int?,
    ): Map<String, String> { ran += "pages"; return urls.associateWith { page } }

    override suspend fun favicons(
        targets: Collection<IconTarget>, headers: List<HttpHeader>, userAgent: String?, scope: ScopeMatcher?, concurrency: Int, requestsPerSecond: Int?,
    ): Map<String, Int> = targets.associate { it.host to 42 }

    override suspend fun naabu(addresses: List<String>, strings: Strings, extras: ToolExtras, onLog: LogSink): ToolOutput<OpenPort>? = null

    override suspend fun httpx(targets: List<String>, strings: Strings, extras: ToolExtras, onLog: LogSink): ToolOutput<ProbeResult>? = null

    override suspend fun nuclei(urls: List<String>, strings: Strings, extras: ToolExtras, onLog: LogSink): ToolOutput<NucleiResult>? = null

    override suspend fun gowitness(activeSubdomains: List<String>, scanDirectory: String, strings: Strings, extras: ToolExtras, onLog: LogSink) { ran += "gowitness" }
}

class ScanServiceTest {
    private val fs = FakeFileSystem()
    private val env = FakeEnv()
    private val runners = FakeRunners()
    private val history = ScanHistoryRepository(env, fs)
    private val time = TimeSource { LocalDateTime(2026, 1, 2, 3, 4, 5) }
    private val installer = ToolInstaller(env, fs, NoNetworkPlatform(), Binaries(env, fs))
    private var prefersHttprobe = false
    private val service = ScanService(env, fs, runners, installer, history, time, prefersHttprobe = { prefersHttprobe })
    private val logs = mutableListOf<String>()

    private suspend fun scan(preset: ScanPreset, profile: ProgramProfile? = null, domain: String = "https://Example.com/x") =
        service.scanDomainWithProgress(domain, StringsPt, preset, profile, onLog = { logs += it })

    private val dir = "/docs/inviscan/02012026_030405"

    @Test
    fun scanPassivoGravaListasJuicyMetaEHistorico() = runTest {
        val out = scan(ScanPreset.Passive)
        assertEquals(setOf("a.example.com", "dev.example.com", "x.other.com"), out.subdomains)
        assertTrue(out.active.isEmpty())
        assertEquals(listOf("subfinder", "assetfinder", "crtsh"), runners.ran)
        assertTrue(fs.exists("$dir/subdominios_unicos.txt"))
        assertEquals("dev.example.com", fs.readText("$dir/juicy_targets.txt"))
        assertTrue(fs.readText("$dir/meta.json").contains("\"domain\": \"example.com\""))
        val rec = history.getAll().single()
        assertEquals("example.com", rec.domain)
        assertEquals("passive", rec.preset)
        assertEquals(3, rec.subdomainsFound)
    }

    @Test
    fun chaveDeApiNaoApareceNoLogNemNosArquivos() = runTest {
        val key = "shodan-key-123"
        runners.assetfinderLog = "GET https://api.example.org/x?key=$key falhou: $key"
        val service = ScanService(env, fs, runners, installer, history, time, secrets = { listOf(key) })
        service.scanDomainWithProgress("example.com", StringsPt, ScanPreset.Passive, onLog = { logs += it })
        assertTrue("GET https://api.example.org/x?key=**** falhou: ****" in logs)
        assertTrue(logs.none { key in it })
        assertTrue(fs.files.values.none { key in it.decodeToString() })
    }

    @Test
    fun semPerfilUsaOProberNativoComAConcorrenciaDoPreset() = runTest {
        val out = scan(ScanPreset.Discreet)
        assertFalse("httprobe" in runners.ran)
        assertEquals(5, runners.proberConcurrency)
        assertEquals(emptyList(), runners.proberHeaders)
        assertEquals(3, out.active.size)
    }

    @Test
    fun httprobePreferidoFiltraAtivos() = runTest {
        prefersHttprobe = true
        val out = scan(ScanPreset.Quick)
        assertEquals(listOf("https://dev.example.com"), out.active)
        assertTrue("httprobe" in runners.ran)
        assertFalse("gowitness" in runners.ran)
        assertEquals("https://dev.example.com", fs.readText("$dir/subdominios_unicos_ativos.txt"))
    }

    @Test
    fun presetCompletoRodaGowitnessComAtivos() = runTest {
        scan(ScanPreset.Complete)
        assertTrue(runners.ffufCalled)
        assertTrue("gowitness" in runners.ran)
    }

    @Test
    fun hostQueNaoResolveNaoEVerificadoMasFicaNoResultado() = runTest {
        runners.dns = FakeDnsResolver(
            mapOf("dev.example.com" to DnsInfo(true, listOf("192.0.2.1")), "a.example.com" to DnsInfo(false)),
            otherwise = DnsInfo(false),
        )
        val out = scan(ScanPreset.Quick)
        assertEquals(listOf("dev.example.com"), runners.proberHosts)
        assertEquals(setOf("a.example.com", "dev.example.com", "x.other.com"), out.subdomains)
        assertTrue(StringsPt.logDnsNotProbed(2) in logs, logs.toString())
        val hosts = HostStore(fs).load(dir).associateBy { it.host }
        assertEquals(listOf("192.0.2.1"), hosts.getValue("dev.example.com").dns?.a)
        assertEquals(false, hosts.getValue("a.example.com").dns?.resolves)
    }

    @Test
    fun hostDoCuringaRecebeORotulo() = runTest {
        runners.dns = FakeDnsResolver(mapOf("x.other.com" to DnsInfo(false)), otherwise = DnsInfo(true, listOf("192.0.2.9")))
        scan(ScanPreset.Passive)
        val tags = HostStore(fs).load(dir).associate { it.host to it.tags }
        assertEquals(mapOf("a.example.com" to listOf("wildcard"), "dev.example.com" to listOf("juicy", "wildcard"), "x.other.com" to listOf("ghost")), tags)
    }

    @Test
    fun escopoBloqueiaDominioForaDele() = runTest {
        val profile = ProgramProfile(id = "p", name = "Prog", scope = ScopeRules(include = listOf("*.other.org")))
        val out = scan(ScanPreset.Quick, profile)
        assertTrue(out.subdomains.isEmpty())
        assertTrue(runners.ran.isEmpty())
        assertTrue(history.getAll().isEmpty())
    }

    @Test
    fun escopoFiltraHostsNasEtapasAtivasEIgnoraFfufQuandoNaoCobreTudo() = runTest {
        val profile = ProgramProfile(id = "p", name = "Prog", scope = ScopeRules(include = listOf("dev.example.com", "a.example.com")))
        scan(ScanPreset.Complete, profile)
        assertFalse(runners.ffufCalled)
        assertEquals(setOf("a.example.com", "dev.example.com"), runners.proberHosts!!.toSet())
        assertEquals("x.other.com", fs.readText("$dir/fora_do_escopo.txt"))
        assertTrue(fs.readText("$dir/meta.json").contains("ffuf"))
    }

    @Test
    fun perfilComCabecalhosUsaProberNativoEGravaProbeJson() = runTest {
        val profile = ProgramProfile(
            id = "p", name = "Prog",
            headers = listOf(HttpHeader("X-Bug-Bounty", "me"), HttpHeader("Authorization", "segredo", sensitive = true)),
            rateLimit = RateLimit(requestsPerSecond = 5),
        )
        scan(ScanPreset.Quick, profile)
        assertTrue("prober" in runners.ran)
        assertFalse("httprobe" in runners.ran)
        assertEquals(listOf("X-Bug-Bounty", "Authorization"), runners.proberHeaders!!.map { it.name })
        assertTrue(fs.exists("$dir/probe.json"))
        // O valor sensível nunca vai a disco nem ao log.
        assertTrue(fs.files.values.none { it.decodeToString().contains("segredo") })
        assertTrue(logs.none { it.contains("segredo") })
        assertTrue(fs.readText("$dir/meta.json").contains("\"usedNativeProber\": true"))
    }

    @Test
    fun dominioInvalidoLancaErro() = runTest {
        var failed = false
        try { scan(ScanPreset.Passive, domain = "evil.com -X POST") } catch (e: IllegalArgumentException) { failed = true }
        assertTrue(failed)
    }

    @Test
    fun achadosVaoParaATabelaEParaOHistorico() = runTest {
        runners.page = "There isn't a GitHub Pages site here."
        runners.dns = FakeDnsResolver(
            mapOf(
                "a.example.com" to DnsInfo(false, cname = listOf("empresa.azurewebsites.net"), nxdomain = true),
                "dev.example.com" to DnsInfo(true, listOf("192.0.2.1"), cname = listOf("empresa.github.io")),
            ),
            otherwise = DnsInfo(false, nxdomain = true),
        )
        val record = assertNotNull(scan(ScanPreset.Complete).record)
        assertEquals(2, record.findingCount)
        val findings = HostStore(fs).load(dir, record.startedAt).associate { h -> h.host to h.findings.map { it.severity } }
        assertEquals(listOf(Severity.High), findings["a.example.com"])
        assertEquals(listOf(Severity.Medium), findings["dev.example.com"])
    }

    @Test
    fun presetPassivoNaoAbrePaginas() = runTest {
        runners.dns = FakeDnsResolver(otherwise = DnsInfo(true, listOf("192.0.2.1"), cname = listOf("empresa.github.io")))
        scan(ScanPreset.Passive)
        assertTrue("pages" !in runners.ran)
    }
}
