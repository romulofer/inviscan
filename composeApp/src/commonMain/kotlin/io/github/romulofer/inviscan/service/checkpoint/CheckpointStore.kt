package io.github.romulofer.inviscan.service.checkpoint

import io.github.romulofer.inviscan.platform.FileSystem
import io.github.romulofer.inviscan.platform.PlatformEnv
import io.github.romulofer.inviscan.platform.joinPath
import kotlinx.serialization.json.Json

/**
 * Progresso dos scans que ainda não terminaram, um arquivo por scan. Fica fora da pasta do scan,
 * que só existe depois da descoberta e cujos arquivos a auditoria confere. Bloqueante.
 */
class CheckpointStore(env: PlatformEnv, private val fs: FileSystem) {
    private val dir = joinPath(env.supportDir, "checkpoints")

    fun save(checkpoint: ScanCheckpoint) {
        val path = requireNotNull(pathOf(checkpoint.scanId)) { "id de scan inválido" }
        fs.mkdirs(dir)
        fs.writeTextAtomic(path, json.encodeToString(checkpoint))
    }

    /** Nulo se não houver, se estiver corrompido ou se for de uma versão mais nova do app. */
    fun load(scanId: String): ScanCheckpoint? {
        val path = pathOf(scanId)?.takeIf(fs::isFile) ?: return null
        return runCatching { json.decodeFromString<ScanCheckpoint>(fs.readText(path)) }.getOrNull()
            ?.takeIf { it.formatVersion <= ScanCheckpoint.CURRENT_FORMAT && it.scanId == scanId }
    }

    fun delete(scanId: String) {
        pathOf(scanId)?.takeIf(fs::isFile)?.let(fs::delete)
    }

    /** Apaga os de scans que não estão em [scanIds]: ninguém mais pode retomá-los. */
    fun keepOnly(scanIds: Set<String>) {
        if (!fs.isDirectory(dir)) return
        for (name in fs.list(dir)) {
            val id = name.removeSuffix(SUFFIX)
            if (name.endsWith(SUFFIX) && id !in scanIds) delete(id)
        }
    }

    /** O id vem do histórico, que o usuário pode editar: não pode apontar para fora de [dir]. */
    private fun pathOf(scanId: String): String? = if (validId.matches(scanId)) joinPath(dir, scanId + SUFFIX) else null

    private companion object {
        const val SUFFIX = ".json"
        val validId = Regex("[A-Za-z0-9-]{1,64}")
        val json = Json { ignoreUnknownKeys = true }
    }
}
