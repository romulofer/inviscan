package io.github.romulofer.inviscan.service

import io.github.romulofer.inviscan.model.HttpHeader
import io.github.romulofer.inviscan.service.probe.HttpProber
import io.github.romulofer.inviscan.support.FakeHttpTransport
import io.github.romulofer.inviscan.support.certificate
import io.github.romulofer.inviscan.support.response
import io.github.romulofer.inviscan.util.ScopeMatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HttpProberTest {
    private val http = FakeHttpTransport()

    @Test
    fun testaHttpsEHttpEColetaMetadados() = runTest {
        http.responder = { r ->
            if (r.url.startsWith("https://")) {
                response(
                    200, "<html><head><title>  Olá \n mundo </title></head></html>",
                    mapOf("Content-Type" to listOf("text/html; charset=utf-8"), "Server" to listOf("nginx"), "Set-Cookie" to listOf("sid=abc; Path=/", "t=1")),
                )
            } else throw java.io.IOException("recusou")
        }
        val r = HttpProber(http).probe(listOf("a.example.com")).single()
        assertEquals("https://a.example.com", r.url)
        assertEquals("Olá mundo", r.title)
        assertEquals("nginx", r.server)
        assertEquals(listOf("sid", "t"), r.cookieNames)
        assertEquals("text/html", r.contentType)
        assertEquals(listOf("content-type", "server", "set-cookie"), r.headerNames)
    }

    @Test
    fun enviaCabecalhosEUserAgent() = runTest {
        http.responder = { response(200) }
        HttpProber(http, headers = listOf(HttpHeader("X-Bug-Bounty", "me")), userAgent = "UA/1").probe(listOf("a.example.com"))
        assertTrue(http.requests.all { it.headers == listOf("X-Bug-Bounty" to "me") && it.userAgent == "UA/1" })
    }

    @Test
    fun semUserAgentNaoSeIdentificaComoJava() = runTest {
        http.responder = { response(200) }
        HttpProber(http, userAgent = "").probe(listOf("a.example.com"))
        assertTrue(http.requests.all { it.userAgent == HttpProber.DEFAULT_USER_AGENT })
    }

    @Test
    fun certificadoETlsInvalidoSaoDoHostETecnologiasDaPaginaFinal() = runTest {
        http.responder = { r ->
            when (r.url) {
                "https://a.example.com" -> response(
                    302, headers = mapOf("Location" to listOf("https://b.example.com/")), tlsInvalid = true, certificate = certificate("a.example.com"),
                )
                "https://b.example.com/" -> response(
                    200, "<script src='/wp-content/x.js'></script>",
                    mapOf("Content-Type" to listOf("text/html"), "Server" to listOf("nginx/1.25.3"), "Set-Cookie" to listOf("PHPSESSID=x")),
                    certificate = certificate("b.example.com"),
                )
                else -> throw java.io.IOException("recusou")
            }
        }
        val r = HttpProber(http, scope = ScopeMatcher(include = listOf("*.example.com"))).probe(listOf("a.example.com")).single()
        assertEquals("CN=a.example.com", r.certificate?.subject)
        assertTrue(r.tlsInvalid)
        assertEquals(listOf("nginx/1.25.3", "PHP", "WordPress"), r.tech)
    }

    @Test
    fun naoSegueRedirecionamentoParaHostForaDoEscopoENemEnviaCabecalhos() = runTest {
        http.responder = { r ->
            if (r.url == "https://a.example.com") response(302, headers = mapOf("Location" to listOf("https://user:pw@evil.com/x?token=1#f")))
            else response(200)
        }
        val prober = HttpProber(http, headers = listOf(HttpHeader("X-Token", "t")), scope = ScopeMatcher(include = listOf("*.example.com")))
        val r = prober.probe(listOf("a.example.com")).first()
        assertTrue(r.redirectBlocked)
        assertEquals("https://evil.com/x", r.redirectTo)
        assertEquals(302, r.statusCode)
        assertTrue(http.requests.none { it.url.contains("evil.com") })
    }

    @Test
    fun redirecionarParaHttpsNoMesmoHostNaoEBloqueio() = runTest {
        http.responder = { r ->
            if (r.url.startsWith("http://")) response(301, headers = mapOf("Location" to listOf("https://a.example.com/"))) else response(200)
        }
        val (https, plain) = HttpProber(http).probe(listOf("a.example.com"))
        assertEquals(200, https.statusCode)
        assertEquals(301, plain.statusCode)
        assertFalse(plain.redirectBlocked)
        assertEquals(2, http.requests.size)
    }

    @Test
    fun segueRedirecionamentoNoMesmoHostEParaHostNoEscopo() = runTest {
        http.responder = { r ->
            when (r.url) {
                "https://a.example.com" -> response(301, headers = mapOf("Location" to listOf("/login")))
                "https://a.example.com/login" -> response(302, headers = mapOf("Location" to listOf("https://b.example.com/")))
                else -> response(200)
            }
        }
        val prober = HttpProber(http, scope = ScopeMatcher(include = listOf("*.example.com")))
        val r = prober.probe(listOf("a.example.com")).first()
        assertFalse(r.redirectBlocked)
        assertEquals(200, r.statusCode)
        assertEquals("https://b.example.com/", r.finalUrl)
    }

    @Test
    fun semResposta_hostNaoAparece() = runTest {
        assertTrue(HttpProber(http).probe(listOf("a.example.com")).isEmpty())
    }

    @Test
    fun reportaProgressoETituloAusenteEmNaoHtml() = runTest {
        http.responder = { response(200, "{}", mapOf("content-type" to listOf("application/json"))) }
        var last = 0 to 0
        val r = HttpProber(http, concurrency = 3).probe(listOf("a.example.com", "b.example.com")) { d, t -> last = d to t }
        assertEquals(4, r.size)
        assertEquals(4 to 4, last)
        assertNull(r.first().title)
    }

    @Test
    fun guardaContasDeMedicaoEIconeDaPaginaFinal() = runTest {
        http.responder = { r ->
            if (r.url == "https://a.example.com") response(302, headers = mapOf("Location" to listOf("/app/")))
            else response(200, "<link rel=icon href=i.png><script>gtag('config', 'G-AB12CD34EF')</script>", mapOf("Content-Type" to listOf("text/html")))
        }
        val r = HttpProber(http).probe(listOf("a.example.com")).first()
        assertEquals(listOf("G-AB12CD34EF"), r.analyticsIds)
        assertEquals("https://a.example.com/app/i.png", r.iconUrl)
    }
}
