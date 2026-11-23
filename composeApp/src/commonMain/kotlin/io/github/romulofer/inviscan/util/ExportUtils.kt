package io.github.romulofer.inviscan.util

import io.github.romulofer.inviscan.platform.FileSystem
import io.github.romulofer.inviscan.platform.PlatformEnv
import io.github.romulofer.inviscan.platform.joinPath
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private val exportPrettyJson = Json { prettyPrint = true; prettyPrintIndent = "  " }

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

/** JSON exportado na tela de resultados. */
fun resultsJson(subdomains: List<String>, active: List<String>, juicy: List<String>): String =
    exportPrettyJson.encodeToString(
        JsonObject.serializer(),
        JsonObject(
            mapOf(
                "total_subdomains" to JsonPrimitive(subdomains.size),
                "active_subdomains" to JsonArray(active.map(::JsonPrimitive)),
                "juicy_targets" to JsonArray(juicy.map(::JsonPrimitive)),
            ),
        ),
    )

/** Grava o JSON em `<documentos>/inviscan/scan_results_<hora>.json` e devolve o caminho. */
fun exportResultsFile(fs: FileSystem, env: PlatformEnv, time: TimeSource, json: String): String {
    val dir = joinPath(env.documentsDir, "inviscan")
    fs.mkdirs(dir)
    val path = joinPath(dir, "scan_results_${time.now().folderStamp()}.json")
    fs.writeText(path, json)
    return path
}
