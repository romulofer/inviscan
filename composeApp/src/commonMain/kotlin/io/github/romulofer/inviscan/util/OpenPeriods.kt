package io.github.romulofer.inviscan.util

import io.github.romulofer.inviscan.model.MaintenanceWindow
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.offsetAt
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/** Aberto de [opensAt], inclusive, até [closesAt], exclusive. Se já está aberto, pode ter aberto antes de [opensAt]. */
data class OpenPeriod(val opensAt: Instant, val closesAt: Instant)

/**
 * O período em que todas as janelas estão abertas em [from] ou, se alguma não está, o próximo.
 * Nulo se elas nunca coincidem ou se o fuso de alguma não existe neste aparelho.
 */
fun List<MaintenanceWindow>.openPeriod(from: Instant): OpenPeriod? {
    require(isNotEmpty())
    var at = from
    while (at <= from + LOOKAHEAD_DAYS.days) {
        val periods = map { it.openPeriod(at) ?: return null }
        val opensAt = periods.maxOf { it.opensAt }
        val closesAt = periods.minOf { it.closesAt }
        if (opensAt < closesAt) return OpenPeriod(opensAt, closesAt)
        at = opensAt
    }
    return null
}

private fun MaintenanceWindow.openPeriod(from: Instant): OpenPeriod? {
    val zone = timeZoneOf(timeZone) ?: return null
    val today = from.toLocalDateTime(zone).date
    var found: OpenPeriod? = null
    // Dois dias atrás: a janela que passa da meia-noite começou ontem, e um país já pulou um dia inteiro ao mudar de fuso.
    for (offset in -2..LOOKAHEAD_DAYS) {
        val date = today + DatePeriod(days = offset)
        if (date.dayOfWeek !in days) continue
        val opensAt = LocalDateTime(date, start).firstInstantIn(zone)
        val closesAt = LocalDateTime(if (closesNextDay) date + DatePeriod(days = 1) else date, end).firstInstantIn(zone)
        // Uma janela que cabe inteira na hora pulada pelo horário de verão não existe naquele dia.
        if (closesAt <= opensAt || closesAt <= from) continue
        found = when {
            found == null -> OpenPeriod(opensAt, closesAt)
            // Emendada na anterior: não fecha entre as duas.
            opensAt <= found.closesAt -> OpenPeriod(found.opensAt, maxOf(found.closesAt, closesAt))
            else -> return found
        }
    }
    return found
}

/** Nulo se [id] não é um fuso conhecido. */
fun timeZoneOf(id: String): TimeZone? = if (id == "SYSTEM") null else runCatching { TimeZone.of(id) }.getOrNull()

/**
 * O instante em que o relógio de [zone] mostra esta hora pela primeira vez. Se o horário de verão
 * a pula, é o instante do salto: o relógio passa direto para depois dela.
 */
private fun LocalDateTime.firstInstantIn(zone: TimeZone): Instant {
    val guess = toInstant(zone)
    if (guess.toLocalDateTime(zone) == this) return guess
    // Numa hora pulada, [guess] usa a diferença antiga e cai depois do salto; com a nova, cai antes dele.
    val offset = zone.offsetAt(guess)
    var before = toInstant(offset).epochSeconds
    var after = guess.epochSeconds
    while (after - before > 1) {
        val middle = before + (after - before) / 2
        if (zone.offsetAt(Instant.fromEpochSeconds(middle)) == offset) after = middle else before = middle
    }
    return Instant.fromEpochSeconds(after)
}

/** Duas semanas e um dia: a única abertura da semana pode cair na hora pulada pelo horário de verão. */
private const val LOOKAHEAD_DAYS = 15
