package io.github.romulofer.inviscan.service

import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.i18n.StringsPt
import io.github.romulofer.inviscan.model.HostRecord
import io.github.romulofer.inviscan.model.HttpHeader
import io.github.romulofer.inviscan.model.ProgramProfile
import io.github.romulofer.inviscan.model.ScanPreset
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.model.ScanRecord
import io.github.romulofer.inviscan.model.ScopeRules
import io.github.romulofer.inviscan.platform.ToolPlatform
import io.github.romulofer.inviscan.repository.HostStore
import io.github.romulofer.inviscan.repository.ScanHistoryRepository
import io.github.romulofer.inviscan.service.probe.ProbeResult
import io.github.romulofer.inviscan.service.scan.LogSink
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

/** Etapas com sobreposição: o mesmo host aparece em mais de uma fonte. */
private class OverlappingRunners : StageRunners {
    private fun MutableSet<String>.addCounting(vararg hosts: String): Int {
        val before = size
        hosts.forEach { add(it) }
        return size - before
    }

    override suspend fun subfinder(domain: String, accumulator: MutableSet<String>, strings: Strings, extras: ToolExtras, onLog: LogSink) =
        accumulator.addCounting("a.example.com", "x.other.com")

    override suspend fun assetfinder(domain: String, accumulator: MutableSet<String>, strings: Strings, onLog: LogSink) =
        accumulator.addCounting("a.example.com", "dev.example.com")

    override suspend fun crtsh(domain: String, accumulator: MutableSet<String>, strings: Strings, onLog: LogSink) =
        accumulator.addCounting("dev.example.com")

    override suspend fun source(stage: ScanStage, domain: String, accumulator: MutableSet<String>, strings: Strings, onLog: LogSink) = 0

    override suspend fun ffuf(domain: String, strings: Strings, extras: ToolExtras, onLog: LogSink) =
        setOf("dev.example.com", "new.example.com")

    override suspend fun newDnsResolver() = FakeDnsResolver()
    override val asnLookupEnabled = false

    override suspend fun httprobe(
        subdomains: Set<String>, strings: Strings, concurrency: Int?, onLog: LogSink,
        onStart: () -> Unit, onProgress: (Int, Int) -> Unit, onEnd: () -> Unit,
    ) = setOf("https://dev.example.com", "http://dev.example.com")

    override suspend fun prober(
        hosts: Collection<String>, headers: List<HttpHeader>, userAgent: String?, scope: ScopeMatcher?,
        concurrency: Int, requestsPerSecond: Int?, onProgress: (Int, Int) -> Unit,
    ) = hosts.map { ProbeResult(it, "https://$it", 200, "https://$it") }

    override fun takeoverRules() = TakeoverRules.bundled

    override suspend fun pages(
        urls: Collection<String>, headers: List<HttpHeader>, userAgent: String?, concurrency: Int, requestsPerSecond: Int?,
    ) = emptyMap<String, String>()

    override suspend fun gowitness(activeSubdomains: List<String>, scanDirectory: String, strings: Strings, extras: ToolExtras, onLog: LogSink) = Unit
}

private object OfflinePlatform : ToolPlatform {
    override fun sha256Hex(bytes: ByteArray) = ""
    override fun extract(type: ArchiveType, bytes: ByteArray, wanted: String?) = bytes
    override suspend fun download(url: String, maxBytes: Long, timeoutMs: Long, onProgress: (Long, Long) -> Unit): ByteArray =
        throw java.io.IOException("sem rede")
}

class ScanHostsTest {
    private val fs = FakeFileSystem()
    private val env = FakeEnv()
    private val history = ScanHistoryRepository(env, fs)
    private val at = LocalDateTime(2026, 1, 2, 3, 4, 5)
    private val service = ScanService(
        env, fs, OverlappingRunners(), ToolInstaller(env, fs, OfflinePlatform, Binaries(env, fs)), history, TimeSource { at },
        prefersHttprobe = { true },
    )
    private val logs = mutableListOf<String>()

    private suspend fun hostsAfter(preset: ScanPreset, profile: ProgramProfile? = null) =
        service.scanDomainWithProgress("example.com", StringsPt, preset, profile, onLog = { logs += it })
            .let { HostStore(fs).load("/docs/inviscan/02012026_030405") }
            .associateBy { it.host }

    @Test
    fun hostsJsonGuardaTodasAsFontesSemMudarAsContagensDoLog() = runTest {
        val hosts = hostsAfter(ScanPreset.Complete)
        assertTrue(fs.isFile("/docs/inviscan/02012026_030405/hosts.json"))
        assertEquals(listOf("subfinder", "assetfinder"), hosts.getValue("a.example.com").sources)
        assertEquals(listOf("assetfinder", "crtsh", "ffuf"), hosts.getValue("dev.example.com").sources)
        assertEquals(listOf("ffuf"), hosts.getValue("new.example.com").sources)
        assertEquals(listOf("https://dev.example.com", "http://dev.example.com"), hosts.getValue("dev.example.com").activeUrls)
        assertEquals(listOf("juicy"), hosts.getValue("dev.example.com").tags)
        assertEquals(at, hosts.getValue("dev.example.com").firstSeen)
        // assetfinder viu dois hosts, mas só um era novo.
        assertTrue(StringsPt.logSubfinderFound(2) in logs)
        assertTrue(StringsPt.logAssetfinderFound(1) in logs)
    }

    @Test
    fun historicoRecebeAsContagensDaTabela() = runTest {
        hostsAfter(ScanPreset.Complete)
        val record = history.getAll().single()
        assertEquals(4, record.hostCount)
        // Um host ativo, ainda que responda em http e https.
        assertEquals(1, record.activeCount)
        assertEquals(0, record.findingCount)
        assertEquals(ScanRecord.CURRENT_SCHEMA, record.schemaVersion)
    }

    @Test
    fun marcaForaDoEscopoEGuardaOProbe() = runTest {
        val hosts = hostsAfter(
            ScanPreset.Quick,
            ProgramProfile("p", "Prog", headers = listOf(HttpHeader("X-Id", "me")), scope = ScopeRules(include = listOf("*.example.com"))),
        )
        assertFalse(hosts.getValue("x.other.com").inScope)
        assertTrue(hosts.getValue("x.other.com").probes.isEmpty())
        assertEquals(200, hosts.getValue("a.example.com").probes.single().statusCode)
    }

    @Test
    fun primeiraVezVemDoScanMaisAntigoDoMesmoDominio() = runTest {
        suspend fun earlier(id: String, domain: String, time: LocalDateTime, vararg hosts: String) {
            HostStore(fs).save("/old/$id", hosts.map { HostRecord(it, firstSeen = time) })
            history.append(ScanRecord(id, domain, time, outputDir = "/old/$id"))
        }
        val first = LocalDateTime(2025, 1, 1, 0, 0)
        val second = LocalDateTime(2025, 6, 1, 0, 0)
        earlier("1", "example.com", first, "a.example.com")
        // O host ausente do scan mais recente ainda conta pelo mais antigo.
        earlier("2", "example.com", second, "dev.example.com")
        earlier("3", "other.com", first, "new.example.com")
        history.append(ScanRecord("4", "example.com", first, outputDir = "/apagada"))

        val hosts = hostsAfter(ScanPreset.Complete)
        assertEquals(first, hosts.getValue("a.example.com").firstSeen)
        assertEquals(second, hosts.getValue("dev.example.com").firstSeen)
        assertEquals(at, hosts.getValue("new.example.com").firstSeen)
        assertEquals(at, hosts.getValue("a.example.com").lastSeen)
    }
}
