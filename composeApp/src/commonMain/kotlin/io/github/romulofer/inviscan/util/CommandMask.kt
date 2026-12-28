package io.github.romulofer.inviscan.util

private val HeaderOptions = setOf("-H", "--header", "-header", "--headers", "--chrome-header")
private val CookieOptions = setOf("-b", "--cookie", "-cookie")
private val UrlCredentials = Regex("(://)[^/@\\s]+@")
private val SecretParam = Regex("([?&][^=&\\s]*(?:key|token|secret|pass|auth)[^=&\\s]*=)[^&\\s]+", RegexOption.IGNORE_CASE)

/**
 * Comando seguro para gravar. Além de [secrets], esconde o que o usuário pode ter
 * escrito no próprio comando: valores de cabeçalho (o nome fica), cookies,
 * credenciais em URLs e parâmetros com nome de segredo.
 */
fun maskCommand(command: List<String>, secrets: Iterable<String>): List<String> {
    var option = ""
    return command.map { raw ->
        val previous = option
        option = raw
        val masked = when {
            previous in HeaderOptions -> maskHeader(raw)
            previous in CookieOptions -> MASK
            raw.substringBefore('=') in HeaderOptions && '=' in raw -> "${raw.substringBefore('=')}=${maskHeader(raw.substringAfter('='))}"
            raw.substringBefore('=') in CookieOptions && '=' in raw -> "${raw.substringBefore('=')}=$MASK"
            else -> raw.replace(UrlCredentials, "$1$MASK@").replace(SecretParam, "$1$MASK")
        }
        redactSecrets(masked, secrets)
    }
}

private fun maskHeader(line: String): String = if (':' in line) "${line.substringBefore(':')}: $MASK" else MASK
