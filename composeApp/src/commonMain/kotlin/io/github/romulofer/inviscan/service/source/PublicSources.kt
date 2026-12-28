package io.github.romulofer.inviscan.service.source

import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.util.hostOf
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Certificate Transparency pelo Cert Spotter (SSLMate), só certificados ainda válidos.
 * Sem chave, o serviço aceita poucas consultas por hora e responde 429 acima disso.
 */
object CertSpotterSource : PassiveSource {
    private const val MAX_PAGES = 10
    override val stage = ScanStage.CertSpotter

    override suspend fun find(query: SourceQuery) {
        val base = "https://api.certspotter.com/v1/issuances?domain=${query.domain}&include_subdomains=true&expand=dns_names"
        var url = base
        repeat(MAX_PAGES) {
            val page = query.getJson(url) as? JsonArray ?: throw SourceFormatException()
            // A última página é a vazia: o tamanho das outras não é documentado.
            val lastId = page.lastOrNull()?.text("id") ?: return
            for (issuance in page) issuance.list("dns_names").forEach { it.asText()?.let(query::found) }
            url = "$base&after=${encodeQuery(lastId)}"
        }
        query.partial = true
    }
}

/**
 * URLs arquivadas pelo Wayback Machine. O índice é lento e vem ordenado, com todas as
 * páginas do domínio raiz antes dos subdomínios: o filtro pula as da raiz e as de `www`,
 * que o índice não distingue, e o que chegar até o limite de tempo é aproveitado.
 */
object WaybackSource : PassiveSource {
    private const val MAX_URLS = 100_000
    override val stage = ScanStage.Wayback

    override suspend fun find(query: SourceQuery) {
        val response = query.get(
            "https://web.archive.org/cdx/search/cdx?url=${query.domain}&matchType=domain&fl=original&collapse=urlkey" +
                "&filter=!urlkey:${rootUrlKey(query.domain)}&limit=$MAX_URLS",
            maxDurationMs = 90_000,
        )
        val lines = response.completeLines()
        if (lines.isNotEmpty() && lines.none { "://" in it }) throw SourceFormatException()
        for (line in lines) query.found(hostOf(line))
        if (lines.size >= MAX_URLS) query.partial = true
    }
}

/**
 * URLs do rastreamento mais recente do CommonCrawl. O serviço pede uma consulta por
 * vez e leva cerca de meio minuto em cada; por isso só um rastreamento entra.
 */
object CommonCrawlSource : PassiveSource {
    private const val HOST = "https://index.commoncrawl.org/"
    private const val MAX_URLS = 100_000
    override val stage = ScanStage.CommonCrawl

    override suspend fun find(query: SourceQuery) {
        val index = (query.getJson("${HOST}collinfo.json") as? JsonArray)?.firstOrNull()?.text("cdx-api")
            // O endereço vem da resposta: só vale se for do próprio serviço.
            ?.takeIf { it.startsWith(HOST) && ' ' !in it } ?: throw SourceFormatException()
        val response = query.get(
            "$index?url=${query.domain}&matchType=domain&output=json&fl=url&filter=!~urlkey:${rootUrlKey(query.domain)}&limit=$MAX_URLS",
            // 404: nenhuma página do domínio no índice.
            accepted = setOf(200, 404),
            maxDurationMs = 90_000,
        )
        if (response.statusCode == 404) return
        val lines = response.completeLines()
        val urls = lines.mapNotNull { parseLine(it)?.text("url") }
        if (lines.isNotEmpty() && urls.isEmpty()) throw SourceFormatException()
        for (url in urls) query.found(hostOf(url))
        if (lines.size >= MAX_URLS) query.partial = true
    }

    private fun parseLine(line: String): JsonElement? = try {
        Json.parseToJsonElement(line)
    } catch (_: SerializationException) {
        null
    }
}

/**
 * Expressão que casa a chave de índice das páginas da raiz de [domain]. Os índices guardam
 * o host ao contrário: `www.example.com/x` e `example.com/x` viram `com,example)/x`.
 */
internal fun rootUrlKey(domain: String): String = domain.split('.').reversed().joinToString(",") + "%5C)/.*"

/** Linhas não vazias; numa resposta cortada, a última pode estar pela metade e fica de fora. */
private fun io.github.romulofer.inviscan.platform.HttpResponse.completeLines(): List<String> {
    val lines = body.decodeToString().lines()
    return (if (truncated) lines.dropLast(1) else lines).filter { it.isNotBlank() }
}

internal fun JsonElement.asText(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content

internal fun JsonElement.text(field: String): String? = (this as? JsonObject)?.get(field)?.asText()

/** Lista em [field], vazia se ele não existir ou não for uma lista. */
internal fun JsonElement.list(field: String): List<JsonElement> = ((this as? JsonObject)?.get(field) as? JsonArray).orEmpty()

/** Codifica [value] para uso como valor na query de uma URL. */
internal fun encodeQuery(value: String): String = buildString {
    for (byte in value.encodeToByteArray()) {
        val c = byte.toInt().toChar()
        if (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in "-._~") {
            append(c)
        } else {
            append('%').append((byte.toInt() and 0xFF).toString(16).uppercase().padStart(2, '0'))
        }
    }
}
