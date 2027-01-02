package io.github.romulofer.inviscan.service

import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.model.AuditProfile
import io.github.romulofer.inviscan.model.AuditResumption
import io.github.romulofer.inviscan.model.AuditWindow
import io.github.romulofer.inviscan.model.AuthorizationAck
import io.github.romulofer.inviscan.model.HttpHeader
import io.github.romulofer.inviscan.model.ProgramProfile
import io.github.romulofer.inviscan.model.ScanPreset
import io.github.romulofer.inviscan.model.ScanRecord
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.model.ScanStatus
import io.github.romulofer.inviscan.platform.DnsResolver
import io.github.romulofer.inviscan.platform.FileSystem
import io.github.romulofer.inviscan.platform.PlatformEnv
import io.github.romulofer.inviscan.platform.joinPath
import io.github.romulofer.inviscan.repository.ScanHistoryRepository
import io.github.romulofer.inviscan.service.audit.AuditRecorder
import io.github.romulofer.inviscan.service.audit.ScanTrail
import io.github.romulofer.inviscan.service.checkpoint.CheckpointStore
import io.github.romulofer.inviscan.service.checkpoint.ScanCheckpoint
import io.github.romulofer.inviscan.service.checkpoint.toPreset
import io.github.romulofer.inviscan.service.pipeline.AssetfinderStage
import io.github.romulofer.inviscan.service.pipeline.CandidateStage
import io.github.romulofer.inviscan.service.pipeline.CertificateStage
import io.github.romulofer.inviscan.service.pipeline.DanglingCnameStep
import io.github.romulofer.inviscan.service.pipeline.DnsStage
import io.github.romulofer.inviscan.service.pipeline.FaviconStage
import io.github.romulofer.inviscan.service.pipeline.FfufScopeStep
import io.github.romulofer.inviscan.service.pipeline.FfufStage
import io.github.romulofer.inviscan.service.pipeline.HistoryStep
import io.github.romulofer.inviscan.service.pipeline.HttpxStage
import io.github.romulofer.inviscan.service.pipeline.InstallToolsStep
import io.github.romulofer.inviscan.service.pipeline.LivenessStage
import io.github.romulofer.inviscan.service.pipeline.NaabuProfileStep
import io.github.romulofer.inviscan.service.pipeline.NaabuStage
import io.github.romulofer.inviscan.service.pipeline.NucleiStage
import io.github.romulofer.inviscan.service.pipeline.Pipeline
import io.github.romulofer.inviscan.service.pipeline.ProbeProgress
import io.github.romulofer.inviscan.service.pipeline.ProfileLogStep
import io.github.romulofer.inviscan.service.pipeline.SaveResultsStep
import io.github.romulofer.inviscan.service.pipeline.ScanContext
import io.github.romulofer.inviscan.service.pipeline.ScopeFilterStep
import io.github.romulofer.inviscan.service.pipeline.ScreenshotStage
import io.github.romulofer.inviscan.service.pipeline.SourceStage
import io.github.romulofer.inviscan.service.pipeline.SubfinderStage
import io.github.romulofer.inviscan.service.pipeline.TakeoverStage
import io.github.romulofer.inviscan.service.pipeline.VirtualHostStage
import io.github.romulofer.inviscan.service.probe.ProbeResult
import io.github.romulofer.inviscan.service.related.IconTarget
import io.github.romulofer.inviscan.service.scan.LogSink
import io.github.romulofer.inviscan.service.scan.NucleiResult
import io.github.romulofer.inviscan.service.scan.OpenPort
import io.github.romulofer.inviscan.service.scan.ToolOutput
import io.github.romulofer.inviscan.service.takeover.TakeoverRules
import io.github.romulofer.inviscan.util.ScopeMatcher
import io.github.romulofer.inviscan.util.TimeSource
import io.github.romulofer.inviscan.util.ToolExtras
import io.github.romulofer.inviscan.util.buildScanMeta
import io.github.romulofer.inviscan.util.newId
import io.github.romulofer.inviscan.util.prettyJson
import io.github.romulofer.inviscan.util.redactSecrets
import io.github.romulofer.inviscan.util.validateAndNormalizeDomain
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.json.JsonObject

