package io.github.romulofer.inviscan.repository

import io.github.romulofer.inviscan.model.HostRecord
import io.github.romulofer.inviscan.platform.FileSystem
import io.github.romulofer.inviscan.platform.joinPath
import io.github.romulofer.inviscan.service.probe.ProbeResult
import io.github.romulofer.inviscan.util.buildHostRecords
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Lê e grava a tabela de hosts (`hosts.json`) na pasta de cada scan. */
class HostStore(private val fs: FileSystem) {
    fun save(scanDir: String, hosts: List<HostRecord>) {
        fs.writeText(joinPath(scanDir, FILE_NAME), json.encodeToString(hosts))
    }

    /**
     * Hosts do scan em [scanDir]. Sem `hosts.json` (scans antigos) ou com ele
     * corrompido, reconstrói a tabela dos arquivos de texto, sem gravar nada.
     * [seenAt] é a hora do scan, usada só na reconstrução.
     */
    fun load(scanDir: String, seenAt: LocalDateTime? = null): List<HostRecord> =
        decode<List<HostRecord>>(joinPath(scanDir, FILE_NAME)) ?: rebuild(scanDir, seenAt)

    private fun rebuild(scanDir: String, seenAt: LocalDateTime?): List<HostRecord> {
        fun lines(name: String): List<String> {
            val path = joinPath(scanDir, name)
            if (!fs.isFile(path)) return emptyList()
            return fs.readText(path).lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        }
        return buildHostRecords(
            subdomains = lines("subdominios_unicos.txt"),
            outOfScope = lines("fora_do_escopo.txt"),
            activeUrls = lines("subdominios_unicos_ativos.txt"),
            juicy = lines("juicy_targets.txt"),
            probes = decode<List<ProbeResult>>(joinPath(scanDir, "probe.json")).orEmpty(),
            seenAt = seenAt,
        )
    }

    /** Conteúdo de [path], ou `null` se não existir ou não for um JSON válido. */
    private inline fun <reified T> decode(path: String): T? {
        if (!fs.isFile(path)) return null
        return try {
            json.decodeFromString<T>(fs.readText(path))
        } catch (_: SerializationException) {
            null
        }
    }

    private companion object {
        const val FILE_NAME = "hosts.json"

        /** Compacto: a tabela pode ter dezenas de milhares de hosts. */
        val json = Json { ignoreUnknownKeys = true }
    }
}
