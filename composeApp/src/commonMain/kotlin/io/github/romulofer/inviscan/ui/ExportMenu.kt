package io.github.romulofer.inviscan.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.model.ScanRecord
import io.github.romulofer.inviscan.util.ExportFormat
import kotlinx.coroutines.launch

private fun formatLabel(s: Strings, format: ExportFormat) = when (format) {
    ExportFormat.TxtHosts -> s.exportTxtHosts
    ExportFormat.TxtUrls -> s.exportTxtUrls
    ExportFormat.Csv -> "CSV"
    ExportFormat.Json -> "JSON"
    ExportFormat.Markdown -> "Markdown"
}

/**
 * Botão que exporta [record] no formato escolhido e avisa o resultado em
 * [snackbar]. Com [only], exporta apenas esses hosts, e o botão diz isso.
 */
@Composable
fun ExportMenu(state: AppState, record: ScanRecord, snackbar: SnackbarHostState, only: Set<String>? = null) {
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }, enabled = only == null || only.isNotEmpty()) {
            Text(if (only == null) state.strings.exportMenu else state.strings.exportFilteredMenu)
        }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            ExportFormat.entries.forEach { format ->
                DropdownMenuItem(
                    text = { Text(formatLabel(state.strings, format)) },
                    onClick = {
                        open = false
                        scope.launch { snackbar.showSnackbar(state.exportScan(record, format, only)) }
                    },
                )
            }
        }
    }
}
