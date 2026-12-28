package io.github.romulofer.inviscan.service

import io.github.romulofer.inviscan.model.DnsInfo
import io.github.romulofer.inviscan.model.NetworkInfo
import io.github.romulofer.inviscan.platform.DnsException
import io.github.romulofer.inviscan.platform.DnsResolver
import io.github.romulofer.inviscan.platform.HttpResponse
import io.github.romulofer.inviscan.service.dns.DohResolver
import io.github.romulofer.inviscan.service.dns.FallbackResolver
import io.github.romulofer.inviscan.service.dns.findNetworks
import io.github.romulofer.inviscan.service.dns.resolveAll
import io.github.romulofer.inviscan.support.FakeDnsResolver
import io.github.romulofer.inviscan.support.FakeHttpTransport
import io.github.romulofer.inviscan.support.response
import io.github.romulofer.inviscan.util.DnsType
import io.github.romulofer.inviscan.util.encodeDnsQuery
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

@OptIn(ExperimentalEncodingApi::class)
class DnsResolverTest {
    private val http = FakeHttpTransport()
    private val doh = DohResolver(http, "https://dns.test/dns-query")

    private fun queryParam(name: String, type: DnsType) = Base64.UrlSafe.encode(encodeDnsQuery(name, type)).trimEnd('=')

    /** Registro sem compressão: nome, tipo e dados. */
    private fun record(name: String, type: DnsType, data: ByteArray): ByteArray {
        val question = encodeDnsQuery(name, type).drop(12).toByteArray()
        return question + byteArrayOf(0, 0, 0, 60, 0, data.size.toByte()) + data
    }

    private fun cname(name: String, target: String) =
        record(name, DnsType.Cname, encodeDnsQuery(target, DnsType.A).drop(12).dropLast(4).toByteArray())

    private fun dns(rcode: Int, vararg records: ByteArray) = HttpResponse(
        200, emptyMap(),
        records.fold(byteArrayOf(0, 0, 0x81.toByte(), (0x80 or rcode).toByte(), 0, 0, 0, records.size.toByte(), 0, 0, 0, 0)) { a, b -> a + b },
        tlsInvalid = false,
    )

    @Test
    fun resolveEnderecosECadeiaDeCnameEmOrdem() = runTest {
        val v6 = ByteArray(16).also { it[0] = 0x20; it[15] = 1 }
        http.responder = { r ->
            when (r.url.substringAfter("?dns=")) {
                // Cadeia embaralhada de propósito.
                queryParam("www.example.com", DnsType.A) -> dns(
                    0, cname("b.example.net", "c.example.net"), cname("www.example.com", "b.example.net"),
                    record("c.example.net", DnsType.A, byteArrayOf(192.toByte(), 0, 2, 1)),
                )
                queryParam("www.example.com", DnsType.Aaaa) -> dns(0, record("c.example.net", DnsType.Aaaa, v6))
                else -> error(r.url)
            }
        }
        assertEquals(
            DnsInfo(true, listOf("192.0.2.1"), listOf("2000::1"), listOf("b.example.net", "c.example.net")),
            doh.resolve("WWW.example.com."),
        )
        assertTrue(http.requests.all { it.headers == listOf("Accept" to "application/dns-message") })
    }

    @Test
    fun nxdomainNaoConsultaAaaaEMantemOCnamePendurado() = runTest {
        http.responder = { dns(3, cname("old.example.com", "gone.provider.test")) }
        assertEquals(DnsInfo(false, cname = listOf("gone.provider.test"), nxdomain = true), doh.resolve("old.example.com"))
        assertEquals(1, http.requests.size)
    }

    @Test
    fun semEnderecoNaoResolve() = runTest {
        http.responder = { dns(0) }
        assertEquals(DnsInfo(false), doh.resolve("txt-only.example.com"))
        assertEquals(2, http.requests.size)
    }

    @Test
    fun cicloDeCnameTermina() = runTest {
        http.responder = { dns(0, cname("a.test", "b.test"), cname("b.test", "a.test")) }
        assertEquals(listOf("b.test", "a.test"), doh.resolve("a.test").cname)
    }

    @Test
    fun falhasNuncaViramNaoResolve() = runTest {
        val failures = listOf<(FakeHttpTransport.Request) -> HttpResponse>(
            { throw java.io.IOException("sem rede") },
            { response(429) },
            { response(200, "<html>portal cativo</html>") },
            { dns(2) }, // SERVFAIL
        )
        for (f in failures) {
            http.responder = f
            assertFailsWith<DnsException> { doh.resolve("a.example.com") }
        }
    }

    @Test
    fun endpointQueJaTemParametros() = runTest {
        http.responder = { dns(3) }
        DohResolver(http, "https://dns.test/q?key=1").resolve("a.test")
        assertTrue(http.requests.single().url.startsWith("https://dns.test/q?key=1&dns="))
    }

