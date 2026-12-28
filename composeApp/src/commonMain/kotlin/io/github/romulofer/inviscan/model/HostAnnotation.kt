package io.github.romulofer.inviscan.model

import kotlinx.serialization.Serializable

/** Marcação manual de um host. Vale para todos os scans de [domain], não só para um. */
@Serializable
data class HostAnnotation(
    val domain: String,
    val host: String,
    val favorite: Boolean = false,
    val note: String = "",
) {
    /** `true` se não há nada a guardar. */
    val isEmpty: Boolean get() = !favorite && note.isBlank()
}
