package io.github.romulofer.inviscan.util

import io.github.romulofer.inviscan.model.HttpHeader
import io.github.romulofer.inviscan.model.ProgramProfile
import io.github.romulofer.inviscan.service.probe.HttpProber

/**
 * Argumentos extras passados a uma ferramenta, mais os valores que devem ser
 * mascarados ao registrar o comando no log.
 */
data class ToolExtras(val args: List<String> = emptyList(), val secrets: List<String> = emptyList()) {
    /** Texto seguro para log. */
    fun redact(text: String): String = redactSecrets(text, secrets)

    companion object {
        val None = ToolExtras()
    }
}

/** Ferramenta que vai receber os cabeçalhos do perfil. */
enum class HeaderTarget { Ffuf, Prober, Gowitness }

/**
 * Cabeçalhos do perfil que podem ser enviados a [target].
 *
 * - Cabeçalhos sem nome, ou sensíveis sem valor, nunca são enviados.
 * - gowitness (Chrome) envia o cabeçalho a todos os recursos da página,
 *   inclusive de terceiros. Por isso nunca recebe cabeçalhos sensíveis, e só
 *   recebe os demais se o perfil permitir.
 */
fun headersFor(profile: ProgramProfile, target: HeaderTarget): List<HttpHeader> {
    if (target == HeaderTarget.Gowitness && !profile.applyHeadersToScreenshots) return emptyList()
    return profile.headers
        .filter { h ->
            h.name.isNotBlank() && h.value.isNotBlank() && !(target == HeaderTarget.Gowitness && h.sensitive)
        }
        .map { it.copy(name = it.name.trim(), value = it.value.trim()) }
}

/** User-Agent do perfil para [target], ou `null`. */
fun userAgentFor(profile: ProgramProfile, target: HeaderTarget): String? {
    val ua = profile.userAgent?.trim()
    if (ua.isNullOrEmpty()) return null
    if (target == HeaderTarget.Gowitness && !profile.applyHeadersToScreenshots) return null
    return ua
}

/**
 * Argumentos extras para o ffuf: cabeçalhos, User-Agent e taxa.
 *
 * Devolve uma lista de argumentos (nunca uma string), então valores com
 * espaços ou aspas não quebram nem injetam opções.
 */
fun ffufProfileArgs(profile: ProgramProfile): List<String> = buildList {
    for (h in headersFor(profile, HeaderTarget.Ffuf)) addAll(listOf("-H", "${h.name}: ${h.value}"))
    userAgentFor(profile, HeaderTarget.Ffuf)?.let { addAll(listOf("-H", "User-Agent: $it")) }
    profile.rateLimit.requestsPerSecond?.takeIf { it > 0 }?.let { addAll(listOf("-rate", "$it")) }
    profile.rateLimit.concurrency?.takeIf { it > 0 }?.let { addAll(listOf("-t", "$it")) }
}

/** Limites do naabu, httpx, nuclei e da busca de sites sem DNS, sem um perfil que os defina. Os das próprias ferramentas são bem maiores. */
private const val DEFAULT_REQUESTS_PER_SECOND = 50
private const val DEFAULT_CONCURRENCY = 10

private val ProgramProfile?.requestsPerSecond get() = this?.rateLimit?.requestsPerSecond?.takeIf { it > 0 } ?: DEFAULT_REQUESTS_PER_SECOND
private val ProgramProfile?.concurrency get() = this?.rateLimit?.concurrency?.takeIf { it > 0 } ?: DEFAULT_CONCURRENCY

/** Cabeçalhos do perfil e um User-Agent: sem ele, o httpx e o nuclei fingem ser um navegador qualquer. */
private fun identityArgs(profile: ProgramProfile?): List<String> {
    val headers = profile?.let { headersFor(it, HeaderTarget.Prober) }.orEmpty().map { it.name to it.value }
    val userAgent = profile?.let { userAgentFor(it, HeaderTarget.Prober) }
        ?: HttpProber.DEFAULT_USER_AGENT.takeIf { headers.none { (name) -> name.equals("User-Agent", ignoreCase = true) } }
    return (headers + listOfNotNull(userAgent?.let { "User-Agent" to it })).flatMap { (name, value) -> listOf("-H", "$name: $value") }
}

/** Taxa e concorrência do naabu, que não envia cabeçalhos. */
fun naabuArgs(profile: ProgramProfile?): List<String> =
    listOf("-rate", "${profile.requestsPerSecond}", "-c", "${profile.concurrency}", "-retries", "1")

fun httpxArgs(profile: ProgramProfile?): List<String> =
    listOf("-rl", "${profile.requestsPerSecond}", "-t", "${profile.concurrency}") + identityArgs(profile)

fun virtualHostArgs(profile: ProgramProfile?): List<String> =
    listOf("-rate", "${profile.requestsPerSecond}", "-t", "${profile.concurrency}") + identityArgs(profile)

/** `-c` conta templates e `-bs`, hosts por template: com um host por vez, `-c` é o total de requisições simultâneas. */
fun nucleiArgs(profile: ProgramProfile?): List<String> =
    listOf("-rl", "${profile.requestsPerSecond}", "-c", "${profile.concurrency}", "-bs", "1", "-pc", "1") + identityArgs(profile)

/** Argumentos extras para o gowitness: cabeçalhos, User-Agent e threads. */
fun gowitnessProfileArgs(profile: ProgramProfile): List<String> = buildList {
    for (h in headersFor(profile, HeaderTarget.Gowitness)) addAll(listOf("--chrome-header", "${h.name}: ${h.value}"))
    userAgentFor(profile, HeaderTarget.Gowitness)?.let { addAll(listOf("--chrome-user-agent", it)) }
    profile.rateLimit.concurrency?.takeIf { it > 0 }?.let { addAll(listOf("--threads", "$it")) }
}

/**
 * Argumentos extras para o subfinder. `-rl` limita as consultas às fontes
 * passivas, não o tráfego ao alvo.
 */
fun subfinderProfileArgs(profile: ProgramProfile): List<String> =
    profile.rateLimit.requestsPerSecond?.takeIf { it > 0 }?.let { listOf("-rl", "$it") } ?: emptyList()

/** Argumentos extras para o httprobe (só concorrência; não há cabeçalho nem taxa). */
fun httprobeProfileArgs(profile: ProgramProfile): List<String> =
    profile.rateLimit.concurrency?.takeIf { it > 0 }?.let { listOf("-c", "$it") } ?: emptyList()

/** Argumentos extras para o nmap (apenas taxa; cabeçalhos HTTP não se aplicam). */
fun nmapProfileArgs(profile: ProgramProfile): List<String> =
    profile.rateLimit.requestsPerSecond?.takeIf { it > 0 }?.let { listOf("--max-rate", "$it") } ?: emptyList()
