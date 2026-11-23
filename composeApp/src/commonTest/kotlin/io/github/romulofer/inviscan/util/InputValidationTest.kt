package io.github.romulofer.inviscan.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class InputValidationTest {
    @Test
    fun removeEsquemaCaminhoQueryFragmentoEPorta() {
        assertEquals("example.com", validateAndNormalizeDomain("https://example.com/path?q=1#frag"))
        assertEquals("sub.example.com", validateAndNormalizeDomain("http://sub.example.com:8080"))
    }

    @Test
    fun conterteParaMinusculasEAparaEspacos() {
        assertEquals("example.com", validateAndNormalizeDomain("  EXAMPLE.COM  "))
    }

    @Test
    fun aceitaDominiosValidosComMultiplosRotulos() {
        assertEquals("a.b.example.co.uk", validateAndNormalizeDomain("a.b.example.co.uk"))
    }

    @Test
    fun rejeitaEntradaVazia() {
        assertFailsWith<IllegalArgumentException> { validateAndNormalizeDomain("   ") }
    }

    @Test
    fun rejeitaPayloadsDeInjecaoDeArgumento() {
        // Vetor real: interpolado no comando do ffuf e tokenizado por espaço.
        assertFailsWith<IllegalArgumentException> { validateAndNormalizeDomain("evil.com -X POST") }
        assertFailsWith<IllegalArgumentException> { validateAndNormalizeDomain("evil.com;rm -rf") }
        assertFailsWith<IllegalArgumentException> { validateAndNormalizeDomain("evil.com\"foo") }
    }

    @Test
    fun rejeitaHostnamesSemTld() {
        assertFailsWith<IllegalArgumentException> { validateAndNormalizeDomain("localhost") }
    }

    @Test
    fun rejeitaDominiosLongosDemais() {
        assertFailsWith<IllegalArgumentException> { validateAndNormalizeDomain("${"a".repeat(250)}.com") }
    }
}
