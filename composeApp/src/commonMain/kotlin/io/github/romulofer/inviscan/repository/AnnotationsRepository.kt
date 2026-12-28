package io.github.romulofer.inviscan.repository

import io.github.romulofer.inviscan.model.HostAnnotation
import io.github.romulofer.inviscan.platform.FileSystem
import io.github.romulofer.inviscan.platform.PlatformEnv
import io.github.romulofer.inviscan.platform.joinPath
import io.github.romulofer.inviscan.util.hostOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * Favoritos e notas por domínio e host, em `annotations.json`, fora das pastas
 * de scan. Operações bloqueantes: chame fora da thread de UI.
 */
class AnnotationsRepository(private val env: PlatformEnv, private val fs: FileSystem) {
    private val _revision = MutableStateFlow(0)

    /** Incrementa a cada mudança, para a UI recarregar. */
    val revision: StateFlow<Int> get() = _revision

    /** Serializa mutações read-modify-write, como em [ScanHistoryRepository]. */
    private val mutations = Mutex()

    private val path get() = joinPath(env.documentsDir, FILE_NAME)

    /** Todas as marcações. Vazio se o arquivo não existir ou estiver corrompido. */
    fun getAll(): List<HostAnnotation> = read().orEmpty()

    /** Marcações de [domain], indexadas pelo host normalizado. */
    fun forDomain(domain: String): Map<String, HostAnnotation> {
        val d = normalize(domain)
        return getAll().filter { it.domain == d }.associateBy { it.host }
    }

    /** Marcação de [host] em [domain]; sem nada guardado, devolve uma vazia. */
    fun get(domain: String, host: String): HostAnnotation {
        val empty = HostAnnotation(normalize(domain), normalize(host))
        return getAll().firstOrNull { it.sameHostAs(empty) } ?: empty
    }

    suspend fun setFavorite(domain: String, host: String, favorite: Boolean) =
        change(domain, host) { it.copy(favorite = favorite) }

    /** Guarda [note] sem espaços nas pontas; em branco, apaga a nota. */
    suspend fun setNote(domain: String, host: String, note: String) =
        change(domain, host) { it.copy(note = note.trim()) }

    private suspend fun change(domain: String, host: String, edit: (HostAnnotation) -> HostAnnotation) =
        mutations.withLock {
            val stored = read()
            val all = stored.orEmpty()
            val empty = HostAnnotation(normalize(domain), normalize(host))
            val index = all.indexOfFirst { it.sameHostAs(empty) }
            val old = all.getOrNull(index) ?: empty
            val new = edit(old)
            if (new == old) return@withLock

            if (stored == null) keepCorruptCopy()
            val updated = when {
                index < 0 -> all + new
                new.isEmpty -> all - old
                else -> all.toMutableList().also { it[index] = new }
            }
            fs.writeTextAtomic(path, json.encodeToString(updated))
            _revision.update { it + 1 }
        }

    /** Conteúdo do arquivo, ou `null` se estiver corrompido. */
    private fun read(): List<HostAnnotation>? {
        if (!fs.isFile(path)) return emptyList()
        return try {
            json.decodeFromString<List<HostAnnotation>>(fs.readText(path))
        } catch (_: SerializationException) {
            null
        }
    }

    /** Notas são digitadas à mão: preserva o arquivo ilegível antes de gravar por cima. */
    private fun keepCorruptCopy() {
        val copy = generateSequence(1) { it + 1 }
            .map { joinPath(env.documentsDir, "annotations.corrupt-$it.json") }
            .first { !fs.exists(it) }
        fs.writeBytes(copy, fs.readBytes(path))
    }

    private fun HostAnnotation.sameHostAs(other: HostAnnotation) = domain == other.domain && host == other.host

    private fun normalize(host: String) = hostOf(host).trimEnd('.')

    private companion object {
        const val FILE_NAME = "annotations.json"

        val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    }
}
