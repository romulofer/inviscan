package io.github.romulofer.inviscan.service

import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.i18n.StringsPt
import io.github.romulofer.inviscan.model.DnsInfo
import io.github.romulofer.inviscan.model.Finding
import io.github.romulofer.inviscan.model.HttpHeader
import io.github.romulofer.inviscan.model.ProgramProfile
import io.github.romulofer.inviscan.model.RateLimit
import io.github.romulofer.inviscan.model.ScanPreset
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.model.ScopeRules
import io.github.romulofer.inviscan.model.Severity
import io.github.romulofer.inviscan.platform.ToolPlatform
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
import io.github.romulofer.inviscan.util.hostOf
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime

/** Registra cada chamada com seus argumentos, na mesma lista dos logs, para fixar também a ordem. */
private class TracingRunners(private val events: MutableList<String>) : StageRunners {
    private fun MutableSet<String>.addCounting(vararg hosts: String): Int {
        val before = size
        hosts.forEach { add(it) }
        return size - before
    }

    override suspend fun subfinder(domain: String, accumulator: MutableSet<String>, strings: Strings, extras: ToolExtras, onLog: LogSink): Int {
        events += "RUN subfinder $domain $extras"
        return accumulator.addCounting("a.example.com", "Dev.example.com", "x.other.com")
    }

    override suspend fun assetfinder(domain: String, accumulator: MutableSet<String>, strings: Strings, onLog: LogSink): Int {
        events += "RUN assetfinder $domain"
        return accumulator.addCounting("a.example.com", "b.example.com")
    }

    override suspend fun crtsh(domain: String, accumulator: MutableSet<String>, strings: Strings, onLog: LogSink): Int {
        events += "RUN crtsh $domain"
        onLog("crtsh interno")
        return accumulator.addCounting("dev.example.com")
    }

    override suspend fun source(stage: ScanStage, domain: String, accumulator: MutableSet<String>, strings: Strings, onLog: LogSink): Int {
        events += "RUN source ${stage.storedName} $domain"
        return accumulator.addCounting("b.example.com", "${stage.storedName}.example.com")
    }

    override suspend fun ffuf(domain: String, strings: Strings, extras: ToolExtras, onLog: LogSink): Set<String> {
        events += "RUN ffuf $domain $extras"
        return setOf("b.example.com", "admin.example.com", "noise.example.com")
    }

    override suspend fun virtualHosts(
        urls: List<String>, names: List<String>, domain: String, strings: Strings, extras: ToolExtras, onLog: LogSink,
    ): Map<String, List<String>> {
        events += "RUN vhosts $urls $names $domain $extras"
        return names.take(1).associateWith { urls.take(1) }
    }

    /** Curinga na zona, `a` e `admin` com respostas próprias e `b` inexistente. */
    override suspend fun newDnsResolver() = FakeDnsResolver(
        mapOf(
            "a.example.com" to DnsInfo(true, listOf("192.0.2.1")),
            "b.example.com" to DnsInfo(false),
            "admin.example.com" to DnsInfo(true, listOf("192.0.2.2"), cname = listOf("admin.provider.test")),
            "x.other.com" to DnsInfo(true, listOf("198.51.100.1")),
        ),
        otherwise = DnsInfo(true, listOf("192.0.2.99")),
        texts = mapOf(
            "1.2.0.192.origin.asn.cymru.com" to listOf("64500 | 192.0.2.0/24 | US | arin | 2020-01-01"),
            "AS64500.asn.cymru.com" to listOf("64500 | US | arin | 2020-01-01 | TEST-NET - Test, US"),
        ),
    ).also { events += "RUN dns" }

    override val asnLookupEnabled = true

    override suspend fun httprobe(
        subdomains: Set<String>, strings: Strings, concurrency: Int?, onLog: LogSink,
        onStart: () -> Unit, onProgress: (Int, Int) -> Unit, onEnd: () -> Unit,
    ): Set<String> {
        events += "RUN httprobe $subdomains c=$concurrency"
        onStart(); onProgress(1, subdomains.size); onEnd()
        return subdomains.filter { "admin" in it || "dev" in it }.flatMap { listOf("https://$it", "http://$it") }.toSet()
    }

