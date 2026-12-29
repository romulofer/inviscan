package io.github.romulofer.inviscan.service

import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.model.AuthorizationAck
import io.github.romulofer.inviscan.model.HttpHeader
import io.github.romulofer.inviscan.model.ProgramProfile
import io.github.romulofer.inviscan.model.ScanPreset
import io.github.romulofer.inviscan.model.ScanRecord
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.platform.DnsResolver
import io.github.romulofer.inviscan.platform.FileSystem
import io.github.romulofer.inviscan.platform.PlatformEnv
import io.github.romulofer.inviscan.platform.joinPath
import io.github.romulofer.inviscan.repository.ScanHistoryRepository
import io.github.romulofer.inviscan.service.audit.AuditRecorder
import io.github.romulofer.inviscan.service.pipeline.AssetfinderStage
import io.github.romulofer.inviscan.service.pipeline.CandidateStage
import io.github.romulofer.inviscan.service.pipeline.CertificateStage
import io.github.romulofer.inviscan.service.pipeline.DanglingCnameStep
import io.github.romulofer.inviscan.service.pipeline.DnsStage
import io.github.romulofer.inviscan.service.pipeline.FaviconStage
import io.github.romulofer.inviscan.service.pipeline.FfufScopeStep
import io.github.romulofer.inviscan.service.pipeline.FfufStage
import io.github.romulofer.inviscan.service.pipeline.HistoryStep
import io.github.romulofer.inviscan.service.pipeline.InstallToolsStep
import io.github.romulofer.inviscan.service.pipeline.LivenessStage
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
import io.github.romulofer.inviscan.service.probe.ProbeResult
import io.github.romulofer.inviscan.service.related.IconTarget
import io.github.romulofer.inviscan.service.scan.LogSink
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
    private val auditRecorder = AuditRecorder(env, fs, installer, history, customCommands)

    init {
        val discovery = listOf(SubfinderStage(runners), AssetfinderStage(runners), CertificateStage(runners)) +
            ScanStage.Sources.map { SourceStage(it, runners) } +
            FfufStage(runners)
        val liveness = LivenessStage(runners)
        val screenshots = ScreenshotStage(runners)
        pipeline = Pipeline(
            listOf(FfufScopeStep, ProfileLogStep, InstallToolsStep(installer, discovery + liveness + screenshots)) +
                discovery +
                listOf(HistoryStep(fs, history), DnsStage(runners), CandidateStage(runners), ScopeFilterStep, DanglingCnameStep(runners), liveness, TakeoverStage(runners), FaviconStage(runners), SaveResultsStep(env, fs, time), screenshots),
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
        )

        // Escopo do programa: bloqueia o scan se o domínio está fora dele.
        if (ctx.scope?.allowsScanOf(ctx.domain) == false) {
            log(strings.logScopeBlocked(ctx.domain, profile!!.name))
            return ScanOutcome(ctx.subdomains, ctx.active)
        }

        val off = (preset.stages - effective.stages).mapNotNull { it.sourceLabel }
        if (off.isNotEmpty()) log(strings.logSourcesOff(off.joinToString(", ")))

        pipeline.run(ctx)

        val finishedAt = time.now()
        val scanDir = checkNotNull(ctx.scanDir)
        val id = newId()
        saveMeta(ctx, scanDir, finishedAt)
        // Por último na pasta: registra o hash de todos os outros arquivos.
        val auditSha256 = saveAudit(ctx, id, finishedAt, authorization, hidden)
        logSummary(ctx, scanDir)
        val record = recordOf(ctx, id, scanDir, finishedAt, auditSha256)
        saveHistory(ctx, record)
        return ScanOutcome(ctx.subdomains, ctx.active, record)
    }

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
        scanId: String,
        finishedAt: LocalDateTime,
        authorization: AuthorizationAck?,
        hidden: List<String>,
    ): String? = try {
        auditRecorder.write(ctx, scanId, finishedAt, authorization, hidden)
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
        status = "success",
        outputDir = scanDir,
        preset = ctx.preset.id,
        hostCount = ctx.hosts.size,
        activeCount = ctx.hosts.count { it.isActive },
        findingCount = ctx.hosts.sumOf { it.findings.size },
        schemaVersion = ScanRecord.CURRENT_SCHEMA,
        auditSha256 = auditSha256,
    )

    private suspend fun saveHistory(ctx: ScanContext, record: ScanRecord) {
        try {
            history.append(record)
            ctx.log(ctx.strings.logHistoryUpdated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ctx.log(ctx.strings.logHistoryFailed(e))
        }
    }
}
