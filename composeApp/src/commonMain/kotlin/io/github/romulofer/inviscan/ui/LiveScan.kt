package io.github.romulofer.inviscan.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.romulofer.inviscan.service.ScanResult
import io.github.romulofer.inviscan.service.ScanRunOutcome
import io.github.romulofer.inviscan.service.queue.QueueListener
import io.github.romulofer.inviscan.service.queue.ScanJob

/**
 * O scan em andamento, ou o último que terminou, para a tela do scan. Não pertence a uma tela: o
 * scan pode ter começado antes de ela abrir.
 */
class LiveScan : QueueListener {
    var isScanning by mutableStateOf(false)
        private set
    var logs by mutableStateOf<List<String>>(emptyList())
        private set
    var probeProgress by mutableStateOf<Float?>(null)
        private set
    var result by mutableStateOf<ScanResult?>(null)
        private set
    var domain by mutableStateOf<String?>(null)
        private set

    override fun onStart(job: ScanJob) {
        isScanning = true
        domain = job.domain
        logs = emptyList()
        result = null
        probeProgress = null
    }

    override fun onLog(line: String) {
        logs = logs + line
    }

    override fun onProbeProgress(fraction: Float?) {
        probeProgress = fraction
    }

    override suspend fun onFinish(job: ScanJob, outcome: ScanRunOutcome?) {
        if (outcome is ScanRunOutcome.Completed) result = outcome.result
        isScanning = false
        probeProgress = null
    }
}
