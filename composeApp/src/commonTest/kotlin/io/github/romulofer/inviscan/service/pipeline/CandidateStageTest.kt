package io.github.romulofer.inviscan.service.pipeline

import io.github.romulofer.inviscan.i18n.StringsPt
import io.github.romulofer.inviscan.model.DnsInfo
import io.github.romulofer.inviscan.model.ProgramProfile
import io.github.romulofer.inviscan.model.ScanPreset
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.model.ScopeRules
import io.github.romulofer.inviscan.platform.DnsException
import io.github.romulofer.inviscan.platform.DnsResolver
import io.github.romulofer.inviscan.service.StageRunners
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CandidateStageTest {
    private val logs = mutableListOf<String>()
    private val queried = mutableListOf<String>()
    private val known = listOf("api-dev.example.com", "web-dev.example.com", "pay.example.com")
    private val missing = DnsInfo(false)

    private val texts = mutableListOf<String>()
    private var asnLookup = false

    private fun ip(address: String) = DnsInfo(true, listOf(address))

    private suspend fun scan(profile: ProgramProfile? = null, answer: (String) -> DnsInfo): ScanContext {
        val resolver = object : DnsResolver {
            override suspend fun resolve(host: String): DnsInfo {
                queried += host
                return answer(host)
            }

            override suspend fun txt(name: String) = emptyList<String>().also { texts += name }
        }
        val runners = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(StageRunners::class.java)) { _, method, _ ->
            when (method.name) {
                "newDnsResolver" -> resolver
                "getAsnLookupEnabled" -> asnLookup
                else -> error(method.name)
            }
        } as StageRunners
        val ctx = ScanContext("example.com", StringsPt, ScanPreset.Complete, profile, LocalDateTime(2026, 1, 2, 3, 4), { logs += it })
        ctx.recorderFor(ScanStage.Crtsh) += known
        DnsStage(runners).run(ctx)
        queried.clear()
        texts.clear()
        CandidateStage(runners).run(ctx)
        return ctx
    }

    private fun ScanContext.added() = sources[ScanStage.Candidates.storedName].orEmpty()

    @Test
    fun acrescentaSoOsQueResolvem() = runTest {
        val ctx = scan { if (it in known || it == "pay-dev.example.com" || it == "api-prod.example.com") ip("192.0.2.1") else missing }
        assertEquals(setOf("pay-dev.example.com", "api-prod.example.com"), ctx.added())
        assertEquals(known.toSet() + ctx.added(), ctx.subdomains)
        assertTrue(ctx.dns.keys.containsAll(ctx.added()) && ctx.dns.size == 5)
        assertTrue(StringsPt.logCandidatesDone(2, 0, 0) in logs, "$logs")
        assertTrue(StringsPt.logCandidatesPatterns("<name>-<env> (2)") in logs, "$logs")
    }

    @Test
    fun procuraARedeSoDosIpsNovos() = runTest {
        asnLookup = true
        scan { if (it in known || it == "pay-dev.example.com") ip("192.0.2.1") else if (it == "api-prod.example.com") ip("198.51.100.1") else missing }
        assertEquals(listOf("1.100.51.198.origin.asn.cymru.com"), texts)
    }

    @Test
    fun curingaNaoGeraHosts() = runTest {
        val ctx = scan { if (it == "api-prod.example.com") ip("192.0.2.7") else if (it in known) ip("192.0.2.1") else ip("192.0.2.99") }
        assertEquals(setOf("api-prod.example.com"), ctx.added())
    }

    @Test
    fun curingaQueAEtapaAnteriorNaoViuTambemConta() = runTest {
        var calls = 0
        // Na etapa DNS nenhum nome aleatório teve resposta; agora o curinga aparece.
        val ctx = scan {
            when {
                it in known -> ip("192.0.2.1")
                "-" in it -> ip("192.0.2.99")
                ++calls <= 2 -> throw DnsException("tempo esgotado")
                else -> ip("192.0.2.99")
            }
        }
        assertEquals(emptySet(), ctx.added())
        assertTrue(logs.any { "por possível curinga" in it && " 0 hosts novos" in it }, "$logs")
    }

    @Test
    fun zonaSemRespostaNaoServeDeProva() = runTest {
        val ctx = scan {
            when {
                it in known -> ip("192.0.2.1")
                "-" in it -> ip("192.0.2.5")
                else -> throw DnsException("tempo esgotado")
            }
        }
        assertEquals(emptySet(), ctx.added())
    }

    @Test
    fun naoConsultaNomesForaDoEscopo() = runTest {
        scan(ProgramProfile("p", "Prog", scope = ScopeRules(include = listOf("*.example.com"), exclude = listOf("api-prod.example.com")))) {
            if (it in known) ip("192.0.2.1") else missing
        }
        assertTrue("api-stg.example.com" in queried && "api-prod.example.com" !in queried)
    }

    @Test
    fun comODnsForaDoArNaoTestaNada() = runTest {
        scan { throw DnsException("sem rede") }
        assertEquals(emptyList(), queried)
        assertEquals(StringsPt.logCandidatesNone, logs.last())
    }
}
