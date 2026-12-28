package io.github.romulofer.inviscan.util

import kotlin.test.Test
import kotlin.test.assertEquals

class CsvTest {
    @Test
    fun leAspasVirgulasEQuebrasDeLinhaDentroDaCelula() {
        assertEquals(
            listOf(listOf("a", "x, \"y\"\nz", ""), listOf("b", "2", "3")),
            parseCsv("a,\"x, \"\"y\"\"\nz\",\r\n\r\nb,2,3"),
        )
        assertEquals(emptyList(), parseCsv(""))
    }

    @Test
    fun celulaNaoViraFormulaNaPlanilha() {
        assertEquals("'=HYPERLINK(1)", csvCell("=HYPERLINK(1)"))
        for (start in listOf("+", "-", "@")) assertEquals("'${start}1", csvCell("${start}1"))
        assertEquals("\"'=A1,\"\"b\"\"\"", csvCell("=A1,\"b\""))
        assertEquals("a=b", csvCell("a=b"))
        assertEquals("", csvCell(""))
    }

    @Test
    fun oQueEEscritoELidoDeVolta() {
        for (cell in listOf("simples", "com, vírgula", "\"aspas\"", "duas\r\nlinhas")) {
            assertEquals(listOf(listOf(cell, "fim")), parseCsv("${csvCell(cell)},fim"))
        }
    }
}
