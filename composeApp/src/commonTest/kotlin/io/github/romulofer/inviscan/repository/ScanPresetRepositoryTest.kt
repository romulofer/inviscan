package io.github.romulofer.inviscan.repository

import io.github.romulofer.inviscan.model.ScanPreset
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.platform.InMemoryKeyValueStore
import kotlin.test.Test
import kotlin.test.assertEquals

class ScanPresetRepositoryTest {
    private val prefs = InMemoryKeyValueStore()
    private val repo = ScanPresetRepository(prefs)

    @Test
    fun semValorSalvoUsaPadrao() {
        assertEquals(ScanPreset.Default, repo.load())
    }

    @Test
    fun roundTripDePresetsBuiltIn() {
        for (p in ScanPreset.BuiltIn) {
            repo.save(p)
            assertEquals(p, repo.load())
        }
    }

    @Test
    fun roundTripDePresetPersonalizadoComEtapas() {
        val custom = ScanPreset.custom(setOf(ScanStage.Crtsh, ScanStage.Httprobe, ScanStage.Gowitness))
        repo.save(custom)
        val loaded = repo.load()
        assertEquals(ScanPreset.CustomId, loaded.id)
        assertEquals(custom.stages, loaded.stages)
        assertEquals(custom.noise, loaded.noise)
    }

    @Test
    fun personalizadoSemEtapasValidasVoltaAoPadrao() {
        prefs.putString("last_scan_preset", ScanPreset.CustomId)
        prefs.putStringList("last_custom_stages", listOf("inexistente"))
        assertEquals(ScanPreset.Default, repo.load())
    }

    @Test
    fun idDesconhecidoVoltaAoPadrao() {
        prefs.putString("last_scan_preset", "obsoleto")
        assertEquals(ScanPreset.Default, repo.load())
    }
}