/**
 * Executa cada etapa. Interface para testar o encadeamento sem rodar as
 * ferramentas reais.
 */
interface StageRunners {
    suspend fun subfinder(domain: String, accumulator: MutableSet<String>, strings: Strings, extras: ToolExtras, onLog: LogSink): Int

    /** assetfinder e crt.sh só consultam fontes públicas: não recebem cabeçalhos do perfil. */
    suspend fun assetfinder(domain: String, accumulator: MutableSet<String>, strings: Strings, onLog: LogSink): Int
    suspend fun crtsh(domain: String, accumulator: MutableSet<String>, strings: Strings, onLog: LogSink): Int

    /** Consulta a fonte passiva opcional [stage]. */
    suspend fun source(stage: ScanStage, domain: String, accumulator: MutableSet<String>, strings: Strings, onLog: LogSink): Int
    suspend fun ffuf(domain: String, strings: Strings, extras: ToolExtras, onLog: LogSink): Set<String>

    /** Ver [io.github.romulofer.inviscan.service.scan.IsolatedTools.virtualHosts]. */
    suspend fun virtualHosts(
        urls: List<String>, names: List<String>, domain: String, strings: Strings, extras: ToolExtras, onLog: LogSink,
    ): Map<String, List<String>>?

    /** Resolvedor para uma única etapa. */
    suspend fun newDnsResolver(): DnsResolver

    /** Se o scan deve identificar as redes (ASN) dos IPs. */
    val asnLookupEnabled: Boolean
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

    /** Regras de subdomínio abandonado em vigor. */
    fun takeoverRules(): TakeoverRules

    /** Corpo das páginas de [urls] que responderam, por URL. */
    suspend fun pages(
        urls: Collection<String>,
        headers: List<HttpHeader>,
        userAgent: String?,
        concurrency: Int,
        requestsPerSecond: Int?,
    ): Map<String, String>

    /** Hash do favicon de cada host que tem um. */
    suspend fun favicons(
        targets: Collection<IconTarget>,
        headers: List<HttpHeader>,
        userAgent: String?,
        scope: ScopeMatcher?,
        concurrency: Int,
        requestsPerSecond: Int?,
    ): Map<String, Int>

    /** Ver [io.github.romulofer.inviscan.service.scan.IsolatedTools]. */
    suspend fun naabu(addresses: List<String>, strings: Strings, extras: ToolExtras, onLog: LogSink): ToolOutput<OpenPort>?
    suspend fun httpx(targets: List<String>, strings: Strings, extras: ToolExtras, onLog: LogSink): ToolOutput<ProbeResult>?
    suspend fun nuclei(urls: List<String>, strings: Strings, extras: ToolExtras, onLog: LogSink): ToolOutput<NucleiResult>?

    suspend fun gowitness(activeSubdomains: List<String>, scanDirectory: String, strings: Strings, extras: ToolExtras, onLog: LogSink)
}

/** Resultado de um scan: subdomínios únicos e as URLs ativas. */
data class ScanOutcome(
    val subdomains: Set<String>,
    val active: List<String>,
    /** Nulo quando o escopo do programa bloqueou o scan: nada foi gravado. */
    val record: ScanRecord? = null,
)

