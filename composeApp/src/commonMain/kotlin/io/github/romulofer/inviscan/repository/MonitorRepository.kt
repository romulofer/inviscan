package io.github.romulofer.inviscan.repository

import io.github.romulofer.inviscan.model.Monitor
import io.github.romulofer.inviscan.platform.FileSystem
import io.github.romulofer.inviscan.platform.PlatformEnv
import io.github.romulofer.inviscan.platform.joinPath
import io.github.romulofer.inviscan.service.monitor.MonitorState
import kotlinx.serialization.json.Json

/**
 * Guarda os monitores em `monitors.json` e o que cada um já viu em `monitors/<id>.json`: apagar o
 * histórico não faz hosts conhecidos parecerem novos. Bloqueante.
 */
class MonitorRepository(env: PlatformEnv, private val fs: FileSystem) {
    private val path = joinPath(env.supportDir, "monitors.json")
    private val dir = joinPath(env.supportDir, "monitors")

    /** Vazia se o arquivo não existir ou estiver corrompido. */
    fun load(): List<Monitor> {
        if (!fs.isFile(path)) return emptyList()
        // Um arquivo editado à mão não pode apontar o estado para fora da pasta.
        return runCatching { json.decodeFromString<List<Monitor>>(fs.readText(path)) }.getOrDefault(emptyList()).filter { validId.matches(it.id) }
    }

    fun save(monitors: List<Monitor>) = fs.writeTextAtomic(path, json.encodeToString(monitors))

    /** Nulo se o monitor ainda não terminou nenhuma execução. */
    fun loadState(monitorId: String): MonitorState? {
        val file = statePath(monitorId).takeIf(fs::isFile) ?: return null
        return runCatching { json.decodeFromString<MonitorState>(fs.readText(file)) }.getOrNull()
    }

    fun saveState(monitorId: String, state: MonitorState) {
        fs.mkdirs(dir)
        fs.writeTextAtomic(statePath(monitorId), json.encodeToString(state))
    }

    fun deleteState(monitorId: String) {
        statePath(monitorId).takeIf(fs::isFile)?.let(fs::delete)
    }

    private fun statePath(monitorId: String): String {
        require(validId.matches(monitorId)) { "id de monitor inválido" }
        return joinPath(dir, "$monitorId.json")
    }

    private companion object {
        val validId = Regex("[A-Za-z0-9-]{1,64}")
        val json = Json { ignoreUnknownKeys = true }
    }
}
