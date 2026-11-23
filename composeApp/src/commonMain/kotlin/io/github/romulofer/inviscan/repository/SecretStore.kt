package io.github.romulofer.inviscan.repository

/**
 * Guarda valores sigilosos (tokens, cookies) fora do disco.
 *
 * Na v1 o armazenamento é só em memória: o valor vale para a sessão e o app
 * pede de novo ao reabrir. A interface permite trocar por armazenamento seguro
 * do sistema sem mexer em quem a usa.
 */
interface SecretStore {
    fun read(key: String): String?
    fun write(key: String, value: String)
    fun delete(key: String)

    /** Remove todos os segredos cujo identificador começa com [prefix]. */
    fun deleteWithPrefix(prefix: String)
}

class InMemorySecretStore : SecretStore {
    private val values = mutableMapOf<String, String>()

    override fun read(key: String) = values[key]
    override fun write(key: String, value: String) { values[key] = value }
    override fun delete(key: String) { values.remove(key) }
    override fun deleteWithPrefix(prefix: String) { values.keys.removeAll { it.startsWith(prefix) } }
}
