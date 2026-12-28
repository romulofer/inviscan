package io.github.romulofer.inviscan.repository

import io.github.romulofer.inviscan.platform.InMemoryKeyValueStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DnsSettingsTest {
    private val prefs = InMemoryKeyValueStore()
    private val settings = DnsSettings(prefs)

    @Test
    fun padraoEhCloudflare() {
        assertEquals(DnsProvider.Cloudflare, settings.provider)
        assertEquals("https://cloudflare-dns.com/dns-query", settings.endpoint)
    }

    @Test
    fun escolhaPersiste() {
        settings.choose(DnsProvider.Google)
        assertEquals(DnsProvider.Google, DnsSettings(prefs).provider)
        assertTrue(settings.chooseCustom(" https://dns.exemplo.com:8443/dns-query{?dns} "))
        assertEquals("https://dns.exemplo.com:8443/dns-query", DnsSettings(prefs).endpoint)
        settings.choose(DnsProvider.Cloudflare)
        // A URL digitada continua disponível.
        assertEquals("https://dns.exemplo.com:8443/dns-query", settings.customUrl)
    }

    @Test
    fun urlInvalidaMantemAEscolhaAnterior() {
        settings.choose(DnsProvider.Google)
        assertFalse(settings.chooseCustom("http://dns.exemplo.com/dns-query"))
        assertEquals(DnsProvider.Google, settings.provider)
        assertEquals("", settings.customUrl)
    }

    @Test
    fun validaUrl() {
        for (bad in listOf("", "dns.exemplo.com", "http://x.com", "https://", "https://x.com/a b", "https://u:p@x.com/", "https://x.com/#f")) {
            assertNull(DnsSettings.normalizeDohUrl(bad), bad)
        }
        assertEquals("https://x.com", DnsSettings.normalizeDohUrl("https://x.com"))
    }

    @Test
    fun preferenciaCorrompidaVoltaAoPadrao() {
        prefs.putString("dns_provider", "custom")
        prefs.putString("dns_custom_url", "lixo")
        assertEquals(DnsProvider.Cloudflare, settings.provider)
        assertEquals("https://cloudflare-dns.com/dns-query", settings.endpoint)
    }
}
