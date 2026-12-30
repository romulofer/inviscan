package io.github.romulofer.inviscan.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.service.scan.CommandKeys
import io.github.romulofer.inviscan.service.scan.DEFAULT_ASSETFINDER_COMMAND
import io.github.romulofer.inviscan.service.scan.DEFAULT_CRTSH_COMMAND
import io.github.romulofer.inviscan.service.scan.DEFAULT_GOWITNESS_COMMAND
import io.github.romulofer.inviscan.service.scan.DEFAULT_SUBFINDER_COMMAND
import io.github.romulofer.inviscan.util.DEFAULT_NAABU_PORTS
import io.github.romulofer.inviscan.util.normalizePorts

private class CommandField(
    val key: String,
    val label: String,
    val helper: String?,
    val default: String,
    val isValid: (String) -> Boolean = { true },
)

/** Seção de Configurações: comando editável de cada etapa de scan. */
@Composable
fun CommandsSettingsSection(state: AppState, onSaved: () -> Unit) {
    val s = state.strings
    val prefs = state.container.prefs
    val fields = remember(s) {
        listOfNotNull(
            CommandField(CommandKeys.FFUF, s.ffufCommandLabel, s.ffufCommandHelper, state.container.subprocessStages.defaultFfufCommand()),
            CommandField(CommandKeys.SUBFINDER, s.subfinderCommandLabel, s.domainPlaceholderHelper, DEFAULT_SUBFINDER_COMMAND),
            CommandField(CommandKeys.ASSETFINDER, s.assetfinderCommandLabel, s.assetfinderCommandHelper, DEFAULT_ASSETFINDER_COMMAND),
            CommandField(CommandKeys.GOWITNESS, s.gowitnessCommandLabel, null, DEFAULT_GOWITNESS_COMMAND),
            CommandField(CommandKeys.CRTSH, s.crtshCommandLabel, s.crtshCommandHelper, DEFAULT_CRTSH_COMMAND),
            CommandField(CommandKeys.NAABU_PORTS, s.naabuPortsLabel, s.naabuPortsHelper, DEFAULT_NAABU_PORTS) { it.isBlank() || normalizePorts(it) != null }
                .takeIf { state.canRun(ScanStage.Naabu) },
        )
    }
    val values = remember { fields.associate { it.key to mutableStateOf(prefs.getString(it.key) ?: it.default) } }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        fields.forEach { f ->
            val value = values.getValue(f.key)
            OutlinedTextField(
                value = value.value,
                onValueChange = { value.value = it },
                label = { Text(f.label) },
                isError = !f.isValid(value.value),
                supportingText = f.helper?.let { h -> { Text(h) } },
                trailingIcon = {
                    IconButton(onClick = {
                        prefs.remove(f.key)
                        value.value = f.default
                    }) { Icon(Icons.Filled.Restore, s.restoreDefault) }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Button(enabled = fields.all { it.isValid(values.getValue(it.key).value) }, onClick = {
            fields.forEach { f ->
                val v = values.getValue(f.key).value.trim()
                if (v.isEmpty() || v == f.default) prefs.remove(f.key) else prefs.putString(f.key, v)
            }
            onSaved()
        }) { Text(s.saveAllButton) }
    }
}
