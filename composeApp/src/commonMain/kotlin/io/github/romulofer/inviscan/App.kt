package io.github.romulofer.inviscan

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import io.github.romulofer.inviscan.ui.AppState
import io.github.romulofer.inviscan.ui.AppTheme
import io.github.romulofer.inviscan.ui.HomeScreen
import io.github.romulofer.inviscan.ui.ProfileEditorScreen
import io.github.romulofer.inviscan.ui.ScanDetailScreen
import io.github.romulofer.inviscan.ui.ScanScreen
import io.github.romulofer.inviscan.ui.SettingsScreen

private enum class Route { Home, Scan, Settings, ProfileEditor, ScanDetail }

@Composable
fun App(container: AppContainer) {
    val scope = rememberCoroutineScope()
    val state = remember { AppState(container, scope) }
    var route by remember { mutableStateOf(Route.Home) }
    /** Domínio relacionado que o usuário escolheu, para a tela inicial. */
    var suggestedDomain by remember { mutableStateOf("") }
    var editingProfileId by remember { mutableStateOf<String?>(null) }

    AppTheme(state.theme) {
        when (route) {
            Route.Home -> HomeScreen(
                state,
                onScan = { domain, authorization -> state.startScan(domain, authorization); suggestedDomain = ""; route = Route.Scan },
                onOpenSettings = { route = Route.Settings },
                onEditProfile = { id -> editingProfileId = id; route = Route.ProfileEditor },
                onOpenRecord = { r -> state.selectRecord(r); suggestedDomain = ""; route = Route.ScanDetail },
                initialDomain = suggestedDomain,
            )
            Route.Scan -> ScanScreen(state, onBack = { route = Route.Home })
            Route.ProfileEditor -> ProfileEditorScreen(state, editingProfileId, onBack = { route = Route.Home })
            Route.ScanDetail -> ScanDetailScreen(
                state,
                onBack = { state.clearSelectedRecord(); route = Route.Home },
                onRepeat = { request -> state.startScan(request); state.clearSelectedRecord(); route = Route.Scan },
                onScanRelated = { domain -> state.clearSelectedRecord(); suggestedDomain = domain; route = Route.Home },
            )
            Route.Settings -> SettingsScreen(state, onBack = { route = Route.Home })
        }
    }
}
