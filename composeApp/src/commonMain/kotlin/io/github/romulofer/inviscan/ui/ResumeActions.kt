package io.github.romulofer.inviscan.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import io.github.romulofer.inviscan.model.ScanRecord
import io.github.romulofer.inviscan.service.ScanRequest
import io.github.romulofer.inviscan.service.checkpoint.ResumePlan
import kotlinx.coroutines.launch

/** Botão que continua [record], interrompido. Etapas ativas que faltam exigem uma autorização nova. */
@Composable
fun ResumeActions(state: AppState, record: ScanRecord, snackbar: SnackbarHostState, onResume: (ScanRequest) -> Unit) {
    val s = state.strings
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var plan by remember { mutableStateOf<ResumePlan.Ready?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(s.resumeHelp, style = MaterialTheme.typography.bodyMedium)
        Button(
            enabled = !busy,
            onClick = {
                busy = true
                scope.launch {
                    val result = try {
                        state.planResume(record)
                    } finally {
                        busy = false
                    }
                    when (result) {
                        is ResumePlan.Ready -> if (result.remaining.any { it.isActive }) plan = result else onResume(result.request)
                        is ResumePlan.ProfileMissing -> snackbar.showSnackbar(s.resumeProfileMissing(result.name))
                        ResumePlan.Unavailable -> snackbar.showSnackbar(s.scanCannotResume)
                    }
                }
            },
        ) { Text(s.scanResume) }
    }

    plan?.let { ready ->
        AuthorizationDialog(
            state, ready.request.domain, ready.remaining.filter { it.isActive }, ready.profile,
            onResult = { ok ->
                plan = null
                if (ok) onResume(ready.request.copy(authorization = state.acknowledgeAuthorization()))
            },
            notes = {
                if (ready.profileChanged) Text("• ${s.repeatProfileChanged(ready.profile?.name.orEmpty())}", style = MaterialTheme.typography.bodySmall)
            },
        )
    }
}
