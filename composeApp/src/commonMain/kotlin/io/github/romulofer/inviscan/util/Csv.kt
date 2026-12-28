package io.github.romulofer.inviscan.util

/** Lê um CSV (RFC 4180): aspas duplas protegem vírgulas e quebras de linha. Ignora linhas vazias. */
fun parseCsv(text: String): List<List<String>> {
    val rows = mutableListOf<List<String>>()
    var row = mutableListOf<String>()
    val cell = StringBuilder()
    var inQuotes = false

    fun endRow() {
        row += cell.toString()
        cell.clear()
        if (row.size > 1 || row[0].isNotBlank()) rows += row
        row = mutableListOf()
    }

    var i = 0
    while (i < text.length) {
        val ch = text[i]
        when {
            ch == '"' && inQuotes && text.getOrNull(i + 1) == '"' -> {
                cell.append('"')
                i++
            }
            ch == '"' -> inQuotes = !inQuotes
            inQuotes -> cell.append(ch)
            ch == ',' -> {
                row += cell.toString()
                cell.clear()
            }
            ch == '\n' || ch == '\r' -> endRow()
            else -> cell.append(ch)
        }
        i++
    }
    endRow()
    return rows
}

private const val FORMULA_START = "=+-@\t\r"

/**
 * Célula para um CSV que será aberto em planilha. Títulos e cabeçalhos vêm do
 * alvo: o apóstrofo impede que a planilha execute um texto como fórmula.
 */
fun csvCell(value: String): String {
    val safe = if (value.isNotEmpty() && value[0] in FORMULA_START) "'$value" else value
    return if (safe.any { it in "\",\r\n" }) "\"${safe.replace("\"", "\"\"")}\"" else safe
}
