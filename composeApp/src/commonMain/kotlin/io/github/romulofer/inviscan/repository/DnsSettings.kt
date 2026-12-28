package io.github.romulofer.inviscan.repository

import io.github.romulofer.inviscan.platform.KeyValueStore

/**
 * Servidores DNS sobre HTTPS oferecidos nas Configurações. O Quad9 fica de fora:
 * só aceita HTTP/2, e o transporte do app fala HTTP/1.1.
 */
enum class DnsProvider(val id: String, val label: String, val endpoint: String?) {
    Cloudflare("cloudflare", "Cloudflare", "https://cloudflare-dns.com/dns-query"),
    Google("google", "Google", "https://dns.google/dns-query"),

    /** URL digitada pelo usuário; ver [DnsSettings.customUrl]. */
    Custom("custom", "", null),
}

/** Servidor DNS escolhido, guardado nas preferências. */
class DnsSettings(private val prefs: KeyValueStore) {
    val provider: DnsProvider
        get() {
            val saved = DnsProvider.entries.firstOrNull { it.id == prefs.getString(KEY_PROVIDER) } ?: DEFAULT
            return if (saved == DnsProvider.Custom && normalizeDohUrl(customUrl) == null) DEFAULT else saved
        }

    val customUrl: String get() = prefs.getString(KEY_CUSTOM_URL).orEmpty()

    val endpoint: String get() = provider.endpoint ?: checkNotNull(normalizeDohUrl(customUrl))

    fun choose(provider: DnsProvider) {
        require(provider != DnsProvider.Custom) { "use chooseCustom" }
        prefs.putString(KEY_PROVIDER, provider.id)
    }

    /** Passa a usar [url]. Se for inválida, não muda nada e devolve `false`. */
    fun chooseCustom(url: String): Boolean {
        val normalized = normalizeDohUrl(url) ?: return false
        prefs.putString(KEY_CUSTOM_URL, normalized)
        prefs.putString(KEY_PROVIDER, DnsProvider.Custom.id)
        return true
    }

    /** Identificar a rede (ASN) dos IPs encontrados. */
    var asnLookup: Boolean
        get() = prefs.getString(KEY_ASN_LOOKUP) != OFF
        set(value) = if (value) prefs.remove(KEY_ASN_LOOKUP) else prefs.putString(KEY_ASN_LOOKUP, OFF)

    companion object {
        private const val KEY_ASN_LOOKUP = "asn_lookup"
        private const val OFF = "off"
        private const val KEY_PROVIDER = "dns_provider"
        private const val KEY_CUSTOM_URL = "dns_custom_url"
        private val DEFAULT = DnsProvider.Cloudflare
        private val urlRegex = Regex("""^https://[a-zA-Z0-9.\-]+(?::\d{1,5})?(?:/[^\s#{}]*)?$""")

        /** URL DoH utilizável, sem o sufixo `{?dns}` da RFC 8484, ou `null`. Só aceita `https`. */
        fun normalizeDohUrl(url: String): String? =
            url.trim().removeSuffix("{?dns}").takeIf(urlRegex::matches)
    }
}
