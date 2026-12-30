package io.github.romulofer.inviscan.service.audit

import io.github.romulofer.inviscan.AppInfo
import io.github.romulofer.inviscan.model.AuditPreset
import io.github.romulofer.inviscan.model.AuditRecord
import io.github.romulofer.inviscan.model.AuditRules
import io.github.romulofer.inviscan.model.AuditStage
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.platform.FileSystem
import io.github.romulofer.inviscan.platform.PlatformEnv
import io.github.romulofer.inviscan.repository.ScanHistoryRepository
import io.github.romulofer.inviscan.service.ToolInstaller
import io.github.romulofer.inviscan.service.checkpoint.ScanCheckpoint
import io.github.romulofer.inviscan.service.pipeline.ScanContext
import io.github.romulofer.inviscan.util.maskCommand
import io.github.romulofer.inviscan.util.secretValues
import io.github.romulofer.inviscan.util.tokenizeCommand
import kotlinx.datetime.LocalDateTime

/** Reúne o que um scan terminado fez e grava o `audit.json` dele. */
class AuditRecorder(
    private val env: PlatformEnv,
    fs: FileSystem,
    private val installer: ToolInstaller,
    private val history: ScanHistoryRepository,
    /** Comandos trocados nas Configurações, por etapa. */
    private val customCommands: () -> Map<ScanStage, String>,
) {
    private val store = AuditStore(fs)

    /** Grava o registro do scan e devolve o sha256 dele. [secrets] nunca aparecem no arquivo. */
    suspend fun write(
        ctx: ScanContext,
        trail: ScanTrail,
        finishedAt: LocalDateTime,
        secrets: List<String>,
    ): String {
        val hidden = secrets + secretValues(ctx.profile?.headers.orEmpty())
        // O último a terminar, que não é o primeiro do histórico se um scan mais antigo foi retomado.
        val previous = history.getAll()
            .filter { it.domain == ctx.domain && it.auditSha256 != null }
            .maxWithOrNull(compareBy { it.finishedAt })
        return store.save(
            checkNotNull(ctx.scanDir),
            AuditRecord(
                scanId = trail.scanId,
                domain = ctx.domain,
                startedAt = ctx.startedAt,
                finishedAt = finishedAt,
                appVersion = AppInfo.VERSION,
                platform = env.abi.toString(),
                preset = AuditPreset.of(ctx.preset),
                skippedStages = ctx.skipped.map { it.storedName },
                usedNativeProber = ctx.usesNativeProber,
                stages = ctx.timings.map { AuditStage(it.id.storedName, it.startedAt, it.finishedAt, it.hostsAdded) },
                tools = ctx.commands
                    .mapNotNull { executed -> executed.stage.tool?.let { it to executed.command.first() } }
                    .distinct()
                    .map { (tool, exec) -> installer.identify(tool, exec) },
                commands = ScanCheckpoint.commandsOf(ctx, secrets),
                customCommands = maskedCommands(customCommands(), hidden),
                takeoverRules = ctx.takeoverRules?.let(AuditRules::of),
                profile = trail.profile,
                authorization = trail.authorization,
                window = trail.window,
                resumptions = trail.resumptions,
                previous = previous?.let(store::linkTo),
            ),
        )
    }
}

/** Forma gravada dos comandos do usuário, que [ScanReplayer] compara com os atuais. */
internal fun maskedCommands(commands: Map<ScanStage, String>, secrets: List<String>): Map<String, List<String>> =
    commands.entries.sortedBy { it.key }.associate { (stage, command) -> stage.storedName to maskCommand(tokenizeCommand(command), secrets) }
