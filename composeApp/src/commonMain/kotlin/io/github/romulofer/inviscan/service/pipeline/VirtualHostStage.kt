package io.github.romulofer.inviscan.service.pipeline

import io.github.romulofer.inviscan.model.DnsInfo
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.service.StageRunners
import io.github.romulofer.inviscan.util.virtualHostArgs

/**
 * Procura sites que respondem nos servidores do alvo mas não têm DNS. Pede aos endereços dos hosts
 * conhecidos, pelo cabeçalho `Host`, os nomes que o DNS afirmou não existirem: primeiro os que uma
 * fonte ou um scan anterior viu, depois os de [CandidateStage].
 */
class VirtualHostStage(private val runners: StageRunners) : Stage {
    override val id = ScanStage.VirtualHosts

    override suspend fun run(ctx: ScanContext) {
        val s = ctx.strings
        val inScope = ctx.dns.filterKeys { ctx.scope?.isInScope(it) != false }
        val names = (inScope.filter { (host, info) -> !info.resolves && host != ctx.domain }.keys.sorted() + ctx.unresolvedCandidates).distinct().take(MAX_NAMES)
        // Os endereços com mais hosts primeiro. Os IPv6 costumam ser dos mesmos servidores.
        val addresses = inScope.values.flatMap { it.a.distinct() }.filter(ctx::allowsAddress).groupingBy { it }.eachCount().entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).map { it.key }.take(MAX_ADDRESSES)
        if (names.isEmpty() || addresses.isEmpty()) {
            ctx.log(s.logVirtualHostsNone)
            return
        }
        ctx.log(s.logVirtualHostsStarting(names.size, addresses.size))
        val urls = addresses.flatMap { listOf("http://$it/", "https://$it/") }
        val found = runners.virtualHosts(urls, names, ctx.domain, s, ctx.limitedExtras(::virtualHostArgs), ctx.log) ?: return
        ctx.recorderFor(id) += found.keys
        // Sem DNS, as etapas seguintes não conseguem visitá-los.
        ctx.dns += found.keys.filter { it !in ctx.dns }.associateWith { DnsInfo(false) }
        for ((host, where) in found) ctx.log(s.logVirtualHostFound(host, where.joinToString(", ")))
        ctx.log(s.logVirtualHostsDone(found.size))
    }

    companion object {
        const val MAX_NAMES = 1_000
        const val MAX_ADDRESSES = 10
    }
}
