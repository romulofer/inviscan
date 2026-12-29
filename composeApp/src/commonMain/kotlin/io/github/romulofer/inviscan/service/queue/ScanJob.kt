package io.github.romulofer.inviscan.service.queue

import io.github.romulofer.inviscan.model.AuditPreset
import io.github.romulofer.inviscan.model.AuthorizationAck
import io.github.romulofer.inviscan.service.ScanRequest
import io.github.romulofer.inviscan.service.checkpoint.toPreset
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class JobStatus {
    /** Sobrou de quando o app fechou: só roda se o usuário mandar continuar. */
    @SerialName("held") Held,
    @SerialName("queued") Queued,
    @SerialName("running") Running,
    @SerialName("done") Done,
    @SerialName("failed") Failed,
    @SerialName("cancelled") Cancelled;

    val isFinished: Boolean get() = this == Done || this == Failed || this == Cancelled
}

/** Scan pedido pelo usuário ou por um monitor. [id] é também o do scan no histórico. */
@Serializable
data class ScanJob(
    val id: String,
    val domain: String,
    val preset: AuditPreset,
    val profileId: String? = null,
    val authorization: AuthorizationAck? = null,
    val addedAt: LocalDateTime,
    val status: JobStatus = JobStatus.Queued,
    /** Continua um scan interrompido em vez de começar outro. */
    val resume: Boolean = false,
    /** Por que falhou, já sem segredos. */
    val message: String? = null,
    /** Monitor que pediu o scan. Nulo se foi o usuário. */
    val monitorId: String? = null,
) {
    /** Nulo se o preset tem etapas que esta versão do app não conhece. */
    fun toRequest(): ScanRequest? = preset.toPreset()?.let { ScanRequest(domain, it, profileId, authorization) }
}
