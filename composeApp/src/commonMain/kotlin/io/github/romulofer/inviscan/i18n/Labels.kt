package io.github.romulofer.inviscan.i18n

fun presetName(s: Strings, id: String) = when (id) {
    "passive" -> s.presetPassive
    "quick" -> s.presetQuick
    "complete" -> s.presetComplete
    "discreet" -> s.presetDiscreet
    else -> s.presetCustom
}
