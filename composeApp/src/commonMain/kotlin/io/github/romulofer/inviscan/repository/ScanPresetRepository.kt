package io.github.romulofer.inviscan.repository

import io.github.romulofer.inviscan.model.ScanPreset
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.platform.KeyValueStore

/** Lembra o último preset usado (e, no modo personalizado, as etapas). */
class ScanPresetRepository(private val prefs: KeyValueStore) {
    fun load(): ScanPreset {
        val id = prefs.getString(PRESET_KEY)
        if (id == ScanPreset.CustomId) {
            val stages = prefs.getStringList(STAGES_KEY).orEmpty().mapNotNull(ScanStage::fromName).toSet()
            if (stages.isNotEmpty()) return ScanPreset.custom(stages)
        }
        return ScanPreset.byId(id) ?: ScanPreset.Default
    }

    fun save(preset: ScanPreset) {
        prefs.putString(PRESET_KEY, preset.id)
        if (preset.id == ScanPreset.CustomId) prefs.putStringList(STAGES_KEY, preset.stages.map { it.storedName })
    }

    private companion object {
        const val PRESET_KEY = "last_scan_preset"
        const val STAGES_KEY = "last_custom_stages"
    }
}
