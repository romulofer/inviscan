package io.github.romulofer.inviscan.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.romulofer.inviscan.repository.DnsProvider

/** Seção de Configurações: servidor DNS sobre HTTPS. Cada escolha válida é salva na hora. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DnsSettingsSection(state: AppState) {
    val s = state.strings
    val settings = state.container.dnsSettings
    var selected by remember { mutableStateOf(settings.provider) }
    var url by remember { mutableStateOf(settings.customUrl) }
    var invalid by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(s.dnsSectionTitle, style = MaterialTheme.typography.titleSmall)
        Text(s.dnsSectionHelper, style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DnsProvider.entries.forEach { provider ->
                FilterChip(
                    selected = selected == provider,
                    onClick = {
                        selected = provider
                        if (provider == DnsProvider.Custom) {
                            invalid = !settings.chooseCustom(url) && url.isNotBlank()
                        } else {
                            settings.choose(provider)
                        }
                    },
                    label = { Text(if (provider == DnsProvider.Custom) s.dnsCustom else provider.label) },
                )
            }
        }
        if (selected == DnsProvider.Custom) {
            OutlinedTextField(
                value = url,
                onValueChange = {
                    url = it
                    invalid = !settings.chooseCustom(it) && it.isNotBlank()
                },
                label = { Text(s.dnsCustomUrlLabel) },
                supportingText = { Text(if (invalid) s.dnsCustomUrlInvalid else s.dnsCustomUrlHelper) },
                isError = invalid,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
