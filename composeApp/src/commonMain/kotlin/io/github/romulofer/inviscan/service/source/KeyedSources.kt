package io.github.romulofer.inviscan.service.source

import io.github.romulofer.inviscan.model.ScanStage
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/** Uma consulta por scan, com todos os subdomínios que o SecurityTrails devolver. */
object SecurityTrailsSource : PassiveSource {
    override val stage = ScanStage.SecurityTrails
    override val needsKey = true

    override suspend fun find(query: SourceQuery) {
        val reply = query.getJson(
            "https://api.securitytrails.com/v1/domain/${query.domain}/subdomains?children_only=false",
            listOf("APIKEY" to query.key),
        )
        requireField(reply, "subdomains")
        // Só a parte à esquerda do domínio.
        for (label in reply.list("subdomains")) label.asText()?.let { query.found("$it.${query.domain}") }
    }
}

/** Cada página gasta um crédito de consulta da conta e traz até 100 registros. Limite: uma requisição por segundo. */
object ShodanSource : PassiveSource {
    private const val MAX_PAGES = 5
    private const val PAUSE_MS = 1_100L
    override val stage = ScanStage.Shodan
    override val needsKey = true

    override suspend fun find(query: SourceQuery) {
        for (page in 1..MAX_PAGES) {
            if (page > 1) delay(PAUSE_MS)
            // A API só aceita a chave na URL; o log e a auditoria a mascaram.
            val reply = query.getJson("https://api.shodan.io/dns/domain/${query.domain}?key=${query.key}&page=$page")
            requireField(reply, "data")
            val labels = reply.list("subdomains").mapNotNull { it.asText() } + reply.list("data").mapNotNull { it.text("subdomain") }
            for (label in labels) if (label.isNotEmpty()) query.found("$label.${query.domain}")
            if (((reply as JsonObject)["more"] as? JsonPrimitive)?.booleanOrNull != true) return
        }
        query.partial = true
    }
}

/** A API pública aceita 4 requisições por minuto e 500 por dia, com até 40 nomes em cada. */
object VirusTotalSource : PassiveSource {
    private const val MAX_PAGES = 10
    private const val PAUSE_MS = 15_500L
    override val stage = ScanStage.VirusTotal
    override val needsKey = true

    override suspend fun find(query: SourceQuery) {
        var cursor: String? = null
        repeat(MAX_PAGES) {
            if (cursor != null) delay(PAUSE_MS)
            val reply = query.getJson(
                "https://www.virustotal.com/api/v3/domains/${query.domain}/subdomains?limit=40" +
                    cursor?.let { "&cursor=${encodeQuery(it)}" }.orEmpty(),
                listOf("x-apikey" to query.key),
            )
            requireField(reply, "data")
            for (item in reply.list("data")) item.text("id")?.let(query::found)
            cursor = (reply as JsonObject)["meta"]?.text("cursor")?.takeIf { it.isNotEmpty() } ?: return
        }
        query.partial = true
    }
}

private fun requireField(reply: JsonElement, field: String) {
    if ((reply as? JsonObject)?.containsKey(field) != true) throw SourceFormatException()
}
