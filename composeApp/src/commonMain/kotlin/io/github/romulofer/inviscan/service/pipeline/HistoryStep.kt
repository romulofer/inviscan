package io.github.romulofer.inviscan.service.pipeline

import io.github.romulofer.inviscan.model.HostRecord
import io.github.romulofer.inviscan.platform.FileSystem
import io.github.romulofer.inviscan.repository.HostStore
import io.github.romulofer.inviscan.repository.ScanHistoryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.datetime.LocalDateTime

/** O que os scans anteriores do mesmo domínio sabem sobre um host. */
data class PastHost(
    val firstSeen: LocalDateTime? = null,
    val lastSeen: LocalDateTime? = null,
    /** Ver [HostRecord.lastResolved]. */
    val lastResolved: LocalDateTime? = null,
) {
    fun merge(other: PastHost) = PastHost(
        listOfNotNull(firstSeen, other.firstSeen).minOrNull(),
        listOfNotNull(lastSeen, other.lastSeen).maxOrNull(),
        listOfNotNull(lastResolved, other.lastResolved).maxOrNull(),
    )

    companion object {
        fun of(host: HostRecord) = PastHost(
            host.firstSeen,
            host.lastSeen,
            host.lastSeen.takeIf { host.dns?.resolves == true || host.isActive } ?: host.lastResolved,
        )
    }
}

/** Lê do histórico os hosts já vistos em [ScanContext.domain]. */
class HistoryStep(fs: FileSystem, private val history: ScanHistoryRepository) : Step {
    private val hostStore = HostStore(fs)

    override suspend fun run(ctx: ScanContext) {
        val past = hashMapOf<String, PastHost>()
        try {
            for (record in history.getAll()) {
                currentCoroutineContext().ensureActive()
                val dir = record.outputDir
                if (record.domain != ctx.domain || record.id == ctx.scanId || dir.isNullOrBlank()) continue
                for (host in hostStore.load(dir, record.startedAt)) {
                    val known = PastHost.of(host)
                    past[host.host] = past[host.host]?.merge(known) ?: known
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Histórico ilegível não pode impedir que o scan seja gravado.
        }
        ctx.past = past
    }
}
