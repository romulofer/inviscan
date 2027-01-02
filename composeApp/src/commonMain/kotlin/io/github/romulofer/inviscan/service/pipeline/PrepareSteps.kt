package io.github.romulofer.inviscan.service.pipeline

import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.service.ToolInstaller
import io.github.romulofer.inviscan.util.HeaderTarget
import io.github.romulofer.inviscan.util.headersFor
import io.github.romulofer.inviscan.util.userAgentFor

/**
 * ffuf testa nomes em massa e não dá para filtrar as requisições uma a uma. Com
 * escopo que não cobre todos os subdomínios, não roda. Vale também para [ScanStage.VirtualHosts],
 * que pede nomes aleatórios para saber o que o servidor responde a um site que não existe.
 */
object FfufScopeStep : Step {
    override suspend fun run(ctx: ScanContext) {
        val scope = ctx.scope ?: return
        val pending = listOf(ScanStage.Ffuf, ScanStage.VirtualHosts).filter { it in ctx.stages && !ctx.isDone(it) }
        if (pending.isNotEmpty() && !scope.coversAllSubdomainsOf(ctx.domain)) {
            pending.forEach(ctx::skip)
            ctx.log(ctx.strings.logFfufSkippedScope(ctx.domain))
        }
    }
}

/** Registra no log o que o perfil aplica. Só nomes de cabeçalhos, nunca valores. */
object ProfileLogStep : Step {
    override suspend fun run(ctx: ScanContext) {
        val profile = ctx.profile ?: return
        val strings = ctx.strings
        val names = profile.headers.map { it.name.trim() }.filter { it.isNotEmpty() } +
            listOfNotNull("User-Agent".takeIf { !profile.userAgent.isNullOrEmpty() })
        ctx.log(strings.logProfileApplied(profile.name, if (names.isEmpty()) strings.logNone else names.joinToString(", ")))
        for (h in profile.headers) {
            if (h.sensitive && h.value.isBlank() && h.name.isNotBlank()) ctx.log(strings.logMissingSecret(h.name.trim()))
        }
        if (ScanStage.Gowitness in ctx.stages &&
            (headersFor(profile, HeaderTarget.Gowitness).isNotEmpty() || userAgentFor(profile, HeaderTarget.Gowitness) != null)
        ) {
            ctx.log(strings.logScreenshotHeadersNote)
        }
    }
}

/**
 * Garante que os binários de [stages] existam antes de rodar. Baixa os
 * faltantes das releases fixadas; uma falha só vai para o log.
 */
class InstallToolsStep(private val installer: ToolInstaller, private val stages: List<Stage>) : Step {
    override suspend fun run(ctx: ScanContext) {
        val needed = stages.filter { it.id in ctx.stages && !ctx.isDone(it.id) }.flatMapTo(mutableSetOf()) { it.tools(ctx) }
        val missing = installer.missing().filter { it in needed }
        if (missing.isEmpty()) return

        ctx.log(ctx.strings.logDownloadingTools(missing.joinToString(", ")))
        val errors = installer.installMissing(
            only = missing.toSet(),
            onProgress = { tool, received, total ->
                if (total > 0 && received == total) ctx.log(ctx.strings.logToolDownloaded(tool))
            },
        )
        for ((tool, error) in errors) ctx.log(ctx.strings.logToolDownloadFailed(tool, error))
    }
}
