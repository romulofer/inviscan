package io.github.romulofer.inviscan.ui

import io.github.romulofer.inviscan.i18n.StringsEn
import io.github.romulofer.inviscan.i18n.StringsPt
import io.github.romulofer.inviscan.i18n.windowName
import io.github.romulofer.inviscan.model.MaintenanceWindow
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WindowDraftTest {
    private val window = MaintenanceWindow(DayOfWeek.entries.drop(1).take(5).toSet(), LocalTime(1, 0), LocalTime(5, 0), "America/Sao_Paulo")

    @Test
    fun leOQueFoiDigitado() {
        assertEquals(window, WindowDraft.of(window).window)
        assertEquals(LocalTime(1, 5), WindowDraft(true, start = " 1:05 ").startTime)
        assertTrue(WindowDraft(enabled = true).isValid)
        val draft = WindowDraft.of(window)
        for (bad in listOf(draft.copy(start = "25:00"), draft.copy(end = "5"), draft.copy(end = ""), draft.copy(zone = "Brasil"), draft.copy(days = emptySet()))) {
            assertFalse(bad.isValid, "$bad")
            // Desligada, o que ficou digitado não importa.
            assertTrue(bad.copy(enabled = false).isValid)
            assertNull(bad.copy(enabled = false).window)
        }
    }

    @Test
    fun descreveAJanela() {
        assertEquals("Ter–Sáb, 01:00–05:00 (America/Sao_Paulo)", windowName(StringsPt, window))
        assertEquals("Mon, Wed, Thu, 01:00–05:00 (America/Sao_Paulo)", windowName(StringsEn, window.copy(days = setOf(DayOfWeek.THURSDAY, DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY))))
        assertEquals("Every day, 01:00–05:00 (America/Sao_Paulo)", windowName(StringsEn, window.copy(days = DayOfWeek.entries.toSet())))
    }
}
