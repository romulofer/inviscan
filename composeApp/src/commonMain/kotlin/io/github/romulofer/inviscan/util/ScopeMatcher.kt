package io.github.romulofer.inviscan.util

/** Forma normalizada de um padrão de escopo. */
sealed interface ScopePattern {
    fun matches(host: String): Boolean

    /** `true` se o padrão alcança [domain] ou algum subdomínio dele. */
    fun touches(domain: String): Boolean = false

    /** `true` se o padrão cobre **todos** os subdomínios de [domain]. */
    fun coversAllSubdomainsOf(domain: String): Boolean = false
}

private class ExactHost(val host: String) : ScopePattern {
    override fun matches(host: String) = host == this.host
    override fun touches(domain: String) = host == domain || host.endsWith(".$domain")
}

/** `*.example.com`: casa subdomínios, nunca o domínio raiz. */
private class Wildcard(val suffix: String) : ScopePattern { // ".example.com"
    override fun matches(host: String) = host.length > suffix.length && host.endsWith(suffix)
    override fun touches(domain: String) =
        suffix == ".$domain" || suffix.endsWith(".$domain") || domain.endsWith(suffix)

    override fun coversAllSubdomainsOf(domain: String) = suffix == ".$domain" || domain.endsWith(suffix)
}

private class Ipv4(val value: Long) : ScopePattern {
    override fun matches(host: String) = ipv4ToLong(host) == value
}

private class Cidr(val network: Long, val mask: Long) : ScopePattern {
    override fun matches(host: String): Boolean {
        val ip = ipv4ToLong(host) ?: return false
        return (ip and mask) == network
    }
}

/** IPv4 em decimal pontuado estrito (4 octetos de 0 a 255), ou `null`. */
internal fun ipv4ToLong(s: String): Long? {
    val parts = s.split('.')
    if (parts.size != 4) return null
    var v = 0L
    for (p in parts) {
        if (p.isEmpty() || p.length > 3 || !p.all { it in '0'..'9' }) return null
        val n = p.toInt()
        if (n > 255) return null
        v = (v shl 8) or n.toLong()
    }
    return v
}

private val hostRegex =
    Regex("""^(?:[a-z0-9](?:[a-z0-9\-]{0,61}[a-z0-9])?\.)*[a-z0-9](?:[a-z0-9\-]{0,61}[a-z0-9])?$""")
internal val cidrRegex = Regex("""^(\d{1,3}(?:\.\d{1,3}){3})/(\d{1,2})$""")
private val schemePrefix = Regex("^[a-z][a-z0-9+.\\-]*://")

/**
 * Interpreta um padrão de escopo. Devolve `null` se for inválido.
 *
 * Aceita host exato, curinga `*.dominio`, IPv4 e CIDR IPv4.
 */
fun parseScopePattern(raw: String): ScopePattern? {
    var s = raw.trim().lowercase()
    if (s.isEmpty()) return null

    // CIDR: guarda o prefixo antes de remover caminho.
    cidrRegex.find(s)?.let { m ->
        val base = ipv4ToLong(m.groupValues[1])
        val bits = m.groupValues[2].toInt()
        if (base == null || bits > 32) return null
        val mask = if (bits == 0) 0L else (0xFFFFFFFFL shl (32 - bits)) and 0xFFFFFFFFL
        return Cidr(base and mask, mask)
    }

    s = s.replace(schemePrefix, "")
    s = s.substringBefore('/').substringBefore('?').substringBefore('#')
    // Porta (host:porta). IPv6 não é suportado no escopo.
    if (':' in s) s = s.substring(0, s.lastIndexOf(':'))
    if (s.isEmpty()) return null

    ipv4ToLong(s)?.let { return Ipv4(it) }

    if (s.startsWith("*.")) {
        val rest = s.substring(2)
        if ('*' in rest || '.' !in rest || !hostRegex.matches(rest)) return null
        return Wildcard(".$rest")
    }
    if ('*' in s || !hostRegex.matches(s)) return null
    return ExactHost(s)
}

/** `true` se [raw] é um padrão de escopo válido. */
fun isValidScopePattern(raw: String): Boolean = parseScopePattern(raw) != null

/**
 * Decide se um host está no escopo de um programa.
 *
 * "Fora de escopo" sempre vence "dentro de escopo". Sem regras de inclusão,
 * nada é bloqueado (exceto o que estiver na lista de exclusão).
 */
class ScopeMatcher(include: Iterable<String> = emptyList(), exclude: Iterable<String> = emptyList()) {
    private val include = include.mapNotNull(::parseScopePattern)
    private val exclude = exclude.mapNotNull(::parseScopePattern)

    /** `true` se há regras de inclusão definidas. */
    val hasIncludeRules: Boolean get() = include.isNotEmpty()

    /** `true` se não há nenhuma regra. */
    val isEmpty: Boolean get() = include.isEmpty() && exclude.isEmpty()

    fun isInScope(host: String): Boolean {
        val h = hostOf(host)
        if (exclude.any { it.matches(h) }) return false
        if (include.isEmpty()) return true
        return include.any { it.matches(h) }
    }

    /**
     * `true` se o escopo permite varrer [domain]: ele (ou algum subdomínio) está
     * incluído e o próprio [domain] não está excluído. Sem regras de inclusão,
     * só a exclusão explícita do domínio bloqueia.
     */
    fun allowsScanOf(domain: String): Boolean {
        val d = hostOf(domain)
        if (exclude.any { it.matches(d) }) return false
        if (include.isEmpty()) return true
        return include.any { it.touches(d) }
    }

    /**
     * `true` se o escopo cobre todos os subdomínios de [domain] e nenhuma
     * exclusão toca neles. Ferramentas que testam nomes em massa (ffuf) só são
     * seguras nesse caso, porque não dá para filtrar as requisições uma a uma.
     */
    fun coversAllSubdomainsOf(domain: String): Boolean {
        val d = hostOf(domain)
        if (exclude.any { it.touches(d) }) return false
        if (include.isEmpty()) return true
        return include.any { it.coversAllSubdomainsOf(d) }
    }

    /**
     * `true` se dá para varrer as portas do IP [address], para onde um host do escopo aponta. O DNS do
     * alvo pode apontar para a rede de quem escaneia: endereços não públicos só entram se o escopo os incluir.
     */
    fun allowsAddress(address: String): Boolean =
        exclude.none { it.matches(address) } && (isPublicAddress(address) || include.any { it.matches(address) })

    /** Hosts de [hosts] dentro do escopo, preservando a ordem. */
    fun filterInScope(hosts: Iterable<String>): List<String> = hosts.filter(::isInScope)
}

/** Extrai o host de uma URL ou `host:porta`. */
internal fun hostOf(input: String): String {
    var s = input.trim().lowercase()
    s = s.replace(schemePrefix, "")
    s = s.substringBefore('/').substringBefore('?').substringBefore('#')
    if (':' in s) s = s.substring(0, s.lastIndexOf(':'))
    return s
}
