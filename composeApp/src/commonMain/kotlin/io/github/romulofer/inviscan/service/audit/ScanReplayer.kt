package io.github.romulofer.inviscan.service.audit

import io.github.romulofer.inviscan.AppInfo
import io.github.romulofer.inviscan.model.AuditPreset
import io.github.romulofer.inviscan.model.AuditProfile
import io.github.romulofer.inviscan.model.AuditRecord
import io.github.romulofer.inviscan.model.AuditRules
import io.github.romulofer.inviscan.model.AuditTool
import io.github.romulofer.inviscan.model.ScanPreset
import io.github.romulofer.inviscan.model.ScanRecord
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.platform.FileSystem
import io.github.romulofer.inviscan.repository.ProfileRepository
import io.github.romulofer.inviscan.service.ScanRequest
import io.github.romulofer.inviscan.service.ToolInstaller
import io.github.romulofer.inviscan.service.pipeline.usesNativeProber
import io.github.romulofer.inviscan.service.takeover.TakeoverRules
import io.github.romulofer.inviscan.util.secretValues

/** O que mudou desde o scan original e pode fazer a repetição dar outro resultado. */
sealed interface ReplayDifference {
    data class App(val before: String, val now: String) : ReplayDifference

    /** Versão nula: desconhecida. */
    data class Tool(val name: String, val before: String?, val now: String?) : ReplayDifference

    data class Profile(val name: String) : ReplayDifference

    data class Command(val stage: ScanStage) : ReplayDifference

    /** Fontes passivas consultadas antes e as que seriam agora, pelo que está ligado nas Configurações. */
    data class Sources(val before: List<ScanStage>, val now: List<ScanStage>) : ReplayDifference

    /** Regras de subdomínio abandonado. */
    data class Rules(val before: AuditRules, val now: AuditRules) : ReplayDifference

    /** Quem verifica os hosts ativos: o prober nativo ou o httprobe. */
    data class Liveness(val wasNative: Boolean) : ReplayDifference
}

sealed interface ReplayPlan {
    /** [request] sai sem autorização: quem chama precisa pedir uma nova. */
    class Ready(val request: ScanRequest, val differences: List<ReplayDifference>) : ReplayPlan

    /** Sem o perfil não há escopo nem limite de taxa: a repetição não seria o mesmo scan. */
    class ProfileMissing(val name: String) : ReplayPlan

    /** O registro sumiu, foi alterado ou é de outra versão do app. */
    data object Unreadable : ReplayPlan
}

/**
 * Remonta a configuração de um scan a partir do `audit.json`.
 *
 * O perfil é o **atual**, não o gravado: o escopo do programa pode ter encolhido, e
 * repetir o antigo atingiria alvos hoje proibidos. O que mudou vira aviso.
 */
class ScanReplayer(
    private val fs: FileSystem,
    private val installer: ToolInstaller,
    private val profiles: ProfileRepository,
    private val customCommands: () -> Map<ScanStage, String>,
    private val secrets: () -> List<String>,
    private val prefersHttprobe: () -> Boolean = { false },
    private val enabledSources: () -> Set<ScanStage> = { emptySet() },
    private val takeoverRules: () -> TakeoverRules = { TakeoverRules.bundled },
) {
    private val store = AuditStore(fs)

    /** Bloqueante. */
    fun plan(scan: ScanRecord): ReplayPlan {
        val audit = (store.read(scan) as? AuditRead.Valid)?.audit ?: return ReplayPlan.Unreadable
        val preset = presetOf(audit.preset) ?: return ReplayPlan.Unreadable
        val profile = audit.profile?.let { profiles.getById(it.id) ?: return ReplayPlan.ProfileMissing(it.name) }
        val differences = buildList {
            if (audit.appVersion != AppInfo.VERSION) add(ReplayDifference.App(audit.appVersion, AppInfo.VERSION))
            addAll(toolDifferences(audit))
            if (profile != null && AuditProfile.of(profile).copy(name = "") != audit.profile.copy(name = "")) {
                add(ReplayDifference.Profile(profile.name))
            }
            val hidden = secrets() + secretValues(profile?.headers.orEmpty())
            val current = maskedCommands(customCommands(), hidden)
            preset.stages.filter { current[it.storedName] != audit.customCommands[it.storedName] }
                .mapTo(this) { ReplayDifference.Command(it) }
            val sourcesBefore = ScanStage.Sources.filter { it.storedName in audit.preset.stages }
            val sourcesNow = preset.withSources(enabledSources()).stages.filter { it.isSource }.sorted()
            if (sourcesBefore != sourcesNow) add(ReplayDifference.Sources(sourcesBefore, sourcesNow))
            val rulesNow = AuditRules.of(takeoverRules())
            if (audit.takeoverRules != null && audit.takeoverRules != rulesNow) add(ReplayDifference.Rules(audit.takeoverRules, rulesNow))
            if (ScanStage.Httprobe in preset.stages && usesNativeProber(preset.stages, profile, prefersHttprobe()) != audit.usedNativeProber) {
                add(ReplayDifference.Liveness(audit.usedNativeProber))
            }
        }
        return ReplayPlan.Ready(ScanRequest(audit.domain, preset, profile?.id), differences)
    }

    /** Preset gravado, ou `null` se ele tem etapas que esta versão do app não conhece. */
    private fun presetOf(saved: AuditPreset): ScanPreset? {
        val stages = saved.stages.map { ScanStage.fromName(it) ?: return null }.toSet()
        // As fontes de um preset pronto vêm das Configurações, não dele.
        // O preset de mesmo nome pode ter mudado numa atualização: valem as etapas gravadas.
        return ScanPreset.byId(saved.id)?.takeIf { it.stages == stages.filterNot(ScanStage::isSource).toSet() && it.httprobeConcurrency == saved.httprobeConcurrency }
            ?: ScanPreset.custom(stages).copy(httprobeConcurrency = saved.httprobeConcurrency)
    }

    private fun toolDifferences(audit: AuditRecord): List<ReplayDifference> = audit.tools.mapNotNull { before ->
        // Executável resolvido pelo sistema (PATH): não há o que comparar.
        if (before.sha256 == null) return@mapNotNull null
        val exec = audit.commands.firstOrNull { ScanStage.fromName(it.stage)?.tool == before.name }?.command?.firstOrNull()
        val now = installer.current(before.name, exec ?: before.name)
        ReplayDifference.Tool(before.name, before.version, now.version).takeUnless { sameTool(before, now) }
    }

    private fun sameTool(a: AuditTool, b: AuditTool): Boolean =
        if (a.sha256 != null && b.sha256 != null) a.sha256 == b.sha256 else a.version != null && a.version == b.version
}
