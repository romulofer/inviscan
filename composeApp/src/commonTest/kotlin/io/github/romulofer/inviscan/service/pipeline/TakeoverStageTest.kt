package io.github.romulofer.inviscan.service.pipeline

import io.github.romulofer.inviscan.i18n.StringsPt
import io.github.romulofer.inviscan.model.DnsInfo
import io.github.romulofer.inviscan.model.HttpHeader
import io.github.romulofer.inviscan.model.ProgramProfile
import io.github.romulofer.inviscan.model.ScanPreset
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.model.ScopeRules
import io.github.romulofer.inviscan.model.Severity
import io.github.romulofer.inviscan.service.StageRunners
import io.github.romulofer.inviscan.service.takeover.PageFetcher
import io.github.romulofer.inviscan.service.takeover.TakeoverRules
import io.github.romulofer.inviscan.support.FakeHttpTransport
import io.github.romulofer.inviscan.support.response
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TakeoverStageTest {
    private val http = FakeHttpTransport().apply { responder = { response(404, GITHUB) } }
    private val logs = mutableListOf<String>()

    @Suppress("UNCHECKED_CAST")
    private val runners = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(StageRunners::class.java)) { _, method, _ ->
        if (method.name == "takeoverRules") TakeoverRules.bundled else error(method.name)
    } as StageRunners

    /** Só [StageRunners.pages] precisa de rede; o resto vem de [runners]. */
    private val stage = TakeoverStage(object : StageRunners by runners {
        override suspend fun pages(
            urls: Collection<String>, headers: List<HttpHeader>, userAgent: String?, concurrency: Int, requestsPerSecond: Int?,
        ) = PageFetcher(http, headers, userAgent, concurrency, requestsPerSecond).fetch(urls)
    })

    private val pages = DnsInfo(true, listOf("192.0.2.1"), cname = listOf("empresa.github.io"))

    private suspend fun scan(
        dns: Map<String, DnsInfo>,
        profile: ProgramProfile? = null,
        preset: ScanPreset = ScanPreset.custom(setOf(ScanStage.Dns, ScanStage.Takeover)),
        active: List<String> = emptyList(),
    ): ScanContext {
        val ctx = ScanContext("example.com", StringsPt, preset, profile, LocalDateTime(2026, 1, 2, 3, 4), { logs += it })
        ctx.subdomains += dns.keys
        ctx.dns = dns
        ScopeFilterStep.run(ctx)
        ctx.active += active
        DanglingCnameStep(runners).run(ctx)
        stage.run(ctx)
        return ctx
    }

    @Test
    fun abreSoPaginasDeServicosConhecidos() = runTest {
        val ctx = scan(
            mapOf(
                "docs.example.com" to pages,
                "www.example.com" to DnsInfo(true, listOf("192.0.2.2")),
                "old.example.com" to DnsInfo(false, cname = listOf("empresa.azurewebsites.net"), nxdomain = true),
            ),
        )
        assertEquals(listOf("http://docs.example.com"), http.requests.map { it.url })
        assertEquals(Severity.Medium, ctx.findings.getValue("docs.example.com").single().severity)
        assertEquals(Severity.High, ctx.findings.getValue("old.example.com").single().severity)
        assertEquals(2, ctx.findings.size)
        assertTrue(StringsPt.logDanglingCnames(1) in logs && StringsPt.logTakeoverDone(1, 1) in logs, "$logs")
    }

    @Test
    fun respeitaEscopoEEnviaCabecalhosDoPerfil() = runTest {
        val profile = ProgramProfile(
            "p", "Prog", headers = listOf(HttpHeader("X-Bug-Bounty", "me")), userAgent = "UA/1",
            scope = ScopeRules(include = listOf("*.example.com"), exclude = listOf("fora.example.com", "sumiu.example.com")),
        )
        val ctx = scan(
            mapOf(
                "docs.example.com" to pages,
                "fora.example.com" to pages,
                "sumiu.example.com" to DnsInfo(false, cname = listOf("empresa.azurewebsites.net"), nxdomain = true),
            ),
            profile,
        )
        val request = http.requests.single()
        assertEquals("http://docs.example.com", request.url)
        assertEquals(listOf("X-Bug-Bounty" to "me"), request.headers)
        assertEquals("UA/1", request.userAgent)
        assertEquals(setOf("docs.example.com"), ctx.findings.keys)
    }

    @Test
    fun comVerificacaoDeAtivosUsaSoOQueRespondeu() = runTest {
        val dns = mapOf("a.example.com" to pages, "b.example.com" to pages, "c.example.com" to pages)
        scan(dns, preset = ScanPreset.Complete, active = listOf("https://a.example.com", "https://b.example.com", "http://b.example.com"))
        assertEquals(setOf("https://a.example.com", "http://b.example.com"), http.requests.map { it.url }.toSet())
    }

    @Test
    fun soSegueATrocaParaHttpsNoMesmoHost() = runTest {
        http.responder = { r ->
            when (r.url) {
                "http://a.example.com" -> response(301, headers = mapOf("Location" to listOf("https://a.example.com/")))
                "http://b.example.com" -> response(301, headers = mapOf("Location" to listOf("https://other.test/")))
                else -> response(404, GITHUB)
            }
        }
        val ctx = scan(mapOf("a.example.com" to pages, "b.example.com" to pages))
        assertEquals(setOf("a.example.com"), ctx.findings.keys)
        assertTrue(http.requests.none { "other.test" in it.url })
    }

    @Test
    fun falhaEmUmHostNaoImpedeOsOutros() = runTest {
        http.responder = { r -> if ("a.example" in r.url) throw java.io.IOException("recusou") else response(404, GITHUB) }
        assertEquals(setOf("b.example.com"), scan(mapOf("a.example.com" to pages, "b.example.com" to pages)).findings.keys)
    }

    @Test
    fun bloqueioPorExcessoDeRequisicoesNaoContaComoVerificada() = runTest {
        http.responder = { response(429, "Just a moment...") }
        scan(mapOf("a.example.com" to pages))
        assertEquals(StringsPt.logTakeoverDone(0, 0), logs.last())
    }

    @Test
    fun semRespostasDeDnsNaoFazNada() = runTest {
        val ctx = scan(emptyMap())
        assertEquals(null, ctx.takeoverRules)
        assertEquals(listOf(StringsPt.logTakeoverNone), logs)
    }

    private companion object {
        const val GITHUB = "<strong>There isn't a GitHub Pages site here.</strong>"
    }
}