    override suspend fun prober(
        hosts: Collection<String>, headers: List<HttpHeader>, userAgent: String?, scope: ScopeMatcher?,
        concurrency: Int, requestsPerSecond: Int?, onProgress: (Int, Int) -> Unit,
    ): List<ProbeResult> {
        events += "RUN prober $hosts headers=${headers.map { it.name }} ua=$userAgent scope=${scope != null} c=$concurrency rps=$requestsPerSecond"
        onProgress(1, hosts.size * 2)
        return hosts.map { ProbeResult(it, "https://$it", 200, "https://$it/", title = "T") }
    }

    override fun takeoverRules() = TakeoverRules.bundled

    override suspend fun pages(
        urls: Collection<String>, headers: List<HttpHeader>, userAgent: String?, concurrency: Int, requestsPerSecond: Int?,
    ): Map<String, String> {
        events += "RUN pages $urls headers=${headers.map { it.name }} ua=$userAgent c=$concurrency rps=$requestsPerSecond"
        return urls.associateWith { "There isn't a GitHub Pages site here." }
    }

    override suspend fun favicons(
        targets: Collection<IconTarget>, headers: List<HttpHeader>, userAgent: String?, scope: ScopeMatcher?, concurrency: Int, requestsPerSecond: Int?,
    ): Map<String, Int> {
        events += "RUN favicons ${targets.map { it.page }} headers=${headers.map { it.name }} ua=$userAgent scope=${scope != null} c=$concurrency rps=$requestsPerSecond"
        return targets.associate { it.host to 42 }
    }

    override suspend fun naabu(addresses: List<String>, strings: Strings, extras: ToolExtras, onLog: LogSink): ToolOutput<OpenPort>? {
        events += "RUN naabu $addresses $extras"
        return ToolOutput(addresses.flatMap { listOf(OpenPort(it, 443), OpenPort(it, 8443), OpenPort(it, 22)) }, "naabu\n")
    }

    override suspend fun httpx(targets: List<String>, strings: Strings, extras: ToolExtras, onLog: LogSink): ToolOutput<ProbeResult>? {
        events += "RUN httpx $targets $extras"
        val results = targets.map { if ("://" in it) it else "https://$it" }.map { ProbeResult(hostOf(it), it, 200, "$it/", tech = listOf("Nginx/1.25")) }
        return ToolOutput(results, "httpx\n")
    }

    override suspend fun nuclei(urls: List<String>, strings: Strings, extras: ToolExtras, onLog: LogSink): ToolOutput<NucleiResult>? {
        events += "RUN nuclei $urls $extras"
        val finding = Finding("nuclei", Severity.Medium, "Git Config [git-config] ${urls.first()}/.git/config", "nuclei")
        return ToolOutput(listOf(NucleiResult(hostOf(urls.first()), listOf("PHP"), finding), NucleiResult("fora.test", finding = finding)), "nuclei\n")
    }

    override suspend fun gowitness(activeSubdomains: List<String>, scanDirectory: String, strings: Strings, extras: ToolExtras, onLog: LogSink) {
        events += "RUN gowitness $activeSubdomains $scanDirectory $extras"
    }
}

private object UnreachablePlatform : ToolPlatform {
    override fun sha256Hex(bytes: ByteArray) = ""
    override fun extract(type: ArchiveType, bytes: ByteArray, wanted: String?) = bytes
    override suspend fun download(url: String, maxBytes: Long, timeoutMs: Long, onProgress: (Long, Long) -> Unit): ByteArray =
        throw java.io.IOException("sem rede")
}

/**
 * Fixa a saída inteira do scan (ordem dos logs, chamadas às etapas, callbacks e
 * conteúdo dos arquivos). Mudança intencional: rode com `UPDATE_GOLDEN=1` e
 * revise o diff de `golden/scan_service.txt`.
 */
class ScanServiceGoldenTest {
    private val fullProfile = ProgramProfile(
        id = "p", name = "Prog",
        headers = listOf(
            HttpHeader("X-Bug-Bounty", "me"),
            HttpHeader("Authorization", "segredo", sensitive = true),
            HttpHeader("X-Token", "", sensitive = true),
        ),
        userAgent = "UA/1",
        applyHeadersToScreenshots = true,
        rateLimit = RateLimit(requestsPerSecond = 5, concurrency = 3),
        scope = ScopeRules(include = listOf("*.example.com", "example.com")),
    )

