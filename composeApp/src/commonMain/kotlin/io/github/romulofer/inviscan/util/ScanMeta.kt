package io.github.romulofer.inviscan.util

import io.github.romulofer.inviscan.model.ProgramProfile
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.service.pipeline.StageTiming
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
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
    stages: List<StageTiming>,
    profile: ProgramProfile? = null,
    usedProber: Boolean = false,
    skippedStages: List<String> = emptyList(),
): JsonObject = buildJsonObject {
    put("domain", domain)
    put("preset", presetId)
    put("startedAt", startedAt.toString())
    put("finishedAt", finishedAt.toString())
    putJsonArray("stages") {
        for (stage in stages) add(buildJsonObject {
            put("id", stage.id.storedName)
            put("startedAt", stage.startedAt.toString())
            put("finishedAt", stage.finishedAt.toString())
            put("status", "done")
            put("hostsAdded", stage.hostsAdded)
        })
    }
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

/**
 * Tempos das etapas gravados em [metaJson]. Ignora o que não reconhece: scans
 * antigos têm só os nomes das etapas, e versões futuras podem ter outras.
 */
fun parseStageTimings(metaJson: String): List<StageTiming> {
    val stages = metaObject(metaJson)?.get("stages") as? JsonArray
    return stages.orEmpty().mapNotNull { (it as? JsonObject)?.let(::parseStageTiming) }
}

/** O que o perfil aplicou a um scan, segundo o `meta.json`. */
data class AppliedProfile(val name: String, val include: List<String>, val exclude: List<String>)

/** Perfil gravado em [metaJson], ou `null` se o scan rodou sem perfil. */
fun parseAppliedProfile(metaJson: String): AppliedProfile? {
    val profile = metaObject(metaJson)?.get("profile") as? JsonObject ?: return null
    val scope = profile["scope"] as? JsonObject
    return AppliedProfile(
        name = (profile["name"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
        include = strings(scope?.get("include")),
        exclude = strings(scope?.get("exclude")),
    )
}

/** Etapas do preset que não rodaram por causa do perfil. */
fun parseSkippedStages(metaJson: String): List<String> = strings(metaObject(metaJson)?.get("skippedStages"))

private fun metaObject(metaJson: String): JsonObject? = try {
    Json.parseToJsonElement(metaJson) as? JsonObject
} catch (_: SerializationException) {
    null
}

private fun strings(element: JsonElement?): List<String> =
    (element as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }

private fun parseStageTiming(json: JsonObject): StageTiming? {
    fun field(name: String) = (json[name] as? JsonPrimitive)?.contentOrNull
    return StageTiming(
        id = field("id")?.let(ScanStage::fromName) ?: return null,
        startedAt = field("startedAt")?.let(LocalDateTime.Formats.ISO::parseOrNull) ?: return null,
        finishedAt = field("finishedAt")?.let(LocalDateTime.Formats.ISO::parseOrNull) ?: return null,
        hostsAdded = field("hostsAdded")?.toIntOrNull() ?: 0,
    )
}

/** JSON legível, como o `JsonEncoder.withIndent('  ')` do app Flutter. */
@OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
val prettyJson = Json { prettyPrint = true; prettyPrintIndent = "  " }
