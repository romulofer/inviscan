package io.github.romulofer.inviscan.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.i18n.changeLabels
import io.github.romulofer.inviscan.i18n.displayLocal
import io.github.romulofer.inviscan.i18n.monitorRunStatusName
import io.github.romulofer.inviscan.i18n.notifyRuleName
import io.github.romulofer.inviscan.i18n.presetName
import io.github.romulofer.inviscan.i18n.windowName
import io.github.romulofer.inviscan.model.AuditPreset
import io.github.romulofer.inviscan.model.AuthorizationAck
import io.github.romulofer.inviscan.model.ChangeList
import io.github.romulofer.inviscan.model.Monitor
import io.github.romulofer.inviscan.model.MonitorRunStatus
import io.github.romulofer.inviscan.model.NotifyRule
import io.github.romulofer.inviscan.model.ScanPreset
import io.github.romulofer.inviscan.model.ScanRecord
import io.github.romulofer.inviscan.platform.SystemBack
import io.github.romulofer.inviscan.platform.isAndroid
import io.github.romulofer.inviscan.service.window.ClosedWindow
import io.github.romulofer.inviscan.service.window.ScanWindows
import io.github.romulofer.inviscan.util.newId
import io.github.romulofer.inviscan.util.openPeriod
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.launch

/** Scans que se repetem sozinhos e o que cada um achou de novo. [onCreated] roda depois de criar um. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MonitorsScreen(state: AppState, onBack: () -> Unit, onOpenRecord: (ScanRecord) -> Unit, onCreated: () -> Unit = {}) {
    val s = state.strings
    val monitors by state.monitors.collectAsState()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Monitor?>(null) }
    var overriding by remember { mutableStateOf<Pair<Monitor, ClosedWindow>?>(null) }
    val windows = state.container.windows

    SystemBack(enabled = creating) { creating = false }
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(if (creating) s.monitorCreate else s.monitorsTitle) },
                navigationIcon = {
                    IconButton(onClick = { if (creating) creating = false else onBack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) }
                },
                actions = { if (!creating) TextButton(onClick = { creating = true }) { Text(s.monitorCreate) } },
            )
        },
    ) { padding ->
        val content = Modifier.padding(padding).padding(horizontal = 16.dp).fillMaxSize()
        if (creating) {
            MonitorForm(state, content) { monitor ->
                state.addMonitor(monitor)
                creating = false
                onCreated()
            }
            return@Scaffold
        }
        LazyColumn(content, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Text(
                    if (state.container.env.isAndroid) s.monitorsAndroidHint else s.monitorsDesktopHint,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (monitors.isEmpty()) item { Text(s.monitorsEmpty, style = MaterialTheme.typography.bodyMedium) }
            items(monitors, key = { it.id }) { monitor ->
                val profile = monitor.profileId?.let { id -> state.profiles.firstOrNull { it.id == id }?.name ?: id }
                MonitorCard(
                    s, monitor, profile,
                    next = nextLabel(s, monitor, windows),
                    onRun = {
                        val closed = windows.closed(monitor.profileId, monitor.window)
                        if (closed == null) state.runMonitor(monitor.id) else overriding = monitor to closed
                    },
                    onEnable = { state.setMonitorEnabled(monitor.id, it) },
                    onOpenScan = { scanId ->
                        scope.launch { state.findRecord(scanId)?.let(onOpenRecord) ?: snackbar.showSnackbar(s.monitorScanDeleted) }
                    },
                    onDelete = { deleting = monitor },
                )
            }
        }
    }

    overriding?.let { (monitor, closed) ->
        WindowDialog(
            s, monitor.domain, closed, s.windowMonitorHint, onWait = null,
            onOverride = { state.runMonitor(monitor.id, state.confirmOutsideWindow()); overriding = null },
            onDismiss = { overriding = null },
        )
    }

    deleting?.let { monitor ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(s.monitorDeleteQuestion) },
            text = { Text("${monitor.domain}\n\n${s.monitorDeleteBody}") },
            confirmButton = { TextButton(onClick = { state.removeMonitor(monitor.id); deleting = null }) { Text(s.remove) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(s.cancel) } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MonitorCard(
    s: Strings,
    monitor: Monitor,
    profile: String?,
    next: String,
    onRun: () -> Unit,
    onEnable: (Boolean) -> Unit,
    onOpenScan: (scanId: String) -> Unit,
    onDelete: () -> Unit,
) {
    val run = monitor.lastRun
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(monitor.domain, style = MaterialTheme.typography.titleSmall)
            Text(
                listOfNotNull(presetName(s, monitor.preset.id), profile, s.monitorEvery(monitor.intervalHours), notifyRuleName(s, monitor.notify)).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
            )
            if (run == null) {
                Text(s.monitorNeverRan, style = MaterialTheme.typography.bodySmall)
            } else {
                Text(
                    s.monitorLast(run.startedAt.displayLocal(), monitorRunStatusName(s, run.status)),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (run.status == MonitorRunStatus.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                run.message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
            if (run?.status == MonitorRunStatus.Done) {
                val changes = run.changes
                Text(s.monitorHosts(run.hosts), style = MaterialTheme.typography.bodySmall)
                when {
                    changes == null -> Text(s.monitorFirstRun, style = MaterialTheme.typography.bodySmall)
                    changes.isEmpty -> Text(s.monitorNoChanges, style = MaterialTheme.typography.bodySmall)
                    else -> changeLabels(s, changes).forEach { (label, list) ->
                        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text(preview(list), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            monitor.window?.let { Text(s.summaryWindow(windowName(s, it)), style = MaterialTheme.typography.bodySmall) }
            if (next.isNotEmpty()) Text(next, style = MaterialTheme.typography.bodySmall)
            FlowRow {
                TextButton(onClick = onRun, enabled = run?.status != MonitorRunStatus.Running) { Text(s.monitorRunNow) }
                val scanId = run?.scanId
                if (scanId != null && run.status == MonitorRunStatus.Done) TextButton(onClick = { onOpenScan(scanId) }) { Text(s.monitorOpenScan) }
                TextButton(onClick = { onEnable(!monitor.enabled) }) { Text(if (monitor.enabled) s.monitorPause else s.monitorEnable) }
                TextButton(onClick = onDelete) { Text(s.remove) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MonitorForm(state: AppState, modifier: Modifier, onCreate: (Monitor) -> Unit) {
    val s = state.strings
    var domainText by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var profileId by remember { mutableStateOf(state.activeProfileId) }
    var preset by remember { mutableStateOf(ScanPreset.Passive) }
    var interval by remember { mutableStateOf(Monitor.DEFAULT_INTERVAL) }
    /** Nula enquanto o usuário não escolhe: vale a padrão do preset. */
    var chosenRule by remember { mutableStateOf<NotifyRule?>(null) }
    val rules = NotifyRule.availableFor(preset)
    val rule = chosenRule?.takeIf { it in rules } ?: NotifyRule.defaultFor(preset)
    val profile = remember(profileId, state.profiles) { profileId?.let(state.container.profiles::getById) }
    var pendingDomain by remember { mutableStateOf<String?>(null) }
    var window by remember { mutableStateOf(WindowDraft.of(null)) }
    val neverOverlaps = remember(window, profile) {
        val both = listOfNotNull(profile?.window, window.window)
        both.size == 2 && both.openPeriod(Clock.System.now()) == null
    }

    fun create(domain: String, authorization: AuthorizationAck?) =
        onCreate(Monitor(newId(), domain, AuditPreset.of(preset), profile?.id, interval, rule, authorization, window.window))

    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = domainText,
            onValueChange = { domainText = it; error = null },
            label = { Text(s.scanUrlLabel) },
            singleLine = true,
            isError = error != null,
            supportingText = { error?.let { Text(it) } },
            modifier = Modifier.fillMaxWidth(),
        )
        if (state.profiles.isNotEmpty()) ProfileDropdown(state, profileId, { profileId = it }, Modifier.fillMaxWidth())

        Text(s.presetSectionTitle, style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // As etapas do personalizado são as escolhidas na tela inicial.
            (ScanPreset.BuiltIn + ScanPreset.custom(state.customStages)).forEach { p ->
                FilterChip(preset.id == p.id, { preset = p }, { Text(presetName(s, p.id)) })
            }
        }
        Text(
            if (preset.id == ScanPreset.CustomId) preset.stages.sorted().joinToString(", ") { stageLabel(s, it) }
            else "${presetDescription(s, preset.id)} • ${noiseLabel(s, preset.noise)}",
            style = MaterialTheme.typography.bodySmall,
        )

        Text(s.monitorIntervalLabel, style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Monitor.Intervals.forEach { hours -> FilterChip(interval == hours, { interval = hours }, { Text(s.monitorEvery(hours)) }) }
        }

        Text(s.monitorNotifyLabel, style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            rules.forEach { r -> FilterChip(rule == r, { chosenRule = r }, { Text(notifyRuleName(s, r)) }) }
        }

        WindowEditor(s, window, s.windowMonitorEnable, s.windowMonitorHelp) { window = it }
        if (neverOverlaps) Text(s.windowNeverOverlaps, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)

        Button(
            enabled = window.isValid && !neverOverlaps,
            onClick = {
                when (val target = checkScanTarget(s, domainText, preset.withSources(state.enabledSources), profile)) {
                    is ScanTarget.Invalid -> error = target.error
                    is ScanTarget.Ok -> if (preset.isPassiveOnly) create(target.domain, null) else pendingDomain = target.domain
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(s.monitorSave) }
    }

    pendingDomain?.let { domain ->
        AuthorizationDialog(
            state, domain, preset.activeStages.sorted(), profile,
            onResult = { ok ->
                pendingDomain = null
                if (ok) create(domain, state.acknowledgeAuthorization())
            },
            notes = { Text(s.monitorAuthNote, style = MaterialTheme.typography.bodySmall) },
        )
    }
}

/** Quando o monitor roda de novo, contando com as janelas. Vazio se é já. */
internal fun nextLabel(s: Strings, monitor: Monitor, windows: ScanWindows, now: Instant = Clock.System.now()): String {
    if (!monitor.enabled) return s.monitorPaused
    val due = monitor.nextRunAt?.coerceAtLeast(now)
    // Uma execução cortada pela janela continua assim que ela abrir, sem esperar o intervalo.
    val from = if (due == null || monitor.lastRun?.status == MonitorRunStatus.Running) now else due
    val closed = windows.closed(monitor.profileId, monitor.window, from) ?: return due?.let { s.monitorNext(it.displayLocal()) }.orEmpty()
    return closed.opensAt?.let { s.monitorNext(it.displayLocal()) } ?: s.windowNever
}

private fun preview(list: ChangeList, max: Int = 5): String {
    val shown = list.hosts.take(max)
    return shown.joinToString(", ") + if (list.count > shown.size) "… +${list.count - shown.size}" else ""
}
