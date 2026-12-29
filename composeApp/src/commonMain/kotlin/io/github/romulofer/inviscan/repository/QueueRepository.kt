package io.github.romulofer.inviscan.repository

import io.github.romulofer.inviscan.platform.FileSystem
import io.github.romulofer.inviscan.platform.PlatformEnv
import io.github.romulofer.inviscan.platform.joinPath
import io.github.romulofer.inviscan.service.queue.ScanJob
import kotlinx.serialization.json.Json

/** Guarda a fila de scans em `scan_queue.json`. Bloqueante. */
class QueueRepository(env: PlatformEnv, private val fs: FileSystem) {
    private val path = joinPath(env.supportDir, "scan_queue.json")

    /** Vazia se o arquivo não existir ou estiver corrompido. */
    fun load(): List<ScanJob> {
        if (!fs.isFile(path)) return emptyList()
        return runCatching { json.decodeFromString<List<ScanJob>>(fs.readText(path)) }.getOrDefault(emptyList())
    }

    fun save(jobs: List<ScanJob>) = fs.writeTextAtomic(path, json.encodeToString(jobs))

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}
