package io.github.romulofer.inviscan.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.i18n.openingLabel
import io.github.romulofer.inviscan.i18n.windowName
import io.github.romulofer.inviscan.service.window.ClosedWindow

/**
 * O scan de [domain] foi pedido com a janela fechada. [hint] diz o que acontece sem a confirmação.
 * Com [onWait] nulo, só dá para confirmar ou desistir.
 */
@Composable
fun WindowDialog(
    s: Strings,
    domain: String,
    closed: ClosedWindow,
    hint: String,
    onWait: (() -> Unit)?,
    onOverride: () -> Unit,
    onDismiss: () -> Unit,
) {
    var accepted by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(s.windowClosedTitle) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(domain, style = MaterialTheme.typography.titleSmall)
                closed.windows.forEach { Text("• ${windowName(s, it)}") }
                Text(openingLabel(s, closed.opensAt))
                if (closed.opensAt != null) Text(hint, style = MaterialTheme.typography.bodySmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(accepted, { accepted = it })
                    Text(s.windowOverrideCheckbox, Modifier.weight(1f))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onOverride, enabled = accepted) { Text(s.windowOverrideAction) }
            if (onWait != null && closed.opensAt != null) TextButton(onClick = onWait) { Text(s.windowWait) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(s.cancel) } },
    )
}
