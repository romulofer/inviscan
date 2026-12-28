package io.github.romulofer.inviscan.repository

import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.platform.FileSystem
import io.github.romulofer.inviscan.platform.PlatformEnv
import io.github.romulofer.inviscan.platform.SecretCipher
import io.github.romulofer.inviscan.platform.UndecryptableException
import io.github.romulofer.inviscan.platform.joinPath
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlin.concurrent.Volatile

/** Fontes de dados que exigem chave de API. O [id] é gravado em disco: não mude. */
enum class KeyedSource(val id: String, val label: String) {
    SecurityTrails("securitytrails", "SecurityTrails"),
    Shodan("shodan", "Shodan"),
    VirusTotal("virustotal", "VirusTotal"),
    ;

    companion object {
        /** Chave usada pela fonte [stage], ou `null` se ela não precisa de uma. */
        fun of(stage: ScanStage): KeyedSource? = entries.firstOrNull { it.id == stage.storedName }
    }
}

enum class SourceKeyState { Missing, SessionOnly, Saved }

/** Situação das chaves, sem nenhum valor. */
class SourceKeysStatus(
    val states: Map<KeyedSource, SourceKeyState>,
    /** Há um arquivo de chaves que não pôde ser decifrado; a próxima gravação o substitui. */
    val unreadable: Boolean,
)

/**
 * Chaves de API das fontes de dados. As salvas ficam cifradas em `source_keys.enc`,
 * com a chave de cifra em `source_keys.key`; as de sessão, só em memória.
 *
 * Protege contra exposição acidental (backup ou cópia só do arquivo cifrado), não
 * contra programas rodando com o mesmo usuário. Operações bloqueantes: chame fora
 * da thread de UI.
 */
class SourceKeys(env: PlatformEnv, private val fs: FileSystem, private val cipher: SecretCipher) {
    private val dataPath = joinPath(env.supportDir, "source_keys.enc")
    private val cipherKeyPath = joinPath(env.supportDir, "source_keys.key")

    /** Serializa mutações read-modify-write. */
    private val mutations = Mutex()

    @Volatile
    private var session: Map<KeyedSource, String> = emptyMap()

    fun get(source: KeyedSource): String? = session[source] ?: read().orEmpty()[source.id]

    fun status(): SourceKeysStatus {
        val stored = read()
        val states = KeyedSource.entries.associateWith {
            when {
                it in session -> SourceKeyState.SessionOnly
                stored?.containsKey(it.id) == true -> SourceKeyState.Saved
                else -> SourceKeyState.Missing
            }
        }
        return SourceKeysStatus(states, unreadable = stored == null)
    }

    /** Valores a mascarar em logs. Se o arquivo não puder ser lido, nenhuma etapa tem as chaves salvas. */
    fun secrets(): List<String> {
        val stored = try {
            read().orEmpty()
        } catch (_: Exception) {
            emptyMap()
        }
        return (session.values + stored.values).distinct()
    }

    /**
     * Guarda [value] para [source]. Com [sessionOnly], fica só em memória e a cópia
     * em disco, se houver, é apagada. Devolve `false`, sem mudar nada, se o valor
     * não parecer uma chave (ver [normalizeKey]).
     */
    suspend fun set(source: KeyedSource, value: String, sessionOnly: Boolean): Boolean {
        val key = normalizeKey(value) ?: return false
        mutations.withLock {
            if (sessionOnly) {
                session = session + (source to key)
                eraseStored(source)
            } else {
                write(read().orEmpty() + (source.id to key))
                session = session - source
            }
        }
        return true
    }

    suspend fun remove(source: KeyedSource) = mutations.withLock {
        session = session - source
        eraseStored(source)
    }

    private fun eraseStored(source: KeyedSource) {
        val stored = read().orEmpty()
        if (source.id !in stored) return
        val rest = stored - source.id
        if (rest.isEmpty()) {
            fs.delete(dataPath)
            fs.delete(cipherKeyPath)
        } else {
            write(rest)
        }
    }

    /** Chaves em disco por id de fonte, ou `null` se o arquivo não puder ser decifrado. */
    private fun read(): Map<String, String>? {
        if (!fs.isFile(dataPath)) return emptyMap()
        if (!fs.isFile(cipherKeyPath)) return null
        return try {
            json.decodeFromString<Map<String, String>>(
                cipher.decrypt(fs.readBytes(cipherKeyPath), fs.readBytes(dataPath)).decodeToString(),
            )
        } catch (_: UndecryptableException) {
            null
        } catch (_: SerializationException) {
            null
        }
    }

    private fun write(keys: Map<String, String>) {
        // Sem um arquivo legível, a chave de cifra pode ser a errada ou estar danificada: gera outra.
        val reusable = fs.isFile(dataPath) && read() != null
        val cipherKey = if (reusable) fs.readBytes(cipherKeyPath) else cipher.newKey().also { fs.writePrivate(cipherKeyPath, it) }
        fs.writePrivate(dataPath, cipher.encrypt(cipherKey, json.encodeToString(keys).encodeToByteArray()))
    }

    companion object {
        private val json = Json

        /**
         * Só caracteres que não mudam ao entrar numa URL, para a chave ser mascarada
         * também ali; e um tamanho mínimo, para a máscara não apagar texto comum do log.
         */
        private val keyRegex = Regex("""[A-Za-z0-9._~\-]{8,}""")

        /** Chave sem espaços nas pontas, ou `null` se não parecer uma. */
        fun normalizeKey(value: String): String? = value.trim().takeIf(keyRegex::matches)
    }
}
