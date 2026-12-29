package io.github.romulofer.inviscan.i18n

import io.github.romulofer.inviscan.model.ChangeList
import io.github.romulofer.inviscan.model.MonitorChanges
import io.github.romulofer.inviscan.model.MonitorRunStatus
import io.github.romulofer.inviscan.model.NotifyRule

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
