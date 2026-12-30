package io.github.romulofer.inviscan.service.audit

import io.github.romulofer.inviscan.model.AuditProfile
import io.github.romulofer.inviscan.model.AuditResumption
import io.github.romulofer.inviscan.model.AuditWindow
import io.github.romulofer.inviscan.model.AuthorizationAck

/** Com que identidade, regras e autorização um scan rodou, inclusive cada retomada. */
class ScanTrail(
    val scanId: String,
    /** O que o perfil aplicava no início. */
    val profile: AuditProfile? = null,
    val authorization: AuthorizationAck? = null,
    val window: AuditWindow? = null,
    val resumptions: List<AuditResumption> = emptyList(),
)
