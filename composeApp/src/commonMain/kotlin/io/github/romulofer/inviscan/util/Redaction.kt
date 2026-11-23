package io.github.romulofer.inviscan.util

import io.github.romulofer.inviscan.model.HttpHeader

const val MASK = "****"

/** Texto do cabeçalho seguro para exibir ou registrar. */
fun maskedHeaderLine(h: HttpHeader): String = "${h.name}: ${if (h.sensitive) MASK else h.value}"

/** Troca cada segredo presente em [text] por [MASK]. */
fun redactSecrets(text: String, secrets: Iterable<String>): String {
    var out = text
    // Mais longos primeiro: evita deixar resto de um segredo que contém outro.
    for (s in secrets.filter { it.isNotEmpty() }.sortedByDescending { it.length }) {
        out = out.replace(s, MASK)
    }
    return out
}

/** Valores sigilosos de uma lista de cabeçalhos. */
fun secretValues(headers: Iterable<HttpHeader>): List<String> =
    headers.filter { it.sensitive && it.value.isNotEmpty() }.map { it.value }