class ScanService(
    env: PlatformEnv,
    private val fs: FileSystem,
    runners: StageRunners,
    installer: ToolInstaller,
    private val history: ScanHistoryRepository,
    private val time: TimeSource = TimeSource.System,
    /** Valores que nunca podem aparecer no log, lidos no início de cada scan. */
    private val secrets: () -> List<String> = { emptyList() },
    /** Comandos que o usuário trocou nas Configurações, para a auditoria. */
    customCommands: () -> Map<ScanStage, String> = { emptyMap() },
    /** Usar o httprobe na verificação de ativos, quando o perfil permitir. */
    private val prefersHttprobe: () -> Boolean = { false },
    /** Fontes passivas ligadas nas Configurações. */
    private val enabledSources: () -> Set<ScanStage> = { emptySet() },
) {
    private val pipeline: Pipeline
    private val checkpoints = CheckpointStore(env, fs)
    private val auditRecorder = AuditRecorder(env, fs, installer, history, customCommands)

    init {
        val discovery = listOf(SubfinderStage(runners), AssetfinderStage(runners), CertificateStage(runners)) +
            ScanStage.Sources.map { SourceStage(it, runners) } +
            FfufStage(runners)
        val liveness = LivenessStage(runners)
        val virtualHosts = VirtualHostStage(runners)
        val ports = NaabuStage(runners)
        val httpx = HttpxStage(runners)
        val nuclei = NucleiStage(runners)
        val screenshots = ScreenshotStage(runners)
        pipeline = Pipeline(
            listOf(FfufScopeStep, NaabuProfileStep, ProfileLogStep, InstallToolsStep(installer, discovery + virtualHosts + liveness + ports + httpx + nuclei + screenshots)) +
                discovery +
                listOf(
                    HistoryStep(fs, history), DnsStage(runners), CandidateStage(runners), virtualHosts, ScopeFilterStep,
                    DanglingCnameStep(runners),
                    liveness, ports, httpx, TakeoverStage(runners), FaviconStage(runners), nuclei, SaveResultsStep(env, fs, time), screenshots,
                ),
            time,
        )
    }

    suspend fun scanDomainWithProgress(
        domain: String,
        strings: Strings,
        preset: ScanPreset = ScanPreset.Complete,
        profile: ProgramProfile? = null,
        authorization: AuthorizationAck? = null,
        onLog: LogSink = {},
        onHttprobeStart: () -> Unit = {},
        onHttprobeProgress: (current: Int, total: Int) -> Unit = { _, _ -> },
        onHttprobeEnd: () -> Unit = {},
        scanId: String = newId(),
        window: AuditWindow? = null,
    ): ScanOutcome {
        val hidden = secrets()
        val log: LogSink = { onLog(redactSecrets(it, hidden)) }
        val effective = preset.withSources(enabledSources())
        val ctx = ScanContext(
            // Valida e normaliza. Rejeita espaços, aspas e metacaracteres que
            // permitiriam injeção de argumento no comando do ffuf (DOMAIN é
            // interpolado numa string de comando e depois tokenizado por espaço).
            domain = validateAndNormalizeDomain(domain),
            strings = strings,
            preset = effective,
            profile = profile,
            startedAt = time.now(),
            log = log,
            probeProgress = ProbeProgress(onHttprobeStart, onHttprobeProgress, onHttprobeEnd),
            prefersHttprobe = prefersHttprobe(),
            scanId = scanId,
        )

        // Escopo do programa: bloqueia o scan se o domínio está fora dele.
        if (isBlocked(ctx)) return ScanOutcome(ctx.subdomains, ctx.active)

        val off = (preset.stages - effective.stages).mapNotNull { it.sourceLabel }
        if (off.isNotEmpty()) log(strings.logSourcesOff(off.joinToString(", ")))

        return execute(ctx, ScanTrail(scanId, profile?.let(AuditProfile::of), authorization, window), hidden)
    }

    /**
     * Continua o scan interrompido [scanId] a partir da primeira etapa que não terminou, com o
     * [profile] atual. Devolve `null` se não há progresso utilizável gravado. [authorization] é a
     * que o usuário deu agora, para as etapas que faltam.
     */
    suspend fun resume(
        scanId: String,
        strings: Strings,
        profile: ProgramProfile? = null,
        authorization: AuthorizationAck? = null,
        onLog: LogSink = {},
        probeProgress: ProbeProgress = ProbeProgress(),
        window: AuditWindow? = null,
    ): ScanOutcome? {
        val saved = checkpoints.load(scanId) ?: return null
        val preset = saved.preset.toPreset() ?: return null
        val hidden = secrets()
        val enabled = enabledSources()
        val ctx = ScanContext(
            domain = validateAndNormalizeDomain(saved.domain),
            strings = strings,
            // Uma fonte desligada desde então não é mais consultada; uma ligada depois não entra no meio do scan.
            preset = preset.copy(stages = preset.stages.filterTo(linkedSetOf()) { !it.isSource || it in enabled || it in saved.done }),
            profile = profile,
            startedAt = saved.startedAt,
            log = { onLog(redactSecrets(it, hidden)) },
            probeProgress = probeProgress,
            prefersHttprobe = saved.prefersHttprobe,
            scanId = scanId,
        )
        if (isBlocked(ctx)) return ScanOutcome(ctx.subdomains, ctx.active)
        saved.restoreTo(ctx)
        ctx.log(strings.logScanResumed(saved.stages.size))
        val resumption = AuditResumption(time.now(), saved.stages.map { it.id }, profile?.let(AuditProfile::of), authorization, window)
        return execute(ctx, ScanTrail(scanId, saved.profile, saved.authorization, saved.window, saved.resumptions + resumption), hidden)
    }

    fun checkpointOf(scanId: String): ScanCheckpoint? = checkpoints.load(scanId)

    /**
     * Marca como interrompidos os scans que o fechamento do app cortou, e apaga o progresso dos que
     * saíram do histórico. Chame ao abrir o app, antes de qualquer scan.
     */
    suspend fun recoverInterrupted() {
        val records = history.getAll()
        for (record in records.filter { it.status == ScanStatus.RUNNING }) {
            val saved = checkpoints.load(record.id)
            history.upsert(
                record.copy(status = ScanStatus.INTERRUPTED, subdomainsFound = saved?.subdomains?.size ?: record.subdomainsFound, outputDir = saved?.scanDir),
            )
        }
        checkpoints.keepOnly(records.mapTo(hashSetOf()) { it.id })
    }

    private fun isBlocked(ctx: ScanContext): Boolean {
        if (ctx.scope?.allowsScanOf(ctx.domain) != false) return false
        ctx.log(ctx.strings.logScopeBlocked(ctx.domain, ctx.profile!!.name))
        return true
    }

    private suspend fun execute(ctx: ScanContext, trail: ScanTrail, hidden: List<String>): ScanOutcome {
        var checkpoint = ScanCheckpoint.of(ctx, trail, hidden)
        var finished = false
        try {
            trySave(checkpoint)
            tryUpdateHistory(unfinishedRecord(checkpoint, ScanStatus.RUNNING))
            pipeline.run(ctx) {
                checkpoint = ScanCheckpoint.of(ctx, trail, hidden)
                trySave(checkpoint)
            }

            val finishedAt = time.now()
            val scanDir = checkNotNull(ctx.scanDir)
            saveMeta(ctx, scanDir, finishedAt)
            // Por último na pasta: registra o hash de todos os outros arquivos.
            val auditSha256 = saveAudit(ctx, trail, finishedAt, hidden)
            logSummary(ctx, scanDir)
            val record = recordOf(ctx, trail.scanId, scanDir, finishedAt, auditSha256)
            withContext(NonCancellable) {
                if (saveHistory(ctx, record)) runCatching { checkpoints.delete(trail.scanId) }
                finished = true
            }
            return ScanOutcome(ctx.subdomains, ctx.active, record)
        } catch (e: Throwable) {
            if (!finished) withContext(NonCancellable) {
                // Os comandos da etapa cortada já chegaram ao alvo: a auditoria precisa deles.
                trySave(checkpoint.copy(commands = ScanCheckpoint.commandsOf(ctx, hidden)))
                tryUpdateHistory(unfinishedRecord(checkpoint, ScanStatus.INTERRUPTED))
                ctx.log(ctx.strings.logScanInterrupted)
            }
            throw e
        }
    }

    /** Sem o progresso gravado, o scan continua; só não poderá ser retomado. */
    private fun trySave(checkpoint: ScanCheckpoint) {
        runCatching { checkpoints.save(checkpoint) }
    }

    private suspend fun tryUpdateHistory(record: ScanRecord) {
        try {
            history.upsert(record)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Se o histórico não puder ser gravado, o aviso sai no fim do scan.
        }
    }

    private fun unfinishedRecord(checkpoint: ScanCheckpoint, status: String) = ScanRecord(
        id = checkpoint.scanId,
        domain = checkpoint.domain,
        startedAt = checkpoint.startedAt,
        subdomainsFound = checkpoint.subdomains.size,
        status = status,
        outputDir = checkpoint.scanDir,
        preset = checkpoint.preset.id,
        schemaVersion = ScanRecord.CURRENT_SCHEMA,
    )

    private fun saveMeta(ctx: ScanContext, scanDir: String, finishedAt: LocalDateTime) {
        try {
            val meta = buildScanMeta(
                ctx.domain, ctx.preset.id, ctx.startedAt, finishedAt, ctx.timings, ctx.profile,
                ctx.usesNativeProber, ctx.skipped.map { it.storedName },
            )
            fs.writeText(joinPath(scanDir, "meta.json"), prettyJson.encodeToString(JsonObject.serializer(), meta))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Metadados são informativos; falhar aqui não invalida o scan.
        }
    }

    private suspend fun saveAudit(
        ctx: ScanContext,
        trail: ScanTrail,
        finishedAt: LocalDateTime,
        hidden: List<String>,
    ): String? = try {
        auditRecorder.write(ctx, trail, finishedAt, hidden)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        ctx.log(ctx.strings.logAuditFailed(e))
        null
    }

    private fun logSummary(ctx: ScanContext, scanDir: String) {
        val strings = ctx.strings
        val tookScreenshots = ScanStage.Gowitness in ctx.stages && ctx.active.isNotEmpty()
        val divider = "-----------------------------------------------------------"
        ctx.log(divider)
        ctx.log(strings.logSummaryHeader)
        ctx.log(divider)
        ctx.log(strings.logSummaryUnique(ctx.subdomains.size))
        ctx.log(strings.logSummaryActive(ctx.active.size))
        ctx.log(strings.logSummaryJuicy(ctx.juicy.size))
        ctx.log(strings.logSummaryScreenshots(if (tookScreenshots) strings.yes else strings.no))
        ctx.log(strings.logSummaryDir(scanDir))
        ctx.log(divider)
    }

    private fun recordOf(ctx: ScanContext, id: String, scanDir: String, finishedAt: LocalDateTime, auditSha256: String?) = ScanRecord(
        id = id,
        domain = ctx.domain,
        startedAt = ctx.startedAt,
        finishedAt = finishedAt,
        subdomainsFound = ctx.subdomains.size,
        status = ScanStatus.SUCCESS,
        outputDir = scanDir,
        preset = ctx.preset.id,
        hostCount = ctx.hosts.size,
        activeCount = ctx.hosts.count { it.isActive },
        findingCount = ctx.hosts.sumOf { it.findings.size },
        schemaVersion = ScanRecord.CURRENT_SCHEMA,
        auditSha256 = auditSha256,
    )

    private suspend fun saveHistory(ctx: ScanContext, record: ScanRecord): Boolean {
        try {
            history.upsert(record)
            ctx.log(ctx.strings.logHistoryUpdated)
            return true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ctx.log(ctx.strings.logHistoryFailed(e))
            return false
        }
    }
}
