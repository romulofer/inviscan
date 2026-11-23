package io.github.romulofer.inviscan.platform

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Properties

/** Preferências em um arquivo `.properties` legível, gravado a cada mudança. */
class PropertiesKeyValueStore(private val file: File) : KeyValueStore {
    private val props = Properties()
    private val listSerializer = ListSerializer(String.serializer())

    init {
        if (file.exists()) file.inputStream().use { props.load(it.reader(Charsets.UTF_8)) }
    }

    @Synchronized
    private fun flush() {
        file.parentFile?.mkdirs()
        file.outputStream().use { props.store(it.writer(Charsets.UTF_8), null) }
    }

    @Synchronized
    override fun getString(key: String): String? = props.getProperty(key)

    @Synchronized
    override fun putString(key: String, value: String) {
        props.setProperty(key, value)
        flush()
    }

    @Synchronized
    override fun remove(key: String) {
        props.remove(key)
        flush()
    }

    @Synchronized
    override fun getStringList(key: String): List<String>? =
        props.getProperty(key)?.let { runCatching { Json.decodeFromString(listSerializer, it) }.getOrNull() }

    @Synchronized
    override fun putStringList(key: String, value: List<String>) {
        props.setProperty(key, Json.encodeToString(listSerializer, value))
        flush()
    }
}
