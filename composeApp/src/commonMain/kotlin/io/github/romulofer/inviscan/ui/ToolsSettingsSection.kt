package io.github.romulofer.inviscan.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.romulofer.inviscan.platform.isAndroid

/** Seção de Configurações: status de cada ferramenta e ações de instalação. */
@Composable
fun ToolsSettingsSection(state: AppState) {
    val s = state.strings
    val android = state.container.env.isAndroid
    LaunchedEffect(Unit) { state.refreshTools() }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(s.toolsSectionTitle, style = MaterialTheme.typography.titleSmall)
        if (android) {
            Text(s.toolsAndroidBundledNote, style = MaterialTheme.typography.bodySmall)
        } else {
            Text(s.downloadToolsSubtitle, style = MaterialTheme.typography.bodySmall)
        }
        state.tools.forEach { tool ->
            val progress = state.toolProgress
            val installing = tool.name in progress
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(tool.name, style = MaterialTheme.typography.bodyLarge)
                        val label = when (tool.state) {
                            ToolState.Installed -> s.toolStatusInstalled
                            ToolState.Missing -> s.toolStatusMissing
                            ToolState.Bundled -> s.toolStatusBundled
                            ToolState.Unsupported -> s.toolStatusUnsupported
                        }
                        Text(
                            label,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (tool.state == ToolState.Missing) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (!android) {
                        OutlinedButton(
                            onClick = { state.install(tool.name) },
                            enabled = !state.isInstallingTools,
                        ) { Text(s.toolInstallAction) }
                    }
                }
                if (installing) {
                    val p = progress[tool.name]
                    if (p == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                    else LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
                }
                state.toolErrors[tool.name]?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        }
        if (!android) {
            Button(
                onClick = { state.installMissing() },
                enabled = !state.isInstallingTools && state.tools.any { it.state == ToolState.Missing },
            ) { Text(s.toolInstallMissingAction) }
        }
    }
}
