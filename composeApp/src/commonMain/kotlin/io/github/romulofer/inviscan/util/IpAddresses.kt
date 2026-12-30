package io.github.romulofer.inviscan.util

/** Faixas IPv4 que não são da internet pública: rede local, loopback, CGNAT, multicast e reservadas. */
private val nonPublicIpv4 = listOf(
    "0.0.0.0/8", "10.0.0.0/8", "100.64.0.0/10", "127.0.0.0/8", "169.254.0.0/16", "172.16.0.0/12", "192.168.0.0/16", "198.18.0.0/15", "224.0.0.0/3",
).map { checkNotNull(parseScopePattern(it)) }

/** `false` também para o que não for um endereço IP. */
fun isPublicAddress(ip: String): Boolean {
    if (':' !in ip) return ipv4ToLong(ip) != null && nonPublicIpv4.none { it.matches(ip) }
    // Só 2000::/3 é distribuído na internet; o resto é local, multicast ou IPv4 disfarçado.
    val first = ip.substringBefore(':').toIntOrNull(16) ?: return false
    return first in 0x2000..0x3fff
}
