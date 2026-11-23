package io.github.romulofer.inviscan.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ScopeImportTest {
    @Test
    fun listaSimplesUmaEntradaPorLinha() {
        val r = parseScopeText("example.com\n*.example.com\n10.0.0.0/24\n")
        assertEquals(listOf("example.com", "*.example.com", "10.0.0.0/24"), r.valid)
        assertTrue(r.invalid.isEmpty())
    }

    @Test
    fun ignoraLinhasVaziasEComentarios() {
        assertEquals(listOf("example.com"), parseScopeText("# escopo\n\n  \nexample.com\n# fim").valid)
    }

    @Test
    fun removeRepetidosSemDiferenciarCaixaEPreservaAOrdem() {
        assertEquals(listOf("b.com", "a.com"), parseScopeText("B.com\na.com\nb.COM").valid)
    }

    @Test
    fun separaEntradasInvalidas() {
        val r = parseScopeText("ok.com\n*.com\nexa mple.com\n*")
        assertEquals(listOf("ok.com"), r.valid)
        assertEquals(listOf("*.com", "exa mple.com", "*"), r.invalid)
    }

    @Test
    fun aceitaFimDeLinhaDoWindows() {
        assertEquals(listOf("a.com", "b.com"), parseScopeText("a.com\r\nb.com\r\n").valid)
    }

    @Test
    fun csvComColunaIdentifier() {
        val r = parseScopeText("identifier,asset_type,eligible\n\"a.example.com\",URL,true\n*.example.org,WILDCARD,true")
        assertEquals(listOf("a.example.com", "*.example.org"), r.valid)
    }

    @Test
    fun csvComCabecalhoReconhecidoEmOutraPosicao() {
        val r = parseScopeText("type,asset,notes\nurl,a.example.com,x\nurl,b.example.com,y")
        assertEquals(listOf("a.example.com", "b.example.com"), r.valid)
    }

    @Test
    fun csvSemCabecalhoReconhecidoUsaAPrimeiraColuna() {
        val r = parseScopeText("a.example.com,nota\nb.example.com,outra")
        assertEquals(listOf("a.example.com", "b.example.com"), r.valid)
    }

    @Test
    fun celulaEntreAspasComVirgulaNaoQuebraAColuna() {
        assertEquals(listOf("a.example.com"), parseScopeText("identifier,notes\na.example.com,\"x, y\"").valid)
    }

    @Test
    fun textoVazioDevolveListasVazias() {
        val r = parseScopeText("")
        assertTrue(r.valid.isEmpty())
        assertTrue(r.invalid.isEmpty())
    }
}
