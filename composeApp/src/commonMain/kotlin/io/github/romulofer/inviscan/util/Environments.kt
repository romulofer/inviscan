package io.github.romulofer.inviscan.util

import io.github.romulofer.inviscan.model.HostRecord
import io.github.romulofer.inviscan.service.probe.ParsedUrl
import io.github.romulofer.inviscan.service.probe.ProbeResult

/** Palavras que marcam o ambiente no nome de um host (`api-dev`, `stg.pay`). */
internal val environmentTokens = setOf(
    "dev", "develop", "development", "stg", "stage", "staging", "qa", "uat", "test", "tst", "testing", "hml", "hom", "homolog",
    "homologacao", "pre", "preprod", "prd", "prod", "production", "sandbox", "sbx", "demo", "beta", "canary", "preview", "int", "lab",
)

private val productionTokens = setOf("prd", "prod", "production")

/** Host de um [EnvironmentGroup]. */
class EnvironmentMember(
    val record: HostRecord,
    /** O ambiente (`dev2`), ou o nome do host quando ele não diz o ambiente ou outro do grupo diz o mesmo. */
    val label: String,
    /** O nome diz produção ou não diz ambiente nenhum: `api` ao lado de `api-dev`. */
    val isProduction: Boolean,
    internal val probe: ProbeResult,
)

enum class EnvironmentField { Status, Title, Server, PoweredBy, Tech, Cookies, Headers }

/** Um campo que não é igual em todos os hosts do grupo. */
data class EnvironmentDifference(
    val field: EnvironmentField,
    /** Valor de cada host, por [EnvironmentMember.label]. Em listas, só os itens que não estão em todos. */
    val values: Map<String, List<String>>,
)

enum class EnvironmentRisk {
    /** Cabeçalho de depuração que a produção não envia. */
    DebugHeader,

    /** Título com mensagem de erro da aplicação, que a produção não mostra. */
    ErrorTitle,

    /** Abre direto o que a produção só mostra depois do login. */
    NoLogin,
}

data class EnvironmentFlag(val host: String, val risk: EnvironmentRisk, val evidence: String)

/** Hosts que são o mesmo serviço em ambientes diferentes, e no que as respostas deles diferem. */
class EnvironmentGroup(
    /** Nome sem o ambiente, com o domínio: `api.example.com`. */
    val name: String,
    val members: List<EnvironmentMember>,
    val differences: List<EnvironmentDifference>,
    val flags: List<EnvironmentFlag>,
)

/**
 * Agrupa os hosts de [domain] que só diferem no ambiente e compara as respostas já coletadas pelo
 * prober nativo; não acessa a rede. Hosts sem resposta ficam de fora, e um grupo precisa de pelo
 * menos dois ambientes. Primeiro os grupos com indícios de risco.
 */
fun compareEnvironments(hosts: Collection<HostRecord>, domain: String): List<EnvironmentGroup> {
    val root = domain.trim().lowercase()
    return hosts.distinctBy { it.host }
        .mapNotNull { host ->
            val probe = host.probes.firstOrNull { it.url.startsWith("https://") } ?: host.probes.firstOrNull()
            if (probe == null) null else parseName(host.host, root)?.let { Named(host, it, probe) }
        }
        .groupBy { it.name.base }
        .filterValues { found -> found.distinctBy { it.name.environment }.size > 1 }
        .map { (base, found) -> compare(if (base.isEmpty()) root else "$base.$root", found.sortedBy { it.record.host }) }
        .sortedWith(compareByDescending<EnvironmentGroup> { it.flags.size }.thenBy { it.name })
}

private class Named(val record: HostRecord, val name: EnvironmentName, val probe: ProbeResult)

/** [environment] é nulo quando o nome não diz nenhum. */
private class EnvironmentName(val base: String, val environment: String?, val isProduction: Boolean)

/** Separa o ambiente do resto do nome. Nulo para hosts de outro domínio. */
private fun parseName(host: String, domain: String): EnvironmentName? {
    if (host == domain) return EnvironmentName("", null, true)
    if (!host.endsWith(".$domain")) return null
    val found = mutableListOf<String>()
    val base = host.removeSuffix(".$domain").split('.').mapNotNull { label ->
        val (environment, rest) = label.split('-', '_').partition { word(it) in environmentTokens || word(it) in negations }
        // Sozinho, `non` ou `np` não diz ambiente nenhum.
        if (environment.none { word(it) in environmentTokens }) return@mapNotNull label
        found += environment
        rest.joinToString("-").ifEmpty { null }
    }.joinToString(".")
    // `pre-prod` e `non-prod` não são produção: todas as palavras precisam dizer que é.
    return EnvironmentName(base, found.joinToString("-").ifEmpty { null }, found.all { word(it) in productionTokens })
}

private val negations = setOf("non", "np")

/** `dev2` é o ambiente `dev`. */
private fun word(chunk: String) = chunk.trimEnd { it.isDigit() }

