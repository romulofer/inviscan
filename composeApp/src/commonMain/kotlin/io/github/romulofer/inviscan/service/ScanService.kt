package io.github.romulofer.inviscan.service

import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.model.HttpHeader
import io.github.romulofer.inviscan.model.ProgramProfile
import io.github.romulofer.inviscan.model.ScanPreset
import io.github.romulofer.inviscan.model.ScanRecord
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.platform.FileSystem
import io.github.romulofer.inviscan.platform.PlatformEnv
import io.github.romulofer.inviscan.platform.joinPath
import io.github.romulofer.inviscan.repository.HostStore
import io.github.romulofer.inviscan.repository.ScanHistoryRepository
import io.github.romulofer.inviscan.service.probe.ProbeResult
import io.github.romulofer.inviscan.service.scan.LogSink
import io.github.romulofer.inviscan.util.HeaderTarget
import io.github.romulofer.inviscan.util.RecordingSet
import io.github.romulofer.inviscan.util.ScopeMatcher
import io.github.romulofer.inviscan.util.TimeSource
import io.github.romulofer.inviscan.util.ToolExtras
import io.github.romulofer.inviscan.util.buildHostRecords
import io.github.romulofer.inviscan.util.buildScanMeta
import io.github.romulofer.inviscan.util.ffufProfileArgs
import io.github.romulofer.inviscan.util.folderStamp
import io.github.romulofer.inviscan.util.gowitnessProfileArgs
import io.github.romulofer.inviscan.util.headersFor
import io.github.romulofer.inviscan.util.identifyJuicyTargets
import io.github.romulofer.inviscan.util.newId
import io.github.romulofer.inviscan.util.prettyJson
import io.github.romulofer.inviscan.util.secretValues
import io.github.romulofer.inviscan.util.subfinderProfileArgs
import io.github.romulofer.inviscan.util.userAgentFor
import io.github.romulofer.inviscan.util.validateAndNormalizeDomain
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.builtins.ListSerializer

/**
 * Executa cada etapa. Interface para testar o encadeamento sem rodar as
 * ferramentas reais.
 */
interface StageRunners {
    suspend fun subfinder(domain: String, accumulator: MutableSet<String>, strings: Strings, extras: ToolExtras, onLog: LogSink): Int

    /** assetfinder e crt.sh só consultam fontes públicas: não recebem cabeçalhos do perfil. */
    suspend fun assetfinder(domain: String, accumulator: MutableSet<String>, strings: Strings, onLog: LogSink): Int
    suspend fun crtsh(domain: String, accumulator: MutableSet<String>, strings: Strings, onLog: LogSink): Int
    suspend fun ffuf(domain: String, strings: Strings, extras: ToolExtras, onLog: LogSink): Set<String>
    suspend fun httprobe(
        subdomains: Set<String>,
        strings: Strings,
        concurrency: Int?,
        onLog: LogSink,
        onStart: () -> Unit,
        onProgress: (current: Int, total: Int) -> Unit,
        onEnd: () -> Unit,
    ): Set<String>

    suspend fun prober(
        hosts: Collection<String>,
        headers: List<HttpHeader>,
        userAgent: String?,
        scope: ScopeMatcher?,
        concurrency: Int,
        requestsPerSecond: Int?,
        onProgress: (done: Int, total: Int) -> Unit,
    ): List<ProbeResult>

    suspend fun gowitness(activeSubdomains: List<String>, scanDirectory: String, strings: Strings, extras: ToolExtras, onLog: LogSink)
}

/** Resultado de um scan: subdomínios únicos e as URLs ativas. */
data class ScanOutcome(val subdomains: Set<String>, val active: List<String>)

