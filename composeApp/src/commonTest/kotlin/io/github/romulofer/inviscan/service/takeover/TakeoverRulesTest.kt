package io.github.romulofer.inviscan.service.takeover

import io.github.romulofer.inviscan.model.DnsInfo
import io.github.romulofer.inviscan.model.Severity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TakeoverRulesTest {
    private val rules = TakeoverRules.bundled

    private fun live(vararg cname: String) = DnsInfo(true, listOf("192.0.2.1"), cname = cname.toList())
    private fun gone(vararg cname: String) = DnsInfo(false, cname = cname.toList(), nxdomain = true)

    /** Trechos das páginas que cada serviço mostrou em 2026-12-28 para um nome inexistente. */
    private val s3 = "<Error><Code>NoSuchBucket</Code><Message>The specified bucket does not exist</Message></Error>"
    private val github = "<p><strong>There isn't a GitHub Pages site here.</strong></p>"
    private val heroku = """<iframe src="//www.herokucdn.com/error-pages/no-such-app.html"></iframe>"""
    private val fastly = "Fastly error: unknown domain: www.example.com. Please check that this domain has been added to a service."

    @Test
    fun paginaSemDonoDeCadaServico() {
        val expected = listOf(
            Triple("files.s3.amazonaws.com", s3, Severity.Medium),
            Triple("files.s3-website-us-east-1.amazonaws.com", s3, Severity.Medium),
            Triple("empresa.github.io", github, Severity.Medium),
            Triple("quiet-lake-1.herokudns.com", heroku, Severity.Medium),
            // Fastly só aceita um domínio de quem prova ser o dono.
            Triple("dualstack.example.map.fastly.net", fastly, Severity.Info),
        )
        for ((cname, body, severity) in expected) {
            assertTrue(rules.needsPage(live(cname)), cname)
            val finding = assertNotNull(rules.pageFinding(live(cname), body), cname)
            assertEquals(severity, finding.severity, cname)
            assertEquals("takeover", finding.kind)
            assertTrue("CNAME $cname" in finding.evidence, finding.evidence)
        }
    }

    @Test
    fun destinoInexistenteDeServicoReutilizavelEhGrave() {
        val finding = assertNotNull(rules.danglingFinding(gone("empresa.azurewebsites.net")))
        assertEquals(Severity.High, finding.severity)
        assertEquals("Microsoft Azure, CNAME empresa.azurewebsites.net: NXDOMAIN", finding.evidence)
        // Vale o último destino, que é o que sumiu.
        assertEquals(Severity.High, rules.danglingFinding(gone("cdn.example.net", "empresa.trafficmanager.net"))?.severity)
        assertEquals(Severity.High, rules.danglingFinding(gone("empresa.eastus.cloudapp.azure.com"))?.severity)
    }

    @Test
    fun destinoInexistenteDesconhecidoEhSoInformativo() {
        assertEquals(Severity.Info, rules.danglingFinding(gone("old.example.net"))?.severity)
        assertEquals(Severity.Info, rules.danglingFinding(gone("azurewebsites.net.example.org"))?.severity)
        // Um nome com mais níveis pertence a um recurso que ainda pode existir.
        assertEquals(Severity.Info, rules.danglingFinding(gone("a.b.azurewebsites.net"))?.severity)
    }

    @Test
    fun cnameSaudavelNaoGeraAchado() {
        for (cname in listOf("files.s3.amazonaws.com", "empresa.github.io", "x.herokudns.com", "empresa.azurewebsites.net", "a.fastly.net")) {
            assertNull(rules.danglingFinding(live(cname)), cname)
            assertNull(rules.pageFinding(live(cname), "<title>Empresa</title>"), cname)
        }
        assertFalse(rules.needsPage(live("empresa.azurewebsites.net")))
    }

    @Test
    fun mensagemDeUmServicoNaoValeParaOutro() {
        assertNull(rules.pageFinding(live("empresa.github.io"), s3))
        assertNull(rules.pageFinding(live(), github))
        assertFalse(rules.needsPage(live("github.io.example.com")))
    }

    @Test
    fun semCnameOuSemNxdomainNaoHaDestinoPendurado() {
        assertNull(rules.danglingFinding(gone()))
        assertNull(rules.danglingFinding(DnsInfo(false, cname = listOf("empresa.azurewebsites.net"))))
    }

    @Test
    fun recusaRegrasInutilizaveis() {
        fun provider(cname: String = """["\\.x\\.test$"]""", rest: String = """, "signatures": ["not found here"]""") =
            """{"version": "1", "providers": [{"name": "X", "cname": $cname$rest}]}"""
        assertEquals(1, TakeoverRules.parse(provider()).providerCount)
        val invalid = listOf(
            "", "[]", "{}", "não é json",
            """{"version": "1", "providers": []}""",
            """{"version": "", "providers": [{"name": "X", "cname": ["x"], "dangling": true}]}""",
            provider(cname = "[]"),
            provider(cname = """[""]"""),
            provider(cname = """["("]"""),
            provider(rest = ""),
            provider(rest = """, "signatures": ["404"]"""),
            provider(rest = """, "signatures": ["not found here"], "severidade": "high""""),
        )
        for (json in invalid) assertFailsWith<InvalidTakeoverRulesException>(json) { TakeoverRules.parse(json) }
    }
}
