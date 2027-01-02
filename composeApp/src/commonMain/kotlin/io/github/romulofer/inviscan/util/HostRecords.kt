package io.github.romulofer.inviscan.util

import io.github.romulofer.inviscan.model.DnsInfo
import io.github.romulofer.inviscan.model.Finding
import io.github.romulofer.inviscan.model.HostRecord
import io.github.romulofer.inviscan.model.HostTags
import io.github.romulofer.inviscan.model.NetworkInfo
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.model.TlsCertificate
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
    /** Por IP. */
    networks: Map<String, List<NetworkInfo>> = emptyMap(),
    /** Por nome normalizado. */
    findings: Map<String, List<Finding>> = emptyMap(),
    /** Por nome normalizado. */
    favicons: Map<String, Int> = emptyMap(),
    /** Por nome normalizado. */
    ports: Map<String, List<Int>> = emptyMap(),
    /** Por nome normalizado. */
    extraTech: Map<String, List<String>> = emptyMap(),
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
            networks = dns[host]?.ips.orEmpty().flatMap { networks[it].orEmpty() }.distinct(),
            activeUrls = urlsByHost[host].orEmpty(),
            probes = probesByHost[host].orEmpty(),
            ports = ports[host].orEmpty(),
            extraTech = extraTech[host].orEmpty(),
            faviconHash = favicons[host],
            findings = findings[host].orEmpty(),
            tags = listOfNotNull(
                HostTags.JUICY.takeIf { host in juicyHosts },
                HostTags.WILDCARD.takeIf { dns[host]?.wildcard == true },
                HostTags.GHOST.takeIf { dns[host]?.resolves == false && isForgotten(sourcesByHost[host].orEmpty()) },
            ),
            firstSeen = seenAt,
            lastSeen = seenAt,
        )
    }
}

/**
 * Se um nome sem DNS, achado por [sources], foi abandonado. O que só o ffuf achou, ou o que
 * [ScanStage.VirtualHosts] achou, acabou de responder por HTTP: é um site sem DNS.
 */
private fun isForgotten(sources: Set<String>) =
    ScanStage.VirtualHosts.storedName !in sources && sources.any { it != ScanStage.Ffuf.storedName }

internal val HostRecord.statuses get() = probes.map { "${it.statusCode}" }.distinct()
internal val HostRecord.titles get() = probes.mapNotNull(ProbeResult::title).distinct()
internal val HostRecord.analyticsIds get() = probes.flatMap { it.analyticsIds }.distinct()
internal val DnsInfo.ips get() = a + aaaa
internal val HostRecord.ips get() = dns?.ips.orEmpty()
internal val HostRecord.certificates: List<TlsCertificate> get() = probes.mapNotNull { it.certificate }.distinct()

/** `AS13335 CLOUDFLARENET - Cloudflare, Inc., US` */
internal val NetworkInfo.label get() = listOfNotNull("AS$asn", organization).joinToString(" ")

/**
 * Tecnologias reconhecidas, mais o que `Server` e `X-Powered-By` dizem e nenhuma
 * regra reconheceu. Scans antigos só têm os cabeçalhos.
 */
internal val HostRecord.tech: List<String>
    get() {
        val found = probes.flatMap { it.tech }.distinct()
        val versioned = found.filter { '/' in it }.mapTo(hashSetOf(), ::techName)
        val names = found.mapTo(hashSetOf(), ::techName)
        // As mesmas tecnologias vistas por outra ferramenta só somam o que faltava: um nome ou uma versão.
        val extra = extraTech.distinctBy(::techName).filter { techName(it) !in names || '/' in it && techName(it) !in versioned }
        extra.mapTo(names, ::techName)
        extra.filter { '/' in it }.mapTo(versioned, ::techName)
        return (found + extra).filter { '/' in it || techName(it) !in versioned } +
            probes.flatMap { listOfNotNull(it.server, it.poweredBy) }.distinct().filter { techName(it) !in names }
    }

/** Nomes de [tech] sem versão nem comentário: `Apache/2.4 (Ubuntu)` vira `apache`. */
internal val HostRecord.techNames: Set<String> get() = tech.mapTo(linkedSetOf(), ::techName).apply { remove("") }

private fun techName(value: String) = value.substringBefore('/').substringBefore('(').trim().lowercase()
