package io.github.romulofer.inviscan.service.pipeline

import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.service.StageRunners
import io.github.romulofer.inviscan.service.related.IconTarget
import io.github.romulofer.inviscan.util.HeaderTarget
import io.github.romulofer.inviscan.util.headersFor
import io.github.romulofer.inviscan.util.hostOf
import io.github.romulofer.inviscan.util.userAgentFor

/** Baixa o favicon dos hosts ativos: o mesmo ícone em outro domínio sugere o mesmo dono. */
class FaviconStage(private val runners: StageRunners) : Stage {
    override val id = ScanStage.Favicon

    override suspend fun run(ctx: ScanContext) {
        val targets = targetsOf(ctx)
        if (targets.isEmpty()) {
            ctx.log(ctx.strings.logFaviconNone)
            return
        }
        ctx.log(ctx.strings.logFaviconStarting(targets.size))
        val profile = ctx.profile
        ctx.favicons = runners.favicons(
            targets,
            profile?.let { headersFor(it, HeaderTarget.Prober) }.orEmpty(),
            profile?.let { userAgentFor(it, HeaderTarget.Prober) },
            ctx.scope,
            profile?.rateLimit?.concurrency ?: ctx.preset.httprobeConcurrency ?: 20,
            profile?.rateLimit?.requestsPerSecond,
        )
        ctx.log(ctx.strings.logFaviconDone(ctx.favicons.size))
    }

    /** Um por host, de preferência por `https`. O httprobe não abre a página: resta o endereço padrão do ícone. */
    private fun targetsOf(ctx: ScanContext): List<IconTarget> {
        val probes = ctx.probes.groupBy { hostOf(it.host) }
        return ctx.active.groupBy(::hostOf).map { (host, urls) ->
            val probe = probes[host]?.minByOrNull { !it.url.startsWith("https://") }
            // Num scan retomado, a página final pode ter saído do escopo.
            val reachable = probe != null && (hostOf(probe.finalUrl) == host || ctx.scope?.isInScope(probe.finalUrl) != false)
            if (probe != null && reachable) IconTarget(host, probe.finalUrl, probe.iconUrl)
            else IconTarget(host, urls.minBy { !it.startsWith("https://") })
        }
    }
}
