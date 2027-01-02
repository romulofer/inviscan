package io.github.romulofer.inviscan.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.i18n.changesSummary
import io.github.romulofer.inviscan.i18n.presetName
import io.github.romulofer.inviscan.model.ScanNoise
import io.github.romulofer.inviscan.model.AuthorizationAck
import io.github.romulofer.inviscan.model.ProgramProfile
import io.github.romulofer.inviscan.model.ScanPreset
import io.github.romulofer.inviscan.model.ScanRecord
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.model.ScanStatus
import io.github.romulofer.inviscan.service.nuclei.TemplateFilter
import io.github.romulofer.inviscan.service.pipeline.VirtualHostStage
import io.github.romulofer.inviscan.service.queue.JobStatus
import io.github.romulofer.inviscan.service.queue.ScanJob
import io.github.romulofer.inviscan.service.scan.naabuPorts
import io.github.romulofer.inviscan.util.display

fun stageLabel(s: Strings, stage: ScanStage) = when (stage) {
    ScanStage.Subfinder -> s.stageSubfinder
    ScanStage.Assetfinder -> s.stageAssetfinder
    ScanStage.Crtsh -> s.stageCrtsh
    ScanStage.Ffuf -> s.stageFfuf
    ScanStage.Dns -> s.stageDns
    ScanStage.Candidates -> s.stageCandidates
    ScanStage.VirtualHosts -> s.stageVirtualHosts
    ScanStage.Httprobe -> s.stageHttprobe
    ScanStage.Naabu -> s.stageNaabu
    ScanStage.Httpx -> s.stageHttpx
    ScanStage.Takeover -> s.stageTakeover
    ScanStage.Favicon -> s.stageFavicon
    ScanStage.Nuclei -> s.stageNuclei
    ScanStage.Gowitness -> s.stageGowitness
    else -> s.stageSource(stage.sourceLabel.orEmpty())
}

/** O que o usuário precisa saber antes de autorizar [stage], além do nome. */
private fun stageDetail(s: Strings, stage: ScanStage, ports: String): String? = when (stage) {
    ScanStage.VirtualHosts -> s.stageVirtualHostsDetail(VirtualHostStage.MAX_NAMES, VirtualHostStage.MAX_ADDRESSES)
    ScanStage.Naabu -> s.stageNaabuDetail(ports.replace(",", ", "))
    ScanStage.Nuclei -> s.stageNucleiDetail(TemplateFilter.allowedTags.joinToString(", "))
    else -> null
}

/** Nulo se o scan terminou. [job] é o pedido dele na fila: o histórico em memória pode estar atrasado. */
fun unfinishedLabel(s: Strings, record: ScanRecord, job: ScanJob?): String? = when {
    job?.status == JobStatus.Running -> s.scanStatusRunning
    job?.status == JobStatus.Queued -> s.jobQueued
    job?.status == JobStatus.Waiting -> s.jobWaiting
    record.status == ScanStatus.INTERRUPTED -> s.scanStatusInterrupted
    record.status == ScanStatus.RUNNING -> s.scanStatusRunning
    else -> null
}

fun presetDescription(s: Strings, id: String) = when (id) {
    "passive" -> s.presetPassiveDesc
    "quick" -> s.presetQuickDesc
    "complete" -> s.presetCompleteDesc
    "discreet" -> s.presetDiscreetDesc
    else -> s.presetCustomDesc
}

