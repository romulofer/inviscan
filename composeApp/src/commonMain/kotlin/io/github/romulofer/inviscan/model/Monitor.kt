package io.github.romulofer.inviscan.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/** Scan que se repete sozinho. Compara cada execução com as anteriores e avisa conforme [notify]. */
@Serializable
data class Monitor(
    val id: String,
    /** Já validado e normalizado. */
    val domain: String,
    val preset: AuditPreset,
    val profileId: String? = null,
    val intervalHours: Int,
    val notify: NotifyRule,
    /** Dada ao criar o monitor e usada em todas as execuções. Nula só se o preset não tem etapas ativas. */
    val authorization: AuthorizationAck? = null,
    /** Vale junto com a do perfil: só roda com as duas abertas. */
    val window: MaintenanceWindow? = null,
    val enabled: Boolean = true,
    /** Da mais recente para a mais antiga. */
    val runs: List<MonitorRun> = emptyList(),
) {
    val lastRun: MonitorRun? get() = runs.firstOrNull()

    /** Nulo se nunca rodou: já está na hora. */
    val nextRunAt: Instant? get() = lastRun?.let { it.startedAt + intervalHours.hours }

    fun isDue(now: Instant): Boolean {
        val last = lastRun?.startedAt ?: return true
        // O relógio voltou: melhor rodar antes da hora do que ficar parado até alcançá-la.
        return now < last || now >= last + intervalHours.hours
    }

    companion object {
        /** Intervalos oferecidos. As fontes passivas são serviços públicos: não faz sentido consultá-las a toda hora. */
        val Intervals = listOf(1, 6, 12, 24, 72, 168)
        const val DEFAULT_INTERVAL = 24
    }
}

/** O que faz um monitor avisar. */
@Serializable
enum class NotifyRule(
    /** Etapa sem a qual nada disso é detectado. */
    private val needs: ScanStage? = null,
) {
    @SerialName("newHost") NewHost,
    @SerialName("newLiveHost") NewLiveHost(ScanStage.Httprobe),
    @SerialName("newFinding") NewFinding(ScanStage.Dns),
    @SerialName("anyChange") AnyChange;

    fun matches(changes: MonitorChanges): Boolean = when (this) {
        NewHost -> !changes.newHosts.isEmpty
        NewLiveHost -> !changes.newLive.isEmpty
        NewFinding -> !changes.newFindings.isEmpty
        AnyChange -> !changes.isEmpty
    }

    companion object {
        fun availableFor(preset: ScanPreset): List<NotifyRule> = entries.filter { it.needs == null || it.needs in preset.stages }

        fun defaultFor(preset: ScanPreset): NotifyRule = NewFinding.takeIf { it in availableFor(preset) } ?: NewHost
    }
}

@Serializable
enum class MonitorRunStatus {
    /** Na fila, em andamento ou cortada pelo fechamento do app: neste caso, continua na próxima verificação. */
    @SerialName("running") Running,
    @SerialName("done") Done,
    @SerialName("failed") Failed,
    @SerialName("cancelled") Cancelled,
}

@Serializable
data class MonitorRun(
    /** Id do scan no histórico. Nulo se nenhum chegou a ser pedido. */
    val scanId: String? = null,
    val startedAt: Instant,
    val status: MonitorRunStatus = MonitorRunStatus.Running,
    val hosts: Int = 0,
    /** Nulo na primeira execução, que não tem com o que comparar. */
    val changes: MonitorChanges? = null,
    /** Por que falhou, já sem segredos. */
    val message: String? = null,
    /** Vezes seguidas em que foi cortada sem terminar nenhuma etapa nova. */
    val stalls: Int = 0,
    /** Etapas terminadas quando foi retomada pela última vez. */
    val stagesDone: Int = 0,
)

/** O que mudou desde a execução anterior do mesmo monitor. */
@Serializable
data class MonitorChanges(
    val newHosts: ChangeList = ChangeList(),
    val newLive: ChangeList = ChangeList(),
    val newFindings: ChangeList = ChangeList(),
    val goneHosts: ChangeList = ChangeList(),
    val goneLive: ChangeList = ChangeList(),
    val goneFindings: ChangeList = ChangeList(),
) {
    val isEmpty: Boolean get() = listOf(newHosts, newLive, newFindings, goneHosts, goneLive, goneFindings).all { it.isEmpty }
}

/** [hosts] traz só os primeiros: a lista completa está no scan. */
@Serializable
data class ChangeList(val count: Int = 0, val hosts: List<String> = emptyList()) {
    val isEmpty: Boolean get() = count == 0

    companion object {
        private const val MAX_LISTED = 20

        fun of(hosts: Collection<String>) = ChangeList(hosts.size, hosts.sorted().take(MAX_LISTED))
    }
}
