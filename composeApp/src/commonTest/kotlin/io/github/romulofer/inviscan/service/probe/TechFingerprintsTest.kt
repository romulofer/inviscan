package io.github.romulofer.inviscan.service.probe

import io.github.romulofer.inviscan.model.HostRecord
import io.github.romulofer.inviscan.platform.bundledText
import io.github.romulofer.inviscan.util.tech
import io.github.romulofer.inviscan.util.techNames
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

class TechFingerprintsTest {
    private val bundled = TechFingerprints.bundled

    private fun header(name: String, value: String) = bundled.detect(mapOf(name to listOf(value)))
    private fun html(text: String) = bundled.detect(emptyMap(), html = text)

    @Test
    fun reconhecePorCabecalho() {
        val cases = mapOf(
            ("server" to "nginx/1.25.3") to listOf("nginx/1.25.3"),
            ("server" to "nginx") to listOf("nginx"),
            ("server" to "Apache/2.4.41 (Ubuntu) OpenSSL/1.1.1f PHP/7.4.3") to listOf("Apache/2.4.41", "PHP/7.4.3"),
            ("server" to "Apache-Coyote/1.1") to listOf("Tomcat"),
            ("server" to "Apache") to listOf("Apache"),
            ("server" to "Microsoft-IIS/10.0") to listOf("Microsoft-IIS/10.0"),
            ("server" to "Jetty(9.4.51.v20230217)") to listOf("Jetty/9.4.51"),
            ("server" to "cloudflare") to listOf("Cloudflare"),
            ("cf-ray" to "8a1b") to listOf("Cloudflare"),
            ("x-powered-by" to "PHP/8.1.2") to listOf("PHP/8.1.2"),
            ("x-powered-by" to "Express") to listOf("Express"),
            ("x-jenkins" to "2.426.1") to listOf("Jenkins/2.426.1"),
            ("x-generator" to "Drupal 10 (https://www.drupal.org)") to listOf("Drupal/10"),
            ("server" to "servidor-proprio") to emptyList(),
        )
        for ((case, expected) in cases) assertEquals(expected, header(case.first, case.second), "$case")
    }

    @Test
    fun reconhecePorCookieEPagina() {
        assertEquals(listOf("Laravel"), bundled.detect(emptyMap(), listOf("laravel_session", "XSRF-TOKEN")))
        assertEquals(listOf("F5 BIG-IP"), bundled.detect(emptyMap(), listOf("BIGipServerpool_web")))
        val cases = mapOf(
            "<META content='WordPress 6.4.2' name=generator>" to listOf("WordPress/6.4.2"),
            "<meta name=\"generator\" content=\"Joomla! - Open Source Content Management\">" to listOf("Joomla"),
            "<link href=\"https://a/wp-content/themes/x.css\">" to listOf("WordPress"),
            "<script src=\"/js/jquery-3.7.1.min.js\"></script>" to listOf("jQuery/3.7.1"),
            "<script src=\"/js/jquery.min.js?ver=3.6.0\"></script>" to listOf("jQuery/3.6.0"),
            "<app-root ng-version=\"17.0.4\">" to listOf("Angular/17.0.4"),
            "<link href=\"https://cdn.jsdelivr.net/npm/bootstrap@5.3.2/dist/css/bootstrap.min.css\">" to listOf("Bootstrap/5.3.2"),
            // Falar de uma ferramenta não é usá-la.
            "<p>Migramos de WordPress 5 e Jenkins para nginx</p><meta name=\"description\" content=\"WordPress 6\">" to emptyList(),
        )
        for ((page, expected) in cases) assertEquals(expected, html(page), page)
    }

    @Test
    fun regrasDoAppSaoValidasESemNomesRepetidos() {
        val rules = TechFingerprints.parse(bundledText("fingerprints/tech.json"))
        assertTrue(rules.size > 70)
        assertEquals(rules.size, rules.distinctBy { it.name.lowercase() }.size)
        for (rule in rules) {
            // `/` separa a versão do nome.
            assertTrue('/' !in rule.name && rule.headers.keys.all { it == it.lowercase() }, rule.name)
            assertTrue(rule.headers.isNotEmpty() || rule.cookies.isNotEmpty() || rule.generator != null || rule.body.isNotEmpty(), rule.name)
            // Repetição sem limite no corpo deixaria uma página maliciosa travar o scan.
            assertTrue(rule.body.none { Regex("""(?<!\\)[*+]|\{\d+,}""").containsMatchIn(it.replace(Regex("""\(\[\\d\.\]\+\)?"""), "")) }, rule.name)
        }
    }

    @Test
    fun paginasMaliciosasNaoTravam() {
        val pages = listOf(
            "<meta ", "<meta name=generator content=\"", "<meta name=\"generator\" content=\"WordPress 1.1.1", "jquery-1", "jquery.", "bootstrap@1.", "bootstrap/1",
            "ng-version=\"1.", "<title>Apache Tomcat/1", "a",
        ).map { it.repeat(64 * 1024 / it.length) }
        val time = measureTime { pages.forEach(::html) }
        println("fingerprints: ${time / pages.size} por página de 64 KB")
        assertTrue(time < 3.seconds, "$time")
    }

    @Test
    fun hostJuntaRegrasECabecalhosSemRepetir() {
        fun probe(tech: List<String>, server: String? = null, poweredBy: String? = null) =
            ProbeResult("a", "https://a", 200, "https://a/", server = server, poweredBy = poweredBy, tech = tech)
        val host = HostRecord(
            "a",
            probes = listOf(probe(listOf("nginx", "WordPress/6.4"), "nginx", "MeuFramework/2"), probe(listOf("nginx/1.25", "WordPress/6.4"), "nginx/1.25")),
        )
        assertEquals(listOf("WordPress/6.4", "nginx/1.25", "MeuFramework/2"), host.tech)
        assertEquals(setOf("wordpress", "nginx", "meuframework"), host.techNames)
        // Scan antigo: só os cabeçalhos.
        assertEquals(listOf("nginx/1.18"), HostRecord("a", probes = listOf(probe(emptyList(), "nginx/1.18"))).tech)
    }
}
