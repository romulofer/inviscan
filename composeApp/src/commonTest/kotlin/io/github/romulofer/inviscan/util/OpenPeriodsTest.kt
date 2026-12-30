package io.github.romulofer.inviscan.util

import io.github.romulofer.inviscan.model.MaintenanceWindow
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalTime
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class OpenPeriodsTest {
    private val everyDay = DayOfWeek.entries.toSet()

    private fun window(start: String, end: String, zone: String = "UTC", days: Set<DayOfWeek> = everyDay) =
        MaintenanceWindow(days, LocalTime.parse(start), LocalTime.parse(end), zone)

    private fun period(from: String, vararg windows: MaintenanceWindow) =
        windows.toList().openPeriod(Instant.parse(from))?.let { "${it.opensAt} ${it.closesAt}" }

    @Test
    fun exemploDaEspecificacao() {
        // Terça a sábado, 01:00 às 05:00 em São Paulo (UTC-3). 2026-01-05 é segunda-feira.
        val window = window("01:00", "05:00", "America/Sao_Paulo", everyDay - DayOfWeek.SUNDAY - DayOfWeek.MONDAY)
        val tuesday = "2026-01-06T04:00:00Z 2026-01-06T08:00:00Z"
        assertEquals(tuesday, period("2026-01-05T12:00:00Z", window))
        assertEquals(tuesday, period("2026-01-06T04:00:00Z", window))
        assertEquals(tuesday, period("2026-01-06T07:59:59Z", window))
        // Às 05:00 em ponto já está fechada.
        assertEquals("2026-01-07T04:00:00Z 2026-01-07T08:00:00Z", period("2026-01-06T08:00:00Z", window))
        // Depois do sábado, só na terça.
        assertEquals("2026-01-13T04:00:00Z 2026-01-13T08:00:00Z", period("2026-01-10T08:00:00Z", window))
    }

    @Test
    fun passaDaMeiaNoiteEEmenda() {
        val night = window("22:00", "02:00", days = setOf(DayOfWeek.FRIDAY))
        assertEquals("2026-01-09T22:00:00Z 2026-01-10T02:00:00Z", period("2026-01-10T01:00:00Z", night))
        assertEquals("2026-01-16T22:00:00Z 2026-01-17T02:00:00Z", period("2026-01-10T02:00:00Z", night))
        // Fim de semana inteiro: não fecha à meia-noite do sábado.
        val weekend = window("00:00", "00:00", days = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY))
        assertEquals("2026-01-10T00:00:00Z 2026-01-12T00:00:00Z", period("2026-01-10T05:00:00Z", weekend))
    }

    @Test
    fun horaPuladaPeloHorarioDeVerao() {
        // Em Nova York, 2026-03-08 passa de 01:59 (UTC-5) para 03:00 (UTC-4), às 07:00 UTC.
        val zone = "America/New_York"
        val before = "2026-03-08T04:00:00Z"
        // O relógio nunca mostra 02:30: abre e fecha no salto.
        assertEquals("2026-03-08T07:00:00Z 2026-03-08T09:00:00Z", period(before, window("02:30", "05:00", zone)))
        assertEquals("2026-03-08T06:00:00Z 2026-03-08T07:00:00Z", period(before, window("01:00", "02:30", zone)))
        assertEquals("2026-03-08T06:00:00Z 2026-03-08T09:00:00Z", period(before, window("01:00", "05:00", zone)))
        // A janela inteira sumiu: fica para a próxima, mesmo que só na outra semana.
        assertEquals("2026-03-09T06:15:00Z 2026-03-09T06:45:00Z", period(before, window("02:15", "02:45", zone)))
        assertEquals("2026-03-15T06:15:00Z 2026-03-15T06:45:00Z", period(before, window("02:15", "02:45", zone, setOf(DayOfWeek.SUNDAY))))
    }

    @Test
    fun horaRepetidaPeloFimDoHorarioDeVerao() {
        // Em Nova York, 2026-11-01 volta de 01:59 (UTC-4) para 01:00 (UTC-5), às 06:00 UTC.
        val zone = "America/New_York"
        val before = "2026-11-01T03:00:00Z"
        assertEquals("2026-11-01T05:00:00Z 2026-11-01T10:00:00Z", period(before, window("01:00", "05:00", zone)))
        // Fecha na primeira 01:30 e não abre de novo quando ela se repete.
        val short = window("00:30", "01:30", zone)
        assertEquals("2026-11-01T04:30:00Z 2026-11-01T05:30:00Z", period(before, short))
        assertEquals("2026-11-02T05:30:00Z 2026-11-02T06:30:00Z", period("2026-11-01T06:10:00Z", short))
    }

    @Test
    fun diaPuladoPorMudancaDeFuso() {
        // Samoa pulou 2011-12-30, uma sexta-feira.
        val period = period("2011-12-30T05:00:00Z", window("10:00", "12:00", "Pacific/Apia", setOf(DayOfWeek.FRIDAY)))
        assertEquals("2012-01-05T20:00:00Z 2012-01-05T22:00:00Z", period)
    }

    @Test
    fun duasJanelasSoValemJuntas() {
        val from = "2026-01-05T00:00:00Z"
        assertEquals("2026-01-05T03:00:00Z 2026-01-05T05:00:00Z", period(from, window("01:00", "05:00"), window("03:00", "09:00")))
        assertEquals(
            "2026-01-07T03:00:00Z 2026-01-07T05:00:00Z",
            period(from, window("01:00", "05:00"), window("03:00", "09:00", days = setOf(DayOfWeek.WEDNESDAY))),
        )
        assertNull(period(from, window("01:00", "05:00"), window("05:00", "09:00")))
    }

    @Test
    fun janelaInutilizavelNuncaAbre() {
        assertNull(period("2026-01-05T00:00:00Z", window("01:00", "05:00", "Marte/Olympus")))
        assertNull(period("2026-01-05T00:00:00Z", window("01:00", "05:00", "SYSTEM")))
        assertNull(period("2026-01-05T00:00:00Z", window("01:00", "05:00", days = emptySet())))
    }

    /** Confere minuto a minuto com o que o relógio de parede mostra, em volta das duas mudanças do ano. */
    @Test
    fun coincideComORelogioDeParede() {
        val zones = listOf("America/New_York", "Europe/London", "Australia/Lord_Howe", "America/Sao_Paulo")
        val changes = listOf("2026-03-08T07:00:00Z", "2026-03-29T01:00:00Z", "2026-04-04T15:00:00Z", "2026-10-03T15:30:00Z").map(Instant::parse)
        for (zone in zones) for (w in listOf(window("01:15", "05:00", zone), window("23:00", "02:20", zone), window("02:10", "02:50", zone))) {
            for (change in changes) for (minute in 0 until 24 * 60 step 5) {
                val at = change - 12.hours + minute.minutes
                val clock = with(kotlinx.datetime.TimeZone.of(zone)) { at.toLocalDateTime().time }
                val expected = if (w.closesNextDay) clock >= w.start || clock < w.end else clock >= w.start && clock < w.end
                val period = listOf(w).openPeriod(at)!!
                // Na volta do horário de verão, a hora repetida não reabre a janela: só pode estar mais fechada, nunca mais aberta.
                val open = period.opensAt <= at
                if (open != expected) assertEquals(true, expected && repeats(zone, at), "$zone $w $at")
            }
        }
    }

    /** O relógio já mostrou esta hora antes, neste mesmo dia. */
    private fun repeats(zone: String, at: Instant): Boolean = with(kotlinx.datetime.TimeZone.of(zone)) {
        listOf(30.minutes, 1.hours).any { (at - it).toLocalDateTime() == at.toLocalDateTime() }
    }

    @Test
    fun sobreviveAoDisco() {
        val window = window("01:00", "05:00", "America/Sao_Paulo", setOf(DayOfWeek.TUESDAY))
        val json = Json.encodeToString(window)
        assertEquals("""{"days":["TUESDAY"],"start":"01:00","end":"05:00","timeZone":"America/Sao_Paulo"}""", json)
        assertEquals(window, Json.decodeFromString(json))
    }
}
