package io.github.romulofer.inviscan.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.model.Finding
import io.github.romulofer.inviscan.model.HostRecord
import io.github.romulofer.inviscan.model.ScanRecord
import io.github.romulofer.inviscan.model.ScanStatus
import io.github.romulofer.inviscan.model.Severity
import io.github.romulofer.inviscan.platform.FileSystem
import io.github.romulofer.inviscan.platform.joinPath
import io.github.romulofer.inviscan.repository.HostStore
import io.github.romulofer.inviscan.service.ScanRequest
import io.github.romulofer.inviscan.service.pipeline.StageTiming
import io.github.romulofer.inviscan.service.queue.JobStatus
import io.github.romulofer.inviscan.util.EnvironmentGroup
import io.github.romulofer.inviscan.util.HostFilter
import io.github.romulofer.inviscan.util.HostIndex
import io.github.romulofer.inviscan.util.HostSort
import io.github.romulofer.inviscan.util.compareEnvironments
import io.github.romulofer.inviscan.util.display
import io.github.romulofer.inviscan.util.parseStageTimings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Artefatos lidos do diretório de saída de um scan passado. */
class ScanArtifacts(
    val hosts: HostIndex = HostIndex(emptyList()),
    val screenshots: List<String> = emptyList(),
    /** Vazio em scans antigos, que não registravam os tempos. */
    val timings: List<StageTiming> = emptyList(),
    val environments: List<EnvironmentGroup> = emptyList(),
) {
    val isEmpty: Boolean get() = hosts.size == 0 && screenshots.isEmpty()
}

private val ImageExtensions = setOf("png", "jpg", "jpeg", "webp")

/** Lê os artefatos de [record]; diretório ausente/ilegível resulta em artefatos vazios. Bloqueante. */
fun loadScanArtifacts(fs: FileSystem, record: ScanRecord): ScanArtifacts {
    val dir = record.outputDir?.takeIf { it.isNotBlank() }
    if (dir == null || runCatching { !fs.isDirectory(dir) }.getOrDefault(true)) return ScanArtifacts()

    val shots = runCatching {
        val shotDir = joinPath(dir, "gowitness")
        if (fs.isDirectory(shotDir)) {
            fs.list(shotDir)
                .filter { it.substringAfterLast('.', "").lowercase() in ImageExtensions }
                .map { joinPath(shotDir, it) }
        } else emptyList()
    }.getOrDefault(emptyList())

    val hosts = HostIndex(runCatching { HostStore(fs).load(dir, record.startedAt) }.getOrDefault(emptyList()))
    return ScanArtifacts(
        hosts = hosts,
        screenshots = shots,
        timings = runCatching { parseStageTimings(fs.readText(joinPath(dir, "meta.json"))) }.getOrDefault(emptyList()),
        environments = compareEnvironments(hosts.hosts, record.domain),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanDetailScreen(
    state: AppState,
    onBack: () -> Unit,
    onRepeat: (ScanRequest) -> Unit = {},
    onScanRelated: (String) -> Unit = {},
    onResume: (scanId: String, ScanRequest) -> Unit = { _, _ -> },
) {
    val s = state.strings
    val record = state.selectedRecord
    val jobs by state.queue.jobs.collectAsState()
    val job = jobs.firstOrNull { it.id == record?.id }
    val isPending = job?.status == JobStatus.Queued || job?.status == JobStatus.Running
    val artifacts = state.selectedArtifacts
    val annotations = state.selectedAnnotations
    val index = artifacts?.hosts
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val findings = index?.findings.orEmpty()
    val environments = artifacts?.environments.orEmpty()
    val related = state.selectedRelated
    val clipboard = LocalClipboardManager.current

    var filter by remember { mutableStateOf(HostFilter()) }
    var sort by remember { mutableStateOf(HostSort.Host) }
    var tab by remember { mutableStateOf(DetailTab.Hosts) }
    var relatedDomain by remember { mutableStateOf<String?>(null) }
    var openHost by remember { mutableStateOf<String?>(null) }
    var shown by remember { mutableStateOf<List<HostRecord>?>(null) }

    // Marcar um favorito só refaz a busca quando o filtro depende disso.
    val favorites = remember(annotations, filter.favoritesOnly) {
        if (filter.favoritesOnly) annotations.values.filter { it.favorite }.mapTo(hashSetOf()) { it.host } else emptySet()
    }
    LaunchedEffect(index, filter, sort, favorites) {
        shown = index?.let { withContext(Dispatchers.Default) { it.query(filter, sort, favorites) } }
    }
    LaunchedEffect(state.annotationError) {
        state.annotationError?.let {
            snackbar.showSnackbar(it)
            state.dismissAnnotationError()
        }
    }
    fun copy(items: List<String>) {
        clipboard.setText(AnnotatedString(items.joinToString("\n")))
        scope.launch { snackbar.showSnackbar(s.hostsCopied(items.size)) }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(s.scanDetailTitle) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) }
                },
                actions = {
                    if (record != null && artifacts?.isEmpty == false) {
                        val only = if (filter.isEmpty) null else shown.orEmpty().mapTo(hashSetOf()) { it.host }
                        ExportMenu(state, record, snackbar, only)
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.padding(padding).padding(horizontal = 16.dp).fillMaxSize()) {
            if (record != null) item {
                Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(s.domainLabel(record.domain), style = MaterialTheme.typography.titleMedium)
                    Text(
                        s.scanListSubtitle(record.startedAt.display(), record.finishedAt?.display() ?: "-", record.subdomainsFound),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    unfinishedLabel(s, record, job)?.let { Text(it, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary) }
                    if (record.status == ScanStatus.INTERRUPTED && !isPending) ResumeActions(state, record, snackbar) { onResume(record.id, it) }
                    if (record.auditSha256 != null) AuditActions(state, record, snackbar, onRepeat)
                    if (artifacts != null) ScanExtras(s, artifacts) { copy(it) }
                }
            }
            if (artifacts?.isEmpty == true && record?.status == ScanStatus.SUCCESS) item { Text(s.scanArtifactsMissing, style = MaterialTheme.typography.bodyMedium) }
            val tabs = listOfNotNull(
                (DetailTab.Hosts to s.sectionWithCount(s.hostsSection, index?.size ?: 0)),
                (DetailTab.Findings to s.sectionWithCount(s.hostFindingsLabel, findings.size)).takeIf { findings.isNotEmpty() },
                (DetailTab.Environments to s.sectionWithCount(s.environmentsSection, environments.size)).takeIf { environments.isNotEmpty() },
                (DetailTab.Related to s.sectionWithCount(s.relatedSection, related.size)).takeIf { related.isNotEmpty() },
            )
            if (tabs.size > 1) item {
                PrimaryScrollableTabRow(tabs.indexOfFirst { it.first == tab }.coerceAtLeast(0), Modifier.padding(bottom = 8.dp), edgePadding = 0.dp) {
                    tabs.forEach { (value, title) -> Tab(tab == value, { tab = value }, text = { Text(title) }) }
                }
            }
            if (tab == DetailTab.Findings) {
                item { Text(s.findingsHelp, Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.bodySmall) }
                items(findings) { (host, finding) -> FindingRow(host, finding, onOpen = { openHost = host }) }
            } else if (tab == DetailTab.Environments) {
                item { Text(s.environmentsHelp, Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.bodySmall) }
                items(environments, key = { it.name }) { group -> EnvironmentCard(s, group, onOpen = { openHost = it }) }
            } else if (tab == DetailTab.Related) {
                item { Text(s.relatedHelp, Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.bodySmall) }
                items(related, key = { it.domain }) { asset -> RelatedAssetCard(s, asset, onScan = { relatedDomain = asset.domain }) }
            } else if (index != null && index.size > 0) {
                stickyHeader {
                    Surface(color = MaterialTheme.colorScheme.background) {
                        HostSearchField(s, filter.text, { filter = filter.copy(text = it) }, Modifier.padding(bottom = 8.dp))
                    }
                }
                item { HostFilterChips(s, index.facets, filter, sort, onFilter = { filter = it }, onSort = { sort = it }) }
                shown?.let { hosts ->
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (hosts.size == index.size) s.sectionWithCount(s.hostsSection, index.size) else s.hostsShown(hosts.size, index.size),
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = { copy(hosts.map { it.host }) }, enabled = hosts.isNotEmpty()) { Text(s.copyHosts) }
                            TextButton(onClick = { copy(hosts.flatMap { it.activeUrls }) }, enabled = hosts.any { it.isActive }) { Text(s.copyUrls) }
                        }
                    }
                    if (hosts.isEmpty()) item { Text(s.hostsNoMatch, style = MaterialTheme.typography.bodyMedium) }
                    items(hosts, key = { it.host }) { host ->
                        HostRow(
                            s, host, annotations[host.host],
                            onFavorite = { state.setFavorite(host.host, it) },
                            onOpen = { openHost = host.host },
                        )
                    }
                }
            }
        }
    }

    relatedDomain?.let { domain ->
        RelatedScopeDialog(s, domain) { ok ->
            relatedDomain = null
            if (ok) onScanRelated(domain)
        }
    }
    openHost?.let { index?.get(it) }?.let { host ->
        HostSheet(
            s, host, annotations[host.host],
            onFavorite = { state.setFavorite(host.host, it) },
            onNote = { state.setNote(host.host, it) },
            onClose = { openHost = null },
        )
    }
}

