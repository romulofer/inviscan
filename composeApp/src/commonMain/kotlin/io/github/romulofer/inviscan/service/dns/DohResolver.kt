package io.github.romulofer.inviscan.service.dns

import io.github.romulofer.inviscan.model.DnsInfo
import io.github.romulofer.inviscan.platform.DnsException
import io.github.romulofer.inviscan.platform.DnsResolver
import io.github.romulofer.inviscan.platform.HttpTransport
import io.github.romulofer.inviscan.util.DnsAnswer
import io.github.romulofer.inviscan.util.DnsType
import io.github.romulofer.inviscan.util.RateLimiter
import io.github.romulofer.inviscan.util.decodeDnsAnswer
import io.github.romulofer.inviscan.util.encodeDnsQuery
import kotlinx.coroutines.CancellationException
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * DNS sobre HTTPS no formato binário padrão (RFC 8484), que todo servidor DoH
 * aceita. O formato JSON é uma extensão de alguns, e uma URL própria pode não ter.
 */
class DohResolver(
    private val http: HttpTransport,
    private val endpoint: String,
    queriesPerSecond: Int = 100,
    private val timeoutMs: Int = 8_000,
) : DnsResolver {
    private val limiter = RateLimiter(queriesPerSecond)

    override suspend fun resolve(host: String): DnsInfo {
        val name = host.trim().trimEnd('.').lowercase()
        val a = query(name, DnsType.A)
        // NXDOMAIN vale para o nome inteiro: a consulta AAAA daria o mesmo.
        val aaaa = if (a.rcode == DnsAnswer.NX_DOMAIN) null else query(name, DnsType.Aaaa)

        val v4 = a.values(DnsType.A)
        val v6 = aaaa?.values(DnsType.Aaaa).orEmpty()
        return DnsInfo(
            resolves = v4.isNotEmpty() || v6.isNotEmpty(),
            a = v4,
            aaaa = v6,
            cname = cnameChain(name, a).ifEmpty { aaaa?.let { cnameChain(name, it) }.orEmpty() },
            nxdomain = a.rcode == DnsAnswer.NX_DOMAIN,
        )
    }

    override suspend fun txt(name: String): List<String> = query(name, DnsType.Txt).values(DnsType.Txt)

    private fun DnsAnswer.values(type: DnsType) = records.filter { it.type == type }.map { it.value }.distinct()

    /** Destinos na ordem em que são seguidos, qualquer que seja a ordem na resposta. */
    private fun cnameChain(name: String, answer: DnsAnswer): List<String> {
        val targets = answer.records.filter { it.type == DnsType.Cname }.associate { it.name to it.value }
        val chain = linkedSetOf<String>()
        var next = targets[name]
        while (next != null && chain.add(next)) next = targets[next]
        return chain.toList()
    }

    @OptIn(ExperimentalEncodingApi::class)
    private suspend fun query(name: String, type: DnsType): DnsAnswer {
        val question = Base64.UrlSafe.encode(encodeDnsQuery(name, type)).trimEnd('=')
        limiter.acquire()
        val response = try {
            http.get(
                url = endpoint + (if ('?' in endpoint) "&" else "?") + "dns=" + question,
                headers = listOf("Accept" to "application/dns-message"),
                timeoutMs = timeoutMs,
                keepAlive = true,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw DnsException("falha ao consultar $endpoint: ${e.message}", e)
        }
        if (response.statusCode != 200) throw DnsException("$endpoint respondeu HTTP ${response.statusCode}")
        val answer = decodeDnsAnswer(response.body)
        if (answer.rcode != DnsAnswer.NO_ERROR && answer.rcode != DnsAnswer.NX_DOMAIN) {
            throw DnsException(
                "$endpoint respondeu com o código DNS ${answer.rcode} para $name",
                onlyThisHost = answer.rcode == DnsAnswer.SERVER_FAILURE,
            )
        }
        return answer
    }
}
