package io.github.romulofer.inviscan.service.queue

import io.github.romulofer.inviscan.model.AuditPreset
import io.github.romulofer.inviscan.model.AuthorizationAck
import io.github.romulofer.inviscan.model.MaintenanceWindow
import io.github.romulofer.inviscan.model.WindowOverride
import io.github.romulofer.inviscan.service.ScanRequest
import io.github.romulofer.inviscan.service.checkpoint.toPreset
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Instant

@Serializable
enum class JobStatus {
    /** Sobrou de quando o app fechou: só roda se o usuário mandar continuar. */
    @SerialName("held") Held,
    @SerialName("queued") Queued,
    /** A janela está fechada: roda sozinho quando ela abrir, se o app estiver aberto. */
    @SerialName("waiting") Waiting,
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
    /** Ver [ScanRequest.window]. */
    val window: MaintenanceWindow? = null,
    val windowOverride: WindowOverride? = null,
    /** Quando a janela abre, se o pedido está [JobStatus.Waiting]. Nulo se nunca. */
    val opensAt: Instant? = null,
    /** Vezes seguidas em que a janela fechou sem que o scan terminasse nenhuma etapa nova. */
    val stalls: Int = 0,
    /** Etapas terminadas quando a janela fechou pela última vez. */
    val stagesDone: Int = 0,
) {
    /** Nulo se o preset tem etapas que esta versão do app não conhece. */
    fun toRequest(): ScanRequest? = preset.toPreset()?.let { ScanRequest(domain, it, profileId, authorization, window, windowOverride) }
}
