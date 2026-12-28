package io.github.romulofer.inviscan.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.util.ScopeImportRow
import io.github.romulofer.inviscan.util.ScopeRowNote
import io.github.romulofer.inviscan.util.ScopeSide
import io.github.romulofer.inviscan.util.parseProgramScope

/**
 * Recebe o escopo colado e mostra cada entrada para conferência. [onApply]
 * recebe só as regras marcadas; nada é salvo aqui.
 */
@Composable
fun ScopeImportDialog(
    s: Strings,
    onDismiss: () -> Unit,
    initialText: String = "",
    onApply: (include: List<String>, exclude: List<String>) -> Unit,
) {
    var text by remember { mutableStateOf(initialText) }
    val rows = remember(text) { parseProgramScope(text).toMutableStateList() }
    fun accepted(side: ScopeSide) = rows.filter { it.accepted && it.side == side }.mapNotNull { it.pattern }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.scopeImport) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    text, { text = it },
                    supportingText = { Text(s.scopeImportHint) },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (rows.isNotEmpty()) {
                    val valid = rows.count { it.pattern != null }
                    Text(s.scopeImportPreview(valid, rows.size - valid), style = MaterialTheme.typography.titleSmall)
                } else if (text.isNotBlank()) {
                    Text(s.scopeImportNothing, color = MaterialTheme.colorScheme.error)
                }
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    itemsIndexed(rows) { i, row -> ScopeRow(s, row) { rows[i] = it } }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onApply(accepted(ScopeSide.Include), accepted(ScopeSide.Exclude)) },
                enabled = rows.any { it.accepted },
            ) { Text(s.scopeImportApply) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(s.cancel) } },
    )
}

@Composable
private fun ScopeRow(s: Strings, row: ScopeImportRow, onChange: (ScopeImportRow) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(row.accepted, { onChange(row.copy(accepted = it)) }, enabled = row.pattern != null)
        Column(Modifier.weight(1f)) {
            Text(row.pattern ?: row.entry, style = MaterialTheme.typography.bodyMedium)
            when (row.note) {
                ScopeRowNote.Unsupported -> Text(
                    s.scopeImportUnsupported,
                    style = MaterialTheme.typography.bodySmall,
                    // Uma exclusão que não vira regra precisa ser respeitada à mão.
                    color = if (row.side == ScopeSide.Exclude) MaterialTheme.colorScheme.error else Color.Unspecified,
                )
                ScopeRowNote.PartOfHost -> {
                    Text(row.entry, style = MaterialTheme.typography.bodySmall)
                    Text(s.scopeImportPartOfHost, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                null -> Unit
            }
        }
        val other = if (row.side == ScopeSide.Include) ScopeSide.Exclude else ScopeSide.Include
        TextButton(onClick = { onChange(row.copy(side = other)) }, enabled = row.pattern != null) {
            Text(if (row.side == ScopeSide.Include) s.scopeImportInclude else s.scopeImportExclude)
        }
    }
}
