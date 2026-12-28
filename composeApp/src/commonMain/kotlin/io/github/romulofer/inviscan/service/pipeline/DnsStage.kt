package io.github.romulofer.inviscan.service.pipeline

import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.platform.DnsResolver
import io.github.romulofer.inviscan.service.StageRunners
import io.github.romulofer.inviscan.service.dns.findNetworks
import io.github.romulofer.inviscan.service.dns.findWildcards
import io.github.romulofer.inviscan.service.dns.resolveAll
import io.github.romulofer.inviscan.service.dns.suspectZones
import io.github.romulofer.inviscan.util.hostOf
import io.github.romulofer.inviscan.util.ips

/**
 * Resolve todos os hosts descobertos e marca os que só existem por causa de um
 * curinga. Também identifica as redes dos IPs. Passiva: as consultas vão para o servidor DNS, não para o alvo, e por
 * isso inclui os hosts fora do escopo.
 */
class DnsStage(private val runners: StageRunners) : Stage {
    override val id = ScanStage.Dns

    override suspend fun run(ctx: ScanContext) {
        val hosts = ctx.subdomains.map(::hostOf).filter { it.isNotEmpty() }.distinct()
        if (hosts.isEmpty()) return
        val s = ctx.strings
        ctx.log(s.logDnsStarting(hosts.size))

        val resolver = runners.newDnsResolver()
        val answers = resolver.resolveAll(hosts) { done, total ->
            if (done % PROGRESS_EVERY == 0 && done < total) ctx.log(s.logDnsProgress(done, total))
        }

        val base = resolver.findWildcards(listOf(ctx.domain))
        if (base.unknown.isNotEmpty()) ctx.log(s.logDnsWildcardUnknown(ctx.domain))
        // O que o curinga do domínio já explica não torna suspeita uma zona abaixo dele.
        val unexplained = answers.filterNot { (host, info) -> base.found.any { it.covers(host, info) } }
        val wildcards = base.found + resolver.findWildcards(suspectZones(ctx.domain, unexplained)).found
        wildcards.forEach { ctx.log(s.logDnsWildcard(it.zone, it.describe())) }
        ctx.wildcards = wildcards

        ctx.dns = answers.mapValues { (host, info) ->
            if (wildcards.any { it.covers(host, info) }) info.copy(wildcard = true) else info
        }
        ctx.log(s.logDnsDone(answers.values.count { it.resolves }, answers.values.count { !it.resolves }, hosts.size - answers.size))
        dropWildcardNoise(ctx)
        val flagged = ctx.dns.values.count { it.wildcard }
        if (flagged > 0) ctx.log(s.logDnsWildcardHosts(flagged))

        identifyNetworks(ctx, runners, resolver, ctx.dns.values.flatMapTo(linkedSetOf()) { it.ips })
    }

    /** Tira da lista o que só o ffuf achou e responde como o curinga. Host visto por outra fonte fica. */
    private fun dropWildcardNoise(ctx: ScanContext) {
        val confirmed = hashSetOf<String>()
        for ((source, hosts) in ctx.sources) if (source != ScanStage.Ffuf.storedName) hosts.mapTo(confirmed, ::hostOf)
        val noise = ctx.sources[ScanStage.Ffuf.storedName].orEmpty().map(::hostOf)
            .filterTo(hashSetOf()) { ctx.dns[it]?.wildcard == true && it !in confirmed }
        if (noise.isEmpty()) return
        ctx.subdomains.removeAll { hostOf(it) in noise }
        ctx.dns -= noise
        ctx.log(ctx.strings.logDnsFfufDropped(noise.size))
    }

    private companion object {
        const val PROGRESS_EVERY = 1000
    }
}

/** Procura as redes de [ips], se o usuário não desligou a consulta. */
internal suspend fun identifyNetworks(ctx: ScanContext, runners: StageRunners, resolver: DnsResolver, ips: Set<String>) {
    if (!runners.asnLookupEnabled || ips.isEmpty()) return
    val found = resolver.findNetworks(ips)
    ctx.networks += found
    ctx.log(ctx.strings.logDnsNetworks(found.size, ips.size, found.values.flatten().distinctBy { it.asn }.size))
}
