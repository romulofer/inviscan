package io.github.romulofer.inviscan.service.pipeline

import io.github.romulofer.inviscan.i18n.StringsPt
import io.github.romulofer.inviscan.model.DnsInfo
import io.github.romulofer.inviscan.model.NetworkInfo
import io.github.romulofer.inviscan.model.ScanPreset
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.platform.DnsException
import io.github.romulofer.inviscan.platform.DnsResolver
import io.github.romulofer.inviscan.service.StageRunners
import io.github.romulofer.inviscan.service.dns.suspectZones
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DnsStageTest {
    private val logs = mutableListOf<String>()
    private val queried = mutableListOf<String>()
    private val missing = DnsInfo(false)
    private var asnLookup = false

    private fun ip(vararg addresses: String) = DnsInfo(true, addresses.toList())
    private fun alias(target: String, address: String) = DnsInfo(true, listOf(address), cname = listOf(target))

    private suspend fun run(vararg sources: Pair<ScanStage, List<String>>, answer: (String) -> DnsInfo): ScanContext {
        val resolver = object : DnsResolver {
            override suspend fun resolve(host: String): DnsInfo {
                queried += host
                return answer(host)
            }

            override suspend fun txt(name: String): List<String> = when {
                name.startsWith("AS") -> listOf("64500 | US | arin | 2020-01-01 | TEST-NET")
                name.startsWith("1.2.0.192.") -> listOf("64500 | 192.0.2.0/24 | US | arin | 2020-01-01")
                else -> emptyList()
            }
        }
        // Só o DNS é usado: qualquer outra etapa faria o teste falhar.
        val runners = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(StageRunners::class.java)) { _, method, _ ->
            when (method.name) {
                "newDnsResolver" -> resolver
                "getAsnLookupEnabled" -> asnLookup
                else -> error(method.name)
            }
        } as StageRunners
        val ctx = ScanContext("example.com", StringsPt, ScanPreset.Complete, null, LocalDateTime(2026, 1, 2, 3, 4), { logs += it })
        for ((source, hosts) in sources) ctx.recorderFor(source) += hosts
        DnsStage(runners).run(ctx)
        ScopeFilterStep.run(ctx)
        return ctx
    }

    @Test
    fun curingaDescartaORuidoDoFfufEMantemQuemRespondeDiferente() = runTest {
        val noise = (1..50).map { "n$it.example.com" }
        val ctx = run(
            ScanStage.Crtsh to listOf("www.example.com", "Velho.example.com"),
            ScanStage.Ffuf to noise + listOf("real.example.com", "velho.example.com"),
        ) {
            when (it) {
                "www.example.com" -> ip("192.0.2.1")
                "real.example.com" -> ip("192.0.2.2")
                else -> ip("192.0.2.99")
            }
        }
        // `velho` responde como o curinga, mas o crt.sh também o viu.
        assertEquals(setOf("www.example.com", "Velho.example.com", "real.example.com", "velho.example.com"), ctx.subdomains)
        assertEquals(setOf("velho.example.com"), ctx.dns.filterValues { it.wildcard }.keys)
        assertTrue(StringsPt.logDnsWildcard("example.com", "192.0.2.99") in logs, logs.toString())
        assertTrue(StringsPt.logDnsFfufDropped(50) in logs)
        assertTrue(StringsPt.logDnsWildcardHosts(1) in logs)
    }

    @Test
    fun semCuringaNadaEDescartado() = runTest {
        val ctx = run(ScanStage.Ffuf to listOf("a.example.com", "b.example.com")) {
            if (it.length > "a.example.com".length) missing else ip("192.0.2.1")
        }
        assertEquals(setOf("a.example.com", "b.example.com"), ctx.subdomains)
        assertTrue(ctx.dns.values.none { it.wildcard })
        assertTrue(logs.none { "uringa" in it }, logs.toString())
        assertEquals(4, queried.size)
    }

    @Test
    fun respostaParcialDoCuringaTambemContaMasEnderecoAMaisNao() = runTest {
        val ctx = run(ScanStage.Ffuf to listOf("part.example.com", "more.example.com")) {
            when (it) {
                "part.example.com" -> ip("192.0.2.98")
                "more.example.com" -> ip("192.0.2.98", "192.0.2.1")
                else -> ip("192.0.2.98", "192.0.2.99")
            }
        }
        assertEquals(setOf("more.example.com"), ctx.subdomains)
    }

    @Test
    fun comCnameValeODestinoENaoOIp() = runTest {
        var last = 0
        val ctx = run(ScanStage.Ffuf to listOf("noise.example.com", "shop.example.com", "example.com")) {
            when (it) {
                // Destino próprio, no mesmo IP do curinga.
                "shop.example.com" -> alias("shops.provider.test", "192.0.2.1")
                "example.com" -> ip("192.0.2.1")
                // O balanceador devolve um IP diferente a cada consulta.
                else -> alias("lb.provider.test", "192.0.2.${++last}")
            }
        }
        assertEquals(setOf("shop.example.com", "example.com"), ctx.subdomains)
    }

    @Test
    fun achaCuringaAbaixoDoDominioSoNasZonasSuspeitas() = runTest {
        val ctx = run(
            ScanStage.Crtsh to listOf("a.dev.example.com", "b.c.dev.example.com", "x.app.example.com", "y.app.example.com", "dev.example.com"),
        ) {
            when {
                it.endsWith(".dev.example.com") -> ip("192.0.2.50")
                it == "x.app.example.com" -> ip("192.0.2.1")
                it == "y.app.example.com" -> ip("192.0.2.2")
                it == "dev.example.com" -> ip("192.0.2.50")
                else -> missing
            }
        }
        assertEquals(setOf("a.dev.example.com", "b.c.dev.example.com"), ctx.dns.filterValues { it.wildcard }.keys)
        assertEquals(5, ctx.subdomains.size)
        // Cinco hosts, dois nomes aleatórios no domínio e dois em dev; app não é suspeita.
        assertEquals(9, queried.size)
        assertTrue(StringsPt.logDnsWildcard("dev.example.com", "192.0.2.50") in logs)
    }

    @Test
    fun zonaSuspeitaPrecisaDeDoisHostsComAMesmaResposta() {
        val same = ip("192.0.2.1", "192.0.2.2")
        val answers = mapOf(
            "a.x.example.com" to same, "b.x.example.com" to ip("192.0.2.2", "192.0.2.1"),
            "a.y.example.com" to same, "b.y.example.com" to ip("192.0.2.3"),
            "a.z.example.com" to missing, "b.z.example.com" to missing,
            "a.other.com" to same, "b.other.com" to same,
        )
        assertEquals(setOf("x.example.com"), suspectZones("example.com", answers))
    }

    @Test
    fun soVerificaHostsQueResolvemOuSemResposta() = runTest {
        val ctx = run(ScanStage.Crtsh to listOf("up.example.com", "gone.example.com", "slow.example.com")) {
            when (it) {
                "up.example.com" -> ip("192.0.2.1")
                "slow.example.com" -> throw DnsException("tempo esgotado")
                else -> missing
            }
        }
        assertEquals(listOf("up.example.com", "slow.example.com"), ctx.probeTargets)
        // O host que não resolve continua no resultado, com a negativa registrada.
        assertTrue("gone.example.com" in ctx.subdomains)
        assertEquals(missing, ctx.dns["gone.example.com"])
        assertFalse("slow.example.com" in ctx.dns)
        assertTrue(StringsPt.logDnsDone(1, 1, 1) in logs, logs.toString())
    }

    @Test
    fun semRespostaNaoAfirmaNadaSobreCuringa() = runTest {
        val ctx = run(ScanStage.Ffuf to listOf("a.example.com")) { throw DnsException("sem rede") }
        assertEquals(setOf("a.example.com"), ctx.subdomains)
        assertEquals(listOf("a.example.com"), ctx.probeTargets)
        assertTrue(StringsPt.logDnsWildcardUnknown("example.com") in logs)
    }

    @Test
    fun identificaRedesSoComAOpcaoLigada() = runTest {
        val hosts = ScanStage.Crtsh to listOf("a.example.com", "b.example.com")
        val answer = { host: String ->
            when (host) {
                "a.example.com" -> ip("192.0.2.1")
                "b.example.com" -> ip("198.51.100.1")
                else -> missing
            }
        }
        assertEquals(emptyMap(), run(hosts, answer = answer).networks)
        asnLookup = true
        assertEquals(mapOf("192.0.2.1" to listOf(NetworkInfo(64500, "TEST-NET"))), run(hosts, answer = answer).networks)
        assertTrue(StringsPt.logDnsNetworks(1, 2, 1) in logs, logs.toString())
    }

    @Test
    fun semHostsNaoConsultaNada() = runTest {
        run { missing }
        assertTrue(queried.isEmpty() && logs.isEmpty())
    }
}