private enum class DetailTab { Hosts, Findings, Environments, Related }

@Composable
private fun FindingRow(host: String, finding: Finding, onOpen: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            "${finding.severity.name.lowercase()} · ${finding.kind}",
            style = MaterialTheme.typography.labelMedium,
            color = if (finding.severity >= Severity.High) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(host, fontFamily = FontFamily.Monospace)
        Text(finding.evidence, style = MaterialTheme.typography.bodySmall)
    }
}

/** Tempos e capturas de tela, recolhidos para a lista de hosts começar logo no topo. */
@Composable
private fun ScanExtras(s: Strings, artifacts: ScanArtifacts, onCopy: (List<String>) -> Unit) {
    if (artifacts.timings.isNotEmpty()) {
        Collapsible(s.stageTimingsSection) { artifacts.timings.forEach { TimingRow(s, it) } }
    }
    val shots = artifacts.screenshots
    if (shots.isNotEmpty()) {
        Collapsible(s.sectionWithCount(s.screenshotsSection, shots.size)) {
            TextButton(onClick = { onCopy(shots) }) { Text(s.copyList) }
            shots.take(200).forEach { Text(it, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall) }
            if (shots.size > 200) Text("… +${shots.size - 200}", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Collapsible(title: String, content: @Composable () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        Icon(if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null)
    }
    if (open) content()
}

@Composable
private fun TimingRow(s: Strings, timing: StageTiming) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f)) {
            Text(stageLabel(s, timing.id), style = MaterialTheme.typography.bodyMedium)
            if (timing.id.findsHosts) Text(s.stageHostsAdded(timing.hostsAdded), style = MaterialTheme.typography.bodySmall)
        }
        Text(timing.duration.display(), style = MaterialTheme.typography.bodyMedium)
    }
}
