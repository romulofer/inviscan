package io.github.romulofer.inviscan.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.util.RelatedAsset
import io.github.romulofer.inviscan.util.RelatedLink
import io.github.romulofer.inviscan.util.RelationKind

/** Domínio que parece ter o mesmo dono, com o que o liga ao que foi escaneado. */
@Composable
fun RelatedAssetCard(s: Strings, asset: RelatedAsset, onScan: () -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SelectionContainer(Modifier.weight(1f)) { Text(asset.domain, style = MaterialTheme.typography.titleSmall) }
                TextButton(onClick = onScan) { Text(s.relatedScanAction) }
            }
            SelectionContainer {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { asset.links.forEach { LinkFacts(s, it) } }
            }
        }
    }
}

@Composable
private fun LinkFacts(s: Strings, link: RelatedLink) {
    val kind = when (link.kind) {
        RelationKind.Certificate -> s.relatedCertificate
        RelationKind.Analytics -> s.relatedAnalytics
        RelationKind.Favicon -> s.relatedFavicon
    }
    // A impressão digital inteira está no detalhe do host.
    val value = if (link.kind == RelationKind.Certificate) "${link.value.take(16)}…" else link.value
    Column {
        Text("$kind: $value", style = MaterialTheme.typography.labelMedium)
        Text("${s.relatedThere}: ${shortList(link.names)}", style = MaterialTheme.typography.bodySmall)
        Text("${s.relatedHere}: ${shortList(link.hosts)}", style = MaterialTheme.typography.bodySmall)
    }
}

private fun shortList(items: List<String>) = items.take(5).joinToString() + if (items.size > 5) " +${items.size - 5}" else ""

/** Lembra de conferir o escopo antes de levar [domain] para a tela inicial. Não inicia o scan. */
@Composable
fun RelatedScopeDialog(s: Strings, domain: String, onResult: (Boolean) -> Unit) {
    AlertDialog(
        onDismissRequest = { onResult(false) },
        title = { Text(s.relatedScopeTitle(domain)) },
        text = { Text(s.relatedScopeBody) },
        confirmButton = { TextButton(onClick = { onResult(true) }) { Text(s.relatedScopeConfirm) } },
        dismissButton = { TextButton(onClick = { onResult(false) }) { Text(s.cancel) } },
    )
}
