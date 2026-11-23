package io.github.romulofer.inviscan.util

/**
 * Regex que aceita apenas domínios válidos (RFC 1123 + IDN básico).
 * Rejeita IPs, wildcards, e qualquer caractere que possa ser usado
 * para injeção de argumento (espaços, aspas, ponto-e-vírgula, etc.).
 */
private val domainRegex = Regex("""^(?:[a-zA-Z0-9](?:[a-zA-Z0-9\-]{0,61}[a-zA-Z0-9])?\.)+[a-zA-Z]{2,}$""")

private val schemeRegex = Regex("^https?://", RegexOption.IGNORE_CASE)

/**
 * Valida e normaliza um domínio digitado pelo usuário.
 * Remove esquema (http/https) e caminho, depois valida o formato.
 * Lança [IllegalArgumentException] se o domínio for inválido.
 */
fun validateAndNormalizeDomain(input: String): String {
    var d = input.trim()
    d = d.replace(schemeRegex, "")
    d = d.substringBefore('/').substringBefore('?').substringBefore('#')

    val portIndex = d.lastIndexOf(':')
    if (portIndex != -1) d = d.substring(0, portIndex)

    d = d.lowercase().trim()

    require(d.isNotEmpty()) { "Domínio não pode ser vazio." }
    require(d.length <= 253) { "Domínio muito longo (máx. 253 caracteres)." }
    require(domainRegex.matches(d)) { "Domínio inválido: \"$d\". Use apenas letras, números e hífens." }
    return d
}
