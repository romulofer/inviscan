package io.github.romulofer.inviscan.util

/** Resultado da leitura de uma lista de escopo. */
data class ScopeImportResult(
    /** Entradas válidas, sem repetição, na ordem em que apareceram. */
    val valid: List<String>,
    /** Entradas ignoradas por não serem padrões de escopo válidos. */
    val invalid: List<String>,
)

private val csvColumnNames = setOf("identifier", "asset", "target", "scope", "domain")
private val lineBreak = Regex("\r\n|\r|\n")

/**
 * Lê uma lista de escopo colada ou vinda de arquivo (`.txt` ou `.csv`).
 *
 * Uma entrada por linha. Em CSV usa a coluna `identifier`, `asset`, `target`,
 * `scope` ou `domain` (a primeira que existir); sem cabeçalho reconhecido usa
 * a primeira coluna. Ignora linhas vazias e as iniciadas por `#`.
 */
fun parseScopeText(text: String): ScopeImportResult {
    val lines = text.split(lineBreak).map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }

    var column = 0
    var skipFirst = false
    if (lines.isNotEmpty() && ',' in lines.first()) {
        val header = splitCsv(lines.first()).map { it.lowercase() }
        val idx = header.indexOfFirst { it in csvColumnNames }
        if (idx >= 0) {
            column = idx
            skipFirst = true
        }
    }

    val valid = mutableListOf<String>()
    val invalid = mutableListOf<String>()
    val seen = mutableSetOf<String>()
    for (line in lines.drop(if (skipFirst) 1 else 0)) {
        val cell = if (',' in line) splitCsv(line).getOrElse(column) { "" } else line
        val entry = cell.trim()
        if (entry.isEmpty()) continue
        if (!isValidScopePattern(entry)) {
            invalid += entry
            continue
        }
        val normalized = entry.lowercase()
        if (seen.add(normalized)) valid += normalized
    }
    return ScopeImportResult(valid, invalid)
}

/** Separa uma linha CSV respeitando aspas duplas. */
private fun splitCsv(line: String): List<String> {
    val out = mutableListOf<String>()
    val cur = StringBuilder()
    var inQuotes = false
    var i = 0
    while (i < line.length) {
        val ch = line[i]
        when {
            ch == '"' -> {
                if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                    cur.append('"')
                    i++
                } else {
                    inQuotes = !inQuotes
                }
            }
            ch == ',' && !inQuotes -> {
                out += cur.toString()
                cur.clear()
            }
            else -> cur.append(ch)
        }
        i++
    }
    out += cur.toString()
    return out
}
