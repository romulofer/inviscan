package io.github.romulofer.inviscan.util

/** Teto do que o app aceita varrer: a etapa é uma lista curta, não uma varredura completa. */
const val MAX_SCAN_PORTS = 1000

/** Serviços comuns e portas alternativas de sites. */
const val DEFAULT_NAABU_PORTS =
    "21,22,25,80,81,110,143,443,445,1433,2375,3000,3306,3389,4443,5000,5432,5601,5900,6379," +
        "7001,8000,8008,8080,8081,8088,8443,8888,9000,9090,9200,9443,10000,11211,27017"

/** Portas em que não adianta procurar um site. */
val NonHttpPorts = setOf(21, 22, 25, 110, 143, 445, 1433, 3306, 3389, 5432, 5900, 6379, 11211, 27017)

/**
 * Lista de portas e faixas (`80,8000-8010`) sem espaços, ou `null` se for inválida, vazia ou passar
 * de [MAX_SCAN_PORTS].
 */
fun normalizePorts(text: String): String? {
    val parts = text.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    var total = 0
    for (part in parts) {
        val ends = part.split('-').map { end -> end.toIntOrNull()?.takeIf { it in 1..65535 && end.all(Char::isDigit) } ?: return null }
        if (ends.size > 2 || ends.last() < ends.first()) return null
        total += ends.last() - ends.first() + 1
    }
    return parts.joinToString(",").takeIf { total in 1..MAX_SCAN_PORTS }
}
