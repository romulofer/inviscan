package io.github.romulofer.inviscan.repository

import io.github.romulofer.inviscan.model.ScanPreset
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.platform.InMemoryKeyValueStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SourceSettingsTest {
    private val prefs = InMemoryKeyValueStore()
    private val settings = SourceSettings(prefs)

    @Test
    fun fontesComecamDesligadasEAEscolhaPersiste() {
        assertEquals(emptySet(), settings.enabled)
        settings.set(ScanStage.Shodan, true)
        settings.set(ScanStage.Wayback, true)
        assertEquals(setOf(ScanStage.Wayback, ScanStage.Shodan), SourceSettings(prefs).enabled)
        settings.set(ScanStage.Shodan, false)
        assertEquals(setOf(ScanStage.Wayback), SourceSettings(prefs).enabled)
        assertFailsWith<IllegalArgumentException> { settings.set(ScanStage.Ffuf, true) }
    }

    @Test
    fun presetProntoUsaTodasAsLigadasEOPersonalizadoSoAsEscolhidas() {
        val on = setOf(ScanStage.Wayback, ScanStage.Shodan)
        assertEquals(ScanPreset.Passive.stages + on, ScanPreset.Passive.withSources(on).stages)
        assertTrue(ScanPreset.Passive.withSources(on).isPassiveOnly)
        val custom = ScanPreset.custom(setOf(ScanStage.Crtsh, ScanStage.Wayback, ScanStage.VirusTotal))
        assertEquals(setOf(ScanStage.Crtsh, ScanStage.Wayback), custom.withSources(on).stages)
    }

    @Test
    fun todaFonteComChaveTemUmaEtapa() {
        assertEquals(KeyedSource.entries, ScanStage.Sources.mapNotNull(KeyedSource::of))
    }

    @Test
    fun consultaDeRedeEVerificadorDeAtivosPersistem() {
        assertTrue(DnsSettings(prefs).asnLookup)
        DnsSettings(prefs).asnLookup = false
        assertFalse(DnsSettings(prefs).asnLookup)
        assertFalse(LivenessSettings(prefs).prefersHttprobe)
        LivenessSettings(prefs).prefersHttprobe = true
        assertTrue(LivenessSettings(prefs).prefersHttprobe)
    }
}
