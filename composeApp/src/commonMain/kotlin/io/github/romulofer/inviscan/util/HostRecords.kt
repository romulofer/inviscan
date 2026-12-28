package io.github.romulofer.inviscan.util

import io.github.romulofer.inviscan.model.DnsInfo
import io.github.romulofer.inviscan.model.HostRecord
import io.github.romulofer.inviscan.model.HostTags
import io.github.romulofer.inviscan.service.probe.ProbeResult
import kotlinx.datetime.LocalDateTime

/**
 * Repassa tudo a [target] e guarda em [seen] cada item oferecido, inclusive os
 * que [target] já tinha. Permite saber quais fontes acharam um host sem mudar a
 * contagem de novos que as etapas calculam pelo tamanho do acumulador.
 */
class RecordingSet(private val target: MutableSet<String>) : MutableSet<String> by target {
    val seen = linkedSetOf<String>()

    override fun add(element: String): Boolean {
        seen += element
        return target.add(element)
    }

    override fun addAll(elements: Collection<String>): Boolean {
        seen += elements
        return target.addAll(elements)
    }
}

/**
 * Monta a tabela de hosts a partir das listas de um scan. Nomes que só diferem
 * em maiúsculas, esquema ou porta viram um único registro; a ordem é a da
 * primeira aparição.
 */
fun buildHostRecords(
    subdomains: Iterable<String>,
    outOfScope: Iterable<String> = emptyList(),
    activeUrls: Iterable<String> = emptyList(),
    juicy: Iterable<String> = emptyList(),
    probes: Iterable<ProbeResult> = emptyList(),
    sources: Map<String, Set<String>> = emptyMap(),
    seenAt: LocalDateTime? = null,
    /** Por nome normalizado. */
    dns: Map<String, DnsInfo> = emptyMap(),
): List<HostRecord> {
    val sourcesByHost = mutableMapOf<String, MutableSet<String>>()
    for ((source, hosts) in sources) {
        for (h in hosts) sourcesByHost.getOrPut(hostOf(h)) { linkedSetOf() } += source
    }
    val urlsByHost = activeUrls.distinct().groupBy(::hostOf)
    val probesByHost = probes.groupBy { hostOf(it.host) }
    val outHosts = outOfScope.mapTo(hashSetOf(), ::hostOf)
    val juicyHosts = juicy.mapTo(hashSetOf(), ::hostOf)

    val hosts = subdomains.mapTo(linkedSetOf(), ::hostOf)
    hosts += outHosts
    hosts += urlsByHost.keys
    hosts += probesByHost.keys
    hosts -= ""

    return hosts.map { host ->
        HostRecord(
            host = host,
            sources = sourcesByHost[host]?.toList().orEmpty(),
            inScope = host !in outHosts,
            dns = dns[host],
            activeUrls = urlsByHost[host].orEmpty(),
            probes = probesByHost[host].orEmpty(),
            tags = listOfNotNull(
                HostTags.JUICY.takeIf { host in juicyHosts },
                HostTags.WILDCARD.takeIf { dns[host]?.wildcard == true },
            ),
            firstSeen = seenAt,
            lastSeen = seenAt,
        )
    }
}

internal val HostRecord.statuses get() = probes.map { "${it.statusCode}" }.distinct()
internal val HostRecord.titles get() = probes.mapNotNull(ProbeResult::title).distinct()
internal val HostRecord.tech get() = probes.flatMap { listOfNotNull(it.server, it.poweredBy) }.distinct()
internal val HostRecord.ips get() = dns?.let { it.a + it.aaaa }.orEmpty()

/** Nomes de [tech] sem versão nem comentário: `Apache/2.4 (Ubuntu)` vira `apache`. */
internal val HostRecord.techNames: Set<String>
    get() = tech.mapNotNullTo(linkedSetOf()) { value ->
        value.substringBefore('/').substringBefore('(').trim().lowercase().ifEmpty { null }
    }
