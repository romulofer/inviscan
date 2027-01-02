package io.github.romulofer.inviscan

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts

class MainActivity : ComponentActivity() {
    private val container get() = (application as InviScanApplication).container

    /** Recusada, os monitores rodam do mesmo jeito, só não avisam. */
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Ao girar a tela, o aviso que a abriu já foi atendido.
        if (savedInstanceState == null) openScanOf(intent)
        setContent {
            App(
                container,
                onMonitorCreated = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                },
                onThemeApplied = ::styleSystemBars,
            )
        }
    }

    /** O tema é escolhido no app e pode ser diferente do tema do sistema. */
    private fun styleSystemBars(dark: Boolean) = enableEdgeToEdge(
        statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
        // Antes do Android 8 os botões de navegação são sempre claros: a barra precisa de um fundo.
        navigationBarStyle = SystemBarStyle.auto(NAVIGATION_LIGHT, NAVIGATION_DARK) { dark },
    )

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openScanOf(intent)
    }

    /** Outro app pode mandar qualquer id: só abre um scan que já esteja no histórico. */
    private fun openScanOf(intent: Intent) {
        intent.getStringExtra(AndroidNotifier.EXTRA_SCAN_ID)?.let { container.scanToOpen.value = it }
    }

    private companion object {
        val NAVIGATION_LIGHT = Color.argb(0xE6, 0xFF, 0xFF, 0xFF)
        val NAVIGATION_DARK = Color.argb(0x80, 0x1B, 0x1B, 0x1B)
    }
}
