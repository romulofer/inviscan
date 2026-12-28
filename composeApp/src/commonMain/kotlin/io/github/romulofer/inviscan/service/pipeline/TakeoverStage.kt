package io.github.romulofer.inviscan.service.pipeline

import io.github.romulofer.inviscan.model.Finding
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.service.StageRunners
import io.github.romulofer.inviscan.util.HeaderTarget
import io.github.romulofer.inviscan.util.headersFor
import io.github.romulofer.inviscan.util.hostOf
import io.github.romulofer.inviscan.util.userAgentFor

/**
 * Aponta CNAMEs cujo destino não existe mais. Só lê as respostas que as etapas de DNS
 * já têm: não gera tráfego, e por isso roda sempre que houver respostas.
 */
class DanglingCnameStep(private val runners: StageRunners) : Step {
    override suspend fun run(ctx: ScanContext) {
        if (ctx.dns.isEmpty()) return
        val rules = runners.takeoverRules()
        ctx.takeoverRules = rules
        val found = ctx.inScope.map(::hostOf).distinct().count { host ->
            val finding = ctx.dns[host]?.let(rules::danglingFinding) ?: return@count false
            ctx.addFinding(host, finding)
            true
        }
        if (found > 0) ctx.log(ctx.strings.logDanglingCnames(found))
    }
}

/**
 * Abre a página dos hosts que apontam para um serviço conhecido e procura a mensagem de
 * endereço sem dono. Nunca tenta registrar o recurso.
 */
class TakeoverStage(private val runners: StageRunners) : Stage {
    override val id = ScanStage.Takeover

    override suspend fun run(ctx: ScanContext) {
        val s = ctx.strings
        val rules = ctx.takeoverRules
        val active = ctx.active.toHashSet()
        val urls = if (rules == null) emptyMap() else ctx.probeTargets.map(::hostOf).distinct()
            .filter { host -> ctx.dns[host]?.let(rules::needsPage) == true }
            .mapNotNull { host -> urlOf(host, active.takeIf { ScanStage.Httprobe in ctx.stages })?.let { host to it } }.toMap()
        if (rules == null || urls.isEmpty()) {
            ctx.log(s.logTakeoverNone)
            return
        }
        ctx.log(s.logTakeoverStarting(urls.size))
        val profile = ctx.profile
        val pages = runners.pages(
            urls.values,
            profile?.let { headersFor(it, HeaderTarget.Prober) }.orEmpty(),
            profile?.let { userAgentFor(it, HeaderTarget.Prober) },
            profile?.rateLimit?.concurrency ?: ctx.preset.httprobeConcurrency ?: 20,
            profile?.rateLimit?.requestsPerSecond,
        )
        var found = 0
        for ((host, url) in urls) {
            val finding: Finding = pages[url]?.let { rules.pageFinding(ctx.dns.getValue(host), it) } ?: continue
            ctx.addFinding(host, finding)
            found++
        }
        ctx.log(s.logTakeoverDone(found, pages.size))
    }

    /**
     * `http` sempre que possível: o serviço raramente tem certificado para um endereço sem
     * dono. Com a verificação de ativos feita, só o que está em [active] é tentado.
     */
    private fun urlOf(host: String, active: Set<String>?): String? =
        listOf("http://$host", "https://$host").firstOrNull { active == null || it in active }
}