private fun compare(name: String, found: List<Named>): EnvironmentGroup {
    val repeated = found.groupingBy { it.name.environment }.eachCount().filterValues { it > 1 }.keys
    val members = found.map {
        val environment = it.name.environment
        EnvironmentMember(it.record, if (environment == null || environment in repeated) it.record.host else environment, it.name.isProduction, it.probe)
    }.sortedBy { it.isProduction }
    return EnvironmentGroup(name, members, EnvironmentField.entries.mapNotNull { difference(it, members) }, flags(members))
}

private fun difference(field: EnvironmentField, members: List<EnvironmentMember>): EnvironmentDifference? {
    val values = members.associate { it.label to valuesOf(field, it.probe) }
    if (values.values.distinct().size == 1) return null
    val shared = values.values.reduce { a, b -> a intersect b }
    return EnvironmentDifference(field, values.mapValues { (_, own) -> (own - shared).sorted() })
}

private fun valuesOf(field: EnvironmentField, probe: ProbeResult): Set<String> = when (field) {
    EnvironmentField.Status -> setOf("${probe.statusCode}")
    EnvironmentField.Title -> setOfNotNull(probe.title)
    EnvironmentField.Server -> setOfNotNull(probe.server)
    EnvironmentField.PoweredBy -> setOfNotNull(probe.poweredBy)
    EnvironmentField.Tech -> probe.tech.toSet()
    EnvironmentField.Cookies -> probe.cookieNames.toSet()
    EnvironmentField.Headers -> probe.headerNames.toSet() - volatileHeaders
}

private fun flags(members: List<EnvironmentMember>): List<EnvironmentFlag> {
    val (production, others) = members.partition { it.isProduction }
    val productionHeaders = production.flatMapTo(hashSetOf()) { it.probe.headerNames }
    val productionShowsErrors = production.any { it.probe.errorTitle != null }
    val productionAsksLogin = production.any { it.probe.asksLogin }
    return others.flatMap { member ->
        val probe = member.probe
        listOfNotNull(
            probe.headerNames.filter { isDebugHeader(it) && it !in productionHeaders }.takeIf { it.isNotEmpty() }
                ?.let { EnvironmentFlag(member.record.host, EnvironmentRisk.DebugHeader, it.joinToString()) },
            probe.errorTitle?.takeUnless { productionShowsErrors }
                ?.let { EnvironmentFlag(member.record.host, EnvironmentRisk.ErrorTitle, it) },
            EnvironmentFlag(member.record.host, EnvironmentRisk.NoLogin, "${probe.finalUrl} (${probe.statusCode})")
                .takeIf { productionAsksLogin && probe.statusCode in 200..299 && !probe.asksLogin },
        )
    }
}

/** Mudam de uma resposta para outra do mesmo servidor, sem dizer nada sobre ele. */
private val volatileHeaders = setOf(
    "age", "connection", "content-encoding", "content-length", "date", "etag", "expires", "keep-alive", "last-modified", "transfer-encoding",
)

private val debugHeaders = setOf(
    "server-timing", "x-aspnet-version", "x-aspnetmvc-version", "x-runtime", "x-sourcefiles", "x-sourcemap", "sourcemap",
)
private val debugWord = Regex("(^|-)(debug|debugbar|trace|profiler|clockwork)(-|$)")

/** Identificadores de rastreamento (`x-trace-id`) são comuns em produção e não revelam nada. */
private fun isDebugHeader(name: String) = name in debugHeaders || (debugWord.containsMatchIn(name) && !name.endsWith("trace-id"))

private val errorTitleRegex = Regex(
    """stack ?trace|traceback|exception|fatal error|parse error|syntax error|runtime error|server error in|whoops|werkzeug|debugger|\w+Error\b( at |:)""",
    RegexOption.IGNORE_CASE,
)

private val ProbeResult.errorTitle: String? get() = title?.takeIf { errorTitleRegex.containsMatchIn(it) }

private val loginWord = Regex("""(^|[^a-z])(log-?in|sign-?in|logon|auth|authorize|oauth2?|openid(-connect)?|sso|saml2?|idp|cas|adfs)([^a-z]|$)""")
private val loginTitle = Regex("""\b(log ?in|sign ?in|logon|entrar|iniciar sess[aã]o)\b""", RegexOption.IGNORE_CASE)

/** Pede senha, mostra uma tela de login ou redireciona para uma. */
private val ProbeResult.asksLogin: Boolean
    get() = statusCode == 401 || title?.let(loginTitle::containsMatchIn) == true ||
        listOfNotNull(finalUrl, redirectTo).any { isLoginUrl(it, host) }

/** O nome do próprio host não conta: `auth-dev` não exige login só por se chamar assim. */
private fun isLoginUrl(url: String, origin: String): Boolean {
    val target = ParsedUrl.parse(url) ?: return false
    val path = url.substringAfter("://").substringBefore('?').substringBefore('#').substringAfter('/', "").lowercase()
    return loginWord.containsMatchIn(path) || (target.host != origin.lowercase() && loginWord.containsMatchIn(target.host))
}
