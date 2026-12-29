package io.github.romulofer.inviscan.service.probe

import io.github.romulofer.inviscan.model.HttpHeader
import io.github.romulofer.inviscan.model.TlsCertificate
import io.github.romulofer.inviscan.platform.HttpTransport
import io.github.romulofer.inviscan.util.RateLimiter
import io.github.romulofer.inviscan.util.ScopeMatcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/** Resultado do teste de um host em um esquema (`http` ou `https`). */
@Serializable
data class ProbeResult(
    val host: String,
    /** URL testada (`https://host`), no mesmo formato da saída do httprobe. */
    val url: String,
    val statusCode: Int,
    /** URL da última resposta, depois dos redirecionamentos seguidos. */
    val finalUrl: String,
    val title: String? = null,
    val server: String? = null,
    val poweredBy: String? = null,
    val contentType: String? = null,
    /** Somente os nomes dos cookies, nunca os valores. */
    val cookieNames: List<String> = emptyList(),
    /** Somente os nomes dos cabeçalhos da última resposta, em minúsculas. Vazio em scans antigos. */
    val headerNames: List<String> = emptyList(),
    /** Tecnologias reconhecidas, com versão quando informada (`nginx/1.25`). Ver [TechFingerprints]. */
    val tech: List<String> = emptyList(),
    /** Contas de medição e anúncios da página. Ver [analyticsIds]. */
    val analyticsIds: List<String> = emptyList(),
    /** Ícone que a página declara, em URL absoluta. Só serve durante o scan. */
    @Transient val iconUrl: String? = null,
    /** O do próprio host, não o do destino de um redirecionamento. Nulo em `http`. */
    val certificate: TlsCertificate? = null,
    /** Certificado inválido (autoassinado, expirado, nome divergente). */
    val tlsInvalid: Boolean = false,
    /**
     * Um redirecionamento foi interrompido porque o destino estava fora da
     * política (outro host fora do escopo). Os cabeçalhos do perfil não foram
     * enviados a ele.
     */
    val redirectBlocked: Boolean = false,
    /** Destino do redirecionamento de [redirectBlocked], sem credenciais, parâmetros nem fragmento. */
    val redirectTo: String? = null,
    val durationMs: Long = 0,
)

/** Alvo normalizado de uma URL: esquema, host e porta efetiva. */
internal data class ParsedUrl(val scheme: String, val host: String, val port: Int, val raw: String) {
    val origin: String get() = "$scheme://$host:$port"

    companion object {
        fun parse(url: String): ParsedUrl? {
            val m = Regex("^([a-zA-Z][a-zA-Z0-9+.\\-]*)://([^/?#]+)").find(url) ?: return null
            val scheme = m.groupValues[1].lowercase()
            val authority = m.groupValues[2].substringAfterLast('@')
            val host = authority.substringBeforeLast(':', authority).lowercase()
            val port = authority.substringAfterLast(':', "").toIntOrNull()
                ?: if (scheme == "https") 443 else 80
            return ParsedUrl(scheme, host, port, url)
        }
    }
}

/** Resolve [location] contra [base] (absoluta, relativa à raiz, ao caminho ou de mesmo esquema). */
internal fun resolveLocation(base: String, location: String): String {
    val loc = location.trim()
    if (Regex("^[a-zA-Z][a-zA-Z0-9+.\\-]*://").containsMatchIn(loc)) return loc
    val p = ParsedUrl.parse(base) ?: return loc
    val hostPart = base.substringBefore("://") + "://" + base.removePrefix(p.scheme + "://").substringBefore('/').substringBefore('?').substringBefore('#')
    return when {
        loc.startsWith("//") -> "${p.scheme}:$loc"
        loc.startsWith("/") -> hostPart + loc
        loc.startsWith("?") || loc.startsWith("#") -> base.substringBefore('#').substringBefore('?') + loc
        else -> {
            val path = base.removePrefix(hostPart).substringBefore('?').substringBefore('#')
            val dir = path.substringBeforeLast('/', "")
            "$hostPart$dir/$loc"
        }
    }
}

/**
 * Um redirecionamento de [origin] só é seguido (e só recebe os cabeçalhos do perfil) se o destino
 * for o mesmo host ou estiver explicitamente em [scope].
 */
internal fun mayFollowRedirect(origin: ParsedUrl, targetUrl: String, scope: ScopeMatcher?): Boolean {
    val target = ParsedUrl.parse(targetUrl) ?: return false
    if (target.scheme != "http" && target.scheme != "https") return false
    if (target.host == origin.host && target.port == origin.port) return true
    return scope != null && scope.hasIncludeRules && scope.isInScope(target.host)
}

/**
 * Testa quais hosts respondem por HTTP/HTTPS, coletando metadados.
 *
 * Substitui o httprobe quando é preciso enviar cabeçalhos do perfil de
 * programa, limitar a taxa ou coletar status/título/tecnologias.
 */
