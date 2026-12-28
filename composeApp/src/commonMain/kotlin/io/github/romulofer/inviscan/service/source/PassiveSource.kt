package io.github.romulofer.inviscan.service.source

import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.platform.HttpResponse
import io.github.romulofer.inviscan.platform.HttpTransport
import io.github.romulofer.inviscan.service.audit.CommandRecorder
import io.github.romulofer.inviscan.service.scan.LogSink
import io.github.romulofer.inviscan.util.normalizeFoundHost
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/** Base pública de nomes que o próprio app consulta. Nenhum tráfego vai para o alvo. */
interface PassiveSource {
    /** Etapa que representa a fonte; precisa ser uma [ScanStage.isSource]. */
    val stage: ScanStage
    val needsKey: Boolean get() = false

    /**
     * Entrega a [query] os nomes sob o domínio dela. Uma falha é lançada como
     * exceção; o que já foi entregue continua valendo.
     */
    suspend fun find(query: SourceQuery)
}

/** A fonte respondeu com um status que não é o esperado. */
class SourceStatusException(val status: Int) : Exception("HTTP $status")

/** A fonte respondeu algo que não está no formato dela. */
class SourceFormatException : Exception()

/** Uma consulta a uma fonte: o domínio, a chave e o destino dos nomes. */
class SourceQuery(
    val domain: String,
    /** Vazia nas fontes sem chave. */
    val key: String,
    private val http: HttpTransport,
    private val hosts: MutableSet<String>,
) {
    /** A fonte tinha mais resultados do que os lidos. */
    var partial = false

    /** Aceita um nome completo, com ou sem `*.`; ignora o que não for host de [domain]. */
    fun found(name: String) {
        normalizeFoundHost(name, domain)?.let(hosts::add)
    }

    /**
     * GET registrado na auditoria. Resposta cortada pelos limites marca [partial].
     * Um status fora de [accepted] vira [SourceStatusException].
     */
    suspend fun get(
        url: String,
        headers: List<Pair<String, String>> = emptyList(),
        accepted: Set<Int> = setOf(200),
        maxDurationMs: Int? = null,
    ): HttpResponse {
        CommandRecorder.record(listOf("GET", url))
        val response = http.get(
            url = url,
            headers = headers,
            userAgent = USER_AGENT,
            timeoutMs = 60_000,
            maxBodyBytes = MAX_BODY_BYTES,
            maxDurationMs = maxDurationMs,
        )
        if (response.statusCode !in accepted) throw SourceStatusException(response.statusCode)
        if (response.truncated) partial = true
        return response
    }

    suspend fun getJson(url: String, headers: List<Pair<String, String>> = emptyList()): JsonElement = try {
        Json.parseToJsonElement(get(url, headers).body.decodeToString())
    } catch (_: SerializationException) {
        throw SourceFormatException()
    }

    private companion object {
        const val USER_AGENT = "Mozilla/5.0 (Compose; Inviscan)"
        const val MAX_BODY_BYTES = 16 * 1024 * 1024
    }
}

/** Consulta as fontes e transforma as falhas delas em linhas de log: nenhuma interrompe o scan. */
class PassiveSources(
    private val http: HttpTransport,
    private val keyOf: (ScanStage) -> String?,
    sources: List<PassiveSource> = ALL,
) {
    private val byStage = sources.associateBy { it.stage }

    suspend fun run(stage: ScanStage, domain: String, accumulator: MutableSet<String>, strings: Strings, onLog: LogSink): Int {
        val source = byStage.getValue(stage)
        val name = checkNotNull(stage.sourceLabel)
        val before = accumulator.size
        try {
            val key = if (source.needsKey) keyOf(stage) else ""
            if (key == null) {
                onLog(strings.logSourceNoKey(name))
                return 0
            }
            onLog(strings.logSourceQuerying(name))
            val query = SourceQuery(domain, key, http, accumulator)
            source.find(query)
            if (query.partial) onLog(strings.logSourcePartial(name))
        } catch (e: CancellationException) {
            throw e
        } catch (e: SourceStatusException) {
            onLog(
                when {
                    e.status == 429 -> strings.logSourceRateLimited(name)
                    source.needsKey && (e.status == 401 || e.status == 403) -> strings.logSourceKeyRejected(name, e.status)
                    else -> strings.logSourceStatus(name, e.status)
                },
            )
        } catch (_: SourceFormatException) {
            onLog(strings.logSourceBadResponse(name))
        } catch (e: Exception) {
            onLog(strings.logSourceFailed(name, e))
        }
        val added = accumulator.size - before
        onLog(strings.logSourceAdded(name, added))
        return added
    }

    companion object {
        val ALL = listOf(CertSpotterSource, WaybackSource, CommonCrawlSource, SecurityTrailsSource, ShodanSource, VirusTotalSource)
    }
}
