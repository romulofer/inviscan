package io.github.romulofer.inviscan.repository

import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.platform.KeyValueStore

/** Fontes passivas que o usuário ligou, guardadas nas preferências. Todas começam desligadas. */
class SourceSettings(private val prefs: KeyValueStore) {
    val enabled: Set<ScanStage>
        get() = prefs.getStringList(KEY).orEmpty().mapNotNull(ScanStage::fromName).filterTo(linkedSetOf()) { it.isSource }

    fun set(source: ScanStage, on: Boolean) {
        require(source.isSource) { "$source não é uma fonte" }
        prefs.putStringList(KEY, (if (on) enabled + source else enabled - source).sorted().map { it.storedName })
    }

    private companion object {
        const val KEY = "enabled_sources"
    }
}
