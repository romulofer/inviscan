package io.github.romulofer.inviscan.util

import io.github.romulofer.inviscan.model.HostRecord
import io.github.romulofer.inviscan.model.TlsCertificate

/** O que dois domínios têm em comum, do indício mais forte ao mais fraco. */
enum class RelationKind { Certificate, Analytics, Favicon }

/** Um indício de que outro domínio tem o mesmo dono. */
data class RelatedLink(
    val kind: RelationKind,
    /** Impressão digital do certificado, conta de medição ou hash do favicon. */
    val value: String,
    /** Nomes do outro domínio que têm [value]. */
    val names: List<String>,
    /** Hosts deste scan que têm [value]. */
    val hosts: List<String>,
)

/** Domínio fora do que foi escaneado, com o que o liga a ele. É só uma sugestão: pode não estar no escopo. */
data class RelatedAsset(val domain: String, val links: List<RelatedLink>)

/**
 * Domínios que parecem ter o mesmo dono de [domain], comparando os [hosts] do scan dele com os de
 * outros scans ([others]). Os certificados também bastam sozinhos: listam os nomes para os quais
 * valem. Não acessa a rede.
 */
fun findRelatedAssets(hosts: Collection<HostRecord>, domain: String, others: Collection<HostRecord> = emptyList()): List<RelatedAsset> {
    val own = registrableDomain(domain)
    val (mine, foreign) = (hosts + others).partition { registrableDomain(it.host) == own }
    val found = hashMapOf<String, MutableMap<Pair<RelationKind, String>, Shared>>()
    fun link(kind: RelationKind, value: String, name: String, host: String) {
        val shared = found.getOrPut(registrableDomain(name)) { hashMapOf() }.getOrPut(kind to value) { Shared() }
        shared.names += name
        shared.hosts += host
    }

    val theirs = hashMapOf<Pair<RelationKind, String>, MutableList<String>>()
    for (host in foreign) for (key in keysOf(host)) theirs.getOrPut(key) { mutableListOf() } += host.host
    val scanned = hosts.mapTo(hashSetOf()) { it.host }
    for (host in mine) {
        if (host.host !in scanned) continue
        for (certificate in ownCertificates(host)) {
            certificate.names.filter { isDomainName(it) && registrableDomain(it.removePrefix("*.")) != own }
                .forEach { link(RelationKind.Certificate, certificate.sha256, it.removePrefix("*."), host.host) }
        }
        for (key in keysOf(host)) theirs[key]?.forEach { link(key.first, key.second, it, host.host) }
    }
    return found.map { (related, links) ->
        RelatedAsset(
            related,
            links.map { (key, shared) -> RelatedLink(key.first, key.second, shared.names.toList(), shared.hosts.toList()) }
                .sortedWith(compareBy({ it.kind }, { it.value })),
        )
    }.sortedWith(compareBy<RelatedAsset> { it.links.first().kind }.thenByDescending { it.links.distinctBy(RelatedLink::kind).size }.thenBy { it.domain })
}

/** Se [host] tem algo que possa ligá-lo a outro domínio. */
internal fun hasRelationKeys(host: HostRecord) = keysOf(host).isNotEmpty()

private class Shared {
    val names = sortedSetOf<String>()
    val hosts = sortedSetOf<String>()
}

private fun keysOf(host: HostRecord): List<Pair<RelationKind, String>> =
    ownCertificates(host).map { RelationKind.Certificate to it.sha256 } +
        host.analyticsIds.map { RelationKind.Analytics to it } +
        listOfNotNull(host.faviconHash?.let { RelationKind.Favicon to "$it" })

/**
 * Certificados que valem para [host]. Os demais são o padrão do servidor de hospedagem, e os das
 * redes de distribuição juntam clientes que não têm relação entre si.
 */
private fun ownCertificates(host: HostRecord): List<TlsCertificate> = host.certificates.filter { certificate ->
    val owner = commonName.find(certificate.subject)?.groupValues?.get(1)?.trim()?.removePrefix("*.")?.lowercase()?.let(::registrableDomain)
    (owner !in sharedCertificateOwners || owner == registrableDomain(host.host)) && certificate.names.any { covers(it, host.host) }
}

private val commonName = Regex("""(?:^|,)\s?CN=([^,]+)""", RegexOption.IGNORE_CASE)

private val sharedCertificateOwners = setOf(
    "cloudflaressl.com", "incapsula.com", "imperva.com", "fastly.net", "akamai.net", "akamaized.net", "cloudfront.net", "azureedge.net",
)

/** Um curinga vale para um nível só. */
private fun covers(name: String, host: String) =
    name == host || (name.startsWith("*.") && host.substringAfter('.', "") == name.removePrefix("*."))

private fun isDomainName(name: String) = '.' in name && ':' !in name && ipv4ToLong(name) == null

/** Segundo nível reservado em muitos países: `com.br`, `co.uk`. */
private val secondLevels = setOf("com", "co", "net", "org", "gov", "gob", "gouv", "edu", "ac", "mil", "or", "ne", "go", "gen", "nom", "ind", "adm", "art", "blog", "eco")

/**
 * Domínio que alguém registrou: `a.b.example.com.br` vira `example.com.br`. Aproximação sem a lista
 * pública de sufixos: num sufixo incomum, o resultado pode ser curto demais.
 */
internal fun registrableDomain(host: String): String {
    val labels = host.lowercase().trimEnd('.').split('.')
    val size = if (labels.last().length == 2 && labels.getOrNull(labels.size - 2) in secondLevels) 3 else 2
    return labels.takeLast(size).joinToString(".")
}
