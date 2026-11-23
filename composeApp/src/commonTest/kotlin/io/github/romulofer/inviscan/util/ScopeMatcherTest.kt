package io.github.romulofer.inviscan.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScopeMatcherTest {
    @Test
    fun aceitaHostCuringaIpv4ECidr() {
        for (p in listOf(
            "example.com", "app.example.com", "*.example.com", "10.0.0.1", "10.0.0.0/24",
            "EXAMPLE.com", "https://example.com/path", "example.com:8443",
        )) assertNotNull(parseScopePattern(p), p)
    }

    @Test
    fun rejeitaPadroesInvalidos() {
        for (p in listOf(
            "", "   ", "*", "*.com", "a.*.example.com", "*.*.example.com", "exa mple.com",
            "example..com", "-example.com", "10.0.0.0/33", "999.1.1.1/8", "exa;mple.com",
        )) assertNull(parseScopePattern(p), p)
    }

    @Test
    fun hostExatoCasaSoEleMesmo() {
        val m = ScopeMatcher(include = listOf("app.example.com"))
        assertTrue(m.isInScope("app.example.com"))
        assertTrue(m.isInScope("APP.example.com"))
        assertFalse(m.isInScope("example.com"))
        assertFalse(m.isInScope("x.app.example.com"))
    }

    @Test
    fun curingaCasaSubdominiosMasNaoARaiz() {
        val m = ScopeMatcher(include = listOf("*.example.com"))
        assertTrue(m.isInScope("a.example.com"))
        assertTrue(m.isInScope("a.b.example.com"))
        assertFalse(m.isInScope("example.com"))
    }

    @Test
    fun curingaNaoCasaDominioQueApenasTerminaIgual() {
        val m = ScopeMatcher(include = listOf("*.example.com"))
        assertFalse(m.isInScope("evilexample.com"))
        assertFalse(m.isInScope("a.notexample.com"))
    }

    @Test
    fun foraDeEscopoVenceDentroDeEscopo() {
        val m = ScopeMatcher(
            include = listOf("*.example.com"),
            exclude = listOf("admin.example.com", "*.internal.example.com"),
        )
        assertTrue(m.isInScope("www.example.com"))
        assertFalse(m.isInScope("admin.example.com"))
        assertFalse(m.isInScope("db.internal.example.com"))
    }

    @Test
    fun ipECidr() {
        val m = ScopeMatcher(include = listOf("10.0.0.5", "192.168.1.0/24"))
        assertTrue(m.isInScope("10.0.0.5"))
        assertFalse(m.isInScope("10.0.0.6"))
        assertTrue(m.isInScope("192.168.1.200"))
        assertFalse(m.isInScope("192.168.2.1"))
        assertFalse(m.isInScope("example.com"))
    }

    @Test
    fun cidrZeroCasaQualquerIpv4EBarra32SoOProprio() {
        assertTrue(ScopeMatcher(include = listOf("0.0.0.0/0")).isInScope("8.8.8.8"))
        val m = ScopeMatcher(include = listOf("8.8.8.8/32"))
        assertTrue(m.isInScope("8.8.8.8"))
        assertFalse(m.isInScope("8.8.8.9"))
    }

    @Test
    fun semRegrasDeInclusaoNadaEBloqueado() {
        val m = ScopeMatcher()
        assertTrue(m.isInScope("qualquer.coisa.com"))
        assertTrue(m.isEmpty)
        assertFalse(m.hasIncludeRules)
    }

    @Test
    fun soExclusaoBloqueiaOExcluidoELiberaOResto() {
        val m = ScopeMatcher(exclude = listOf("admin.example.com"))
        assertFalse(m.isInScope("admin.example.com"))
        assertTrue(m.isInScope("www.example.com"))
    }

    @Test
    fun aceitaUrlEHostPortaComoEntrada() {
        val m = ScopeMatcher(include = listOf("*.example.com"))
        assertTrue(m.isInScope("https://a.example.com/login"))
        assertTrue(m.isInScope("a.example.com:8443"))
        assertFalse(m.isInScope("https://outro.com/a.example.com"))
    }

    @Test
    fun padroesInvalidosSaoIgnoradosNaoViramTudo() {
        val m = ScopeMatcher(include = listOf("*", "a.example.com"))
        assertTrue(m.isInScope("a.example.com"))
        assertFalse(m.isInScope("b.example.com"))
    }

    @Test
    fun filterInScopePreservaAOrdem() {
        val m = ScopeMatcher(include = listOf("*.example.com"))
        assertEquals(listOf("b.example.com", "a.example.com"), m.filterInScope(listOf("b.example.com", "x.com", "a.example.com")))
    }

    @Test
    fun allowsScanOf() {
        assertTrue(ScopeMatcher().allowsScanOf("example.com"))
        assertTrue(ScopeMatcher(include = listOf("*.example.com")).allowsScanOf("example.com"))
        assertTrue(ScopeMatcher(include = listOf("example.com")).allowsScanOf("example.com"))
        assertTrue(ScopeMatcher(include = listOf("app.example.com")).allowsScanOf("example.com"))
        assertTrue(ScopeMatcher(include = listOf("*.example.com")).allowsScanOf("api.example.com"))
        val m = ScopeMatcher(include = listOf("*.example.com"))
        assertFalse(m.allowsScanOf("outro.com"))
        assertFalse(m.allowsScanOf("notexample.com"))
        assertFalse(ScopeMatcher(include = listOf("*.example.com"), exclude = listOf("example.com")).allowsScanOf("example.com"))
        assertTrue(ScopeMatcher(include = listOf("*.example.com"), exclude = listOf("admin.example.com")).allowsScanOf("example.com"))
        assertTrue(ScopeMatcher(include = listOf("*.example.com")).allowsScanOf("https://example.com/"))
    }

    @Test
    fun coversAllSubdomainsOf() {
        assertTrue(ScopeMatcher().coversAllSubdomainsOf("example.com"))
        assertTrue(ScopeMatcher(include = listOf("*.example.com")).coversAllSubdomainsOf("example.com"))
        assertTrue(ScopeMatcher(include = listOf("*.example.com")).coversAllSubdomainsOf("api.example.com"))
        assertFalse(ScopeMatcher(include = listOf("a.example.com", "b.example.com")).coversAllSubdomainsOf("example.com"))
        assertFalse(
            ScopeMatcher(include = listOf("*.example.com"), exclude = listOf("admin.example.com")).coversAllSubdomainsOf("example.com"),
        )
        assertFalse(ScopeMatcher(exclude = listOf("*.internal.example.com")).coversAllSubdomainsOf("example.com"))
        assertTrue(
            ScopeMatcher(include = listOf("*.example.com"), exclude = listOf("x.outro.com")).coversAllSubdomainsOf("example.com"),
        )
        assertFalse(ScopeMatcher(include = listOf("10.0.0.0/8")).coversAllSubdomainsOf("example.com"))
    }
}
