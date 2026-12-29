package io.github.romulofer.inviscan.service.related

import io.github.romulofer.inviscan.model.HostRecord
import io.github.romulofer.inviscan.model.ScanRecord
import io.github.romulofer.inviscan.platform.FileSystem
import io.github.romulofer.inviscan.repository.HostStore
import io.github.romulofer.inviscan.repository.ScanHistoryRepository
import io.github.romulofer.inviscan.util.RelatedAsset
import io.github.romulofer.inviscan.util.findRelatedAssets
import io.github.romulofer.inviscan.util.hasRelationKeys
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Compara um scan com o último de cada outro domínio do histórico. */
class RelatedAssetFinder(fs: FileSystem, private val history: ScanHistoryRepository) {
    private val hostStore = HostStore(fs)

    /** [hosts] são os do scan [record]. */
    suspend fun find(record: ScanRecord, hosts: List<HostRecord>): List<RelatedAsset> {
        val latest = history.getAll().filter { it.domain != record.domain && !it.outputDir.isNullOrBlank() }
            .groupBy { it.domain }.values.map { scans -> scans.maxBy { it.startedAt } }
        val others = latest.flatMap { scan ->
            currentCoroutineContext().ensureActive()
            // Uma pasta apagada ou ilegível não impede a comparação com as outras.
            runCatching { hostStore.load(scan.outputDir!!, scan.startedAt) }.getOrDefault(emptyList()).filter(::hasRelationKeys)
        }
        return findRelatedAssets(hosts, record.domain, others)
    }
}