class HttpProber(
    private val transport: HttpTransport,
    /** Cabeçalhos enviados em toda requisição ao alvo. */
    private val headers: List<HttpHeader> = emptyList(),
    /** Nulo ou vazio usa [DEFAULT_USER_AGENT]. */
    private val userAgent: String? = null,
    /**
     * Escopo do programa. Usado para decidir se um redirecionamento para outro
     * host pode ser seguido (e receber os cabeçalhos).
     */
    private val scope: ScopeMatcher? = null,
    private val concurrency: Int = 20,
    requestsPerSecond: Int? = null,
    private val timeoutMs: Int = 8_000,
    private val maxRedirects: Int = 5,
    private val maxBodyBytes: Int = 64 * 1024,
    private val fingerprints: TechFingerprints = TechFingerprints.bundled,
) {
    init {
        require(concurrency > 0)
    }

    private val limiter = requestsPerSecond?.takeIf { it > 0 }?.let { RateLimiter(it) }

    /**
     * Testa [hosts] em `https` e `http`. Devolve um resultado por esquema que
     * respondeu, na ordem dos hosts (https antes de http).
     */
    suspend fun probe(
        hosts: Iterable<String>,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): List<ProbeResult> {
        val targets = hosts.flatMap { listOf(it to "https", it to "http") }
        val results = arrayOfNulls<ProbeResult>(targets.size)
        val counter = Mutex()
        var next = 0
        var done = 0

        coroutineScope {
            repeat(minOf(concurrency, targets.size)) {
                launch {
                    while (true) {
                        ensureActive()
                        val i = counter.withLock { if (next < targets.size) next++ else -1 }
                        if (i < 0) return@launch
                        val (host, scheme) = targets[i]
                        try {
                            results[i] = probeOne(host, scheme)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            // Sem resposta (recusou, timeout, TLS impossível): host não ativo neste esquema.
                        }
                        val d = counter.withLock { ++done }
                        onProgress(d, targets.size)
                    }
                }
            }
        }
        return results.filterNotNull()
    }

    private suspend fun probeOne(host: String, scheme: String): ProbeResult? {
        val started = kotlin.time.TimeSource.Monotonic.markNow()
        val startUrl = "$scheme://$host"
        val start = ParsedUrl.parse(startUrl) ?: return null
        var url = startUrl
        var redirectTo: String? = null
        var tlsInvalid = false
        var certificate: TlsCertificate? = null
        var response: io.github.romulofer.inviscan.platform.HttpResponse? = null

        for (hop in 0..maxRedirects) {
            limiter?.acquire()
            val sent = transport.get(
                url = url,
                headers = headers.filter { it.name.isNotBlank() && it.value.isNotEmpty() }.map { it.name.trim() to it.value },
                userAgent = userAgent?.takeIf { it.isNotEmpty() } ?: DEFAULT_USER_AGENT,
                timeoutMs = timeoutMs,
                maxBodyBytes = maxBodyBytes,
                allowInvalidTls = true,
            )
            response = sent
            if (hop == 0) certificate = sent.certificate
            if (sent.tlsInvalid) tlsInvalid = true

            val location = sent.header("location")
            val isRedirect = sent.statusCode in 300..399 && location != null
            if (!isRedirect) break

            val target = resolveLocation(url, location!!)
            if (!mayFollowRedirect(start, target, scope)) {
                // De http para https no mesmo host não há o que avisar: o https é testado à parte.
                if (ParsedUrl.parse(target)?.host != start.host) redirectTo = withoutSecrets(target)
                break
            }
            if (hop == maxRedirects) break
            url = target
        }

        val r = response ?: return null
        val mime = r.header("content-type")?.substringBefore(';')?.trim()?.lowercase()
        val html = if (mime == "text/html") r.body.decodeToString() else null
        val cookies = cookieNames(r.headers["set-cookie"])
        return ProbeResult(
            host = host,
            url = startUrl,
            statusCode = r.statusCode,
            finalUrl = url,
            title = html?.let(::extractTitle),
            server = r.header("server"),
            poweredBy = r.header("x-powered-by"),
            contentType = mime,
            cookieNames = cookies,
            headerNames = r.headers.keys.sorted(),
            tech = fingerprints.detect(r.headers, cookies, html),
            analyticsIds = html?.let(::analyticsIds).orEmpty(),
            iconUrl = html?.let(::declaredIcon)?.let { resolveLocation(url, it) },
            certificate = certificate,
            tlsInvalid = tlsInvalid,
            redirectBlocked = redirectTo != null,
            redirectTo = redirectTo,
            durationMs = started.elapsedNow().inWholeMilliseconds,
        )
    }

    internal companion object {
        private val titleRegex = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        private val spaces = Regex("\\s+")

        /** Sem um próprio, a JVM se identificaria como `Java/17`, que muitos firewalls recusam. */
        const val DEFAULT_USER_AGENT = "Mozilla/5.0 (Compose; Inviscan)"

        fun extractTitle(text: String): String? {
            val m = titleRegex.find(text) ?: return null
            val t = m.groupValues[1].replace(spaces, " ").trim()
            if (t.isEmpty()) return null
            return if (t.length > 256) t.substring(0, 256) else t
        }

        private fun withoutSecrets(url: String): String {
            val address = url.substringBefore('?').substringBefore('#')
            val authority = address.substringAfter("://", "").substringBefore('/')
            return if ('@' in authority) address.replaceFirst(authority, authority.substringAfterLast('@')) else address
        }

        fun cookieNames(setCookies: List<String>?): List<String> =
            setCookies.orEmpty().filter { '=' in it }.map { it.substringBefore('=').trim() }
    }
}