    /** O id do scan é aleatório, e o hash do registro de auditoria depende dele. */
    private val unstable = mapOf(
        Regex("\"id\":\"[^\"]*\"") to "\"id\":\"ID\"",
        Regex("\"scanId\": \"[^\"]*\"") to "\"scanId\": \"ID\"",
        Regex("\"auditSha256\":\"[0-9a-f]{64}\"") to "\"auditSha256\":\"HASH\"",
        Regex("\"appVersion\": \"[^\"]*\"") to "\"appVersion\": \"VERSION\"",
    )

    private suspend fun trace(name: String, preset: ScanPreset, profile: ProgramProfile? = null, httprobe: Boolean = false, sources: Set<ScanStage> = emptySet()): String {
        val fs = FakeFileSystem()
        val env = FakeEnv()
        val events = mutableListOf<String>()
        val service = ScanService(
            env, fs, TracingRunners(events), ToolInstaller(env, fs, UnreachablePlatform, Binaries(env, fs)),
            ScanHistoryRepository(env, fs), TimeSource { LocalDateTime(2026, 1, 2, 3, 4, 5) },
            prefersHttprobe = { httprobe }, enabledSources = { sources },
        )
        val outcome = service.scanDomainWithProgress(
            "https://Example.com/x", StringsPt, preset, profile,
            onLog = { events += "LOG $it" },
            onHttprobeStart = { events += "PROBE start" },
            onHttprobeProgress = { c, t -> events += "PROBE $c/$t" },
            onHttprobeEnd = { events += "PROBE end" },
        )
        return buildString {
            appendLine("######## $name")
            events.forEach(::appendLine)
            appendLine("OUTCOME ScanOutcome(subdomains=${outcome.subdomains}, active=${outcome.active})")
            for (path in fs.files.keys.sorted()) {
                appendLine("==== $path")
                appendLine(unstable.entries.fold(fs.readText(path)) { text, (pattern, fixed) -> text.replace(pattern, fixed) })
            }
        }
    }

    @Test
    fun saidaDoScanNaoMuda() = runTest {
        val actual = listOf(
            trace("passivo", ScanPreset.Passive),
            trace("discreto", ScanPreset.Discreet),
            trace("completo", ScanPreset.Complete),
            trace("discreto com httprobe", ScanPreset.Discreet, httprobe = true),
            trace("completo com perfil e httprobe preferido", ScanPreset.Complete, fullProfile, httprobe = true),
            trace("passivo com fontes extras", ScanPreset.Passive, sources = setOf(ScanStage.Wayback, ScanStage.CertSpotter)),
            trace(
                "personalizado com fonte desligada", ScanPreset.custom(setOf(ScanStage.Wayback, ScanStage.Shodan)),
                sources = setOf(ScanStage.Wayback, ScanStage.CertSpotter),
            ),
            trace("so ffuf", ScanPreset.custom(setOf(ScanStage.Ffuf))),
            trace("completo com perfil", ScanPreset.Complete, fullProfile),
            trace("passivo com perfil", ScanPreset.Passive, fullProfile),
            trace(
                "perfil so com concorrencia e escopo parcial", ScanPreset.Complete,
                ProgramProfile("p", "Prog", rateLimit = RateLimit(concurrency = 7), scope = ScopeRules(include = listOf("dev.example.com"))),
            ),
            trace("portas, httpx e nuclei", ScanPreset.custom(ScanStage.entries.filter { !it.isSource && it != ScanStage.Ffuf }.toSet())),
            trace(
                "portas, httpx e nuclei com perfil", ScanPreset.custom(setOf(ScanStage.Crtsh, ScanStage.Dns, ScanStage.Httprobe, ScanStage.Naabu, ScanStage.Httpx, ScanStage.Nuclei)),
                fullProfile,
            ),
            trace("bloqueado pelo escopo", ScanPreset.Complete, ProgramProfile("p", "Prog", scope = ScopeRules(include = listOf("*.other.org")))),
        ).joinToString("\n")

        if (System.getenv("UPDATE_GOLDEN") == "1") {
            File("src/commonTest/resources/golden/scan_service.txt").apply { parentFile.mkdirs() }.writeText(actual)
            return@runTest
        }
        val expected = javaClass.getResource("/golden/scan_service.txt")!!.readText()
        assertEquals(expected, actual)
    }
}
