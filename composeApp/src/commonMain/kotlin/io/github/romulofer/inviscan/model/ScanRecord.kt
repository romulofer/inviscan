package io.github.romulofer.inviscan.model

import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class ScanRecord(
    val id: String,
    val domain: String,
    val startedAt: LocalDateTime,
    val finishedAt: LocalDateTime? = null,
    val subdomainsFound: Int = 0,
    val status: String = "success",
    val outputDir: String? = null,
    /**
     * Preset usado no scan (`passive`, `quick`, `complete`, `discreet`,
     * `custom`). Nulo em registros anteriores aos presets.
     */
    val preset: String? = null,
) {
    companion object {
        private val json = Json { ignoreUnknownKeys = true; explicitNulls = true }

        fun listFromJson(text: String): List<ScanRecord> =
            if (text.isBlank()) emptyList() else json.decodeFromString(text)

        fun listToJson(items: List<ScanRecord>): String = json.encodeToString(items)
    }
}
