package io.github.romulofer.inviscan

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Confere de tempos em tempos se algum monitor está na hora. O sistema decide quando ele roda e o
 * para depois de cerca de 10 minutos: o scan cortado continua na próxima vez, da etapa em que parou.
 */
class MonitorWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val app = applicationContext as InviScanApplication
        try {
            app.container.monitors.runDue()
            Result.success()
        } catch (e: CancellationException) {
            if (!app.isVisible) withContext(NonCancellable) { app.container.queue.suspendMonitors() }
            throw e
        } catch (_: Exception) {
            // Disco cheio ou histórico ilegível: a próxima conferência tenta de novo.
            Result.success()
        }
    }

    companion object {
        private const val NAME = "monitors"

        /** Menor que o menor intervalo de um monitor, para um horário perdido não custar outro inteiro. */
        private const val PERIOD_MINUTES = 30L

        fun schedule(context: Context, needed: Boolean) {
            val manager = WorkManager.getInstance(context)
            if (!needed) {
                manager.cancelUniqueWork(NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<MonitorWorker>(PERIOD_MINUTES, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            manager.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
