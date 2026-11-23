package io.github.romulofer.inviscan.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import io.github.romulofer.inviscan.util.TimeSource
import io.github.romulofer.inviscan.util.exportResultsFile
import io.github.romulofer.inviscan.util.resultsJson
import io.github.romulofer.inviscan.util.saveLogsFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
private fun logColor(line: String): Color = when {
    line.startsWith("[+]") -> Color(0xFF2E7D32)
    line.startsWith("[*]") -> Color(0xFF1565C0)
    line.startsWith("[!]") -> Color(0xFFE65100)
    line.startsWith("[-]") -> Color(0xFFC62828)
    else -> MaterialTheme.colorScheme.onSurface
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanScreen(state: AppState, onBack: () -> Unit) {
    val s = state.strings
    val clipboard = LocalClipboardManager.current
    val snackbar = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    fun toast(message: String) { coroutineScope.launch { snackbar.showSnackbar(message) } }
    fun run(onError: (Throwable) -> String, block: suspend () -> String) {
        coroutineScope.launch {
            val message = try { withContext(Dispatchers.IO) { block() } } catch (e: Exception) { onError(e) }
            snackbar.showSnackbar(message)
        }
    }
    val listState = rememberLazyListState()
    LaunchedEffect(state.logs.size) {
        if (state.logs.isNotEmpty()) listState.animateScrollToItem(state.logs.lastIndex)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(s.scanSubdomainsTitle) },
                navigationIcon = {
                    IconButton(onClick = { if (state.isScanning) state.cancelScan(); onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, null)
                    }
                },
                actions = {
                    TextButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(state.logs.joinToString("\n")))
                            toast(s.logsCopied)
                        },
                        enabled = state.logs.isNotEmpty(),
                    ) { Text(s.copyLogs) }
                    TextButton(
                        onClick = {
                            val logs = state.logs
                            run({ s.saveLogsFailed(it) }) {
                                s.logsSavedAt(saveLogsFile(state.container.fs, state.container.env, TimeSource.System, logs, state.scanDomain))
                            }
                        },
                        enabled = state.logs.isNotEmpty(),
                    ) { Text(s.saveLogsToFile) }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).padding(16.dp).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (state.isScanning) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(Modifier.padding(2.dp))
                    Text(s.scanning)
                }
            }
            state.probeProgress?.let {
                Text(s.verifyingHttprobe, fontWeight = FontWeight.Bold)
                LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth())
            }

            Text(s.executionLog, style = MaterialTheme.typography.titleSmall)
            LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth()) {
                items(state.logs.size) { i ->
                    val line = state.logs[i]
                    Text(line, color = logColor(line), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 2.dp))
                }
            }

            state.result?.let { r ->
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(s.resultsTitle, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = {
                            run({ s.exportResultsError(it) }) {
                                val json = resultsJson(r.subdomains, r.active, r.juicy)
                                s.resultsExportedTo(exportResultsFile(state.container.fs, state.container.env, TimeSource.System, json))
                            }
                        }) { Text(s.exportJson) }
                    }
                    ResultSection(s.sectionWithCount(s.subdomainsFoundSection, r.subdomains.size), r.subdomains)
                    ResultSection(s.sectionWithCount(s.activeSubdomainsSection, r.active.size), r.active)
                    ResultSection(s.sectionWithCount(s.juicyTargetsSection, r.juicy.size), r.juicy)
                }
            }
        }
    }
}

@Composable
private fun ResultSection(title: String, items: List<String>) {
    Text(title, style = MaterialTheme.typography.titleSmall)
    Column {
        items.take(200).forEach { Text(it, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall) }
        if (items.size > 200) Text("… +${items.size - 200}", style = MaterialTheme.typography.bodySmall)
    }
}
