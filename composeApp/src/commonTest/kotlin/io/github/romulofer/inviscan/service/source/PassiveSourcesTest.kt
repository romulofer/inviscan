package io.github.romulofer.inviscan.service.source

import io.github.romulofer.inviscan.i18n.StringsPt
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.platform.HttpResponse
import io.github.romulofer.inviscan.support.FakeHttpTransport
import io.github.romulofer.inviscan.support.response
import io.github.romulofer.inviscan.util.normalizeFoundHost
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PassiveSourcesTest {
    private val http = FakeHttpTransport()
    private val logs = mutableListOf<String>()
    private var key: String? = "chave-de-teste"

    private fun fixture(name: String) = javaClass.getResource("/sources/$name")!!.readText()

    private suspend fun run(stage: ScanStage, domain: String = "example.com", reply: (String) -> HttpResponse): Set<String> {
        http.responder = { reply(it.url) }
        val found = linkedSetOf<String>()
        PassiveSources(http, keyOf = { key }).run(stage, domain, found, StringsPt) { logs += it }
        return found
    }

    private val urls get() = http.requests.map { it.url }

    @Test
    fun certSpotterSegueAsPaginasAteAVazia() = runTest {
        val found = run(ScanStage.CertSpotter) { response(body = if ("after=" in it) "[]" else fixture("certspotter.json")) }
        assertTrue("emudhra-lab.example.com" in found, found.toString())
        assertTrue(found.all { it == "example.com" || it.endsWith(".example.com") })
        assertEquals(2, urls.size)
        assertTrue(Regex("&after=\\d+$").containsMatchIn(urls.last()))
        assertEquals("[+] Cert Spotter adicionou ${found.size} subdomínios.", logs.last())
    }

    @Test
    fun waybackAproveitaRespostaCortadaMenosAUltimaLinha() = runTest {
        val body = fixture("wayback.txt") + "http://cortado.iana.org"
        val found = run(ScanStage.Wayback, "iana.org") { response(body = body, truncated = true) }
        assertEquals(setOf("www.iana.org", "data.iana.org"), found)
        assertTrue("&filter=!urlkey:org,iana%5C)/.*&" in urls.single())
        assertTrue(StringsPt.logSourcePartial("Wayback Machine") in logs)
        java.net.URI.create(urls.single())
    }

    @Test
    fun commonCrawlUsaORastreamentoMaisRecente() = runTest {
        val found = run(ScanStage.CommonCrawl) {
            response(body = fixture(if (it.endsWith("collinfo.json")) "commoncrawl_collections.json" else "commoncrawl.txt"))
        }
        assertEquals(setOf("example.com", "www.example.com"), found)
        assertTrue(urls.last().startsWith("https://index.commoncrawl.org/CC-MAIN-2026-51-index?url=example.com&"))
    }

    @Test
    fun commonCrawlSemPaginasNaoEFalhaEEnderecoDeForaERecusado() = runTest {
        run(ScanStage.CommonCrawl) {
            if (it.endsWith("collinfo.json")) response(body = fixture("commoncrawl_collections.json")) else response(404, "{}")
        }
        assertEquals(listOf("[*] Consultando CommonCrawl…", "[+] CommonCrawl adicionou 0 subdomínios."), logs)
        logs.clear()
        http.requests.clear()
        run(ScanStage.CommonCrawl) { response(body = """[{"cdx-api": "https://interno.test/x"}]""") }
        assertEquals(1, http.requests.size)
        assertTrue(StringsPt.logSourceBadResponse("CommonCrawl") in logs)
    }

    @Test
    fun securityTrailsMandaAChaveNoCabecalho() = runTest {
        val found = run(ScanStage.SecurityTrails) { response(body = fixture("securitytrails.json")) }
        assertEquals(setOf("api.example.com", "em.example.com", "mail.example.com", "www.example.com", "a.b.example.com"), found)
        assertEquals(listOf("APIKEY" to "chave-de-teste"), http.requests.single().headers)
        assertTrue("chave-de-teste" !in urls.single())
    }

    @Test
    fun shodanSegueAsPaginasNoRitmoPermitido() = runTest {
        val more = """{"subdomains": ["vpn"], "data": [{"subdomain": "*.dev"}, {"subdomain": ""}], "more": true}"""
        val found = run(ScanStage.Shodan) { response(body = if (it.endsWith("page=1")) more else fixture("shodan.json")) }
        assertEquals(setOf("vpn.example.com", "dev.example.com", "www.example.com"), found)
        assertEquals(2, urls.size)
        assertTrue(currentTime >= 1000)

        http.requests.clear()
        run(ScanStage.Shodan) { response(body = more) }
        assertEquals(5, http.requests.size)
        assertTrue(StringsPt.logSourcePartial("Shodan") in logs)
    }

    @Test
    fun virusTotalSegueOCursorNoRitmoPermitido() = runTest {
        val found = run(ScanStage.VirusTotal) { response(body = fixture(if ("cursor" in it) "virustotal_2.json" else "virustotal_1.json")) }
        assertEquals(setOf("mail.example.com", "www.example.com", "vpn.example.com"), found)
        assertTrue(urls.last().endsWith("&cursor=eyJ%3D"))
        assertTrue(http.requests.all { it.headers == listOf("x-apikey" to "chave-de-teste") })
        assertTrue(currentTime >= 15_000)
    }

    @Test
    fun falhaDeQualquerFonteViraLogENaoDerrubaOScan() = runTest {
        for (stage in ScanStage.Sources) {
            val name = stage.sourceLabel!!
            logs.clear()
            assertEquals(emptySet(), run(stage) { response(429) })
            assertTrue(StringsPt.logSourceRateLimited(name) in logs, "$logs")
            run(stage) { throw java.net.SocketTimeoutException("Read timed out") }
            assertTrue(logs.any { it.startsWith("[-] Falha ao consultar $name") && "timed out" in it }, "$logs")
            run(stage) { response(503) }
            assertTrue(StringsPt.logSourceStatus(name, 503) in logs, "$logs")
            run(stage) { response(body = "<html>fora do ar</html>") }
            assertTrue(StringsPt.logSourceBadResponse(name) in logs, "$logs")
        }
    }

    @Test
    fun falhaNoMeioMantemOQueJaChegou() = runTest {
        val found = run(ScanStage.VirusTotal) { if ("cursor" in it) response(429) else response(body = fixture("virustotal_1.json")) }
        assertEquals(setOf("mail.example.com", "www.example.com"), found)
        assertTrue(StringsPt.logSourceRateLimited("VirusTotal") in logs)
    }

    @Test
    fun chaveAusenteOuRecusadaTemAvisoProprio() = runTest {
        run(ScanStage.Shodan) { response(401) }
        assertTrue(StringsPt.logSourceKeyRejected("Shodan", 401) in logs)
        http.requests.clear()
        logs.clear()
        key = null
        run(ScanStage.Shodan) { response() }
        assertEquals(0, http.requests.size)
        assertEquals(listOf(StringsPt.logSourceNoKey("Shodan")), logs)
    }

    @Test
    fun aceitaSoHostsDoDominio() {
        fun n(name: String) = normalizeFoundHost(name, "example.com")
        assertEquals("a.example.com", n(" *.A.example.com. "))
        assertEquals("example.com", n("example.com"))
        assertEquals("my_host.example.com", n("my_host.example.com"))
        for (bad in listOf("", "notexample.com", "example.com.evil.test", "_dmarc.example.com", "a..example.com", "a b.example.com", "a@b.example.com", "*.*.example.com")) {
            assertNull(n(bad), bad)
        }
    }
}
