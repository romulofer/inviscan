package io.github.romulofer.inviscan.util

import io.github.romulofer.inviscan.platform.FileSystem
import io.github.romulofer.inviscan.platform.PlatformEnv
import io.github.romulofer.inviscan.platform.joinPath

/** Domínio seguro para nome de arquivo: tudo fora de `[a-zA-Z0-9._-]` vira `_`. */
fun safeFileName(value: String): String = value.replace(Regex("[^a-zA-Z0-9._-]"), "_")

/** Grava os logs em `<documentos>/inviscan/logs/scan_logs_<domínio>_<hora>.txt` e devolve o caminho. */
fun saveLogsFile(fs: FileSystem, env: PlatformEnv, time: TimeSource, logs: List<String>, domain: String?): String {
    val dir = joinPath(env.documentsDir, "inviscan", "logs")
    fs.mkdirs(dir)
    val path = joinPath(dir, "scan_logs_${safeFileName(domain ?: "scan")}_${time.now().folderStamp()}.txt")
    fs.writeText(path, logs.joinToString("\n"))
    return path
}
