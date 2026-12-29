package io.github.romulofer.inviscan

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import io.github.romulofer.inviscan.ui.AppState
import io.github.romulofer.inviscan.ui.AppTheme
import io.github.romulofer.inviscan.ui.HomeScreen
import io.github.romulofer.inviscan.ui.MonitorsScreen
import io.github.romulofer.inviscan.ui.ProfileEditorScreen
import io.github.romulofer.inviscan.ui.QueueScreen
import io.github.romulofer.inviscan.ui.ScanDetailScreen
import io.github.romulofer.inviscan.ui.ScanScreen
import io.github.romulofer.inviscan.ui.SettingsScreen

private enum class Route { Home, Scan, Settings, ProfileEditor, ScanDetail, Queue, Monitors }

/** [onMonitorCreated] deixa a plataforma pedir permissão para mostrar avisos. */
@Composable
fun App(container: AppContainer, onMonitorCreated: () -> Unit = {}) {
    val scope = rememberCoroutineScope()
    val state = remember { AppState(container, scope) }
    var route by remember { mutableStateOf(Route.Home) }
    /** Domínio relacionado que o usuário escolheu, para a tela inicial. */
    var suggestedDomain by remember { mutableStateOf("") }
    var editingProfileId by remember { mutableStateOf<String?>(null) }

    /** Com outro scan na frente, mostra a fila em vez do log dele. */
    fun showScan(runsNow: Boolean) {
        route = if (runsNow) Route.Scan else Route.Queue
    }

    LaunchedEffect(Unit) { state.restoreQueue() }
    LaunchedEffect(Unit) {
        container.scanToOpen.collect { scanId ->
            if (scanId == null) return@collect
            container.scanToOpen.value = null
            state.findRecord(scanId)?.let { state.selectRecord(it); route = Route.ScanDetail }
        }
    }

    AppTheme(state.theme) {
        when (route) {
            Route.Home -> HomeScreen(
                state,
                onScan = { domain, authorization -> suggestedDomain = ""; showScan(state.startScan(domain, authorization)) },
                onOpenQueue = { route = Route.Queue },
                onOpenMonitors = { route = Route.Monitors },
                onOpenSettings = { route = Route.Settings },
                onEditProfile = { id -> editingProfileId = id; route = Route.ProfileEditor },
                onOpenRecord = { r -> state.selectRecord(r); suggestedDomain = ""; route = Route.ScanDetail },
                initialDomain = suggestedDomain,
            )
            Route.Scan -> ScanScreen(state, onBack = { route = Route.Home })
            Route.Queue -> QueueScreen(state, onBack = { route = Route.Home }, onOpenLog = { route = Route.Scan })
            Route.Monitors -> MonitorsScreen(
                state,
                onBack = { route = Route.Home },
                onOpenRecord = { r -> state.selectRecord(r); route = Route.ScanDetail },
                onCreated = onMonitorCreated,
            )
            Route.ProfileEditor -> ProfileEditorScreen(state, editingProfileId, onBack = { route = Route.Home })
            Route.ScanDetail -> ScanDetailScreen(
                state,
                onBack = { state.clearSelectedRecord(); route = Route.Home },
                onRepeat = { request -> state.clearSelectedRecord(); showScan(state.startScan(request)) },
                onResume = { scanId, request -> state.clearSelectedRecord(); showScan(state.resumeScan(scanId, request)) },
                onScanRelated = { domain -> state.clearSelectedRecord(); suggestedDomain = domain; route = Route.Home },
            )
            Route.Settings -> SettingsScreen(state, onBack = { route = Route.Home })
        }
    }
}
