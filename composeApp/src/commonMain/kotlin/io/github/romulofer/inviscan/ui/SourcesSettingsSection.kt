package io.github.romulofer.inviscan.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.repository.KeyedSource
import io.github.romulofer.inviscan.repository.SourceKeyState
import io.github.romulofer.inviscan.repository.SourceKeys

/** Seção de Configurações: fontes passivas opcionais e as chaves de API delas. Uma chave guardada nunca volta para a tela. */
@Composable
fun SourcesSettingsSection(state: AppState) {
    val s = state.strings
    LaunchedEffect(Unit) { state.refreshSourceKeys() }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(s.sourceKeysSectionTitle, style = MaterialTheme.typography.titleSmall)
        Text(s.sourceKeysSectionHelper, style = MaterialTheme.typography.bodySmall)
        if (state.sourceKeys?.unreadable == true) ErrorText(s.sourceKeysUnreadable)
        state.sourceKeysError?.let { ErrorText(it) }
        ScanStage.Sources.forEach { source ->
            val keyed = KeyedSource.of(source)
            val keyState = keyed?.let { state.sourceKeys?.states?.get(it) ?: SourceKeyState.Missing }
            SourceSwitch(state, source, hasKey = keyState != SourceKeyState.Missing)
            if (keyed != null && keyState != null) SourceKeyField(state, keyed, keyState)
        }
    }
}

@Composable
private fun SourceSwitch(state: AppState, source: ScanStage, hasKey: Boolean) {
    val s = state.strings
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(source.sourceLabel.orEmpty())
            Text(sourceHelper(s, source), style = MaterialTheme.typography.bodySmall)
            if (!hasKey) Text(s.sourceNeedsKey, style = MaterialTheme.typography.bodySmall)
        }
        Switch(hasKey && source in state.enabledSources, { state.setSource(source, it) }, enabled = hasKey)
    }
}

private fun sourceHelper(s: Strings, source: ScanStage) = when (source) {
    ScanStage.CertSpotter -> s.sourceCertSpotterHelper
    ScanStage.Wayback -> s.sourceWaybackHelper
    ScanStage.CommonCrawl -> s.sourceCommonCrawlHelper
    ScanStage.SecurityTrails -> s.sourceSecurityTrailsHelper
    ScanStage.Shodan -> s.sourceShodanHelper
    ScanStage.VirusTotal -> s.sourceVirusTotalHelper
    else -> ""
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SourceKeyField(state: AppState, source: KeyedSource, current: SourceKeyState) {
    val s = state.strings
    // `remember`, não `rememberSaveable`: a chave digitada não pode ir para o estado salvo pelo sistema.
    var value by remember { mutableStateOf("") }
    var sessionOnly by remember { mutableStateOf(false) }
    val valid = SourceKeys.normalizeKey(value) != null
    val invalid = value.isNotBlank() && !valid

    Column(Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = value,
            onValueChange = { value = it },
            label = { Text(s.sourceKeyInputLabel(source.label)) },
            supportingText = {
                Text(
                    when {
                        invalid -> s.sourceKeyInvalid
                        current == SourceKeyState.Saved -> s.sourceKeySaved
                        current == SourceKeyState.SessionOnly -> s.sourceKeySession
                        else -> s.sourceKeyMissing
                    },
                )
            },
            isError = invalid,
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(sessionOnly, { sessionOnly = it })
            Text(s.sourceKeySessionOnlyLabel, style = MaterialTheme.typography.bodySmall)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    state.saveSourceKey(source, value, sessionOnly)
                    value = ""
                },
                enabled = valid,
            ) { Text(s.sourceKeySaveAction) }
            if (current != SourceKeyState.Missing) {
                TextButton(onClick = { state.removeSourceKey(source) }) { Text(s.sourceKeyRemoveAction) }
            }
        }
    }
}

@Composable
private fun ErrorText(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
