package io.github.romulofer.inviscan.service.takeover

import io.github.romulofer.inviscan.model.HttpHeader
import io.github.romulofer.inviscan.platform.HttpResponse
import io.github.romulofer.inviscan.platform.HttpTransport
import io.github.romulofer.inviscan.service.probe.HttpProber
import io.github.romulofer.inviscan.service.probe.ParsedUrl
import io.github.romulofer.inviscan.service.probe.resolveLocation
import io.github.romulofer.inviscan.util.RateLimiter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** Baixa o começo de páginas do alvo, com os cabeçalhos e limites do perfil. */
class PageFetcher(
    private val transport: HttpTransport,
    private val headers: List<HttpHeader>,
    private val userAgent: String?,
    concurrency: Int,
    requestsPerSecond: Int?,
) {
    private val permits = Semaphore(concurrency)
    private val limiter = requestsPerSecond?.takeIf { it > 0 }?.let { RateLimiter(it) }

    /** Corpo de cada uma de [urls] que respondeu sem recusar por excesso de requisições. */
    suspend fun fetch(urls: Collection<String>): Map<String, String> = coroutineScope {
        urls.distinct().map { url -> async { permits.withPermit { url to load(url) } } }.awaitAll()
            .mapNotNull { (url, body) -> body?.let { url to it } }.toMap()
    }

    /** Uma requisição por página, ou duas se o próprio host só mandar trocar `http` por `https`. */
    private suspend fun load(url: String): String? = try {
        var response = get(url)
        val target = response.header("location")?.takeIf { response.statusCode in 300..399 }?.let { resolveLocation(url, it) }
        if (target != null && isHttpsUpgrade(url, target)) response = get(target)
        // Um bloqueio contra robôs não mostra a página do serviço: não conta como verificada.
        if (response.statusCode == TOO_MANY_REQUESTS) null else response.body.decodeToString()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private fun isHttpsUpgrade(from: String, to: String): Boolean {
        val start = ParsedUrl.parse(from) ?: return false
        val end = ParsedUrl.parse(to) ?: return false
        return start.scheme == "http" && end.scheme == "https" && end.host == start.host && end.port == 443
    }

    private suspend fun get(url: String): HttpResponse {
        limiter?.acquire()
        return transport.get(
            url = url,
            headers = headers.filter { it.name.isNotBlank() && it.value.isNotEmpty() }.map { it.name.trim() to it.value },
            userAgent = userAgent?.takeIf { it.isNotEmpty() } ?: HttpProber.DEFAULT_USER_AGENT,
            timeoutMs = 8_000,
            // O certificado de um endereço abandonado quase nunca vale para o host.
            allowInvalidTls = true,
        )
    }

    private companion object {
        const val TOO_MANY_REQUESTS = 429
    }
}
