package io.github.romulofer.inviscan.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.romulofer.inviscan.service.takeover.InvalidTakeoverRulesException
import io.github.romulofer.inviscan.service.takeover.TakeoverRules
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Seção de Configurações: versão das regras de subdomínio abandonado e importação de outras. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TakeoverRulesSettingsSection(state: AppState) {
    val s = state.strings
    val store = state.container.takeoverRules
    val scope = rememberCoroutineScope()
    var rules by remember { mutableStateOf<TakeoverRules?>(null) }
    var importing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun change(action: () -> TakeoverRules) {
        scope.launch {
            error = try {
                rules = withContext(Dispatchers.IO) { action() }
                importing = false
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: InvalidTakeoverRulesException) {
                s.takeoverRulesInvalid(e.message.orEmpty())
            } catch (e: Exception) {
                s.errorGeneric(e)
            }
        }
    }
    LaunchedEffect(Unit) { change(store::load) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(s.takeoverRulesTitle, style = MaterialTheme.typography.titleSmall)
        Text(s.takeoverRulesHelper, style = MaterialTheme.typography.bodySmall)
        rules?.let {
            Text(
                if (it.sha256 == null) s.takeoverRulesBundled(it.version, it.providerCount) else s.takeoverRulesImported(it.version, it.providerCount),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { error = null; importing = true }) { Text(s.takeoverRulesImport) }
            if (rules?.sha256 != null) TextButton(onClick = { change { store.reset(); store.load() } }) { Text(s.takeoverRulesReset) }
        }
    }

    if (importing) {
        var text by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { importing = false },
            title = { Text(s.takeoverRulesImport) },
            text = {
                OutlinedTextField(
                    text, { text = it; error = null },
                    supportingText = { Text(error ?: s.takeoverRulesImportHint) },
                    isError = error != null,
                    minLines = 5,
                    maxLines = 10,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = { TextButton(onClick = { change { store.import(text) } }, enabled = text.isNotBlank()) { Text(s.takeoverRulesImport) } },
            dismissButton = { TextButton(onClick = { importing = false }) { Text(s.cancel) } },
        )
    }
}
