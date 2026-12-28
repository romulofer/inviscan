package io.github.romulofer.inviscan.service.takeover

import io.github.romulofer.inviscan.model.DnsInfo
import io.github.romulofer.inviscan.model.Finding
import io.github.romulofer.inviscan.model.Severity
import io.github.romulofer.inviscan.platform.bundledText
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Serviço em que um endereço abandonado pode ser registrado por outra pessoa. */
@Serializable
class TakeoverProvider(
    val name: String,
    /** Expressões regulares que reconhecem o destino do CNAME, em minúsculas. */
    val cname: List<String>,
    /** Trechos literais da página que o serviço mostra para um endereço sem dono. */
    val signatures: List<String> = emptyList(),
    /** O destino some do DNS quando o recurso é apagado, e qualquer um pode criar outro com o mesmo nome. */
    val dangling: Boolean = false,
    /** O serviço exige provar a posse do domínio: a página sem dono não basta para tomá-lo. */
    val protected: Boolean = false,
)

@Serializable
private class TakeoverFile(val version: String, val credits: String? = null, val providers: List<TakeoverProvider>)

/** O conteúdo não é uma lista de regras utilizável; [message] diz por quê. */
class InvalidTakeoverRulesException(message: String) : IllegalArgumentException(message)

/**
 * Regras para reconhecer subdomínios que apontam para um recurso abandonado de um
 * serviço externo. Só lê respostas de DNS e páginas: nunca tenta registrar o recurso.
 */
class TakeoverRules private constructor(
    val version: String,
    private val providers: List<TakeoverProvider>,
    /** Do arquivo importado; nulo nas regras que vêm com o app. */
    val sha256: String?,
) {
    private val patterns = providers.map { provider -> provider to provider.cname.map(::Regex) }

    val providerCount: Int get() = providers.size

    /** Achado de um CNAME cujo destino não existe mais, ou `null` se não for o caso. */
    fun danglingFinding(dns: DnsInfo): Finding? {
        // Sem endereço mas existente no DNS, o destino ainda tem dono.
        if (!dns.nxdomain) return null
        val target = dns.cname.lastOrNull() ?: return null
        val provider = providerOf(target)
        val severity = if (provider?.dangling == true) Severity.High else Severity.Info
        return finding(severity, provider, "CNAME $target: NXDOMAIN")
    }

    /** Se vale abrir a página de um host com esta resposta de DNS. */
    fun needsPage(dns: DnsInfo): Boolean = dns.resolves && dns.cname.any { providerOf(it)?.signatures?.isNotEmpty() == true }

    /** Achado de um host cuja página, [body], é a que o serviço mostra para endereços sem dono. */
    fun pageFinding(dns: DnsInfo, body: String): Finding? = dns.cname.firstNotNullOfOrNull { target ->
        val provider = providerOf(target) ?: return@firstNotNullOfOrNull null
        val signature = provider.signatures.firstOrNull { it in body } ?: return@firstNotNullOfOrNull null
        finding(if (provider.protected) Severity.Info else Severity.Medium, provider, "CNAME $target: \"$signature\"")
    }

    private fun providerOf(target: String): TakeoverProvider? =
        patterns.firstOrNull { (_, regexes) -> regexes.any { it.containsMatchIn(target) } }?.first

    private fun finding(severity: Severity, provider: TakeoverProvider?, evidence: String) =
        Finding(KIND, severity, listOfNotNull(provider?.name, evidence).joinToString(", "), KIND)

    companion object {
        const val KIND = "takeover"
        private const val MIN_SIGNATURE = 6
        private val versionRegex = Regex("""[A-Za-z0-9._-]{1,40}""")

        /** Regras que vêm com o app. */
        val bundled: TakeoverRules by lazy { parse(bundledText("fingerprints/takeover_fingerprints.json")) }

        /** Lê e valida [json]. Lança [InvalidTakeoverRulesException]. */
        fun parse(json: String, sha256: String? = null): TakeoverRules {
            val file = try {
                Json.decodeFromString<TakeoverFile>(json)
            } catch (e: SerializationException) {
                throw InvalidTakeoverRulesException(e.message?.lineSequence()?.firstOrNull() ?: "JSON")
            }
            fun check(ok: Boolean, problem: () -> String) {
                if (!ok) throw InvalidTakeoverRulesException(problem())
            }
            check(versionRegex.matches(file.version)) { "version: ${file.version}" }
            check(file.providers.isNotEmpty()) { "providers: []" }
            for (provider in file.providers) {
                check(provider.name.isNotBlank()) { "name: \"\"" }
                check(provider.cname.isNotEmpty() && provider.cname.none { it.isBlank() }) { "${provider.name}: cname" }
                for (pattern in provider.cname) check(runCatching { Regex(pattern) }.isSuccess) { "${provider.name}: $pattern" }
                check(provider.dangling || provider.signatures.isNotEmpty()) { "${provider.name}: signatures" }
                // Um trecho curto demais aparece em qualquer página.
                for (signature in provider.signatures) {
                    check(signature.trim().length >= MIN_SIGNATURE) { "${provider.name}: \"$signature\"" }
                }
            }
            return TakeoverRules(file.version, file.providers, sha256)
        }
    }
}