    @Test
    fun usaOReservaEDesisteDoPrincipalDepoisDeFalhasSeguidas() = runTest {
        val primary = FakeDnsResolver()
        val info = DnsInfo(true, listOf("192.0.2.1"))
        val fallback = FakeDnsResolver((1..5).associate { "h$it" to info })
        val resolver = FallbackResolver(primary, fallback, maxFailures = 2)
        repeat(5) { assertEquals(info, resolver.resolve("h${it + 1}")) }
        assertEquals(listOf("h1", "h2"), primary.queried)
    }

    @Test
    fun sucessoZeraAsFalhasDoPrincipal() = runTest {
        val primary = FakeDnsResolver(mapOf("ok" to DnsInfo(false)))
        val fallback = FakeDnsResolver(mapOf("x" to DnsInfo(true)))
        val resolver = FallbackResolver(primary, fallback, maxFailures = 2)
        for (h in listOf("x", "ok", "x", "ok", "x")) resolver.resolve(h)
        assertEquals(5, primary.queried.size)
        // A negativa do principal vale: não é uma falha.
        assertEquals(listOf("x", "x", "x"), fallback.queried)
    }

    @Test
    fun nomeComProblemaNaoDesligaOServidorPrincipal() = runTest {
        // SERVFAIL e nome inválido são do host; o servidor continua respondendo.
        http.responder = { dns(2) }
        val resolver = FallbackResolver(doh, FakeDnsResolver(otherwise = DnsInfo(true)), maxFailures = 2)
        repeat(5) { resolver.resolve("quebrado$it.example.com") }
        resolver.resolve("${"x".repeat(64)}.example.com")
        assertEquals(5, http.requests.size)

        http.responder = { response(429) }
        repeat(5) { resolver.resolve("h$it.example.com") }
        assertEquals(7, http.requests.size)
    }

    @Test
    fun identificaARedeComUmaConsultaPorBloco() = runTest {
        val v6 = "1.0.0.0." + "0.".repeat(20) + "8.b.d.0.1.0.0.2.origin6.asn.cymru.com"
        val resolver = FakeDnsResolver(texts = mapOf(
            // Dois anúncios: vale o bloco mais específico, que tem dois ASNs.
            "10.2.0.192.origin.asn.cymru.com" to listOf("64499 | 192.0.0.0/16 | US | arin | 2020-01-01", "64500 64501 | 192.0.2.0/24 | US | arin | 2020-01-01"),
            v6 to listOf("64500 | 2001:db8::/32 | US | arin | 2020-01-01"),
            "AS64500.asn.cymru.com" to listOf("64500 | US | arin | 2020-01-01 | TEST-NET - Test | Net, US"),
        ))
        val test = NetworkInfo(64500, "TEST-NET - Test | Net, US")
        assertEquals(
            mapOf("192.0.2.10" to listOf(test, NetworkInfo(64501)), "192.0.2.20" to listOf(test, NetworkInfo(64501)), "2001:db8::1" to listOf(test)),
            resolver.findNetworks(listOf("192.0.2.10", "192.0.2.20", "2001:db8::1", "198.51.100.1", "192.0.2.10", "lixo")),
        )
        // Três blocos e dois ASNs.
        assertEquals(5, resolver.queried.size)
        assertTrue(FakeDnsResolver().findNetworks(emptyList()).isEmpty())
    }

    @Test
    fun txtPassaPeloServidorPrincipalEOReservaNaoSabe() = runTest {
        http.responder = { dns(0, record("x.test", DnsType.Txt, byteArrayOf(2, 'o'.code.toByte(), 'k'.code.toByte()))) }
        val noTxt = object : DnsResolver {
            override suspend fun resolve(host: String) = DnsInfo(false)
        }
        val resolver = FallbackResolver(doh, noTxt)
        assertEquals(listOf("ok"), resolver.txt("x.test"))
        http.responder = { dns(3) }
        assertEquals(emptyList(), resolver.txt("x.test"))
        http.responder = { response(500) }
        assertFailsWith<DnsException> { resolver.txt("x.test") }
    }

    @Test
    fun resolveAllLimitaAConcorrenciaEOmiteFalhas() = runTest {
        var running = 0
        var peak = 0
        val resolver = object : DnsResolver {
            override suspend fun resolve(host: String): DnsInfo {
                peak = maxOf(peak, ++running)
                delay(10)
                running--
                if (host == "h3") throw DnsException("falhou")
                return DnsInfo(true, listOf(host))
            }
        }
        val progress = mutableListOf<Int>()
        val hosts = (1..10).map { "h$it" }
        val result = resolver.resolveAll(hosts + "h1", concurrency = 4) { done, total -> progress += done; assertEquals(10, total) }
        assertEquals(hosts - "h3", result.keys.toList())
        assertEquals(listOf("h7"), result.getValue("h7").a)
        assertEquals(4, peak)
        assertEquals((1..10).toList(), progress)
        assertEquals(30, currentTime)
        assertTrue(resolver.resolveAll(emptyList()).isEmpty())
    }
}
