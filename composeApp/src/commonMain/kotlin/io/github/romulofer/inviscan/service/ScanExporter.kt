package io.github.romulofer.inviscan.service

import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.model.ScanRecord
import io.github.romulofer.inviscan.platform.FileSystem
import io.github.romulofer.inviscan.platform.PlatformEnv
import io.github.romulofer.inviscan.platform.joinPath
import io.github.romulofer.inviscan.repository.AnnotationsRepository
import io.github.romulofer.inviscan.repository.HostStore
import io.github.romulofer.inviscan.util.ExportFormat
import io.github.romulofer.inviscan.util.ScanReport
import io.github.romulofer.inviscan.util.TimeSource
import io.github.romulofer.inviscan.util.folderStamp
import io.github.romulofer.inviscan.util.parseAppliedProfile
import io.github.romulofer.inviscan.util.parseSkippedStages
import io.github.romulofer.inviscan.util.parseStageTimings
import io.github.romulofer.inviscan.util.safeFileName

/** Exporta scans gravados. Operações bloqueantes: chame fora da thread de UI. */
class ScanExporter(
    private val env: PlatformEnv,
    private val fs: FileSystem,
    private val annotations: AnnotationsRepository,
    /** Valores que nunca podem aparecer num arquivo exportado. */
    private val secrets: () -> List<String>,
    private val time: TimeSource = TimeSource.System,
) {
    private val hosts = HostStore(fs)

    /**
     * Grava `<documentos>/inviscan/scan_results_<domínio>_<hora>` no [format]
     * pedido e devolve o caminho. [only] limita a exportação a esses hosts.
     */
    fun export(record: ScanRecord, format: ExportFormat, strings: Strings, only: Set<String>? = null): String {
        val text = load(record, only).redacted(secrets()).export(format, strings)
        val dir = joinPath(env.documentsDir, "inviscan")
        fs.mkdirs(dir)
        val path = joinPath(dir, "scan_results_${safeFileName(record.domain)}_${time.now().folderStamp()}${format.suffix}")
        fs.writeText(path, text)
        return path
    }

    private fun load(record: ScanRecord, only: Set<String>?): ScanReport {
        val dir = record.outputDir.orEmpty()
        // Sem a pasta, a exportação sairia vazia como se o scan não tivesse achado nada.
        require(dir.isNotBlank() && fs.isDirectory(dir)) { "pasta do scan não encontrada: $dir" }
        val metaPath = joinPath(dir, "meta.json")
        val meta = if (fs.isFile(metaPath)) fs.readText(metaPath) else "{}"
        val all = hosts.load(dir, record.startedAt).sortedBy { it.host }
        return ScanReport(
            record = record,
            hosts = if (only == null) all else all.filter { it.host in only },
            annotations = annotations.forDomain(record.domain),
            timings = parseStageTimings(meta),
            profile = parseAppliedProfile(meta),
            skippedStages = parseSkippedStages(meta),
            totalHosts = all.size,
        )
    }
}
