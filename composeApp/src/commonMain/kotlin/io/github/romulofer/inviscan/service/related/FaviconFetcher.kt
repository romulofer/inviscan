package io.github.romulofer.inviscan.service.related

import io.github.romulofer.inviscan.model.HttpHeader
import io.github.romulofer.inviscan.platform.HttpResponse
import io.github.romulofer.inviscan.platform.HttpTransport
import io.github.romulofer.inviscan.service.probe.HttpProber
import io.github.romulofer.inviscan.service.probe.ParsedUrl
import io.github.romulofer.inviscan.service.probe.mayFollowRedirect
import io.github.romulofer.inviscan.service.probe.resolveLocation
import io.github.romulofer.inviscan.util.RateLimiter
import io.github.romulofer.inviscan.util.ScopeMatcher
import io.github.romulofer.inviscan.util.faviconHash
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** Onde procurar o favicon de [host]. */
data class IconTarget(
    val host: String,
    /** Página que respondeu. */
    val page: String,
    /** Ícone que a página declara, como URL absoluta. */
    val icon: String? = null,
)

/** Baixa favicons com os cabeçalhos e limites do perfil. Nunca sai do host da página, a não ser para outro do escopo. */
class FaviconFetcher(
    private val transport: HttpTransport,
    private val headers: List<HttpHeader>,
    private val userAgent: String?,
    private val scope: ScopeMatcher?,
    concurrency: Int,
    requestsPerSecond: Int?,
) {
    private val permits = Semaphore(concurrency)
    private val limiter = requestsPerSecond?.takeIf { it > 0 }?.let { RateLimiter(it) }

    /** Hash ([faviconHash]) do ícone de cada host que tem um. Hosts que levam ao mesmo ícone gastam uma requisição só. */
    suspend fun hashes(targets: Collection<IconTarget>): Map<String, Int> = coroutineScope {
        targets.groupBy(::addressesOf).map { (addresses, sharing) ->
            async {
                val hash = permits.withPermit { addresses.firstNotNullOfOrNull { load(it) } }
                sharing.mapNotNull { target -> hash?.let { target.host to it } }
            }
        }.awaitAll().flatten().toMap()
    }

    /** O ícone declarado, se puder ser aberto, e o endereço padrão. */
    private fun addressesOf(target: IconTarget): List<String> {
        val page = ParsedUrl.parse(target.page) ?: return emptyList()
        val declared = target.icon?.takeIf { mayFollowRedirect(page, it, scope) }
        return listOfNotNull(declared, resolveLocation(target.page, "/favicon.ico")).distinct()
    }

    private suspend fun load(address: String): Int? = try {
        val start = ParsedUrl.parse(address)
        var url = address
        var response = get(url)
        var hops = 0
        while (response.statusCode in 300..399 && hops++ < MAX_REDIRECTS) {
            url = response.header("location")?.let { resolveLocation(url, it) }?.takeIf { start != null && mayFollowRedirect(start, it, scope) } ?: break
            response = get(url)
        }
        response.body.takeIf { response.statusCode == 200 && it.isNotEmpty() && !response.truncated && !isHtml(response) }?.let(::faviconHash)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    /** Muitos sites respondem a qualquer endereço com a mesma página. */
    private fun isHtml(response: HttpResponse): Boolean {
        if (response.header("content-type")?.trim()?.startsWith("text/html", ignoreCase = true) == true) return true
        val start = response.body.copyOf(minOf(response.body.size, 64)).decodeToString().trimStart().lowercase()
        return start.startsWith("<!doctype html") || start.startsWith("<html")
    }

    private suspend fun get(url: String): HttpResponse {
        limiter?.acquire()
        return transport.get(
            url = url,
            headers = headers.filter { it.name.isNotBlank() && it.value.isNotEmpty() }.map { it.name.trim() to it.value },
            userAgent = userAgent?.takeIf { it.isNotEmpty() } ?: HttpProber.DEFAULT_USER_AGENT,
            timeoutMs = 8_000,
            maxBodyBytes = 512 * 1024,
            allowInvalidTls = true,
        )
    }

    private companion object {
        const val MAX_REDIRECTS = 2
    }
}
