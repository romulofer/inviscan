package io.github.romulofer.inviscan.repository

import io.github.romulofer.inviscan.model.ScanRecord
import io.github.romulofer.inviscan.platform.FileSystem
import io.github.romulofer.inviscan.platform.PlatformEnv
import io.github.romulofer.inviscan.platform.joinPath
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class ScanHistoryRepository(private val env: PlatformEnv, private val fs: FileSystem) {
    private val _revision = MutableStateFlow(0)

    /** Incrementa a cada mudança no histórico, para a UI recarregar a lista. */
    val revision: StateFlow<Int> get() = _revision

    /**
     * Serializa mutações read-modify-write para evitar que escritas
     * concorrentes (append/remove simultâneos) sobrescrevam umas às outras.
     */
    private val mutations = Mutex()

    private fun historyFile(): String {
        val path = joinPath(env.documentsDir, FILE_NAME)
        if (!fs.exists(path)) {
            fs.mkdirs(env.documentsDir)
            fs.writeText(path, "[]")
        }
        return path
    }

    fun getAll(): List<ScanRecord> = ScanRecord.listFromJson(fs.readText(historyFile()))

    private fun saveAll(items: List<ScanRecord>) {
        fs.writeTextAtomic(historyFile(), ScanRecord.listToJson(items))
        _revision.value++
    }

    suspend fun append(record: ScanRecord) = mutations.withLock {
        saveAll(listOf(record) + getAll())
    }

    suspend fun removeById(id: String) = mutations.withLock {
        saveAll(getAll().filterNot { it.id == id })
    }

    suspend fun clear() = mutations.withLock { saveAll(emptyList()) }

    private companion object {
        const val FILE_NAME = "scan_history.json"
    }
}
