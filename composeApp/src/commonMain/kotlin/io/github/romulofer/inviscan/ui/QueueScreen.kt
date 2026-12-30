package io.github.romulofer.inviscan.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.i18n.openingLabel
import io.github.romulofer.inviscan.i18n.presetName
import io.github.romulofer.inviscan.service.queue.JobStatus
import io.github.romulofer.inviscan.service.queue.ScanJob
import io.github.romulofer.inviscan.service.window.ClosedWindow
import io.github.romulofer.inviscan.util.display

/** Scans pedidos: o que roda, o que espera e como terminaram os últimos. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueScreen(state: AppState, onBack: () -> Unit, onOpenLog: () -> Unit) {
    val s = state.strings
    val jobs by state.queue.jobs.collectAsState()
    var overriding by remember { mutableStateOf<Pair<ScanJob, ClosedWindow>?>(null) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(s.queueTitle) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) } },
                actions = {
                    if (jobs.any { it.status.isFinished }) TextButton(onClick = state::clearFinishedJobs) { Text(s.queueClearFinished) }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.padding(padding).padding(horizontal = 16.dp).fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (jobs.isEmpty()) item { Text(s.queueEmpty, style = MaterialTheme.typography.bodyMedium) }
            if (jobs.any { it.status == JobStatus.Held }) item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(s.queueHeldHint, style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = state::continueQueue) { Text(s.queueContinue) }
                }
            }
            items(jobs, key = { it.id }) { job ->
                val profile = job.profileId?.let { id -> state.profiles.firstOrNull { it.id == id }?.name ?: id }
                JobCard(
                    s, job, profile, onCancel = { state.cancelJob(job.id) }, onOpenLog = onOpenLog,
                    onOverride = { state.container.windows.closed(job.profileId, job.window)?.let { overriding = job to it } },
                )
            }
        }
    }

    overriding?.let { (job, closed) ->
        WindowDialog(
            s, job.domain, closed, s.windowWaitHint, onWait = null,
            onOverride = { state.overrideJobWindow(job.id); overriding = null },
            onDismiss = { overriding = null },
        )
    }
}

@Composable
internal fun JobCard(s: Strings, job: ScanJob, profile: String?, onCancel: () -> Unit, onOpenLog: () -> Unit, onOverride: () -> Unit = {}) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                statusLabel(s, job.status),
                style = MaterialTheme.typography.labelMedium,
                color = if (job.status == JobStatus.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )
            Text(job.domain, style = MaterialTheme.typography.titleSmall)
            Text(
                listOfNotNull(presetName(s, job.preset.id), profile, job.addedAt.display(), s.jobResumes.takeIf { job.resume }, s.monitorTag.takeIf { job.monitorId != null }).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
            )
            if (job.status == JobStatus.Waiting) Text(openingLabel(s, job.opensAt), style = MaterialTheme.typography.bodySmall)
            job.message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            if (!job.status.isFinished) Row {
                if (job.status == JobStatus.Running) TextButton(onClick = onOpenLog) { Text(s.queueOpenLog) }
                if (job.status == JobStatus.Waiting) TextButton(onClick = onOverride) { Text(s.windowOverrideAction) }
                TextButton(onClick = onCancel) { Text(if (job.status == JobStatus.Running) s.scanCancel else s.cancel) }
            }
        }
    }
}

private fun statusLabel(s: Strings, status: JobStatus) = when (status) {
    JobStatus.Held -> s.jobHeld
    JobStatus.Queued -> s.jobQueued
    JobStatus.Waiting -> s.jobWaiting
    JobStatus.Running -> s.jobRunning
    JobStatus.Done -> s.jobDone
    JobStatus.Failed -> s.jobFailed
    JobStatus.Cancelled -> s.jobCancelled
}
