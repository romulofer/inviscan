package io.github.romulofer.inviscan.service.pipeline

import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.i18n.StringsPt
import io.github.romulofer.inviscan.model.DnsInfo
import io.github.romulofer.inviscan.model.HostRecord
import io.github.romulofer.inviscan.model.ProgramProfile
import io.github.romulofer.inviscan.model.ScanNoise
import io.github.romulofer.inviscan.model.ScanPreset
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.model.ScopeRules
import io.github.romulofer.inviscan.service.StageRunners
import io.github.romulofer.inviscan.service.scan.LogSink
import io.github.romulofer.inviscan.support.ScriptedRunners
import io.github.romulofer.inviscan.util.ToolExtras
import io.github.romulofer.inviscan.util.buildHostRecords
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VirtualHostStageTest {
    private val logs = mutableListOf<String>()
    private var urls = emptyList<String>()
    private var names = emptyList<String>()
    private var found: Map<String, List<String>>? = emptyMap()

    private val stage = VirtualHostStage(object : StageRunners by ScriptedRunners() {
        override suspend fun virtualHosts(
            urls: List<String>, names: List<String>, domain: String, strings: Strings, extras: ToolExtras, onLog: LogSink,
        ): Map<String, List<String>>? {
            this@VirtualHostStageTest.urls = urls
            this@VirtualHostStageTest.names = names
            return found
        }
    })

    private fun context(scope: ScopeRules = ScopeRules()) = ScanContext(
        "example.com", StringsPt, ScanPreset.custom(setOf(ScanStage.Ffuf, ScanStage.Dns, ScanStage.Candidates, ScanStage.VirtualHosts)),
        ProgramProfile("p", "P", scope = scope), LocalDateTime(2026, 1, 2, 3, 4), { logs += it },
    )

    private fun ip(vararg a: String) = DnsInfo(true, a.toList(), aaaa = listOf("2001:db8::1"))

    @Test
    fun testaPrimeiroOsNomesJaVistosNosEnderecosComMaisHosts() = runTest {
        val ctx = context()
        ctx.dns = mapOf(
            "example.com" to ip("192.0.2.9"), "a.example.com" to ip("192.0.2.1", "10.0.0.1"), "b.example.com" to ip("192.0.2.1"),
            "velho.example.com" to DnsInfo(false),
        )
        ctx.unresolvedCandidates = listOf("a-dev.example.com", "velho.example.com")
        found = mapOf("a-dev.example.com" to listOf("https://192.0.2.1/"), "velho.example.com" to listOf("http://192.0.2.1/"))
        stage.run(ctx)
        assertEquals(listOf("velho.example.com", "a-dev.example.com"), names)
        // O endereço de rede local fica de fora.
        assertEquals(listOf("http://192.0.2.1/", "https://192.0.2.1/", "http://192.0.2.9/", "https://192.0.2.9/"), urls)
        assertEquals(found!!.keys, ctx.sources[ScanStage.VirtualHosts.storedName])
        assertTrue(ctx.subdomains.containsAll(found!!.keys))
        assertEquals(DnsInfo(false), ctx.dns["a-dev.example.com"])
        assertTrue(StringsPt.logVirtualHostFound("a-dev.example.com", "https://192.0.2.1/") in logs, "$logs")
        // Ninguém tenta visitar pelo nome um site sem DNS.
        ScopeFilterStep.run(ctx)
        assertFalse(ctx.probeTargets.any { it in found!! })
    }

    @Test
    fun respeitaOEscopoELimitaOTrabalho() = runTest {
        val ctx = context(ScopeRules(include = listOf("*.example.com"), exclude = listOf("fora.example.com", "192.0.2.7")))
        ctx.dns = (1..20).associate { "h$it.example.com" to ip("192.0.2.$it") } +
            mapOf("fora.example.com" to ip("198.51.100.1"), "sem.example.com" to DnsInfo(false))
        ctx.unresolvedCandidates = (1..2_000).map { "c$it.example.com" }
        stage.run(ctx)
        assertEquals(VirtualHostStage.MAX_NAMES, names.size)
        assertEquals(VirtualHostStage.MAX_ADDRESSES * 2, urls.size)
        assertFalse(urls.any { "198.51.100.1" in it || "192.0.2.7/" in it })
    }

    @Test
    fun semNomesOuEnderecosNaoTocaNoAlvo() = runTest {
        val ctx = context()
        ctx.unresolvedCandidates = listOf("x.example.com")
        stage.run(ctx)
        ctx.unresolvedCandidates = emptyList()
        ctx.dns = mapOf("a.example.com" to ip("192.0.2.1"))
        stage.run(ctx)
        assertTrue(urls.isEmpty())
        assertEquals(listOf(StringsPt.logVirtualHostsNone, StringsPt.logVirtualHostsNone), logs)
    }

    @Test
    fun naoRodaComEscopoParcial() = runTest {
        val ctx = context(ScopeRules(include = listOf("*.example.com"), exclude = listOf("fora.example.com")))
        FfufScopeStep.run(ctx)
        assertEquals(listOf(ScanStage.Ffuf, ScanStage.VirtualHosts), ctx.skipped)
        assertEquals(listOf(StringsPt.logFfufSkippedScope("example.com")), logs)
    }

    @Test
    fun siteQueRespondeuNaoEUmNomeAbandonado() {
        fun tags(vararg sources: String) =
            buildHostRecords(listOf("a.example.com"), sources = sources.associateWith { setOf("a.example.com") }, dns = mapOf("a.example.com" to DnsInfo(false))).single().tags
        assertEquals(listOf("ghost"), tags(HostRecord.HISTORY))
        assertEquals(emptyList(), tags(HostRecord.HISTORY, ScanStage.VirtualHosts.storedName))
        assertEquals(emptyList(), tags(ScanStage.VirtualHosts.storedName))
    }

    @Test
    fun soEntraNoPersonalizadoEPrecisaDoDns() {
        assertTrue(ScanPreset.BuiltIn.none { ScanStage.VirtualHosts in it.stages })
        assertTrue(ScanPreset.custom(setOf(ScanStage.VirtualHosts)).stages.isEmpty())
        assertEquals(ScanNoise.High, ScanPreset.custom(setOf(ScanStage.Dns, ScanStage.VirtualHosts)).noise)
    }
}
