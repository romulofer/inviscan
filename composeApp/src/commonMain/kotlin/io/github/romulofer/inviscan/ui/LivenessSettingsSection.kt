package io.github.romulofer.inviscan.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp

/** Seção de Configurações: quem verifica os hosts ativos. A escolha é salva na hora. */
@Composable
fun LivenessSettingsSection(state: AppState) {
    val s = state.strings
    val settings = state.container.livenessSettings
    var httprobe by remember { mutableStateOf(settings.prefersHttprobe) }
    fun choose(value: Boolean) {
        httprobe = value
        settings.prefersHttprobe = value
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(s.livenessSectionTitle, style = MaterialTheme.typography.titleSmall)
        Text(s.livenessSectionHelper, style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!httprobe, { choose(false) }, { Text(s.livenessNative) })
            FilterChip(httprobe, { choose(true) }, { Text("httprobe") })
        }
    }
}
