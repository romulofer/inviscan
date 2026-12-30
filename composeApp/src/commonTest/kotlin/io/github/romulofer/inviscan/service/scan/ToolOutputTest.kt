package io.github.romulofer.inviscan.service.scan

import io.github.romulofer.inviscan.model.Finding
import io.github.romulofer.inviscan.model.Severity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Saídas reais do naabu 2.8.0, httpx 1.13.1 e nuclei 3.11.1 contra um servidor local. */
class ToolOutputTest {
    private fun recorded(tool: String) = javaClass.getResource("/tools/$tool.jsonl")!!.readText().lines()

    @Test
    fun portasDoNaabu() {
        val output = parseNaabu(recorded("naabu") + "[INF] aviso" + "")
        assertEquals(listOf(80, 8443, 8081).map { OpenPort("192.0.2.1", it) }, output.items)
        assertEquals(3, output.raw.lines().count { it.isNotEmpty() })
    }

    @Test
    fun urlsETecnologiasDoHttpx() {
        val output = parseHttpx(recorded("httpx"))
        assertEquals(listOf("http://192.0.2.1:8082", "http://a.example.com:8081", "https://a.example.com:8443"), output.items.map { it.url })
        val site = output.items.last()
        assertEquals("a.example.com", site.host)
        assertEquals(200, site.statusCode)
        assertEquals("Painel de teste", site.title)
        assertEquals("nginx/1.25.3", site.server)
        assertEquals("text/html", site.contentType)
        assertEquals(listOf("MySQL", "Nginx/1.25.3", "PHP/8.2.1", "WordPress/6.4.2", "jQuery"), site.tech)
    }

    @Test
    fun httpxNaoGuardaParametrosDoRedirecionamento() {
        val raw = parseHttpx(recorded("httpx")).raw
        assertTrue("\"location\":\"http://192.0.2.1:8083/landed\"" in raw, raw)
        assertFalse("token=abc" in raw)
    }

    @Test
    fun achadosETecnologiasDoNuclei() {
        val items = parseNuclei(recorded("nuclei")).items
        assertEquals(listOf("Nginx", "Metatag CMS"), items.flatMap { it.tech })
        assertEquals(
            listOf(
                Finding("nuclei", Severity.High, "OVHcloud Backup Configuration - Exposure [ovhcloud-backup-config] http://a.example.com:8081/ovh-backups.json", "nuclei"),
                Finding("nuclei", Severity.Info, "HTTP Missing Security Headers [http-missing-security-headers] http://a.example.com:8081 (x-content-type-options, x-frame-options)", "nuclei"),
                Finding("nuclei", Severity.Medium, "Git Configuration - Detect [git-config] http://a.example.com:8081/.git/config", "nuclei"),
                Finding("nuclei", Severity.Medium, "Git Configuration - Detect [git-config] http://b.example.com:8082/.git/config", "nuclei"),
            ),
            items.mapNotNull { it.finding }.filter { "eol" !in it.evidence },
        )
        assertEquals(setOf("a.example.com", "b.example.com"), items.map { it.host }.toSet())
        assertEquals(2, items.count { "eol" in it.finding?.evidence.orEmpty() })
    }

    @Test
    fun saidaGuardadaDoNucleiNaoTemSegredos() {
        val lines = recorded("nuclei")
        // O comando curl gravado leva o cabeçalho do perfil, e os valores extraídos, as credenciais do alvo.
        for (secret in listOf("segredo1", "/home/user", "u:p", "def456")) {
            assertTrue(lines.any { secret in it }, secret)
            assertFalse(secret in parseNuclei(lines).raw, secret)
        }
        assertTrue("nginx/1.25.3" in parseNuclei(lines).raw)
    }

    @Test
    fun mascaraSegredosMesmoComCaracteresEscapados() {
        val secret = "a\"b\\c"
        val line = """{"template-id":"x","info":{"name":"X","severity":"low","tags":["exposure"]},"matched-at":"http://a.test/?t=a\"b\\c"}"""
        val output = parseNuclei(listOf(line), listOf(secret))
        assertEquals("X [x] http://a.test/?t=****", output.items.single().finding?.evidence)
        assertTrue("http://a.test/?t=****" in output.raw)
    }

    @Test
    fun ignoraItensIncompletos() {
        assertTrue(parseNaabu(listOf("{}", "[]", "{\"ip\":\"192.0.2.1\"}")).items.isEmpty())
        assertTrue(parseHttpx(listOf("{\"url\":\"http://a.test\"}")).items.isEmpty())
        assertTrue(parseNuclei(listOf("{\"template-id\":\"x\"}")).items.isEmpty())
        assertEquals(Severity.Info, parseNuclei(listOf("{\"template-id\":\"x\",\"matched-at\":\"http://a.test\"}")).items.single().finding?.severity)
    }
}