class ScanService(
    private val env: PlatformEnv,
    private val fs: FileSystem,
    private val runners: StageRunners,
    private val installer: ToolInstaller,
    private val history: ScanHistoryRepository,
    private val time: TimeSource = TimeSource.System,
) {
    private val hostStore = HostStore(fs)

    suspend fun scanDomainWithProgress(
        domain: String,
        strings: Strings,
        preset: ScanPreset = ScanPreset.Complete,
        profile: ProgramProfile? = null,
        onLog: LogSink = {},
        onHttprobeStart: () -> Unit = {},
        onHttprobeProgress: (current: Int, total: Int) -> Unit = { _, _ -> },
        onHttprobeEnd: () -> Unit = {},
    ): ScanOutcome {
        val allSubdomains = linkedSetOf<String>()
        val activeList = mutableListOf<String>()
        val startedAt = time.now()

        // Valida e normaliza. Rejeita espaços, aspas e metacaracteres que
        // permitiriam injeção de argumento no comando do ffuf (DOMAIN é
        // interpolado numa string de comando e depois tokenizado por espaço).
        val baseDomain = validateAndNormalizeDomain(domain)

        // Escopo do programa: bloqueia o scan se o domínio está fora dele.
        val scope = if (profile == null || profile.scope.isEmpty) null
        else ScopeMatcher(include = profile.scope.include, exclude = profile.scope.exclude)
        if (scope != null && !scope.allowsScanOf(baseDomain)) {
            onLog(strings.logScopeBlocked(baseDomain, profile!!.name))
            return ScanOutcome(allSubdomains, activeList)
        }

        val stages = preset.stages.toMutableSet()
        val skipped = mutableListOf<String>()

        // ffuf testa nomes em massa e não dá para filtrar as requisições uma a
        // uma. Com escopo que não cobre todos os subdomínios, não roda.
        if (ScanStage.Ffuf in stages && scope != null && !scope.coversAllSubdomainsOf(baseDomain)) {
            stages -= ScanStage.Ffuf
            skipped += ScanStage.Ffuf.storedName
            onLog(strings.logFfufSkippedScope(baseDomain))
        }

        // Prober nativo: único que envia cabeçalhos e limita a taxa (o httprobe
        // não suporta nenhum dos dois).
        val rps = profile?.rateLimit?.requestsPerSecond
        val useProber = ScanStage.Httprobe in stages && profile != null &&
            (profile.hasHeaders || (rps != null && rps > 0))

        if (profile != null) {
            val names = profile.headers.map { it.name.trim() }.filter { it.isNotEmpty() } +
                listOfNotNull("User-Agent".takeIf { !profile.userAgent.isNullOrEmpty() })
            onLog(strings.logProfileApplied(profile.name, if (names.isEmpty()) strings.logNone else names.joinToString(", ")))
            for (h in profile.headers) {
                if (h.sensitive && h.value.isBlank() && h.name.isNotBlank()) onLog(strings.logMissingSecret(h.name.trim()))
            }
            if (ScanStage.Gowitness in stages &&
                (headersFor(profile, HeaderTarget.Gowitness).isNotEmpty() ||
                    userAgentFor(profile, HeaderTarget.Gowitness) != null)
            ) {
                onLog(strings.logScreenshotHeadersNote)
            }
        }

        // Garante que os binários existam antes de rodar. Baixa os faltantes das
        // releases fixadas, reportando progresso no log da UI.
        val neededTools = stages.filter { !(it == ScanStage.Httprobe && useProber) }.mapNotNull { it.tool }.toSet()
        val missing = installer.missing().filter { it in neededTools }
        if (missing.isNotEmpty()) {
            onLog(strings.logDownloadingTools(missing.joinToString(", ")))
            val errors = installer.installMissing(
                only = missing.toSet(),
                onProgress = { tool, received, total ->
                    if (total > 0 && received == total) onLog(strings.logToolDownloaded(tool))
                },
            )
            for ((tool, error) in errors) onLog(strings.logToolDownloadFailed(tool, error))
        }

        // Argumentos extras do perfil, com os segredos para mascarar no log.
        fun extrasFor(args: List<String>) =
            ToolExtras(args, if (profile == null) emptyList() else secretValues(profile.headers))

        // Hosts vistos por cada etapa, inclusive os que outra já tinha achado.
        val sources = mutableMapOf<String, Set<String>>()
        fun recorderFor(stage: ScanStage) = RecordingSet(allSubdomains).also { sources[stage.storedName] = it.seen }

        if (ScanStage.Subfinder in stages) {
            val count = runners.subfinder(
                baseDomain, recorderFor(ScanStage.Subfinder), strings,
                if (profile == null) ToolExtras.None else extrasFor(subfinderProfileArgs(profile)), onLog,
            )
            onLog(strings.logSubfinderFound(count))
        }

        if (ScanStage.Assetfinder in stages) {
            val count = runners.assetfinder(baseDomain, recorderFor(ScanStage.Assetfinder), strings, onLog)
            onLog(strings.logAssetfinderFound(count))
        }

        if (ScanStage.Crtsh in stages) runners.crtsh(baseDomain, recorderFor(ScanStage.Crtsh), strings, onLog)

        if (ScanStage.Ffuf in stages) {
            val found = runners.ffuf(
                baseDomain, strings,
                if (profile == null) ToolExtras.None else extrasFor(ffufProfileArgs(profile)), onLog,
            )
            allSubdomains += found
            sources[ScanStage.Ffuf.storedName] = found
            onLog(strings.logFfufAdded(found.size))
        }

        // Etapas ativas só tocam hosts dentro do escopo.
        val inScope = if (scope == null) allSubdomains.toList() else scope.filterInScope(allSubdomains)
        val outOfScope = if (scope == null) emptyList() else allSubdomains.filterNot(scope::isInScope)
        if (outOfScope.isNotEmpty()) onLog(strings.logOutOfScope(outOfScope.size))

        // Verificação de ativos
        var probeResults: List<ProbeResult> = emptyList()
        if (ScanStage.Httprobe in stages) {
            if (useProber) {
                val p = profile!!
                onLog(strings.logProberStarting(inScope.size))
                onHttprobeStart()
                probeResults = runners.prober(
                    inScope,
                    headersFor(p, HeaderTarget.Prober),
                    userAgentFor(p, HeaderTarget.Prober),
                    scope,
                    p.rateLimit.concurrency ?: 20,
                    rps,
                    onHttprobeProgress,
                )
                onHttprobeEnd()
                val urls = probeResults.map { it.url }.toSet()
                activeList += urls
                onLog(strings.logProberFound(urls.size))
            } else {
                val active = runners.httprobe(
                    inScope.toSet(), strings,
                    profile?.rateLimit?.concurrency ?: preset.httprobeConcurrency,
                    onLog, onHttprobeStart, onHttprobeProgress, onHttprobeEnd,
                )
                activeList += active
            }
        }

        onLog(strings.logTotalUnique(allSubdomains.size))

        // Salva os resultados em disco.
        val scanDir = saveResults(allSubdomains, activeList.toSet(), strings, onLog)

        if (outOfScope.isNotEmpty()) fs.writeText(joinPath(scanDir, "fora_do_escopo.txt"), outOfScope.joinToString("\n"))
        if (probeResults.isNotEmpty()) {
            fs.writeText(
                joinPath(scanDir, "probe.json"),
                prettyJson.encodeToString(ListSerializer(ProbeResult.serializer()), probeResults),
            )
        }

        // Identifica e grava os alvos "suculentos". Sem verificação de ativos
        // (preset Passivo), analisa os subdomínios descobertos dentro do escopo.
        val juicyTargets = identifyJuicyTargets(
            if (ScanStage.Httprobe in stages) activeList else inScope.sorted(),
        )
        if (juicyTargets.isNotEmpty()) {
            try {
                val juicyFile = joinPath(scanDir, "juicy_targets.txt")
                fs.writeText(juicyFile, juicyTargets.joinToString("\n"))
                onLog(strings.logJuicySaved(juicyFile))
            } catch (e: Exception) {
                onLog(strings.logJuicySaveFailed(e))
            }
        }

        val hosts = buildHostRecords(allSubdomains, outOfScope, activeList, juicyTargets, probeResults, sources, startedAt)
        try {
            hostStore.save(scanDir, hosts)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Sem hosts.json, a leitura reconstrói a tabela dos arquivos de texto.
        }

        val ranGowitness = ScanStage.Gowitness in stages && activeList.isNotEmpty()
        if (ranGowitness) {
            runners.gowitness(
                activeList, scanDir, strings,
                if (profile == null) ToolExtras.None else extrasFor(gowitnessProfileArgs(profile)), onLog,
            )
        }

        val finishedAt = time.now()
        try {
            fs.writeText(
                joinPath(scanDir, "meta.json"),
                prettyJson.encodeToString(
                    kotlinx.serialization.json.JsonObject.serializer(),
                    buildScanMeta(baseDomain, preset.id, startedAt, finishedAt, stages, profile, useProber, skipped),
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Metadados são informativos; falhar aqui não invalida o scan.
        }

        val divider = "-----------------------------------------------------------"
        onLog(divider)
        onLog(strings.logSummaryHeader)
        onLog(divider)
        onLog(strings.logSummaryUnique(allSubdomains.size))
        onLog(strings.logSummaryActive(activeList.size))
        onLog(strings.logSummaryJuicy(juicyTargets.size))
        onLog(strings.logSummaryScreenshots(if (ranGowitness) strings.yes else strings.no))
        onLog(strings.logSummaryDir(scanDir))
        onLog(divider)

        try {
            history.append(
                ScanRecord(
                    id = newId(),
                    domain = baseDomain,
                    startedAt = startedAt,
                    finishedAt = finishedAt,
                    subdomainsFound = allSubdomains.size,
                    status = "success",
                    outputDir = scanDir,
                    preset = preset.id,
                    hostCount = hosts.size,
                    activeCount = hosts.count { it.isActive },
                    findingCount = hosts.sumOf { it.findings.size },
                    schemaVersion = ScanRecord.CURRENT_SCHEMA,
                ),
            )
            onLog(strings.logHistoryUpdated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onLog(strings.logHistoryFailed(e))
        }

        return ScanOutcome(allSubdomains, activeList)
    }

    /** Cria `Documentos/inviscan/<timestamp>/` e grava as listas de subdomínios. Devolve a pasta. */
    private fun saveResults(unique: Set<String>, active: Set<String>, strings: Strings, onLog: LogSink): String {
        val baseDir = joinPath(env.documentsDir, "inviscan")
        if (!fs.exists(baseDir)) {
            fs.mkdirs(baseDir)
            onLog(strings.logBaseDirCreated(baseDir))
        }

        val scanDir = joinPath(baseDir, time.now().folderStamp())
        fs.mkdirs(scanDir)
        onLog(strings.logScanDirCreated(scanDir))

        val uniquePath = joinPath(scanDir, "subdominios_unicos.txt")
        fs.writeText(uniquePath, unique.joinToString("\n"))
        onLog(strings.logUniqueSaved(uniquePath))

        val activePath = joinPath(scanDir, "subdominios_unicos_ativos.txt")
        fs.writeText(activePath, active.joinToString("\n"))
        onLog(strings.logActiveSaved(activePath))

        return scanDir
    }
}
