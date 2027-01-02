package io.github.romulofer.inviscan.support

import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.model.DnsInfo
import io.github.romulofer.inviscan.model.Finding
import io.github.romulofer.inviscan.model.HttpHeader
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.model.Severity
import io.github.romulofer.inviscan.platform.ToolPlatform
import io.github.romulofer.inviscan.service.StageRunners
import io.github.romulofer.inviscan.service.audit.CommandRecorder
import io.github.romulofer.inviscan.service.probe.ProbeResult
import io.github.romulofer.inviscan.service.related.IconTarget
import io.github.romulofer.inviscan.service.scan.LogSink
import io.github.romulofer.inviscan.service.scan.NucleiResult
import io.github.romulofer.inviscan.service.scan.OpenPort
import io.github.romulofer.inviscan.service.scan.ToolOutput
import io.github.romulofer.inviscan.service.takeover.TakeoverRules
import io.github.romulofer.inviscan.util.ArchiveType
import io.github.romulofer.inviscan.util.ScopeMatcher
import io.github.romulofer.inviscan.util.ToolExtras
import io.github.romulofer.inviscan.util.hostOf

/**
 * Etapas com resultado fixo. [before] roda no meio de cada uma, depois de ela já ter achado algo:
 * serve para interromper, segurar ou fotografar o scan nesse ponto.
 */
class ScriptedRunners(var before: suspend (stage: String) -> Unit = {}) : StageRunners {
    /** `etapa domínio`, na ordem em que começaram. */
    val ran = mutableListOf<String>()
    val iconTargets = mutableListOf<IconTarget>()

    /** Hosts que o crt.sh também acha. */
    var extra: Set<String> = emptySet()

    /** subfinder e crt.sh terminam sem achar nada, como as fontes reais fazem sem rede. */
    var offline = false

    private suspend fun step(stage: String, domain: String = "") {
        ran += "$stage $domain".trim()
        CommandRecorder.record(listOf(stage, "--key", "segredo-123"))
        before(stage)
    }

    override suspend fun subfinder(domain: String, accumulator: MutableSet<String>, strings: Strings, extras: ToolExtras, onLog: LogSink): Int {
        if (!offline) accumulator += "a.$domain"
        step("subfinder", domain)
        if (!offline) accumulator += "dev.$domain"
        return 2
    }

    override suspend fun assetfinder(domain: String, accumulator: MutableSet<String>, strings: Strings, onLog: LogSink): Int {
        accumulator += "a.$domain"
        step("assetfinder", domain)
        accumulator += "old.$domain"
        return 2
    }

    override suspend fun crtsh(domain: String, accumulator: MutableSet<String>, strings: Strings, onLog: LogSink): Int {
        if (!offline) accumulator += extra + "b.$domain"
        step("crtsh", domain)
        return 1
    }

    override suspend fun source(stage: ScanStage, domain: String, accumulator: MutableSet<String>, strings: Strings, onLog: LogSink): Int {
        accumulator += "${stage.storedName}.$domain"
        step(stage.storedName, domain)
        return 1
    }

    override suspend fun ffuf(domain: String, strings: Strings, extras: ToolExtras, onLog: LogSink): Set<String> {
        step("ffuf", domain)
        return setOf("admin.$domain")
    }

    override suspend fun virtualHosts(
        urls: List<String>, names: List<String>, domain: String, strings: Strings, extras: ToolExtras, onLog: LogSink,
    ): Map<String, List<String>> {
        step("vhosts", names.joinToString(" "))
        return names.take(1).associateWith { urls }
    }

    override suspend fun newDnsResolver(): FakeDnsResolver {
        step("dns")
        val live = listOf("a", "b", "dev", "admin", "qa").associate {
            "$it.example.com" to DnsInfo(true, listOf("192.0.2.${it.length}"), cname = if (it == "b") listOf("x.github.io") else emptyList())
        }
        val gone = "old.example.com" to DnsInfo(false, cname = listOf("sumiu.azurewebsites.net"), nxdomain = true)
        return FakeDnsResolver(live + gone, otherwise = DnsInfo(false))
    }

    override val asnLookupEnabled = false

    override suspend fun httprobe(
        subdomains: Set<String>, strings: Strings, concurrency: Int?, onLog: LogSink,
        onStart: () -> Unit, onProgress: (Int, Int) -> Unit, onEnd: () -> Unit,
    ): Set<String> {
        step("httprobe")
        return subdomains.map { "https://$it" }.toSet()
    }

    override suspend fun prober(
        hosts: Collection<String>, headers: List<HttpHeader>, userAgent: String?, scope: ScopeMatcher?,
        concurrency: Int, requestsPerSecond: Int?, onProgress: (Int, Int) -> Unit,
    ): List<ProbeResult> {
        step("prober")
        return hosts.map { ProbeResult(it, "https://$it", 200, "https://$it/", title = "T", iconUrl = "https://$it/i.png") }
    }

    override fun takeoverRules() = TakeoverRules.bundled

    override suspend fun pages(
        urls: Collection<String>, headers: List<HttpHeader>, userAgent: String?, concurrency: Int, requestsPerSecond: Int?,
    ): Map<String, String> {
        step("pages")
        return urls.associateWith { "There isn't a GitHub Pages site here." }
    }

    override suspend fun favicons(
        targets: Collection<IconTarget>, headers: List<HttpHeader>, userAgent: String?, scope: ScopeMatcher?, concurrency: Int, requestsPerSecond: Int?,
    ): Map<String, Int> {
        step("favicons")
        iconTargets += targets
        return targets.associate { it.host to it.icon.hashCode() }
    }

    override suspend fun naabu(addresses: List<String>, strings: Strings, extras: ToolExtras, onLog: LogSink): ToolOutput<OpenPort>? {
        step("naabu")
        return ToolOutput(addresses.flatMap { listOf(OpenPort(it, 443), OpenPort(it, 8443), OpenPort(it, 22)) }, "naabu\n")
    }

    override suspend fun httpx(targets: List<String>, strings: Strings, extras: ToolExtras, onLog: LogSink): ToolOutput<ProbeResult>? {
        step("httpx")
        val results = targets.map { if ("://" in it) it else "https://$it" }.map { ProbeResult(hostOf(it), it, 200, "$it/", tech = listOf("Nginx/1.25")) }
        return ToolOutput(results, "httpx\n")
    }

    override suspend fun nuclei(urls: List<String>, strings: Strings, extras: ToolExtras, onLog: LogSink): ToolOutput<NucleiResult>? {
        step("nuclei")
        val finding = Finding("nuclei", Severity.Medium, "Git Config [git-config] ${urls.first()}/.git/config", "nuclei")
        return ToolOutput(listOf(NucleiResult(hostOf(urls.first()), listOf("PHP"), finding), NucleiResult("fora.test", finding = finding)), "nuclei\n")
    }

    override suspend fun gowitness(activeSubdomains: List<String>, scanDirectory: String, strings: Strings, extras: ToolExtras, onLog: LogSink) {
        step("gowitness")
    }
}

object OfflineTools : ToolPlatform {
    override fun sha256Hex(bytes: ByteArray) = ""
    override fun extract(type: ArchiveType, bytes: ByteArray, wanted: String?) = bytes
    override suspend fun download(url: String, maxBytes: Long, timeoutMs: Long, onProgress: (Long, Long) -> Unit): ByteArray =
        throw java.io.IOException("sem rede")
}
