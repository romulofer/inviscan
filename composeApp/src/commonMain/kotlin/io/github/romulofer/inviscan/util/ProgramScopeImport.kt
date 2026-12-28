package io.github.romulofer.inviscan.util

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

enum class ScopeSide { Include, Exclude }

enum class ScopeRowNote {
    /** Não é host, curinga, IPv4 ou CIDR (app de loja, código-fonte, hardware...). Não vira regra. */
    Unsupported,

    /** O programa cita só um caminho ou porta, mas a regra vale para o host inteiro. */
    PartOfHost,
}

/** Uma entrada do escopo de um programa, para o usuário conferir antes de virar regra. */
data class ScopeImportRow(
    /** Texto original. */
    val entry: String,
    /** Regra correspondente; nula se [note] for [ScopeRowNote.Unsupported]. */
    val pattern: String?,
    val side: ScopeSide,
    val note: ScopeRowNote? = null,
    /**
     * Na dúvida, o padrão é o lado seguro: uma parte de um host não coloca o host
     * inteiro no escopo, mas o tira dele.
     */
    val accepted: Boolean = pattern != null && !(note == ScopeRowNote.PartOfHost && side == ScopeSide.Include),
)

/** Tipos de ativo do HackerOne e do Bugcrowd que não são hosts, mesmo quando a entrada é uma URL. */
private val nonHostTypes = setOf(
    "source_code", "google_play_app_id", "apple_store_app_id", "windows_app_store_app_id", "testflight",
    "other_apk", "other_ipa", "downloadable_executables", "hardware", "smart_contract", "ai_model",
    "android", "ios", "iot", "collection",
)

private val entryNames = listOf("asset_identifier", "identifier", "uri", "target", "asset", "scope", "domain")
private val typeNames = listOf("asset_type", "category", "type")
private val sideNames = listOf("eligible_for_submission", "in_scope", "inscope")

/** Chaves de objeto que são entradas de escopo. O nome só vale como entrada se uma delas existir, mesmo vazia. */
private val jsonEntryNames = listOf("asset_identifier", "identifier", "uri", "target")

/**
 * Lê o escopo exportado de um programa: o CSV e o JSON da API do HackerOne, o
 * JSON do Bugcrowd ou uma lista simples, uma entrada por linha.
 *
 * Entradas sem indicação de lado ficam dentro do escopo. No HackerOne, um ativo
 * que não aceita relatórios (`eligible_for_submission`) está fora do escopo.
 */
fun parseProgramScope(text: String): List<ScopeImportRow> {
    val clean = text.trim().removePrefix("\uFEFF")
    val rows = if (clean.startsWith("{") || clean.startsWith("[")) jsonRows(clean) else csvRows(clean)
    // A mesma regra pode vir de várias entradas: fica a que vale para o host inteiro.
    return rows.groupBy { it.side to (it.pattern ?: it.entry) }.values.map { same -> same.firstOrNull { it.note == null } ?: same.first() }
}

/** Acrescenta [patterns] ao texto de um campo de escopo, sem repetir os que já estão lá. */
fun appendScope(text: String, patterns: List<String>): String {
    val known = parseScopeText(text).valid.toSet()
    return (listOf(text.trim()).filter { it.isNotEmpty() } + patterns.filter { it !in known }).joinToString("\n")
}

/** Uma linha por regra: há programas que juntam vários hosts numa entrada, separados por vírgula. */
private fun scopeRows(entry: String, type: String?, side: ScopeSide): List<ScopeImportRow> {
    val parts = entry.split(',').filter { it.isNotBlank() }.map { scopeRow(it, type, side) }
    return if (parts.size > 1 && parts.all { it.pattern != null }) parts else listOf(scopeRow(entry, type, side))
}

private fun scopeRow(entry: String, type: String?, side: ScopeSide): ScopeImportRow {
    val clean = entry.trim()
    val pattern = clean.lowercase().takeIf { type?.lowercase() !in nonHostTypes && isValidScopePattern(it) }
        ?.let { if (cidrRegex.matches(it)) it else hostOf(it) }
        // Uma palavra solta é nome de produto, não host.
        ?.takeIf { '.' in it }
        ?: return ScopeImportRow(clean, null, side, ScopeRowNote.Unsupported)
    val rest = clean.lowercase().substringAfter(pattern).removePrefix(":443").removePrefix(":80")
    return ScopeImportRow(clean, pattern, side, ScopeRowNote.PartOfHost.takeIf { rest.trim('/', '*').isNotEmpty() })
}

private fun sideOf(value: String?): ScopeSide? = when (value?.trim()?.lowercase()) {
    "true", "yes", "1" -> ScopeSide.Include
    "false", "no", "0" -> ScopeSide.Exclude
    else -> null
}

private fun csvRows(text: String): List<ScopeImportRow> {
    val rows = parseCsv(text).filterNot { it[0].trimStart().startsWith("#") }
    if (rows.isEmpty()) return emptyList()
    val header = rows[0].map { it.trim().lowercase() }
    fun column(names: List<String>) = names.firstNotNullOfOrNull { name -> header.indexOf(name).takeIf { it >= 0 } }

    val entryColumn = column(entryNames)
        ?: return rows.filter { it[0].isNotBlank() }.flatMap { scopeRows(it[0], null, ScopeSide.Include) }
    val typeColumn = column(typeNames)
    val sideColumn = column(sideNames)
    return rows.drop(1).flatMap { row ->
        fun cell(index: Int?) = index?.let(row::getOrNull)
        cell(entryColumn)?.takeIf { it.isNotBlank() }
            ?.let { scopeRows(it, cell(typeColumn), sideOf(cell(sideColumn)) ?: ScopeSide.Include) }
            .orEmpty()
    }
}

private fun jsonRows(text: String): List<ScopeImportRow> {
    val root = try {
        Json.parseToJsonElement(text)
    } catch (_: SerializationException) {
        return emptyList()
    }
    return buildList { collectRows(root, ScopeSide.Include, this) }
}

/** Percorre [element]; o lado definido por um grupo vale para tudo o que está dentro dele. */
private fun collectRows(element: JsonElement, inherited: ScopeSide, out: MutableList<ScopeImportRow>) {
    when (element) {
        is JsonArray -> element.forEach { collectRows(it, inherited, out) }
        is JsonPrimitive -> Unit
        is JsonObject -> {
            fun text(name: String) = (element[name] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
            val side = sideOf(text("eligible_for_submission") ?: text("inScope") ?: text("in_scope")) ?: inherited
            if (jsonEntryNames.any { element[it] is JsonPrimitive }) {
                val type = typeNames.firstNotNullOfOrNull(::text)
                val candidates = (jsonEntryNames + "name").mapNotNull(::text).map { scopeRows(it, type, side) }
                out += candidates.firstOrNull { rows -> rows.any { it.pattern != null } } ?: candidates.firstOrNull().orEmpty()
                return
            }
            for ((key, value) in element) {
                val childSide = when (key) {
                    "in_scope" -> ScopeSide.Include
                    "out_of_scope" -> ScopeSide.Exclude
                    else -> side
                }
                collectRows(value, childSide, out)
            }
        }
    }
}
