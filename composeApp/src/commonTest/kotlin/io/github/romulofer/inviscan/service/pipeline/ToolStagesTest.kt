package io.github.romulofer.inviscan.service.pipeline

import io.github.romulofer.inviscan.i18n.StringsPt
import io.github.romulofer.inviscan.model.DnsInfo
import io.github.romulofer.inviscan.model.HttpHeader
import io.github.romulofer.inviscan.model.ProgramProfile
import io.github.romulofer.inviscan.model.RateLimit
import io.github.romulofer.inviscan.model.ScanPreset
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.model.ScopeRules
import io.github.romulofer.inviscan.service.StageRunners
import io.github.romulofer.inviscan.service.probe.ProbeResult
import io.github.romulofer.inviscan.service.scan.LogSink
import io.github.romulofer.inviscan.service.scan.OpenPort
import io.github.romulofer.inviscan.service.scan.ToolOutput
import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.support.ScriptedRunners
import io.github.romulofer.inviscan.util.ToolExtras
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ToolStagesTest {
    private val logs = mutableListOf<String>()
    private val scanned = mutableListOf<List<String>>()
    private val visited = mutableListOf<List<String>>()

    private val runners = object : StageRunners by ScriptedRunners() {
        override suspend fun naabu(addresses: List<String>, strings: Strings, extras: ToolExtras, onLog: LogSink): ToolOutput<OpenPort>? {
            scanned += addresses
            return ToolOutput(addresses.flatMap { listOf(OpenPort(it, 8443), OpenPort(it, 443), OpenPort(it, 3306)) } + OpenPort("203.0.113.9", 1), "p")
        }

        override suspend fun httpx(targets: List<String>, strings: Strings, extras: ToolExtras, onLog: LogSink): ToolOutput<ProbeResult>? {
            visited += targets
            return ToolOutput(
                listOf(
                    ProbeResult("a.example.com", "https://a.example.com", 200, "https://a.example.com/", tech = listOf("jQuery")),
                    ProbeResult("a.example.com", "https://a.example.com:8443", 200, "https://a.example.com:8443/", title = "Painel"),
                    ProbeResult("fora.test", "https://fora.test", 200, "https://fora.test/"),
                ),
                "h",
            )
        }
    }

    private fun context(profile: ProgramProfile? = null, dns: Map<String, DnsInfo> = emptyMap(), active: List<String> = emptyList()) = ScanContext(
        "example.com", StringsPt, ScanPreset.custom(setOf(ScanStage.Dns, ScanStage.Httprobe, ScanStage.Naabu, ScanStage.Httpx, ScanStage.Nuclei)),
        profile, LocalDateTime(2026, 1, 2, 3, 4), { logs += it },
    ).also {
        it.dns = dns
        it.inScope = dns.keys.toList()
        it.active += active
    }

    private fun ip(vararg a: String) = DnsInfo(true, a.toList(), aaaa = listOf("2001:db8::1"))

    @Test
    fun varreCadaEnderecoUmaVezEAtribuiATodosOsHosts() = runTest {
        val ctx = context(dns = mapOf("a.example.com" to ip("192.0.2.1"), "b.example.com" to ip("192.0.2.1"), "c.example.com" to DnsInfo(false)))
        NaabuStage(runners).run(ctx)
        assertEquals(listOf(listOf("192.0.2.1")), scanned)
        assertEquals(mapOf("a.example.com" to listOf(443, 3306, 8443), "b.example.com" to listOf(443, 3306, 8443)), ctx.ports)
        assertEquals("p", ctx.toolOutput["naabu.jsonl"])
    }

    @Test
    fun naoVarreARedeDeQuemEscaneiaNemEnderecosExcluidos() = runTest {
        val dns = mapOf("a.example.com" to ip("192.168.0.1", "127.0.0.1", "192.0.2.1", "192.0.2.200"))
        NaabuStage(runners).run(context(dns = mapOf("a.example.com" to ip("10.0.0.1"))))
        assertTrue(scanned.isEmpty())
        assertTrue(StringsPt.logNaabuNone in logs)

        val scope = ScopeRules(include = listOf("*.example.com", "192.168.0.0/24"), exclude = listOf("192.0.2.200"))
        NaabuStage(runners).run(context(ProgramProfile("p", "P", scope = scope), dns))
        assertEquals(listOf("192.168.0.1", "192.0.2.1"), scanned.single())
        assertTrue(StringsPt.logNaabuAddressesSkipped(2) in logs)
    }

    @Test
    fun naabuNaoRodaComPerfilQueExigeIdentificacao() = runTest {
        for (profile in listOf(ProgramProfile("p", "P", userAgent = "ua"), ProgramProfile("p", "P", headers = listOf(HttpHeader("X", "1"))))) {
            val ctx = context(profile)
            NaabuProfileStep.run(ctx)
            assertEquals(listOf(ScanStage.Naabu), ctx.skipped)
        }
        val ctx = context(ProgramProfile("p", "P", rateLimit = RateLimit(5, 1)))
        NaabuProfileStep.run(ctx)
        assertTrue(ScanStage.Naabu in ctx.stages)
    }

    @Test
    fun httpxVisitaAtivosEPortasDeSites() = runTest {
        val ctx = context(active = listOf("https://a.example.com"))
        ctx.ports = mapOf("a.example.com" to listOf(22, 80, 443, 3306, 8443))
        ctx.probes = listOf(ProbeResult("a.example.com", "https://a.example.com", 200, "https://a.example.com/", title = "Nativo"))
        HttpxStage(runners).run(ctx)
        assertEquals(listOf("https://a.example.com", "a.example.com:8443"), visited.single())
        assertEquals(listOf("https://a.example.com", "https://a.example.com:8443"), ctx.active)
        assertEquals(listOf("Nativo", "Painel"), ctx.probes.map { it.title })
        assertEquals(mapOf("a.example.com" to listOf("jQuery")), ctx.extraTech.toMap())
        assertTrue(StringsPt.logHttpxDone(2, 1) in logs, "$logs")
    }

    @Test
    fun nucleiIgnoraResultadosDeOutrosHosts() = runTest {
        val ctx = context(active = listOf("https://a.example.com"))
        NucleiStage(runners).run(ctx)
        assertEquals(setOf("a.example.com"), ctx.findings.keys)
        assertEquals(listOf("PHP"), ctx.extraTech["a.example.com"])
        assertTrue(StringsPt.logNucleiDone(1) in logs)
        NucleiStage(runners).run(context())
        assertEquals(StringsPt.logNucleiNone, logs.last())
    }

    @Test
    fun etapasSoEntramNoPersonalizadoEComAsDependencias() {
        val new = setOf(ScanStage.Naabu, ScanStage.Httpx, ScanStage.Nuclei)
        assertTrue(ScanPreset.BuiltIn.none { preset -> preset.stages.any { it in new } })
        assertTrue(ScanPreset.custom(new).stages.isEmpty())
        assertEquals(io.github.romulofer.inviscan.model.ScanNoise.High, ScanPreset.custom(setOf(ScanStage.Dns, ScanStage.Naabu)).noise)
        assertEquals(io.github.romulofer.inviscan.model.ScanNoise.High, ScanPreset.custom(setOf(ScanStage.Httprobe, ScanStage.Nuclei)).noise)
        assertEquals(io.github.romulofer.inviscan.model.ScanNoise.Low, ScanPreset.custom(setOf(ScanStage.Httprobe, ScanStage.Httpx)).noise)
    }
}
