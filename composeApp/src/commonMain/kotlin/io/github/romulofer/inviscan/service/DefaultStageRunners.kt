package io.github.romulofer.inviscan.service

import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.model.HttpHeader
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.platform.DnsResolver
import io.github.romulofer.inviscan.platform.HttpTransport
import io.github.romulofer.inviscan.service.probe.HttpProber
import io.github.romulofer.inviscan.service.probe.ProbeResult
import io.github.romulofer.inviscan.service.related.FaviconFetcher
import io.github.romulofer.inviscan.service.related.IconTarget
import io.github.romulofer.inviscan.service.scan.CrtshStage
import io.github.romulofer.inviscan.service.scan.IsolatedTools
import io.github.romulofer.inviscan.service.scan.LogSink
import io.github.romulofer.inviscan.service.scan.SubprocessStages
import io.github.romulofer.inviscan.service.source.PassiveSources
import io.github.romulofer.inviscan.service.takeover.PageFetcher
import io.github.romulofer.inviscan.service.takeover.TakeoverRules
import io.github.romulofer.inviscan.util.ScopeMatcher
import io.github.romulofer.inviscan.util.ToolExtras

/** Etapas reais: ferramentas externas, fontes passivas, DNS e prober nativo. */
class DefaultStageRunners(
    private val subprocess: SubprocessStages,
    private val isolated: IsolatedTools,
    private val crtsh: CrtshStage,
    private val http: HttpTransport,
    private val sources: PassiveSources,
    private val asnLookup: () -> Boolean = { false },
    private val rules: () -> TakeoverRules = { TakeoverRules.bundled },
    private val dns: suspend () -> DnsResolver,
) : StageRunners {
    override suspend fun subfinder(domain: String, accumulator: MutableSet<String>, strings: Strings, extras: ToolExtras, onLog: LogSink) =
        subprocess.subfinder(domain, accumulator, strings, extras, onLog)

    override suspend fun assetfinder(domain: String, accumulator: MutableSet<String>, strings: Strings, onLog: LogSink) =
        subprocess.assetfinder(domain, accumulator, strings, onLog)

    override suspend fun crtsh(domain: String, accumulator: MutableSet<String>, strings: Strings, onLog: LogSink) =
        crtsh.run(domain, accumulator, strings, onLog)

    override suspend fun source(stage: ScanStage, domain: String, accumulator: MutableSet<String>, strings: Strings, onLog: LogSink) =
        sources.run(stage, domain, accumulator, strings, onLog)

    override suspend fun ffuf(domain: String, strings: Strings, extras: ToolExtras, onLog: LogSink) =
        subprocess.ffuf(domain, strings, extras, onLog)

    override suspend fun newDnsResolver() = dns()

    override val asnLookupEnabled get() = asnLookup()

    override suspend fun httprobe(
        subdomains: Set<String>,
        strings: Strings,
        concurrency: Int?,
        onLog: LogSink,
        onStart: () -> Unit,
        onProgress: (current: Int, total: Int) -> Unit,
        onEnd: () -> Unit,
    ) = subprocess.httprobe(subdomains, strings, concurrency, onLog, onStart, onProgress, onEnd)

    override suspend fun prober(
        hosts: Collection<String>,
        headers: List<HttpHeader>,
        userAgent: String?,
        scope: ScopeMatcher?,
        concurrency: Int,
        requestsPerSecond: Int?,
        onProgress: (done: Int, total: Int) -> Unit,
    ): List<ProbeResult> = HttpProber(
        transport = http,
        headers = headers,
        userAgent = userAgent,
        scope = scope,
        concurrency = concurrency,
        requestsPerSecond = requestsPerSecond,
    ).probe(hosts, onProgress)

    override fun takeoverRules() = rules()

    override suspend fun pages(
        urls: Collection<String>,
        headers: List<HttpHeader>,
        userAgent: String?,
        concurrency: Int,
        requestsPerSecond: Int?,
    ) = PageFetcher(http, headers, userAgent, concurrency, requestsPerSecond).fetch(urls)

    override suspend fun favicons(
        targets: Collection<IconTarget>,
        headers: List<HttpHeader>,
        userAgent: String?,
        scope: ScopeMatcher?,
        concurrency: Int,
        requestsPerSecond: Int?,
    ) = FaviconFetcher(http, headers, userAgent, scope, concurrency, requestsPerSecond).hashes(targets)

    override suspend fun virtualHosts(
        urls: List<String>, names: List<String>, domain: String, strings: Strings, extras: ToolExtras, onLog: LogSink,
    ) = isolated.virtualHosts(urls, names, domain, strings, extras, onLog)

    override suspend fun naabu(addresses: List<String>, strings: Strings, extras: ToolExtras, onLog: LogSink) =
        isolated.naabu(addresses, strings, extras, onLog)

    override suspend fun httpx(targets: List<String>, strings: Strings, extras: ToolExtras, onLog: LogSink) =
        isolated.httpx(targets, strings, extras, onLog)

    override suspend fun nuclei(urls: List<String>, strings: Strings, extras: ToolExtras, onLog: LogSink) =
        isolated.nuclei(urls, strings, extras, onLog)

    override suspend fun gowitness(activeSubdomains: List<String>, scanDirectory: String, strings: Strings, extras: ToolExtras, onLog: LogSink) =
        subprocess.gowitness(activeSubdomains, scanDirectory, strings, extras, onLog)
}
