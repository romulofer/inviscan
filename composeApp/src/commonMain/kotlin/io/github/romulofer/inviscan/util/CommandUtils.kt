package io.github.romulofer.inviscan.util

/**
 * Quebra uma linha de comando em tokens, respeitando aspas simples e duplas.
 *
 * Não interpreta shell (sem globs, variáveis ou `\` de escape): apenas separa
 * por espaços fora de aspas. A lista resultante é passada ao processo sem shell.
 */
fun tokenizeCommand(cmd: String): List<String> {
    val out = mutableListOf<String>()
    val current = StringBuilder()
    var inSingle = false
    var inDouble = false

    for (ch in cmd) {
        when {
            ch == '\'' && !inDouble -> inSingle = !inSingle
            ch == '"' && !inSingle -> inDouble = !inDouble
            ch == ' ' && !inSingle && !inDouble -> {
                if (current.isNotEmpty()) {
                    out += current.toString()
                    current.clear()
                }
            }
            else -> current.append(ch)
        }
    }
    if (current.isNotEmpty()) out += current.toString()
    return out
}
