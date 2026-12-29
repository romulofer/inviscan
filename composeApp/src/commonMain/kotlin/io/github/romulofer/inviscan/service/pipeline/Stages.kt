package io.github.romulofer.inviscan.service.pipeline

import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.service.StageRunners
import io.github.romulofer.inviscan.util.HeaderTarget
import io.github.romulofer.inviscan.util.ffufProfileArgs
import io.github.romulofer.inviscan.util.gowitnessProfileArgs
import io.github.romulofer.inviscan.util.headersFor
import io.github.romulofer.inviscan.util.subfinderProfileArgs
import io.github.romulofer.inviscan.util.userAgentFor

class SubfinderStage(private val runners: StageRunners) : Stage {
    override val id = ScanStage.Subfinder

    override suspend fun run(ctx: ScanContext) {
        val count = runners.subfinder(ctx.domain, ctx.recorderFor(id), ctx.strings, ctx.extras(::subfinderProfileArgs), ctx.log)
        ctx.log(ctx.strings.logSubfinderFound(count))
    }
}

class AssetfinderStage(private val runners: StageRunners) : Stage {
    override val id = ScanStage.Assetfinder

    override suspend fun run(ctx: ScanContext) {
        val count = runners.assetfinder(ctx.domain, ctx.recorderFor(id), ctx.strings, ctx.log)
        ctx.log(ctx.strings.logAssetfinderFound(count))
    }
}

/** Certificate Transparency pelo crt.sh. O próprio runner registra a contagem no log. */
class CertificateStage(private val runners: StageRunners) : Stage {
    override val id = ScanStage.Crtsh

    override suspend fun run(ctx: ScanContext) {
        runners.crtsh(ctx.domain, ctx.recorderFor(id), ctx.strings, ctx.log)
    }
}

/** Fonte passiva opcional. Como no crt.sh, o runner registra a contagem no log. */
class SourceStage(override val id: ScanStage, private val runners: StageRunners) : Stage {
    override suspend fun run(ctx: ScanContext) {
        runners.source(id, ctx.domain, ctx.recorderFor(id), ctx.strings, ctx.log)
    }
}

class FfufStage(private val runners: StageRunners) : Stage {
    override val id = ScanStage.Ffuf

    override suspend fun run(ctx: ScanContext) {
        val found = runners.ffuf(ctx.domain, ctx.strings, ctx.extras(::ffufProfileArgs), ctx.log)
        ctx.recorderFor(id) += found
        ctx.log(ctx.strings.logFfufAdded(found.size))
    }
}

/** Separa os hosts descobertos pelo escopo: etapas ativas só tocam os de dentro. */
object ScopeFilterStep : Step {
    override suspend fun run(ctx: ScanContext) {
        val (inside, outside) = ctx.subdomains.partition { ctx.scope?.isInScope(it) ?: true }
        ctx.inScope = inside
        ctx.outOfScope = outside
        // Num scan retomado, o escopo pode ter encolhido desde a verificação de ativos.
        ctx.active.retainAll { ctx.scope?.isInScope(it) ?: true }
        if (outside.isNotEmpty()) ctx.log(ctx.strings.logOutOfScope(outside.size))
    }
}

/** Verificação de ativos, pelo prober nativo ou pelo httprobe. */
class LivenessStage(private val runners: StageRunners) : Stage {
    override val id = ScanStage.Httprobe

    override fun tools(ctx: ScanContext) = if (ctx.usesNativeProber) emptySet() else super.tools(ctx)

    override suspend fun run(ctx: ScanContext) {
        val targets = ctx.probeTargets
        val unresolved = ctx.inScope.size - targets.size
        if (unresolved > 0) ctx.log(ctx.strings.logDnsNotProbed(unresolved))
        if (ctx.usesNativeProber) runProber(ctx, targets) else runHttprobe(ctx, targets)
    }

    private suspend fun runProber(ctx: ScanContext, targets: List<String>) {
        val profile = ctx.profile
        ctx.log(ctx.strings.logProberStarting(targets.size))
        ctx.probeProgress.onStart()
        ctx.probes = runners.prober(
            targets,
            profile?.let { headersFor(it, HeaderTarget.Prober) }.orEmpty(),
            profile?.let { userAgentFor(it, HeaderTarget.Prober) },
            ctx.scope,
            profile?.rateLimit?.concurrency ?: ctx.preset.httprobeConcurrency ?: 20,
            profile?.rateLimit?.requestsPerSecond,
            ctx.probeProgress.onProgress,
        )
        ctx.probeProgress.onEnd()
        val urls = ctx.probes.map { it.url }.toSet()
        ctx.active += urls
        ctx.log(ctx.strings.logProberFound(urls.size))
    }

    private suspend fun runHttprobe(ctx: ScanContext, targets: List<String>) {
        val progress = ctx.probeProgress
        ctx.active += runners.httprobe(
            targets.toSet(), ctx.strings,
            ctx.profile?.rateLimit?.concurrency ?: ctx.preset.httprobeConcurrency,
            ctx.log, progress.onStart, progress.onProgress, progress.onEnd,
        )
    }
}

/** Screenshots dos ativos. Roda depois de [SaveResultsStep], que cria a pasta do scan. */
class ScreenshotStage(private val runners: StageRunners) : Stage {
    override val id = ScanStage.Gowitness

    override suspend fun run(ctx: ScanContext) {
        if (ctx.active.isEmpty()) return
        runners.gowitness(ctx.active, checkNotNull(ctx.scanDir), ctx.strings, ctx.extras(::gowitnessProfileArgs), ctx.log)
    }
}
