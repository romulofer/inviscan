package io.github.romulofer.inviscan.service.pipeline

import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.platform.FileSystem
import io.github.romulofer.inviscan.platform.PlatformEnv
import io.github.romulofer.inviscan.platform.joinPath
import io.github.romulofer.inviscan.repository.HostStore
import io.github.romulofer.inviscan.repository.ScanHistoryRepository
import io.github.romulofer.inviscan.service.probe.ProbeResult
import io.github.romulofer.inviscan.util.TimeSource
import io.github.romulofer.inviscan.util.buildHostRecords
import io.github.romulofer.inviscan.util.folderStamp
import io.github.romulofer.inviscan.util.identifyJuicyTargets
import io.github.romulofer.inviscan.util.prettyJson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.builtins.ListSerializer

/** Cria a pasta do scan (`Documentos/inviscan/<timestamp>/`) e grava as listas, o probe e a tabela de hosts. */
class SaveResultsStep(
    private val env: PlatformEnv,
    private val fs: FileSystem,
    private val time: TimeSource,
    private val history: ScanHistoryRepository,
) : Step {
    private val hostStore = HostStore(fs)

    override suspend fun run(ctx: ScanContext) {
        ctx.log(ctx.strings.logTotalUnique(ctx.subdomains.size))
        val scanDir = createScanDir(ctx)
        ctx.scanDir = scanDir

        saveLists(ctx, scanDir)
        saveJuicyTargets(ctx, scanDir)

        val earlier = firstSeenBefore(ctx.domain)
        ctx.hosts = buildHostRecords(ctx.subdomains, ctx.outOfScope, ctx.active, ctx.juicy, ctx.probes, ctx.sources, ctx.startedAt, ctx.dns, ctx.networks, ctx.findings)
            .map { it.copy(firstSeen = earlier[it.host] ?: it.firstSeen) }
        try {
            hostStore.save(scanDir, ctx.hosts)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Sem hosts.json, a leitura reconstrói a tabela dos arquivos de texto.
        }
    }

    /** Quando cada host apareceu pela primeira vez nos scans de [domain] que estão no histórico. */
    private suspend fun firstSeenBefore(domain: String): Map<String, LocalDateTime> {
        val seen = hashMapOf<String, LocalDateTime>()
        try {
            for (record in history.getAll()) {
                currentCoroutineContext().ensureActive()
                val dir = record.outputDir
                if (record.domain != domain || dir.isNullOrBlank()) continue
                for (host in hostStore.load(dir, record.startedAt)) {
                    val time = host.firstSeen ?: continue
                    val known = seen[host.host]
                    if (known == null || time < known) seen[host.host] = time
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Histórico ilegível não pode impedir que o scan seja gravado.
        }
        return seen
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
