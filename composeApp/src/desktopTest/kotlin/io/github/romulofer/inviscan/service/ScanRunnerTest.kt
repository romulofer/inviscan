package io.github.romulofer.inviscan.service

import io.github.romulofer.inviscan.AppContainer
import io.github.romulofer.inviscan.i18n.StringsPt
import io.github.romulofer.inviscan.model.HttpHeader
import io.github.romulofer.inviscan.model.ProgramProfile
import io.github.romulofer.inviscan.model.RateLimit
import io.github.romulofer.inviscan.model.ScanPreset
import io.github.romulofer.inviscan.model.ScanRecord
import io.github.romulofer.inviscan.model.ScanStatus
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.model.ScopeRules
import io.github.romulofer.inviscan.platform.FileSystem
import io.github.romulofer.inviscan.platform.InMemoryKeyValueStore
import io.github.romulofer.inviscan.platform.JvmAesGcmCipher
import io.github.romulofer.inviscan.platform.ToolPlatform
import io.github.romulofer.inviscan.repository.KeyedSource
import io.github.romulofer.inviscan.support.FakeDnsResolver
import io.github.romulofer.inviscan.support.FakeEnv
import io.github.romulofer.inviscan.support.FakeFileSystem
import io.github.romulofer.inviscan.support.FakeHttpTransport
import io.github.romulofer.inviscan.support.FakeProcessRunner
import io.github.romulofer.inviscan.support.response
import io.github.romulofer.inviscan.ui.AppState
import io.github.romulofer.inviscan.util.ArchiveType
import io.github.romulofer.inviscan.util.ExportFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.LocalDateTime
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private object NoDownloads : ToolPlatform {
    override fun sha256Hex(bytes: ByteArray) = ""
    override fun extract(type: ArchiveType, bytes: ByteArray, wanted: String?) = bytes
    override suspend fun download(url: String, maxBytes: Long, timeoutMs: Long, onProgress: (Long, Long) -> Unit): ByteArray =
        throw IOException("sem rede")
}

/** Falha ao criar pastas, com [message] no erro. */
private class ReadOnlyFileSystem(private val fake: FakeFileSystem, private val message: String) : FileSystem by fake {
    override fun mkdirs(path: String) = throw IOException(message)
}

/** Usa só o crt.sh e o prober nativo: nenhuma ferramenta externa roda. */
class ScanRunnerTest {
    private val fs = FakeFileSystem()
    private val http = FakeHttpTransport().apply {
        responder = {
            if ("crt.sh" in it.url) response(body = """[{"name_value":"www.example.com\ndev.example.com"}]""") else response()
        }
    }
    private val container = container(fs)
    private val passive = ScanPreset.custom(setOf(ScanStage.Crtsh))
    private val logs = mutableListOf<String>()

    private fun container(fs: FileSystem) = AppContainer(
        FakeEnv(), fs, FakeProcessRunner(), http, NoDownloads, InMemoryKeyValueStore(), FakeDnsResolver(), JvmAesGcmCipher(),
    )

    private fun profile(scope: ScopeRules = ScopeRules()) = ProgramProfile(
        id = "p1", name = "Programa", scope = scope, rateLimit = RateLimit(requestsPerSecond = 1000),
        headers = listOf(HttpHeader("X-Token", "token-secreto", sensitive = true)),
    )

    private suspend fun run(request: ScanRequest, from: AppContainer = container, onProgress: (Float?) -> Unit = {}) =
        from.scanRunner.run(request, StringsPt, { logs += it }, onProgress)

    @Test
    fun scanSemInterfaceDevolveListasOrdenadasEGravaHistorico() = runTest {
        val result = assertIs<ScanRunOutcome.Completed>(run(ScanRequest("example.com", passive))).result
        assertEquals(listOf("dev.example.com", "www.example.com"), result.subdomains)
        assertEquals(emptyList(), result.active)
        assertEquals("example.com", container.history.getAll().single().domain)
    }

    @Test
    fun perfilPeloIdAplicaCabecalhoSigilosoEInformaProgresso() = runTest {
        container.profiles.save(profile())
        val progress = mutableListOf<Float?>()
        val preset = ScanPreset.custom(setOf(ScanStage.Crtsh, ScanStage.Httprobe))
        val result = assertIs<ScanRunOutcome.Completed>(run(ScanRequest("example.com", preset, "p1"), onProgress = { progress += it })).result
        // O prober verifica cada host em http e https.
        assertEquals(
            listOf("http://dev.example.com", "http://www.example.com", "https://dev.example.com", "https://www.example.com"),
            result.active,
        )
        assertEquals(listOf("http://dev.example.com", "https://dev.example.com"), result.juicy)
        val probes = http.requests.filter { "crt.sh" !in it.url }
        assertTrue(probes.isNotEmpty() && probes.all { ("X-Token" to "token-secreto") in it.headers })
        assertEquals(0f, progress.first())
        assertTrue(1f in progress)
        assertNull(progress.last())
    }

    @Test
    fun auditoriaRegistraOServidorDnsUmaVez() = runTest {
        container.dnsSettings.chooseCustom("https://dns.example.org/dns-query")
        val preset = ScanPreset.custom(setOf(ScanStage.Crtsh, ScanStage.Dns))
        val record = assertNotNull(assertIs<ScanRunOutcome.Completed>(run(ScanRequest("example.com", preset))).result.record)
        assertTrue(http.requests.any { it.url.startsWith("https://dns.example.org/dns-query?dns=") })
        assertEquals(1, Regex("dns\\.example\\.org").findAll(fs.readText("${record.outputDir}/audit.json")).count())
    }

