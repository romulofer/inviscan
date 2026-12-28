package io.github.romulofer.inviscan.repository

import io.github.romulofer.inviscan.platform.KeyValueStore

/** Como verificar quais hosts respondem, guardado nas preferências. */
class LivenessSettings(private val prefs: KeyValueStore) {
    /** `false`, o padrão: o prober nativo, que também coleta título, tecnologias e certificado. */
    var prefersHttprobe: Boolean
        get() = prefs.getString(KEY) == HTTPROBE
        set(value) = if (value) prefs.putString(KEY, HTTPROBE) else prefs.remove(KEY)

    private companion object {
        const val KEY = "liveness_tool"
        const val HTTPROBE = "httprobe"
    }
}
