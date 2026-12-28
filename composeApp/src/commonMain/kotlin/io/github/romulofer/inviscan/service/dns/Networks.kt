package io.github.romulofer.inviscan.service.dns

import io.github.romulofer.inviscan.model.NetworkInfo
import io.github.romulofer.inviscan.platform.DnsResolver

/**
 * Redes (ASN) que anunciam cada um de [ips], pelo serviço DNS público da Team
 * Cymru. IPs sem resposta ficam fora do mapa.
 *
 * Uma consulta por bloco /24 (ou /48 em IPv6): a internet não roteia blocos menores
 * que esses, então todos os IPs de um bloco estão na mesma rede.
 */
suspend fun DnsResolver.findNetworks(ips: Collection<String>): Map<String, List<NetworkInfo>> {
    val blocks = ips.distinct().mapNotNull { ip -> reversedAddress(ip)?.let { ip to it } }.groupBy { (_, address) -> address.block }
    val queries = blocks.mapValues { (_, members) -> members.first().second.originName }
    val origins = txtAll(queries.values).mapValues { (_, texts) -> originAsns(texts) }
    val names = txtAll(origins.values.flatten().distinct().map(::asnName))

    return buildMap {
        for ((block, members) in blocks) {
            val networks = origins[queries.getValue(block)].orEmpty()
                .map { asn -> NetworkInfo(asn, names[asnName(asn)]?.firstNotNullOfOrNull(::organization)) }
            if (networks.isNotEmpty()) for ((ip) in members) put(ip, networks)
        }
    }
}

private fun asnName(asn: Long) = "AS$asn.asn.cymru.com"

/**
 * ASNs do bloco mais específico em [texts], no formato `23028 | 216.90.108.0/24 | US | arin | 1998-09-25`.
 * O primeiro campo pode ter vários números.
 */
private fun originAsns(texts: List<String>): List<Long> {
    val origins = texts.mapNotNull { text ->
        val fields = text.split('|').map { it.trim() }
        val length = fields.getOrNull(1)?.substringAfter('/', "")?.toIntOrNull() ?: return@mapNotNull null
        length to fields[0].split(' ').mapNotNull(String::toLongOrNull)
    }
    val longest = origins.maxOfOrNull { it.first }
    return origins.filter { it.first == longest }.flatMap { it.second }.distinct()
}

/** Último campo de `23028 | US | arin | 2002-01-04 | TEAM-CYMRU - Team Cymru Inc., US`. */
private fun organization(text: String): String? = text.split('|', limit = 5).getOrNull(4)?.trim()?.ifEmpty { null }

private class ReversedAddress(val block: String, val originName: String)

private fun reversedAddress(ip: String): ReversedAddress? {
    if (':' !in ip) {
        val octets = ip.split('.').takeIf { it.size == 4 } ?: return null
        return ReversedAddress(octets.take(3).joinToString("."), octets.reversed().joinToString(".") + ".origin.asn.cymru.com")
    }
    val (head, tail) = (ip.split("::", limit = 2) + "").map { part -> part.split(':').filter { it.isNotEmpty() } }
    if (head.size + tail.size > 8) return null
    val groups = (head + List(8 - head.size - tail.size) { "0" } + tail).map { it.padStart(4, '0') }
    return ReversedAddress(groups.take(3).joinToString(":"), groups.joinToString("").reversed().toList().joinToString(".") + ".origin6.asn.cymru.com")
}
