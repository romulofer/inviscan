package io.github.romulofer.inviscan.util

/** Um rótulo que começa com `_` é registro de serviço no DNS (`_dmarc`), não um host. */
private val foundHost = Regex("""[a-z0-9-][a-z0-9_-]{0,62}(\.[a-z0-9-][a-z0-9_-]{0,62})*""")

/**
 * Host de [domain] a partir de um nome achado numa fonte: em minúsculas, sem `*.` e sem o
 * ponto final. Nulo se não for [domain] nem um subdomínio dele.
 */
fun normalizeFoundHost(name: String, domain: String): String? =
    name.trim().lowercase().removePrefix("*.").removeSuffix(".")
        .takeIf { (it == domain || it.endsWith(".$domain")) && it.length <= 253 && foundHost.matches(it) }
