package io.github.romulofer.inviscan.platform

/** Preferências simples chave-valor (equivalente a SharedPreferences). */
interface KeyValueStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String)
    fun remove(key: String)
    fun getStringList(key: String): List<String>?
    fun putStringList(key: String, value: List<String>)
}

/** Implementação em memória, usada em testes. */
class InMemoryKeyValueStore : KeyValueStore {
    private val strings = mutableMapOf<String, String>()
    private val lists = mutableMapOf<String, List<String>>()

    override fun getString(key: String) = strings[key]
    override fun putString(key: String, value: String) { strings[key] = value }
    override fun remove(key: String) { strings.remove(key); lists.remove(key) }
    override fun getStringList(key: String) = lists[key]
    override fun putStringList(key: String, value: List<String>) { lists[key] = value }
}
