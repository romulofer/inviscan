package io.github.romulofer.inviscan.service.pipeline

import io.github.romulofer.inviscan.model.HostRecord
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.platform.FileSystem
import io.github.romulofer.inviscan.platform.PlatformEnv
import io.github.romulofer.inviscan.platform.joinPath
import io.github.romulofer.inviscan.repository.HostStore
import io.github.romulofer.inviscan.service.probe.ProbeResult
import io.github.romulofer.inviscan.util.TimeSource
import io.github.romulofer.inviscan.util.buildHostRecords
import io.github.romulofer.inviscan.util.folderStamp
import io.github.romulofer.inviscan.util.identifyJuicyTargets
import io.github.romulofer.inviscan.util.prettyJson
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.builtins.ListSerializer

/** Cria a pasta do scan (`Documentos/inviscan/<timestamp>/`) e grava as listas, o probe e a tabela de hosts. */
class SaveResultsStep(
    private val env: PlatformEnv,
    private val fs: FileSystem,
    private val time: TimeSource,
) : Step {
    private val hostStore = HostStore(fs)

    override val isCheckpoint = true

    override suspend fun run(ctx: ScanContext) {
        ctx.log(ctx.strings.logTotalUnique(ctx.subdomains.size))
        // Um scan retomado durante as capturas de tela continua na mesma pasta.
        val scanDir = ctx.scanDir?.also(fs::mkdirs) ?: createScanDir(ctx)
        ctx.scanDir = scanDir

        saveLists(ctx, scanDir)
        saveJuicyTargets(ctx, scanDir)

        ctx.hosts = buildHostRecords(ctx.subdomains, ctx.outOfScope, ctx.active, ctx.juicy, ctx.probes, ctx.sources, ctx.startedAt, ctx.dns, ctx.networks, ctx.findings, ctx.favicons, ctx.ports, ctx.extraTech)
            .map { withPast(it, ctx.past[it.host]) }
        try {
            hostStore.save(scanDir, ctx.hosts)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Sem hosts.json, a leitura reconstrói a tabela dos arquivos de texto.
        }
    }

    /** Junta a [host] as datas que só os scans anteriores conhecem. */
    private fun withPast(host: HostRecord, past: PastHost?): HostRecord {
        if (past == null) return host
        val resolves = host.dns?.resolves == true || host.isActive
        return host.copy(
            firstSeen = past.firstSeen ?: host.firstSeen,
            lastSeen = past.lastSeen.takeIf { !resolves && host.sources == listOf(HostRecord.HISTORY) } ?: host.lastSeen,
            lastResolved = past.lastResolved.takeUnless { resolves },
        )
    }

    private fun createScanDir(ctx: ScanContext): String {
        val baseDir = joinPath(env.documentsDir, "inviscan")
        if (!fs.exists(baseDir)) {
            fs.mkdirs(baseDir)
            ctx.log(ctx.strings.logBaseDirCreated(baseDir))
        }
        val scanDir = joinPath(baseDir, time.now().folderStamp())
        fs.mkdirs(scanDir)
        ctx.log(ctx.strings.logScanDirCreated(scanDir))
        return scanDir
    }

    private fun saveLists(ctx: ScanContext, scanDir: String) {
        val uniquePath = joinPath(scanDir, "subdominios_unicos.txt")
        fs.writeText(uniquePath, ctx.subdomains.joinToString("\n"))
        ctx.log(ctx.strings.logUniqueSaved(uniquePath))

        val activePath = joinPath(scanDir, "subdominios_unicos_ativos.txt")
        fs.writeText(activePath, ctx.active.distinct().joinToString("\n"))
        ctx.log(ctx.strings.logActiveSaved(activePath))

        if (ctx.outOfScope.isNotEmpty()) {
            fs.writeText(joinPath(scanDir, "fora_do_escopo.txt"), ctx.outOfScope.joinToString("\n"))
        }
        if (ctx.probes.isNotEmpty()) {
            fs.writeText(
                joinPath(scanDir, "probe.json"),
                prettyJson.encodeToString(ListSerializer(ProbeResult.serializer()), ctx.probes),
            )
        }
        for ((name, text) in ctx.toolOutput) fs.writeText(joinPath(scanDir, name), text)
    }

    /**
     * Identifica e grava os alvos "suculentos". Sem verificação de ativos
     * (preset Passivo), analisa os subdomínios descobertos dentro do escopo.
     */
    private fun saveJuicyTargets(ctx: ScanContext, scanDir: String) {
        ctx.juicy = identifyJuicyTargets(if (ScanStage.Httprobe in ctx.stages) ctx.active else ctx.inScope.sorted())
        if (ctx.juicy.isEmpty()) return
        try {
            val juicyFile = joinPath(scanDir, "juicy_targets.txt")
            fs.writeText(juicyFile, ctx.juicy.joinToString("\n"))
            ctx.log(ctx.strings.logJuicySaved(juicyFile))
        } catch (e: Exception) {
            ctx.log(ctx.strings.logJuicySaveFailed(e))
        }
    }
}
