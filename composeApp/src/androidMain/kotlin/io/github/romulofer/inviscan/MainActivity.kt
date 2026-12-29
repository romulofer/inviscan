package io.github.romulofer.inviscan

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
            App(container, onMonitorCreated = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            })
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openScanOf(intent)
    }

    /** Outro app pode mandar qualquer id: só abre um scan que já esteja no histórico. */
    private fun openScanOf(intent: Intent) {
        intent.getStringExtra(AndroidNotifier.EXTRA_SCAN_ID)?.let { container.scanToOpen.value = it }
    }
}
