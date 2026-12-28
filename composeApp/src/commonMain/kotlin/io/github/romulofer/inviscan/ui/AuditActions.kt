package io.github.romulofer.inviscan.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.model.AuditRules
import io.github.romulofer.inviscan.model.ScanRecord
import io.github.romulofer.inviscan.service.ScanRequest
import io.github.romulofer.inviscan.service.audit.AuditChain
import io.github.romulofer.inviscan.service.audit.AuditRead
import io.github.romulofer.inviscan.service.audit.AuditVerdict
import io.github.romulofer.inviscan.service.audit.ReplayDifference
import io.github.romulofer.inviscan.service.audit.ReplayPlan
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Botões que repetem [record] e conferem a auditoria dele, com os diálogos de cada um. */
@Composable
fun AuditActions(state: AppState, record: ScanRecord, snackbar: SnackbarHostState, onRepeat: (ScanRequest) -> Unit) {
    val s = state.strings
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var verdict by remember { mutableStateOf<AuditVerdict?>(null) }
    var plan by remember { mutableStateOf<ReplayPlan.Ready?>(null) }

    fun launch(action: suspend () -> Unit) {
        busy = true
        scope.launch {
            val error = try {
                action()
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                s.auditReadError(e.message ?: e)
            } finally {
                busy = false
            }
            error?.let { snackbar.showSnackbar(it) }
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            enabled = !busy && !state.isScanning,
            onClick = {
                launch {
                    when (val result = state.planRepeat(record)) {
                        is ReplayPlan.Ready -> plan = result
                        is ReplayPlan.ProfileMissing -> scope.launch { snackbar.showSnackbar(s.repeatProfileMissing(result.name)) }
                        ReplayPlan.Unreadable -> scope.launch { snackbar.showSnackbar(s.repeatUnreadable) }
                    }
                }
            },
        ) { Text(s.repeatScan) }
        TextButton(onClick = { launch { verdict = state.verifyAudit(record) } }, enabled = !busy) { Text(s.auditVerify) }
    }

    verdict?.let { AuditVerdictDialog(s, it, onClose = { verdict = null }) }
    plan?.let { ready ->
        RepeatDialog(state, ready) { ok ->
            plan = null
            if (ok) {
                val authorization = if (ready.request.preset.isPassiveOnly) null else state.acknowledgeAuthorization()
                onRepeat(ready.request.copy(authorization = authorization))
            }
        }
    }
}

/** Etapas ativas exigem uma autorização nova, como em qualquer scan. */
@Composable
private fun RepeatDialog(state: AppState, plan: ReplayPlan.Ready, onResult: (Boolean) -> Unit) {
    val s = state.strings
    val request = plan.request
    val notes: @Composable () -> Unit = {
        if (plan.differences.isNotEmpty()) {
            Text(s.repeatDifferences, style = MaterialTheme.typography.titleSmall)
            plan.differences.forEach { Text("• ${differenceLine(s, it)}", style = MaterialTheme.typography.bodySmall) }
        }
    }
    if (!request.preset.isPassiveOnly) {
        val profile = remember(request) { request.profileId?.let(state.container.profiles::getById) }
        AuthorizationDialog(s, request.domain, request.preset.activeStages.sorted(), profile, onResult, notes)
        return
    }
    AlertDialog(
        onDismissRequest = { onResult(false) },
        title = { Text(s.repeatScan) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(s.repeatPassiveIntro(request.domain))
                notes()
            }
        },
        confirmButton = { TextButton(onClick = { onResult(true) }) { Text(s.authDialogStart) } },
        dismissButton = { TextButton(onClick = { onResult(false) }) { Text(s.cancel) } },
    )
}

internal fun differenceLine(s: Strings, difference: ReplayDifference): String = when (difference) {
    is ReplayDifference.App -> s.repeatAppChanged(difference.before, difference.now)
    is ReplayDifference.Tool -> {
        val before = difference.before ?: s.repeatToolUnknownVersion
        val now = difference.now ?: s.repeatToolUnknownVersion
        if (before == now) s.repeatToolRebuilt(difference.name, now) else s.repeatToolChanged(difference.name, before, now)
    }
    is ReplayDifference.Profile -> s.repeatProfileChanged(difference.name)
    is ReplayDifference.Command -> s.repeatCommandChanged(stageLabel(s, difference.stage))
    is ReplayDifference.Sources -> s.repeatSourcesChanged(
        difference.before.joinToString(", ") { it.sourceLabel.orEmpty() }.ifEmpty { s.logNone },
        difference.now.joinToString(", ") { it.sourceLabel.orEmpty() }.ifEmpty { s.logNone },
    )
    is ReplayDifference.Rules -> {
        fun label(rules: AuditRules) = if (rules.sha256 == null) rules.version else "${rules.version} (${rules.sha256.take(8)})"
        s.repeatRulesChanged(label(difference.before), label(difference.now))
    }
    is ReplayDifference.Liveness -> if (difference.wasNative) s.repeatNowHttprobe else s.repeatNowNativeProber
}

@Composable
private fun AuditVerdictDialog(s: Strings, verdict: AuditVerdict, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(verdictTitle(s, verdict)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                verdictLines(s, verdict).forEach { Text(it) }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(s.close) } },
    )
}

internal fun verdictTitle(s: Strings, verdict: AuditVerdict): String = when (verdict) {
    is AuditVerdict.Checked -> when {
        verdict.check.isAltered -> s.auditAlteredTitle
        verdict.check.isComplete -> s.auditVerifiedTitle
        else -> s.auditIncompleteTitle
    }
    // Sem o registro não dá para afirmar que algo mudou; com o hash errado, dá.
    is AuditVerdict.Unusable -> if (verdict.reason == AuditRead.Altered) s.auditAlteredTitle else s.auditIncompleteTitle
}

internal fun verdictLines(s: Strings, verdict: AuditVerdict): List<String> = when (verdict) {
    is AuditVerdict.Unusable -> listOf(
        when (verdict.reason) {
            AuditRead.Missing -> s.auditRecordMissing
            AuditRead.Unsupported -> s.auditRecordUnsupported
            else -> s.auditRecordAltered
        },
    )
    is AuditVerdict.Checked -> with(verdict.check) {
        buildList {
            add(s.auditFilesIntact(files - altered.size - missing.size))
            if (altered.isNotEmpty()) add(s.auditFilesAltered(names(altered)))
            if (missing.isNotEmpty()) add(s.auditFilesMissing(names(missing)))
            if (added.isNotEmpty()) add(s.auditFilesAdded(names(added)))
            add(
                when (val c = chain) {
                    is AuditChain.Intact -> if (c.previous == 0) s.auditChainFirst else s.auditChainIntact(c.previous)
                    is AuditChain.Altered -> s.auditChainAltered(c.folder)
                    is AuditChain.Unverifiable -> s.auditChainUnverifiable(c.folder)
                },
            )
        }
    }
}

/** Uma pasta de capturas pode ter milhares de arquivos. */
private fun names(files: List<String>, max: Int = 20): String =
    files.take(max).joinToString(", ") + if (files.size > max) "… +${files.size - max}" else ""
