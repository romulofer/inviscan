package io.github.romulofer.inviscan.model

import io.github.romulofer.inviscan.service.takeover.TakeoverRules
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.Serializable

/**
 * O que um scan fez e com que configuração, gravado em `audit.json` na pasta dele.
 * Não guarda valores de cabeçalho, segredos nem corpos de resposta.
 */
@Serializable
data class AuditRecord(
    val formatVersion: Int = CURRENT_FORMAT,
    val scanId: String,
    val domain: String,
    val startedAt: LocalDateTime,
    val finishedAt: LocalDateTime,
    val appVersion: String,
    val platform: String,
    val preset: AuditPreset,
    /** Etapas do preset que não rodaram por causa do perfil. */
    val skippedStages: List<String> = emptyList(),
    val usedNativeProber: Boolean = false,
    val stages: List<AuditStage> = emptyList(),
    val tools: List<AuditTool> = emptyList(),
    val commands: List<AuditCommand> = emptyList(),
    /** Comandos que o usuário trocou nas Configurações, por etapa. As demais usaram o padrão do app. */
    val customCommands: Map<String, List<String>> = emptyMap(),
    /** Regras de subdomínio abandonado. Nulo em scans sem respostas de DNS. */
    val takeoverRules: AuditRules? = null,
    /** O perfil no início do scan; ver também [resumptions]. Nulo quando o scan rodou sem perfil. */
    val profile: AuditProfile? = null,
    /** Nulo em scans que não pedem autorização. */
    val authorization: AuthorizationAck? = null,
    /** Nulo se só a janela do perfil, se houver, decidiu o horário. */
    val window: AuditWindow? = null,
    /** Vezes em que o scan foi interrompido e continuado. */
    val resumptions: List<AuditResumption> = emptyList(),
    val files: List<AuditFile> = emptyList(),
    /** Scan anterior do mesmo domínio; nulo no primeiro. */
    val previous: AuditLink? = null,
) {
    companion object {
        const val CURRENT_FORMAT = 1
    }
}

@Serializable
data class AuditPreset(val id: String, val stages: List<String>, val httprobeConcurrency: Int? = null) {
    companion object {
        fun of(preset: ScanPreset) = AuditPreset(preset.id, preset.stages.sorted().map { it.storedName }, preset.httprobeConcurrency)
    }
}

/** Continuação de um scan interrompido. */
@Serializable
data class AuditResumption(
    val resumedAt: LocalDateTime,
    /** Etapas que já tinham terminado e não rodaram de novo. */
    val completedStages: List<String>,
    /** O que o perfil aplicava daí em diante. */
    val profile: AuditProfile? = null,
    /** Nulo se só faltavam etapas passivas. */
    val authorization: AuthorizationAck? = null,
    /** Como em [AuditRecord.window]. */
    val window: AuditWindow? = null,
)

@Serializable
data class AuditStage(val id: String, val startedAt: LocalDateTime, val finishedAt: LocalDateTime, val hostsAdded: Int)

@Serializable
data class AuditTool(
    val name: String,
    /** Nula se o app não sabe de qual versão veio este executável. */
    val version: String? = null,
    /** Nulo se o executável foi resolvido pelo sistema (PATH). */
    val sha256: String? = null,
)

/** Conjunto de regras em vigor. [sha256] só existe se o usuário importou o dele. */
@Serializable
data class AuditRules(val version: String, val sha256: String? = null) {
    companion object {
        fun of(rules: TakeoverRules) = AuditRules(rules.version, rules.sha256)
    }
}

/** Um comando executado, ou `GET` e a URL de uma consulta feita pelo próprio app. */
@Serializable
data class AuditCommand(val stage: String, val command: List<String>)

/** O que o perfil aplicava no momento do scan. Dos cabeçalhos, só os nomes. */
@Serializable
data class AuditProfile(
    val id: String,
    val name: String,
    val headerNames: List<String>,
    val userAgentSet: Boolean,
    val applyHeadersToScreenshots: Boolean,
    val scope: ScopeRules,
    val rateLimit: RateLimit,
    val window: MaintenanceWindow? = null,
) {
    companion object {
        fun of(profile: ProgramProfile) = AuditProfile(
            id = profile.id,
            name = profile.name,
            headerNames = profile.headers.map { it.name.trim() }.filter { it.isNotEmpty() },
            userAgentSet = !profile.userAgent.isNullOrEmpty(),
            applyHeadersToScreenshots = profile.applyHeadersToScreenshots,
            scope = profile.scope,
            rateLimit = profile.rateLimit,
            window = profile.window,
        )
    }
}

/** Confirmação dada no diálogo de autorização. */
@Serializable
data class AuthorizationAck(
    /** Frase aceita, no idioma em que foi mostrada. */
    val text: String,
    val acceptedAt: LocalDateTime,
    val textVersion: Int = TEXT_VERSION,
) {
    companion object {
        /** Aumente quando a frase de confirmação mudar em qualquer idioma. */
        const val TEXT_VERSION = 1
    }
}

/** [path] é relativo à pasta do scan, sempre com `/`. */
@Serializable
data class AuditFile(val path: String, val sha256: String)

/** Aponta para o `audit.json` de outro scan. [folder] é o nome da pasta dele, vizinha à deste scan. */
@Serializable
data class AuditLink(val scanId: String, val folder: String, val sha256: String)
