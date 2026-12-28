package io.github.romulofer.inviscan.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.model.ScanRecord
import io.github.romulofer.inviscan.platform.FileSystem
import io.github.romulofer.inviscan.platform.joinPath
import io.github.romulofer.inviscan.service.pipeline.StageTiming
import io.github.romulofer.inviscan.util.display
import io.github.romulofer.inviscan.util.parseStageTimings

/** Artefatos lidos do diretório de saída de um scan passado. */
class ScanArtifacts(
    val subdomains: List<String>,
    val active: List<String>,
    val juicy: List<String>,
    val screenshots: List<String>,
    /** Vazio em scans antigos, que não registravam os tempos. */
    val timings: List<StageTiming> = emptyList(),
) {
    val isEmpty: Boolean get() = subdomains.isEmpty() && active.isEmpty() && juicy.isEmpty() && screenshots.isEmpty()
}

private val ImageExtensions = setOf("png", "jpg", "jpeg", "webp")

/** Lê os artefatos de [record]; diretório ausente/ilegível resulta em artefatos vazios. Bloqueante. */
fun loadScanArtifacts(fs: FileSystem, record: ScanRecord): ScanArtifacts {
    val dir = record.outputDir?.takeIf { it.isNotBlank() }
    val none = ScanArtifacts(emptyList(), emptyList(), emptyList(), emptyList())
    if (dir == null || runCatching { !fs.isDirectory(dir) }.getOrDefault(true)) return none

    fun lines(name: String): List<String> = runCatching {
        val p = joinPath(dir, name)
        if (fs.isFile(p)) fs.readText(p).lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList() else emptyList()
    }.getOrDefault(emptyList())

    val shots = runCatching {
        val shotDir = joinPath(dir, "gowitness")
        if (fs.isDirectory(shotDir)) {
            fs.list(shotDir)
                .filter { it.substringAfterLast('.', "").lowercase() in ImageExtensions }
                .map { joinPath(shotDir, it) }
        } else emptyList()
    }.getOrDefault(emptyList())

    return ScanArtifacts(
        subdomains = lines("subdominios_unicos.txt").sorted(),
        active = lines("subdominios_unicos_ativos.txt").sorted(),
        juicy = lines("juicy_targets.txt").sorted(),
        screenshots = shots,
        timings = runCatching { parseStageTimings(fs.readText(joinPath(dir, "meta.json"))) }.getOrDefault(emptyList()),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanDetailScreen(state: AppState, onBack: () -> Unit) {
    val s = state.strings
    val record = state.selectedRecord
    val artifacts = state.selectedArtifacts
    val snackbar = remember { SnackbarHostState() }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(s.scanDetailTitle) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) }
                },
                actions = {
                    if (record != null && artifacts?.isEmpty == false) ExportMenu(state, record, snackbar)
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).padding(16.dp).fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (record != null) {
                Text(s.domainLabel(record.domain), style = MaterialTheme.typography.titleMedium)
                Text(
                    s.scanListSubtitle(record.startedAt.display(), record.finishedAt?.display() ?: "-", record.subdomainsFound),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (artifacts != null) {
                if (artifacts.timings.isNotEmpty()) StageTimingsSection(s, artifacts.timings)
                if (artifacts.isEmpty) {
                    Text(s.scanArtifactsMissing, style = MaterialTheme.typography.bodyMedium)
                } else {
                    DetailSection(s.sectionWithCount(s.subdomainsFoundSection, artifacts.subdomains.size), artifacts.subdomains, s.copyList)
                    DetailSection(s.sectionWithCount(s.activeSubdomainsSection, artifacts.active.size), artifacts.active, s.copyList)
                    DetailSection(s.sectionWithCount(s.juicyTargetsSection, artifacts.juicy.size), artifacts.juicy, s.copyList)
                    if (artifacts.screenshots.isNotEmpty()) {
                        DetailSection(s.sectionWithCount(s.screenshotsSection, artifacts.screenshots.size), artifacts.screenshots, s.copyList)
                    }
                }
            }
        }
    }
}

@Composable
private fun StageTimingsSection(s: Strings, timings: List<StageTiming>) {
    Text(s.stageTimingsSection, style = MaterialTheme.typography.titleSmall)
    for (timing in timings) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f)) {
                Text(stageLabel(s, timing.id), style = MaterialTheme.typography.bodyMedium)
                if (timing.id.findsHosts) Text(s.stageHostsAdded(timing.hostsAdded), style = MaterialTheme.typography.bodySmall)
            }
            Text(timing.duration.display(), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun DetailSection(title: String, items: List<String>, copyLabel: String) {
    val clipboard = LocalClipboardManager.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        TextButton(onClick = { clipboard.setText(AnnotatedString(items.joinToString("\n"))) }, enabled = items.isNotEmpty()) {
            Text(copyLabel)
        }
    }
    Column {
        items.take(200).forEach { Text(it, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall) }
        if (items.size > 200) Text("… +${items.size - 200}", style = MaterialTheme.typography.bodySmall)
    }
}
