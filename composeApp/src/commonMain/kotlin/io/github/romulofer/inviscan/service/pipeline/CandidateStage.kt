package io.github.romulofer.inviscan.service.pipeline

import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.service.StageRunners
import io.github.romulofer.inviscan.service.candidates.CandidateGenerator
import io.github.romulofer.inviscan.service.dns.findWildcards
import io.github.romulofer.inviscan.service.dns.resolveAll
import io.github.romulofer.inviscan.util.hostOf
import io.github.romulofer.inviscan.util.ips

/**
 * Testa por DNS nomes parecidos com os já encontrados. Só entra no resultado o que
 * resolve e não se explica por um curinga. Passiva, como [DnsStage]: nada vai ao alvo.
 */
class CandidateStage(private val runners: StageRunners) : Stage {
    override val id = ScanStage.Candidates

    override suspend fun run(ctx: ScanContext) {
        val s = ctx.strings
        // Sem nenhuma resposta na etapa anterior, o DNS está fora do ar: não insiste com milhares de nomes.
        val known = ctx.subdomains.map(::hostOf).filter { ctx.dns[it]?.wildcard != true }
        val candidates = if (ctx.dns.isEmpty()) emptyList() else CandidateGenerator(ctx.domain).generate(known) {
            // Já respondem pelo curinga conhecido, ou o perfil os proíbe.
            it !in ctx.dns && ctx.scope?.isInScope(it) != false
        }
        if (candidates.isEmpty()) {
            ctx.log(s.logCandidatesNone)
            return
        }
        ctx.log(s.logCandidatesStarting(candidates.size))
        val resolver = runners.newDnsResolver()
        val answers = resolver.resolveAll(candidates.map { it.host }) { done, total ->
            if (done % PROGRESS_EVERY == 0 && done < total) ctx.log(s.logDnsProgress(done, total))
        }
        ctx.unresolvedCandidates = candidates.map { it.host }.filter { answers[it]?.resolves == false }
        val resolved = answers.filter { (host, info) -> info.resolves && ctx.wildcards.none { it.covers(host, info) } }

        // Diferente dos nomes vindos de uma fonte, aqui só o DNS atesta que o host existe:
        // toda zona acima dele precisa ser conferida, e a que não responde não vale como prova.
        val zones = resolved.keys.flatMapTo(linkedSetOf()) { zonesAbove(it, ctx.domain) } - ctx.wildcards.mapTo(hashSetOf()) { it.zone }
        val check = resolver.findWildcards(zones)
        check.found.forEach { ctx.log(s.logDnsWildcard(it.zone, it.describe())) }
        ctx.wildcards += check.found
        val confirmed = resolved.filter { (host, info) ->
            check.found.none { it.covers(host, info) } && check.unknown.none { host.endsWith(".$it") }
        }

        val knownIps = ctx.dns.values.flatMapTo(hashSetOf()) { it.ips }
        ctx.recorderFor(id) += confirmed.keys
        ctx.dns += confirmed
        ctx.log(s.logCandidatesDone(confirmed.size, answers.values.count { it.resolves } - confirmed.size, candidates.size - answers.size))
        if (confirmed.isEmpty()) return
        val patterns = candidates.filter { it.host in confirmed }.groupingBy { it.pattern }.eachCount().entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
        ctx.log(s.logCandidatesPatterns(patterns.take(MAX_PATTERNS_SHOWN).joinToString { "${it.key} (${it.value})" }))
        identifyNetworks(ctx, runners, resolver, confirmed.values.flatMapTo(linkedSetOf()) { it.ips } - knownIps)
    }

    /** `b.example.com` e `example.com`, para `a.b.example.com`. */
    private fun zonesAbove(host: String, domain: String): List<String> =
        generateSequence(host.substringAfter('.')) { if (it == domain) null else it.substringAfter('.') }.toList()

    private companion object {
        const val PROGRESS_EVERY = 1000
        const val MAX_PATTERNS_SHOWN = 8
    }
}
