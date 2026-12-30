package io.github.romulofer.inviscan.i18n

import io.github.romulofer.inviscan.model.ChangeList
import io.github.romulofer.inviscan.model.MaintenanceWindow
import io.github.romulofer.inviscan.model.MonitorChanges
import io.github.romulofer.inviscan.model.MonitorRunStatus
import io.github.romulofer.inviscan.model.NotifyRule
import io.github.romulofer.inviscan.util.display
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

fun presetName(s: Strings, id: String) = when (id) {
    "passive" -> s.presetPassive
    "quick" -> s.presetQuick
    "complete" -> s.presetComplete
    "discreet" -> s.presetDiscreet
    else -> s.presetCustom
}

fun notifyRuleName(s: Strings, rule: NotifyRule) = when (rule) {
    NotifyRule.NewHost -> s.notifyNewHost
    NotifyRule.NewLiveHost -> s.notifyNewLiveHost
    NotifyRule.NewFinding -> s.notifyNewFinding
    NotifyRule.AnyChange -> s.notifyAnyChange
}

fun monitorRunStatusName(s: Strings, status: MonitorRunStatus) = when (status) {
    MonitorRunStatus.Running -> s.jobRunning
    MonitorRunStatus.Done -> s.jobDone
    MonitorRunStatus.Failed -> s.jobFailed
    MonitorRunStatus.Cancelled -> s.jobCancelled
}

/** Só as contagens. */
fun changesSummary(s: Strings, changes: MonitorChanges): String =
    changeLabels(s, changes).joinToString(" · ") { it.first }.ifEmpty { s.monitorNoChanges }

/** Cada tipo de mudança que houve, com a contagem e os hosts. */
fun changeLabels(s: Strings, changes: MonitorChanges): List<Pair<String, ChangeList>> = listOf(
    s.changeNewHosts(changes.newHosts.count) to changes.newHosts,
    s.changeNewLive(changes.newLive.count) to changes.newLive,
    s.changeNewFindings(changes.newFindings.count) to changes.newFindings,
    s.changeGoneHosts(changes.goneHosts.count) to changes.goneHosts,
    s.changeGoneLive(changes.goneLive.count) to changes.goneLive,
    s.changeGoneFindings(changes.goneFindings.count) to changes.goneFindings,
).filterNot { (_, list) -> list.isEmpty }

/** Como `Ter–Sáb, 01:00–05:00 (America/Sao_Paulo)`. */
fun windowName(s: Strings, window: MaintenanceWindow): String =
    s.windowLabel(daysLabel(s, window.days), window.start.toString(), window.end.toString(), window.timeZone)

/** Junta os dias seguidos: `Seg, Qua–Sex`. */
private fun daysLabel(s: Strings, days: Set<DayOfWeek>): String {
    if (days.size == DayOfWeek.entries.size) return s.windowEveryDay
    val runs = mutableListOf<MutableList<Int>>()
    for (day in days.map { it.ordinal }.sorted()) {
        if (runs.lastOrNull()?.last() == day - 1) runs.last() += day else runs += mutableListOf(day)
    }
    return runs.joinToString(", ") { run ->
        if (run.size > 2) "${s.weekDays[run.first()]}–${s.weekDays[run.last()]}" else run.joinToString(", ") { s.weekDays[it] }
    }
}

/** [opensAt] como em [io.github.romulofer.inviscan.service.window.ClosedWindow]. */
fun openingLabel(s: Strings, opensAt: Instant?): String = opensAt?.let { s.windowOpens(it.displayLocal()) } ?: s.windowNever

/** Na hora deste aparelho. */
fun Instant.displayLocal(): String = toLocalDateTime(TimeZone.currentSystemDefault()).display()
