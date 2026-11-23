package io.github.romulofer.inviscan.util

import io.github.romulofer.inviscan.model.HttpHeader

/** Motivos pelos quais um cabeçalho é rejeitado. */
enum class HeaderError { EmptyName, InvalidName, ForbiddenName, InvalidValue, ValueTooLong, Duplicate }

/** Máximo de cabeçalhos por perfil. */
const val MAX_HEADERS = 10

/** Tamanho máximo do valor de um cabeçalho. */
const val MAX_HEADER_VALUE_LENGTH = 1024

/** Cabeçalhos que controlam o protocolo e não podem ser definidos pelo usuário. */
val forbiddenHeaderNames = setOf("host", "content-length", "transfer-encoding", "connection", "upgrade")

// Token RFC 7230.
private val tokenRegex = Regex("""^[!#$%&'*+.^_`|~0-9A-Za-z-]+$""")

/** Valida nome e valor de um cabeçalho. Devolve `null` se válido. */
fun validateHeader(name: String, value: String): HeaderError? {
    val n = name.trim()
    if (n.isEmpty()) return HeaderError.EmptyName
    if (!tokenRegex.matches(n)) return HeaderError.InvalidName
    if (n.lowercase() in forbiddenHeaderNames) return HeaderError.ForbiddenName
    // CR, LF e NUL permitiriam injetar outros cabeçalhos ou requisições.
    if ('\r' in value || '\n' in value || '\u0000' in value) return HeaderError.InvalidValue
    if (value.trim().length > MAX_HEADER_VALUE_LENGTH) return HeaderError.ValueTooLong
    return null
}

/**
 * Valida a lista inteira e devolve o erro por índice. Detecta duplicados sem
 * diferenciar maiúsculas de minúsculas.
 */
fun validateHeaders(headers: List<HttpHeader>): Map<Int, HeaderError> {
    val errors = mutableMapOf<Int, HeaderError>()
    val seen = mutableSetOf<String>()
    headers.forEachIndexed { i, h ->
        val e = validateHeader(h.name, h.value)
        if (e != null) {
            errors[i] = e
        } else if (!seen.add(h.name.trim().lowercase())) {
            errors[i] = HeaderError.Duplicate
        }
    }
    return errors
}

/** `true` se a lista excede o limite de cabeçalhos. */
fun exceedsHeaderLimit(headers: List<HttpHeader>): Boolean = headers.size > MAX_HEADERS

/** Heurística para nomes de cabeçalho cujo valor é sigiloso. */
fun isSensitiveHeaderName(name: String): Boolean {
    val n = name.trim().lowercase()
    if (n in setOf("authorization", "proxy-authorization", "cookie", "set-cookie", "x-api-key")) return true
    return listOf("token", "secret", "password", "api-key", "apikey").any { it in n }
}
