package io.github.romulofer.inviscan.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(state: AppState, onBack: () -> Unit) {
    val s = state.strings
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(s.settingsTitle) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) } },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(s.languageLabel, style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(state.lang == Lang.Pt, { state.changeLang(Lang.Pt) }, { Text(s.languagePortuguese) })
                FilterChip(state.lang == Lang.En, { state.changeLang(Lang.En) }, { Text(s.languageEnglish) })
            }
            Text(s.themeLabel, style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(state.theme == ThemeChoice.System, { state.changeTheme(ThemeChoice.System) }, { Text(s.themeSystem) })
                FilterChip(state.theme == ThemeChoice.Light, { state.changeTheme(ThemeChoice.Light) }, { Text(s.themeLight) })
                FilterChip(state.theme == ThemeChoice.Dark, { state.changeTheme(ThemeChoice.Dark) }, { Text(s.themeDark) })
            }
            ToolsSettingsSection(state)
            DnsSettingsSection(state)
            LivenessSettingsSection(state)
            TakeoverRulesSettingsSection(state)
            SourcesSettingsSection(state)
            CommandsSettingsSection(state, onSaved = onBack)
        }
    }
}
