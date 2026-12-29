package io.github.romulofer.inviscan.service.dns

import io.github.romulofer.inviscan.model.DnsInfo
import io.github.romulofer.inviscan.platform.DnsResolver
import kotlinx.serialization.Serializable

/** Respostas que qualquer nome inexistente abaixo de [zone] recebe. */
@Serializable
class Wildcard(val zone: String, val addresses: Set<String>, val cnames: Set<String>) {
    /**
     * `true` se [info] não se distingue da resposta do curinga. Com CNAME, vale o
     * destino: os IPs dele podem mudar a cada consulta, e um host que aponta para
     * outro destino é real mesmo que chegue aos mesmos IPs.
     */
    fun covers(host: String, info: DnsInfo): Boolean = info.resolves && host.endsWith(".$zone") &&
        if (info.cname.isNotEmpty()) cnames.containsAll(info.cname) else addresses.containsAll(info.a + info.aaaa)

    /** As respostas, resumidas para o log. */
    fun describe(): String {
        val answers = cnames + addresses
        return answers.take(MAX_ANSWERS_SHOWN).joinToString() + if (answers.size > MAX_ANSWERS_SHOWN) "…" else ""
    }

    private companion object {
        const val MAX_ANSWERS_SHOWN = 6
    }
}

/** [unknown] são as zonas em que nenhuma consulta teve resposta: pode haver curinga ou não. */
class WildcardCheck(val found: List<Wildcard>, val unknown: List<String>)

/** Procura curingas consultando dois nomes aleatórios, que não deveriam existir, em cada zona. */
suspend fun DnsResolver.findWildcards(zones: Collection<String>): WildcardCheck {
    val names = zones.associateWith { zone -> List(2) { "${randomLabel()}.$zone" } }
    val answers = resolveAll(names.values.flatten())
    val found = mutableListOf<Wildcard>()
    val unknown = mutableListOf<String>()
    for ((zone, tried) in names) {
        val answered = tried.mapNotNull(answers::get)
        val resolved = answered.filter { it.resolves }
        when {
            resolved.isNotEmpty() -> found += Wildcard(
                zone,
                addresses = resolved.flatMapTo(linkedSetOf()) { it.a + it.aaaa },
                cnames = resolved.flatMapTo(linkedSetOf()) { it.cname },
            )
            answered.isEmpty() -> unknown += zone
        }
    }
    return WildcardCheck(found, unknown)
}

/**
 * Zonas entre [domain] e os hosts de [answers] que parecem ter curinga: ao menos
 * dois hosts abaixo delas deram a mesma resposta. Testar todas custaria duas
 * consultas por zona, e quase nenhuma tem.
 */
fun suspectZones(domain: String, answers: Map<String, DnsInfo>): Set<String> {
    val seen = hashSetOf<Pair<String, List<String>>>()
    val suspects = linkedSetOf<String>()
    for ((host, info) in answers) {
        if (!info.resolves || !host.endsWith(".$domain")) continue
        val answer = info.cname.ifEmpty { (info.a + info.aaaa).sorted() }
        var zone = host.substringAfter('.')
        while (zone != domain) {
            if (!seen.add(zone to answer)) suspects += zone
            zone = zone.substringAfter('.')
        }
    }
    return suspects
}

private fun randomLabel() = buildString { repeat(16) { append(('a'..'z').random()) } }
