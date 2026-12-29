package io.github.romulofer.inviscan.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.util.EnvironmentDifference
import io.github.romulofer.inviscan.util.EnvironmentField
import io.github.romulofer.inviscan.util.EnvironmentGroup
import io.github.romulofer.inviscan.util.EnvironmentRisk

/** Hosts de um serviço em cada ambiente, com os indícios de risco e as diferenças entre eles. */
@Composable
fun EnvironmentCard(s: Strings, group: EnvironmentGroup, onOpen: (String) -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(group.name, style = MaterialTheme.typography.titleSmall)
            Column {
                group.members.forEach {
                    val host = it.record.host
                    Text(
                        host,
                        Modifier.fillMaxWidth().clickable { onOpen(host) }.padding(vertical = 6.dp),
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            group.flags.forEach { flag ->
                Column {
                    Text(riskLabel(s, flag.risk), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                    Text("${flag.host}: ${flag.evidence}", style = MaterialTheme.typography.bodySmall)
                }
            }
            if (group.differences.isEmpty()) Text(s.environmentsNoDifference, style = MaterialTheme.typography.bodySmall)
            group.differences.forEach { DifferenceRows(s, it) }
        }
    }
}

/** Uma linha por valor, com todos os ambientes que o têm: cabe em telas estreitas, ao contrário de uma coluna por ambiente. */
@Composable
private fun DifferenceRows(s: Strings, difference: EnvironmentDifference) {
    Column {
        Text(fieldLabel(s, difference.field), style = MaterialTheme.typography.labelMedium)
        difference.values.entries.groupBy({ it.value }, { it.key }).forEach { (values, labels) ->
            Text("${labels.joinToString()}: ${values.joinToString().ifEmpty { "–" }}", style = MaterialTheme.typography.bodySmall)
        }
    }
}

private fun riskLabel(s: Strings, risk: EnvironmentRisk) = when (risk) {
    EnvironmentRisk.DebugHeader -> s.environmentRiskDebugHeader
    EnvironmentRisk.ErrorTitle -> s.environmentRiskErrorTitle
    EnvironmentRisk.NoLogin -> s.environmentRiskNoLogin
}

private fun fieldLabel(s: Strings, field: EnvironmentField) = when (field) {
    EnvironmentField.Status -> s.filterStatus
    EnvironmentField.Title -> s.hostTitleLabel
    EnvironmentField.Server -> "Server"
    EnvironmentField.PoweredBy -> "X-Powered-By"
    EnvironmentField.Tech -> s.filterTech
    EnvironmentField.Cookies -> "Cookies"
    EnvironmentField.Headers -> s.environmentHeadersLabel
}
