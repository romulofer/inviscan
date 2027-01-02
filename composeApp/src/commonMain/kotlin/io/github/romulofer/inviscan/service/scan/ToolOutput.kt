package io.github.romulofer.inviscan.service.scan

import io.github.romulofer.inviscan.model.Finding
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.model.Severity
import io.github.romulofer.inviscan.service.probe.ProbeResult
import io.github.romulofer.inviscan.util.hostOf
import io.github.romulofer.inviscan.util.redactSecrets
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/** O que uma ferramenta achou. [raw] é a saída a guardar na pasta do scan, uma linha JSON por item e sem segredos. */
class ToolOutput<T>(val items: List<T>, val raw: String)

data class OpenPort(val address: String, val port: Int)

/** Tecnologias e achados que o nuclei atribuiu a [host]. */
data class NucleiResult(val host: String, val tech: List<String> = emptyList(), val finding: Finding? = null)

/** Linhas que não são JSON são ignoradas: as ferramentas podem misturar avisos à saída. */
private fun jsonLines(lines: List<String>): List<JsonObject> = lines.mapNotNull { line ->
    try {
        Json.parseToJsonElement(line) as? JsonObject
    } catch (_: SerializationException) {
        null
    }
}

private fun rawOf(objects: List<JsonObject>, secrets: List<String>): String =
    objects.joinToString("") { "${redacted(it, secrets)}\n" }

/** Mascara os textos antes de voltarem a ser JSON: escapado, um segredo com aspas passaria despercebido. */
private fun redacted(element: JsonElement, secrets: List<String>): JsonElement = when (element) {
    is JsonObject -> JsonObject(element.mapValues { (_, value) -> redacted(value, secrets) })
    is JsonArray -> JsonArray(element.map { redacted(it, secrets) })
    is JsonPrimitive -> if (element.isString) JsonPrimitive(redactSecrets(element.content, secrets)) else element
}

private fun JsonObject.text(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
private fun JsonObject.number(name: String): Int? = (this[name] as? JsonPrimitive)?.intOrNull
private fun JsonObject.texts(name: String): List<String> =
    (this[name] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }

fun parseNaabu(lines: List<String>, secrets: List<String> = emptyList()): ToolOutput<OpenPort> {
    val objects = jsonLines(lines)
    val ports = objects.mapNotNull { json -> OpenPort(json.text("ip") ?: return@mapNotNull null, json.number("port") ?: return@mapNotNull null) }
    return ToolOutput(ports.distinct(), rawOf(objects, secrets))
}

/** Um resultado por URL que respondeu. */
fun parseHttpx(lines: List<String>, secrets: List<String> = emptyList()): ToolOutput<ProbeResult> {
    val objects = jsonLines(lines).map { json ->
        // Os parâmetros de um redirecionamento podem trazer tokens de sessão.
        val location = json.text("location")?.substringBefore('?')?.substringBefore('#')
        if (location == null) json else JsonObject(json + ("location" to JsonPrimitive(location)))
    }
    fun clean(text: String) = redactSecrets(text, secrets)
    val results = objects.mapNotNull { json ->
        val url = json.text("url")?.trimEnd('/') ?: return@mapNotNull null
        ProbeResult(
            host = hostOf(url),
            url = url,
            statusCode = json.number("status_code") ?: return@mapNotNull null,
            finalUrl = "$url/",
            title = json.text("title")?.let(::clean),
            server = json.text("webserver")?.let(::clean),
            contentType = json.text("content_type")?.let(::clean),
            tech = json.texts("tech").map { clean(techLabel(it)) },
        )
    }
    return ToolOutput(results.distinctBy { it.url }, rawOf(objects, secrets))
}

/** `Nginx:1.25.3` vira `Nginx/1.25.3`, como nas tecnologias que o app reconhece. */
private fun techLabel(value: String): String {
    val version = value.substringAfterLast(':', "")
    return if (version.firstOrNull()?.isDigit() == true) "${value.substringBeforeLast(':')}/$version" else value
}

/**
 * Resultados informativos de templates `tech` viram tecnologias; os demais, achados. Os que só
 * diferem no que casou, como cada cabeçalho de segurança ausente, viram um único achado.
 *
 * A saída guardada perde o comando curl, que contém os cabeçalhos do perfil, o caminho local do
 * template e, fora das tecnologias, os valores extraídos, que podem ser credenciais do alvo.
 */
fun parseNuclei(lines: List<String>, secrets: List<String> = emptyList()): ToolOutput<NucleiResult> {
    val objects = jsonLines(lines).map { json ->
        val dropped = setOfNotNull("curl-command", "template-path", "request", "response", "extracted-results".takeUnless { isTech(json) })
        JsonObject(json.filterKeys { it !in dropped })
    }
    fun clean(text: String) = redactSecrets(text, secrets)
    val (tech, others) = objects.filter { hostOfResult(it) != null }.partition(::isTech)
    val technologies = tech.mapNotNull { json ->
        val name = json.text("matcher-name") ?: (json["info"] as? JsonObject)?.text("name")?.replace(detectionSuffix, "")
        name?.trim()?.ifEmpty { null }?.let { NucleiResult(checkNotNull(hostOfResult(json)), tech = listOf(clean(it))) }
    }
    val findings = others.groupBy { it.text("template-id") to it.text("matched-at") }.values.map { same ->
        val json = same.first()
        val info = json["info"] as? JsonObject
        val matchers = same.mapNotNull { it.text("matcher-name") }.distinct().sorted()
        val evidence = "${info?.text("name") ?: json.text("template-id")} [${json.text("template-id")}] ${json.text("matched-at")}" +
            if (matchers.isEmpty()) "" else " (${matchers.joinToString(", ")})"
        NucleiResult(checkNotNull(hostOfResult(json)), finding = Finding("nuclei", severityOf(info?.text("severity")), clean(evidence).take(MAX_EVIDENCE), ScanStage.Nuclei.storedName))
    }
    return ToolOutput(technologies.distinct() + findings, rawOf(objects, secrets))
}

private fun hostOfResult(json: JsonObject): String? = json.text("matched-at")?.let(::hostOf)?.ifEmpty { null }

/** Um produto sem suporte também leva a etiqueta `tech`, mas é um achado. */
private fun isTech(json: JsonObject): Boolean {
    val info = json["info"] as? JsonObject ?: return false
    return "tech" in info.texts("tags") && severityOf(info.text("severity")) == Severity.Info && json.text("template-id")?.endsWith("-eol") != true
}

private fun severityOf(name: String?): Severity = Severity.entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: Severity.Info

/** Valores do cabeçalho `Host` na saída `-json` do ffuf. */
fun parseVirtualHosts(lines: List<String>): List<String> = jsonLines(lines).mapNotNull { it.text("host")?.lowercase() }.distinct()

private val detectionSuffix = Regex("""(\s+-)?(\s+(tech|technology|version))*\s+detect(ion|ed|or)?$""", RegexOption.IGNORE_CASE)
private const val MAX_EVIDENCE = 500