fun noiseLabel(s: Strings, noise: ScanNoise) = when (noise) {
    ScanNoise.None -> s.noiseNone
    ScanNoise.Low -> s.noiseLow
    ScanNoise.High -> s.noiseHigh
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    state: AppState,
    onScan: (String, AuthorizationAck?) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenQueue: () -> Unit = {},
    onOpenMonitors: () -> Unit = {},
    onEditProfile: (String?) -> Unit = {},
    onOpenRecord: (ScanRecord) -> Unit = {},
    initialDomain: String = "",
) {
    val s = state.strings
    val jobs by state.queue.jobs.collectAsState()
    val monitors by state.monitors.collectAsState()
    val monitorRuns = remember(monitors) { monitors.flatMap { it.runs }.associateBy { it.scanId } }
    var domainText by remember { mutableStateOf(initialDomain) }
    var error by remember { mutableStateOf<String?>(null) }
    var pendingDomain by remember { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { state.reloadHistory() }

    fun begin() {
        val raw = domainText.trim()
        if (raw.isEmpty()) return
        val domain = when (val target = checkScanTarget(s, raw, state.preset.withSources(state.enabledSources), state.activeProfile)) {
            is ScanTarget.Ok -> target.domain
            is ScanTarget.Invalid -> {
                error = target.error
                return
            }
        }
        error = null
        // Etapas ativas contatam o alvo: exigem confirmação de autorização.
        if (!state.preset.isPassiveOnly) pendingDomain = domain else onScan(domain, null)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(s.homeTitle) },
                actions = {
                    val pending = jobs.count { !it.status.isFinished }
                    if (jobs.isNotEmpty()) IconButton(onClick = onOpenQueue) {
                        BadgedBox(badge = { if (pending > 0) Badge { Text("$pending") } }) { Icon(Icons.AutoMirrored.Filled.List, s.queueTitle) }
                    }
                    IconButton(onClick = onOpenMonitors) { Icon(Icons.Filled.Notifications, s.monitorsTitle) }
                    IconButton(onClick = onOpenSettings) { Icon(Icons.Filled.Settings, s.settingsTitle) }
                },
            )
        },
        // Fora da lista: sempre à vista, mesmo com todas as etapas do tipo personalizado na tela.
        bottomBar = {
            Button(onClick = ::begin, modifier = Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth()) {
                Text(s.scanButton)
            }
        },
    ) { padding ->
        // Uma lista só: com a janela pequena, o formulário rola junto com o histórico e nada fica escondido.
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "form") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = domainText,
                        onValueChange = { domainText = it; error = null },
                        label = { Text(s.scanUrlLabel) },
                        singleLine = true,
                        isError = error != null,
                        supportingText = { Text(error ?: "https://") },
                        trailingIcon = {
                            IconButton(onClick = { domainText = "" }) { Icon(Icons.Filled.Clear, s.clearField) }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (state.profiles.isNotEmpty()) {
                            ProfileDropdown(state, state.activeProfileId, state::setActiveProfile, Modifier.weight(1f))
                            state.activeProfileId?.let { id ->
                                IconButton(onClick = { onEditProfile(id) }) { Icon(Icons.Filled.Edit, s.programEditTitle) }
                            }
                        } else {
                            Text(s.programsEmpty, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        }
                        IconButton(onClick = { onEditProfile(null) }) { Icon(Icons.Filled.Add, s.programsAdd) }
                    }

                    PresetSelector(state)

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(s.previousScans, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        if (state.history.isNotEmpty()) {
                            IconButton(onClick = { confirmClear = true }) { Icon(Icons.Filled.Delete, s.clearHistory) }
                        }
                    }
                    if (state.history.isEmpty()) Text(s.noScansYet, style = MaterialTheme.typography.bodyMedium)
                }
            }
            items(state.history, key = { it.id }) { r ->
                val job = jobs.firstOrNull { it.id == r.id }
                Card(onClick = { onOpenRecord(r) }, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(s.domainLabel(r.domain), style = MaterialTheme.typography.titleSmall)
                            Text(
                                s.scanListSubtitle(r.startedAt.display(), r.finishedAt?.display() ?: "-", r.subdomainsFound),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            val run = monitorRuns[r.id]
                            listOfNotNull(
                                s.monitorTag.takeIf { run != null || job?.monitorId != null },
                                unfinishedLabel(s, r, job),
                                run?.changes?.takeUnless { it.isEmpty }?.let { changesSummary(s, it) },
                            ).joinToString(" · ").ifEmpty { null }?.let {
                                Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        IconButton(onClick = { state.removeRecord(r.id) }, enabled = job?.status != JobStatus.Running) { Icon(Icons.Filled.Delete, s.remove) }
                    }
                }
            }
        }
    }

    pendingDomain?.let { domain ->
        AuthorizationDialog(
            state,
            domain = domain,
            stages = state.preset.activeStages.sortedBy { it.ordinal },
            profile = state.activeProfile,
            onResult = { ok ->
                pendingDomain = null
                if (ok) onScan(domain, state.acknowledgeAuthorization())
            },
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(s.clearHistoryQuestion) },
            text = { Text(s.clearHistoryConfirm) },
            confirmButton = { TextButton(onClick = { state.clearHistory(); confirmClear = false }) { Text(s.clearAction) } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(s.cancel) } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun PresetSelector(state: AppState) {
    val s = state.strings
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(s.presetSectionTitle, style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ScanPreset.BuiltIn.forEach { p ->
                FilterChip(selected = state.preset.id == p.id, onClick = { state.selectPreset(p) }, label = { Text(presetName(s, p.id)) })
            }
            FilterChip(
                selected = state.preset.id == ScanPreset.CustomId,
                onClick = { state.changeCustomStages(state.customStages) },
                label = { Text(s.presetCustom) },
            )
        }
        Text(
            "${presetDescription(s, state.preset.id)} • ${noiseLabel(s, state.preset.noise)}",
            style = MaterialTheme.typography.bodySmall,
        )
        if (state.preset.id != ScanPreset.CustomId && state.enabledSources.isNotEmpty()) {
            Text(
                s.presetExtraSources(state.enabledSources.sorted().joinToString(", ") { it.sourceLabel.orEmpty() }),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (state.preset.id == ScanPreset.CustomId) {
            ScanStage.entries.filter { (!it.isSource || it in state.enabledSources) && (state.canRun(it) || it in state.customStages) }.forEach { stage ->
                val checked = stage in state.customStages
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked, onCheckedChange = { on ->
                        state.changeCustomStages(if (on) state.customStages + stage else state.customStages - stage)
                    })
                    Column {
                        Text("${stageLabel(s, stage)}  ${if (stage.isActive) s.stageActiveTag else s.stagePassiveTag}")
                        // Marcada, mas fora do preset por falta de outra etapa.
                        if (checked && stage !in state.preset.stages) {
                            Text(
                                if (ScanStage.Dns in stage.requires) s.customNeedsDns else s.customNeedsHttprobe,
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AuthorizationDialog(
    state: AppState,
    domain: String,
    stages: List<ScanStage>,
    profile: ProgramProfile?,
    onResult: (Boolean) -> Unit,
    /** Mostrado antes da confirmação. */
    notes: @Composable () -> Unit = {},
) {
    val strings = state.strings
    val ports = remember { naabuPorts(state.container.prefs) }
    var accepted by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { onResult(false) },
        title = { Text(strings.authDialogTitle) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(strings.authDialogIntro(domain))
                stages.forEach { stage ->
                    Text("• ${stageLabel(strings, stage)}")
                    stageDetail(strings, stage, ports)?.let { Text(it, Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodySmall) }
                }
                if (profile != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(strings.authDialogProfile(profile.name), style = MaterialTheme.typography.titleSmall)
                    ProfileSummary(strings, profile)
                }
                notes()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(accepted, { accepted = it })
                    Text(strings.authDialogCheckbox, Modifier.weight(1f))
                }
                Spacer(Modifier.height(4.dp))
                Text(strings.authDialogLegal, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { onResult(true) }, enabled = accepted) { Text(strings.authDialogStart) } },
        dismissButton = { TextButton(onClick = { onResult(false) }) { Text(strings.cancel) } },
    )
}
