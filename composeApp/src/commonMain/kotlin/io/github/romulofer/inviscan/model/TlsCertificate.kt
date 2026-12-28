package io.github.romulofer.inviscan.model

import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.Serializable

/** Certificado que o servidor apresentou, válido ou não. */
@Serializable
data class TlsCertificate(
    val subject: String,
    val issuer: String,
    /** Nomes e IPs para os quais ele vale (SAN). */
    val names: List<String> = emptyList(),
    /** Em UTC, como [notAfter]. */
    val notBefore: LocalDateTime,
    val notAfter: LocalDateTime,
    /** Impressão digital: sha256 do certificado inteiro. */
    val sha256: String,
)
