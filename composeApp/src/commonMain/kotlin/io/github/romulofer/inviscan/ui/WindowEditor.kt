package io.github.romulofer.inviscan.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.model.MaintenanceWindow
import io.github.romulofer.inviscan.util.timeZoneOf
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone

/** Janela em edição, como o usuário a digitou. */
data class WindowDraft(
    val enabled: Boolean = false,
    val days: Set<DayOfWeek> = DayOfWeek.entries.toSet(),
    val start: String = "01:00",
    val end: String = "05:00",
    val zone: String = TimeZone.currentSystemDefault().id,
) {
    val startTime: LocalTime? get() = timeOf(start)
    val endTime: LocalTime? get() = timeOf(end)
    val zoneOk: Boolean get() = timeZoneOf(zone.trim()) != null
    val isValid: Boolean get() = !enabled || window != null

    /** Nula se desligada ou inválida: ver [isValid]. */
    val window: MaintenanceWindow? get() {
        if (!enabled || days.isEmpty() || !zoneOk) return null
        return MaintenanceWindow(days, startTime ?: return null, endTime ?: return null, zone.trim())
    }

    companion object {
        fun of(window: MaintenanceWindow?): WindowDraft =
            if (window == null) WindowDraft() else WindowDraft(true, window.days, window.start.toString(), window.end.toString(), window.timeZone)

        /** Aceita `1:00`. */
        private fun timeOf(text: String): LocalTime? {
            val (hour, minute) = Regex("(\\d{1,2}):(\\d{2})").matchEntire(text.trim())?.destructured ?: return null
            return runCatching { LocalTime(hour.toInt(), minute.toInt()) }.getOrNull()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WindowEditor(s: Strings, draft: WindowDraft, enableLabel: String, help: String, onChange: (WindowDraft) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(enableLabel)
                Text(help, style = MaterialTheme.typography.bodySmall)
            }
            Switch(draft.enabled, { onChange(draft.copy(enabled = it)) })
        }
        if (!draft.enabled) return@Column
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DayOfWeek.entries.forEach { day ->
                val on = day in draft.days
                FilterChip(on, { onChange(draft.copy(days = if (on) draft.days - day else draft.days + day)) }, { Text(s.weekDays[day.ordinal]) })
            }
        }
        if (draft.days.isEmpty()) Text(s.windowNoDays, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TimeField(s, s.windowStartLabel, draft.start, draft.startTime != null, Modifier.weight(1f)) { onChange(draft.copy(start = it)) }
            TimeField(s, s.windowEndLabel, draft.end, draft.endTime != null, Modifier.weight(1f)) { onChange(draft.copy(end = it)) }
        }
        if (draft.window?.closesNextDay == true) Text(s.windowNextDay, style = MaterialTheme.typography.bodySmall)
        ZoneField(s, draft) { onChange(draft.copy(zone = it)) }
    }
}

@Composable
private fun TimeField(s: Strings, label: String, value: String, ok: Boolean, modifier: Modifier, onChange: (String) -> Unit) = OutlinedTextField(
    value, onChange,
    label = { Text(label) },
    singleLine = true,
    isError = !ok,
    supportingText = if (!ok) ({ Text(s.windowBadTime) }) else null,
    modifier = modifier,
)

/** Texto livre, com os fusos parecidos enquanto o digitado não é um deles. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ZoneField(s: Strings, draft: WindowDraft, onChange: (String) -> Unit) {
    val ids = remember { TimeZone.availableZoneIds.sorted() }
    val typed = draft.zone.trim().replace(' ', '_')
    val matches = remember(typed) { if (draft.zoneOk || typed.length < 2) emptyList() else ids.filter { it.contains(typed, ignoreCase = true) }.take(MAX_SUGGESTIONS) }
    var dismissed by remember(typed) { mutableStateOf(false) }
    val open = matches.isNotEmpty() && !dismissed
    ExposedDropdownMenuBox(open, {}) {
        OutlinedTextField(
            draft.zone, onChange,
            label = { Text(s.windowZoneLabel) },
            singleLine = true,
            isError = !draft.zoneOk,
            supportingText = if (!draft.zoneOk) ({ Text(s.windowBadZone) }) else null,
            modifier = Modifier.fillMaxWidth().menuAnchor(),
        )
        ExposedDropdownMenu(open, { dismissed = true }) {
            matches.forEach { id -> DropdownMenuItem(text = { Text(id) }, onClick = { onChange(id) }) }
        }
    }
}

private const val MAX_SUGGESTIONS = 6
