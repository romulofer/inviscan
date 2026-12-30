package io.github.romulofer.inviscan

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import io.github.romulofer.inviscan.service.ScanRequest
import io.github.romulofer.inviscan.service.window.ClosedWindow
import io.github.romulofer.inviscan.ui.AppState
import io.github.romulofer.inviscan.ui.AppTheme
import io.github.romulofer.inviscan.ui.HomeScreen
import io.github.romulofer.inviscan.ui.MonitorsScreen
import io.github.romulofer.inviscan.ui.ProfileEditorScreen
import io.github.romulofer.inviscan.ui.QueueScreen
import io.github.romulofer.inviscan.ui.ScanDetailScreen
import io.github.romulofer.inviscan.ui.ScanScreen
import io.github.romulofer.inviscan.ui.SettingsScreen
import io.github.romulofer.inviscan.ui.WindowDialog

private enum class Route { Home, Scan, Settings, ProfileEditor, ScanDetail, Queue, Monitors }

private data class OutsideWindow(val request: ScanRequest, val closed: ClosedWindow, val begin: (ScanRequest) -> Boolean)

/** [onMonitorCreated] deixa a plataforma pedir permissão para mostrar avisos. */
@Composable
fun App(container: AppContainer, onMonitorCreated: () -> Unit = {}) {
    val scope = rememberCoroutineScope()
    val state = remember { AppState(container, scope) }
    var route by remember { mutableStateOf(Route.Home) }
    /** Domínio relacionado que o usuário escolheu, para a tela inicial. */
    var suggestedDomain by remember { mutableStateOf("") }
    var editingProfileId by remember { mutableStateOf<String?>(null) }

    /** Scan pedido com a janela fechada, e como começá-lo quando o usuário decidir. */
    var outsideWindow by remember { mutableStateOf<OutsideWindow?>(null) }

    /** Com outro scan na frente, mostra a fila em vez do log dele. */
    fun showScan(runsNow: Boolean) {
        route = if (runsNow) Route.Scan else Route.Queue
    }

    fun start(request: ScanRequest, begin: (ScanRequest) -> Boolean) {
        val closed = state.closedWindow(request)
        if (closed == null) showScan(begin(request)) else outsideWindow = OutsideWindow(request, closed, begin)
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
                onScan = { domain, authorization ->
                    start(state.requestFor(domain, authorization)) { suggestedDomain = ""; state.startScan(it) }
                },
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
                onRepeat = { request -> start(request) { state.clearSelectedRecord(); state.startScan(it) } },
                onResume = { scanId, request -> start(request) { state.clearSelectedRecord(); state.resumeScan(scanId, it) } },
                onScanRelated = { domain -> state.clearSelectedRecord(); suggestedDomain = domain; route = Route.Home },
            )
            Route.Settings -> SettingsScreen(state, onBack = { route = Route.Home })
        }
        outsideWindow?.let { (request, closed, begin) ->
            WindowDialog(
                state.strings, request.domain, closed, state.strings.windowWaitHint,
                onWait = { outsideWindow = null; begin(request); route = Route.Queue },
                onOverride = { outsideWindow = null; showScan(begin(request.copy(windowOverride = state.confirmOutsideWindow()))) },
                onDismiss = { outsideWindow = null },
            )
        }
    }
}
