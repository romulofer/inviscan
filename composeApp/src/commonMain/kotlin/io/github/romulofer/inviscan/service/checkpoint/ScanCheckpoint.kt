package io.github.romulofer.inviscan.service.checkpoint

import io.github.romulofer.inviscan.model.AuditCommand
import io.github.romulofer.inviscan.model.AuditPreset
import io.github.romulofer.inviscan.model.AuditProfile
import io.github.romulofer.inviscan.model.AuditResumption
import io.github.romulofer.inviscan.model.AuditStage
import io.github.romulofer.inviscan.model.AuditWindow
import io.github.romulofer.inviscan.model.AuthorizationAck
import io.github.romulofer.inviscan.model.DnsInfo
import io.github.romulofer.inviscan.model.Finding
import io.github.romulofer.inviscan.model.NetworkInfo
import io.github.romulofer.inviscan.model.ScanPreset
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.service.audit.ExecutedCommand
import io.github.romulofer.inviscan.service.audit.ScanTrail
import io.github.romulofer.inviscan.service.dns.Wildcard
import io.github.romulofer.inviscan.service.pipeline.ScanContext
import io.github.romulofer.inviscan.service.pipeline.StageTiming
import io.github.romulofer.inviscan.service.probe.ProbeResult
import io.github.romulofer.inviscan.util.maskCommand
import io.github.romulofer.inviscan.util.secretValues
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.Serializable

/**
 * Tudo o que um scan descobriu até o fim da última etapa completa. O que uma etapa interrompida
 * achou pela metade não entra: ela roda de novo. Não guarda segredos.
 */
@Serializable
data class ScanCheckpoint(
    val formatVersion: Int,
    val scanId: String,
    val domain: String,
    val startedAt: LocalDateTime,
    /** Etapas em vigor, já com as fontes que estavam ligadas. */
    val preset: AuditPreset,
    val prefersHttprobe: Boolean = false,
    /** O que o perfil aplicava no início. Ao retomar, vale o atual. */
    val profile: AuditProfile? = null,
    val authorization: AuthorizationAck? = null,
    val window: AuditWindow? = null,
    val resumptions: List<AuditResumption> = emptyList(),
    /** Etapas terminadas, em ordem. */
    val stages: List<AuditStage> = emptyList(),
    /** Inclusive os da etapa interrompida, para a auditoria. */
    val commands: List<AuditCommand> = emptyList(),
    val subdomains: List<String> = emptyList(),
    val sources: Map<String, Set<String>> = emptyMap(),
    val dns: Map<String, DnsInfo> = emptyMap(),
    val unresolvedCandidates: List<String> = emptyList(),
    val wildcards: List<Wildcard> = emptyList(),
    val networks: Map<String, List<NetworkInfo>> = emptyMap(),
    val findings: Map<String, List<Finding>> = emptyMap(),
    val active: List<String> = emptyList(),
    val probes: List<ProbeResult> = emptyList(),
    /** [ProbeResult.iconUrl] por [ProbeResult.url]: o resultado gravado não o inclui. */
    val icons: Map<String, String> = emptyMap(),
    val favicons: Map<String, Int> = emptyMap(),
    val ports: Map<String, List<Int>> = emptyMap(),
    val extraTech: Map<String, List<String>> = emptyMap(),
    val toolOutput: Map<String, String> = emptyMap(),
    /** Pasta do scan, se os resultados já foram gravados. */
    val scanDir: String? = null,
) {
    /** Etapas terminadas que esta versão do app conhece. */
    val done: Set<ScanStage> get() = stages.mapNotNullTo(linkedSetOf()) { ScanStage.fromName(it.id) }

    /** Devolve a [ctx], recém-criado, o que já tinha sido descoberto. */
    fun restoreTo(ctx: ScanContext) {
        stages.mapNotNullTo(ctx.timings) { saved ->
            ScanStage.fromName(saved.id)?.let { StageTiming(it, saved.startedAt, saved.finishedAt, saved.hostsAdded) }
        }
        commands.mapNotNullTo(ctx.commands) { saved -> ScanStage.fromName(saved.stage)?.let { ExecutedCommand(it, saved.command) } }
        ctx.subdomains += subdomains
        ctx.sources += sources
        ctx.dns = dns
        ctx.unresolvedCandidates = unresolvedCandidates
        ctx.wildcards = wildcards
        ctx.networks = networks
        ctx.findings += findings
        ctx.active += active
        ctx.probes = probes.map { it.copy(iconUrl = icons[it.url]) }
        ctx.favicons = favicons
        ctx.ports = ports
        ctx.extraTech += extraTech
        ctx.toolOutput += toolOutput
        ctx.scanDir = scanDir
    }

    companion object {
        const val CURRENT_FORMAT = 1

        /** Retrato de [ctx]. [secrets] são mascarados nos comandos, além dos segredos do perfil. */
        fun of(ctx: ScanContext, trail: ScanTrail, secrets: List<String>) = ScanCheckpoint(
            formatVersion = CURRENT_FORMAT,
            scanId = trail.scanId,
            domain = ctx.domain,
            startedAt = ctx.startedAt,
            preset = AuditPreset.of(ctx.preset),
            prefersHttprobe = ctx.prefersHttprobe,
            profile = trail.profile,
            authorization = trail.authorization,
            window = trail.window,
            resumptions = trail.resumptions,
            stages = ctx.timings.map { AuditStage(it.id.storedName, it.startedAt, it.finishedAt, it.hostsAdded) },
            commands = commandsOf(ctx, secrets),
            subdomains = ctx.subdomains.toList(),
            sources = ctx.sources.mapValues { (_, hosts) -> hosts.toSet() },
            dns = ctx.dns,
            unresolvedCandidates = ctx.unresolvedCandidates,
            wildcards = ctx.wildcards,
            networks = ctx.networks,
            findings = ctx.findings.toMap(),
            active = ctx.active.toList(),
            probes = ctx.probes,
            icons = ctx.probes.mapNotNull { probe -> probe.iconUrl?.let { probe.url to it } }.toMap(),
            favicons = ctx.favicons,
            ports = ctx.ports,
            extraTech = ctx.extraTech.toMap(),
            toolOutput = ctx.toolOutput.toMap(),
            scanDir = ctx.scanDir,
        )

        fun commandsOf(ctx: ScanContext, secrets: List<String>): List<AuditCommand> {
            val hidden = secrets + secretValues(ctx.profile?.headers.orEmpty())
            return ctx.commands.map { AuditCommand(it.stage.storedName, maskCommand(it.command, hidden)) }
        }
    }
}

/** Preset gravado, ou `null` se ele tem etapas que esta versão do app não conhece. */
fun AuditPreset.toPreset(): ScanPreset? {
    val known = stages.map { ScanStage.fromName(it) ?: return null }.toSet()
    return ScanPreset.byId(id)?.takeIf { it.stages == known && it.httprobeConcurrency == httprobeConcurrency }
        ?: ScanPreset.custom(known).copy(id = id, stages = known, httprobeConcurrency = httprobeConcurrency)
}