    @Test
    fun perfilInexistenteFalhaSemEscanear() = runTest {
        val failure = assertIs<ScanRunOutcome.Failed>(run(ScanRequest("example.com", passive, "apagado")))
        assertEquals(StringsPt.scanProfileNotFound("apagado"), failure.message)
        assertEquals(listOf(failure.message), logs)
        assertEquals(0, http.requests.size)
        assertEquals(emptyList(), container.history.getAll())
    }

    @Test
    fun dominioInvalidoViraFalhaNoLog() = runTest {
        val failure = assertIs<ScanRunOutcome.Failed>(run(ScanRequest("não é domínio", passive)))
        assertEquals(listOf(failure.message), logs)
        assertEquals(0, http.requests.size)
    }

    @Test
    fun segredosNaoAparecemNaMensagemDeErro() = runTest {
        val broken = container(ReadOnlyFileSystem(fs, "falhou com shodan-key-123 e token-secreto"))
        broken.profiles.save(profile())
        broken.sourceKeys.set(KeyedSource.Shodan, "shodan-key-123", sessionOnly = true)
        val failure = assertIs<ScanRunOutcome.Failed>(run(ScanRequest("example.com", passive, "p1"), broken))
        assertTrue("falhou com **** e ****" in failure.message, failure.message)
        assertTrue(logs.none { "shodan-key-123" in it || "token-secreto" in it })
    }

    @Test
    fun cancelamentoEPropagado() = runTest {
        http.responder = { throw CancellationException("cancelado") }
        assertFailsWith<CancellationException> { run(ScanRequest("example.com", passive)) }
        assertEquals(ScanStatus.INTERRUPTED, container.history.getAll().single().status)
    }

    @Test
    fun exportaOScanTerminadoSemSegredos() = runTest {
        container.profiles.save(profile())
        http.responder = {
            if ("crt.sh" in it.url) response(body = """[{"name_value":"www.example.com"}]""")
            else response(body = "<title>eco token-secreto</title>", headers = mapOf("Content-Type" to listOf("text/html")))
        }
        val preset = ScanPreset.custom(setOf(ScanStage.Crtsh, ScanStage.Httprobe))
        val result = assertIs<ScanRunOutcome.Completed>(run(ScanRequest("example.com", preset, "p1"))).result
        val record = assertNotNull(result.record)
        container.annotations.setNote("example.com", "www.example.com", "ver depois")

        val csv = fs.readText(container.exporter.export(record, ExportFormat.Csv, StringsPt))
        assertTrue("eco ****" in csv && "ver depois" in csv, csv)
        assertFalse("token-secreto" in csv)
        val report = fs.readText(container.exporter.export(record, ExportFormat.Markdown, StringsPt))
        assertTrue("Programa" in report && "crtsh" in report, report)
    }

    @Test
    fun exportaSoOsHostsFiltrados() = runTest {
        val record = assertNotNull(assertIs<ScanRunOutcome.Completed>(run(ScanRequest("example.com", passive))).result.record)
        val path = container.exporter.export(record, ExportFormat.TxtHosts, StringsPt, only = setOf("www.example.com"))
        assertEquals("www.example.com\n", fs.readText(path))
    }

    @Test
    fun favoritosENotasValemParaOutroScanDoMesmoDominio() = runTest {
        val scope = CoroutineScope(Dispatchers.Default)
        val state = AppState(container, scope)
        fun record(id: String, domain: String = "example.com") = ScanRecord(id, domain, LocalDateTime(2026, 1, 2, 3, 4), outputDir = "/x")
        suspend fun waitFor(condition: () -> Boolean) = withContext(Dispatchers.Default) {
            withTimeout(5_000) { while (!condition()) delay(5) }
        }
        state.selectRecord(record("1"))
        state.setFavorite("www.example.com", true)
        state.setNote("www.example.com", "testar IDOR")
        waitFor { state.selectedAnnotations["www.example.com"]?.let { it.favorite && it.note == "testar IDOR" } == true }

        state.selectRecord(record("2"))
        waitFor { state.selectedAnnotations["www.example.com"]?.note == "testar IDOR" }
        state.selectRecord(record("3", "other.com"))
        waitFor { state.selectedArtifacts != null }
        assertEquals(emptyMap(), state.selectedAnnotations)
        scope.cancel()
    }

    @Test
    fun exportarSemAPastaDoScanFalhaEmVezDeGravarVazio() = runTest {
        val state = AppState(container, CoroutineScope(Dispatchers.Default))
        val record = ScanRecord("1", "example.com", LocalDateTime(2026, 1, 2, 3, 4), outputDir = "/apagada")
        assertTrue("/apagada" in state.exportScan(record, ExportFormat.Csv))
        assertTrue(fs.files.isEmpty())
    }

    @Test
    fun appStateMostraResultadoEFalha() = runTest {
        val scope = CoroutineScope(Dispatchers.Default)
        val state = AppState(container, scope)
        suspend fun scan(domain: String) {
            state.startScan(state.requestFor(domain))
            // O pedido põe a fila para rodar numa segunda corrotina.
            with(container.scope.coroutineContext.job) { while (children.any()) children.toList().joinAll() }
        }
        state.selectPreset(passive)
        scan("example.com")
        assertEquals(listOf("dev.example.com", "www.example.com"), state.live.result?.subdomains)
        assertFalse(state.live.isScanning)
        assertTrue(state.live.logs.isNotEmpty())

        scan("inválido")
        assertNull(state.live.result)
        assertFalse(state.live.isScanning)
        assertEquals(1, state.live.logs.size)
    }
}
