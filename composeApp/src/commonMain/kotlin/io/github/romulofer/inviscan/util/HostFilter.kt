package io.github.romulofer.inviscan.util

import io.github.romulofer.inviscan.model.Finding
import io.github.romulofer.inviscan.model.HostRecord
import io.github.romulofer.inviscan.model.Severity

/** Centena do código de resposta HTTP. */
enum class StatusClass(val label: String) {
    Success("2xx"),
    Redirect("3xx"),
    ClientError("4xx"),
    ServerError("5xx");

    companion object {
        fun of(code: Int): StatusClass? = entries.getOrNull(code / 100 - 2)
    }
}

/**
 * Critérios da lista de hosts. Critérios diferentes se somam (E); dentro de um
 * mesmo conjunto basta um valor (OU). Conjunto vazio não filtra nada.
 */
data class HostFilter(
    /** Termos separados por espaço, procurados no nome do host e nos títulos; todos precisam aparecer. */
    val text: String = "",
    val statuses: Set<StatusClass> = emptySet(),
    val techs: Set<String> = emptySet(),
    val tags: Set<String> = emptySet(),
    val sources: Set<String> = emptySet(),
    val severities: Set<Severity> = emptySet(),
    val inScope: Boolean? = null,
    val activeOnly: Boolean = false,
    val favoritesOnly: Boolean = false,
) {
    val isEmpty: Boolean get() = copy(text = text.trim()) == HostFilter()
}

enum class HostSort { Host, Status, FirstSeen }

/** Valores que aparecem nos hosts de um scan, com a quantidade de hosts de cada um. */
class HostFacets(
    val statuses: Map<StatusClass, Int>,
    val techs: Map<String, Int>,
    val tags: Map<String, Int>,
    val sources: Map<String, Int>,
    val severities: Map<Severity, Int>,
    val inScope: Map<Boolean, Int>,
)

/**
 * Hosts de um scan preparados para busca. Montar e consultar custa tempo
 * proporcional ao número de hosts: faça fora da thread de UI.
 */
class HostIndex(hosts: List<HostRecord>) {
    private class Entry(val record: HostRecord) {
        /** O separador impede que um termo case com o fim de um campo e o começo do outro. */
        val text = (listOf(record.host) + record.titles).joinToString("\n").lowercase()
        val statuses = record.probes.mapNotNullTo(linkedSetOf()) { StatusClass.of(it.statusCode) }
        val techs = record.techNames
        val lowestStatus = record.probes.minOfOrNull { it.statusCode }
    }

    // A lista da tela usa o nome como chave, que não pode se repetir.
    private val entries = hosts.distinctBy { it.host }.sortedBy { it.host }.map(::Entry)

    val size: Int get() = entries.size

    /** Todos os hosts, em ordem alfabética. */
    val hosts: List<HostRecord> get() = entries.map { it.record }

    /** Achados de todos os hosts, com o nome de cada um: primeiro os mais graves. */
    val findings: List<Pair<String, Finding>> = entries.flatMap { e -> e.record.findings.map { e.record.host to it } }
        .sortedByDescending { it.second.severity }

    val facets = HostFacets(
        statuses = count { it.statuses }.toSortedMapBy { it.key },
        techs = count { it.techs }.byFrequency(),
        tags = count { it.record.tags.toSet() }.byFrequency(),
        sources = count { it.record.sources.toSet() }.byFrequency(),
        severities = count { e -> e.record.findings.mapTo(linkedSetOf()) { it.severity } }.toSortedMapBy { -it.key.ordinal },
        inScope = count { setOf(it.record.inScope) },
    )

    operator fun get(host: String): HostRecord? {
        val i = entries.binarySearchBy(host) { it.record.host }
        return entries.getOrNull(i)?.record
    }

    /** Hosts que atendem a [filter]. Empates em [sort] ficam em ordem alfabética. */
    fun query(filter: HostFilter, sort: HostSort = HostSort.Host, favorites: Set<String> = emptySet()): List<HostRecord> {
        val terms = filter.text.lowercase().split(' ').filter { it.isNotEmpty() }
        val found = entries.filter { it.matches(filter, terms, favorites) }
        val sorted = when (sort) {
            HostSort.Host -> found
            HostSort.Status -> found.sortedBy { it.lowestStatus ?: Int.MAX_VALUE }
            HostSort.FirstSeen -> found.sortedWith(compareByDescending(nullsFirst()) { it.record.firstSeen })
        }
        return sorted.map { it.record }
    }

    private fun Entry.matches(f: HostFilter, terms: List<String>, favorites: Set<String>): Boolean =
        (f.inScope == null || record.inScope == f.inScope) &&
            (!f.activeOnly || record.isActive) &&
            (!f.favoritesOnly || record.host in favorites) &&
            f.statuses.accepts(statuses) &&
            f.techs.accepts(techs) &&
            f.tags.accepts(record.tags) &&
            f.sources.accepts(record.sources) &&
            (f.severities.isEmpty() || record.findings.any { it.severity in f.severities }) &&
            terms.all { it in text }

    private fun <T> Set<T>.accepts(values: Collection<T>) = isEmpty() || values.any { it in this }

    private fun <T> count(values: (Entry) -> Set<T>): Map<T, Int> {
        val counts = linkedMapOf<T, Int>()
        for (entry in entries) for (value in values(entry)) counts[value] = (counts[value] ?: 0) + 1
        return counts
    }

    private fun <T, R : Comparable<R>> Map<T, Int>.toSortedMapBy(key: (Map.Entry<T, Int>) -> R): Map<T, Int> =
        entries.sortedBy(key).associate { it.key to it.value }

    private fun Map<String, Int>.byFrequency(): Map<String, Int> =
        entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).associate { it.key to it.value }
}
