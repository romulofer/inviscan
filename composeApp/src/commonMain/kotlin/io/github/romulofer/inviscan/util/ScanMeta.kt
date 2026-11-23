package io.github.romulofer.inviscan.util

import io.github.romulofer.inviscan.model.ProgramProfile
import io.github.romulofer.inviscan.model.ScanStage
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * Metadados gravados em `meta.json` na pasta do scan.
 *
 * Registra o perfil usado só pelos **nomes** dos cabeçalhos: nenhum valor
 * (sensível ou não) é gravado.
 */
fun buildScanMeta(
    domain: String,
    presetId: String,
    startedAt: LocalDateTime,
    finishedAt: LocalDateTime,
    stages: Set<ScanStage>,
    profile: ProgramProfile? = null,
    usedProber: Boolean = false,
    skippedStages: List<String> = emptyList(),
): JsonObject = buildJsonObject {
    put("domain", domain)
    put("preset", presetId)
    put("startedAt", startedAt.toString())
    put("finishedAt", finishedAt.toString())
    putJsonArray("stages") { ScanStage.entries.filter { it in stages }.forEach { add(JsonPrimitive(it.storedName)) } }
    putJsonArray("skippedStages") { skippedStages.forEach { add(JsonPrimitive(it)) } }
    put("usedNativeProber", usedProber)
    if (profile == null) {
        put("profile", JsonNull)
    } else {
        put("profile", buildJsonObject {
            put("id", profile.id)
            put("name", profile.name)
            put("platform", profile.platform.id)
            putJsonArray("headerNames") {
                profile.headers.map { it.name.trim() }.filter { it.isNotEmpty() }.forEach { add(JsonPrimitive(it)) }
            }
            put("userAgentSet", !profile.userAgent.isNullOrEmpty())
            put("applyHeadersToScreenshots", profile.applyHeadersToScreenshots)
            put("rateLimit", buildJsonObject {
                put("requestsPerSecond", profile.rateLimit.requestsPerSecond)
                put("concurrency", profile.rateLimit.concurrency)
            })
            put("scope", buildJsonObject {
                put("include", JsonArray(profile.scope.include.map(::JsonPrimitive)))
                put("exclude", JsonArray(profile.scope.exclude.map(::JsonPrimitive)))
            })
        })
    }
}

/** JSON legível, como o `JsonEncoder.withIndent('  ')` do app Flutter. */
@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
val prettyJson = Json { prettyPrint = true; prettyPrintIndent = "  " }
