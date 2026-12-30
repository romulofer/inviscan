package io.github.romulofer.inviscan.model

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.serialization.Serializable

/** Horário semanal em que os scans podem rodar. */
@Serializable
data class MaintenanceWindow(
    /** Dias em que ela abre. A que passa da meia-noite fecha no dia seguinte. */
    val days: Set<DayOfWeek>,
    val start: LocalTime,
    /** Neste horário já está fechada. Igual a [start]: fica aberta 24 horas. */
    val end: LocalTime,
    /** Id da base IANA, como `America/Sao_Paulo`. */
    val timeZone: String,
) {
    val closesNextDay: Boolean get() = end <= start
}

/** Confirmação de que um scan pode rodar fora da janela. Vale só para ele, até o app fechar. */
@Serializable
data class WindowOverride(
    /** Frase aceita, no idioma em que foi mostrada. */
    val text: String,
    val confirmedAt: LocalDateTime,
)

/** O que decidiu o horário de um scan, além da janela do perfil, que está em [AuditProfile]. */
@Serializable
data class AuditWindow(
    /** Janela própria do monitor que pediu o scan. */
    val monitor: MaintenanceWindow? = null,
    val override: WindowOverride? = null,
)
