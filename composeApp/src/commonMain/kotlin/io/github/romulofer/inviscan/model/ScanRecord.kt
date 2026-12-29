package io.github.romulofer.inviscan.model

import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

object ScanStatus {
    const val SUCCESS = "success"

    /** Em andamento, ou cortado pelo fechamento do app e ainda não marcado como [INTERRUPTED]. */
    const val RUNNING = "running"

    /** Cancelado, cortado ou com falha: pode ser retomado. */
    const val INTERRUPTED = "interrupted"
}

@Serializable
data class ScanRecord(
    val id: String,
    val domain: String,
    val startedAt: LocalDateTime,
    val finishedAt: LocalDateTime? = null,
    val subdomainsFound: Int = 0,
    /** Um dos valores de [ScanStatus]. */
    val status: String = ScanStatus.SUCCESS,
    val outputDir: String? = null,
    /**
     * Preset usado no scan (`passive`, `quick`, `complete`, `discreet`,
     * `custom`). Nulo em registros anteriores aos presets.
     */
    val preset: String? = null,
    /** Contagens da tabela de hosts. Nulas em registros anteriores ao `hosts.json`. */
    val hostCount: Int? = null,
    val activeCount: Int? = null,
    val findingCount: Int? = null,
    /** 1: só arquivos de texto; 2: a pasta do scan tem `hosts.json`. */
    val schemaVersion: Int = 1,
    /** sha256 do `audit.json` deste scan. Nulo em registros anteriores à auditoria. */
    val auditSha256: String? = null,
) {
    companion object {
        const val CURRENT_SCHEMA = 2

        private val json = Json { ignoreUnknownKeys = true; explicitNulls = true }

        fun listFromJson(text: String): List<ScanRecord> =
            if (text.isBlank()) emptyList() else json.decodeFromString(text)

        fun listToJson(items: List<ScanRecord>): String = json.encodeToString(items)
    }
}
