package io.github.romulofer.inviscan.platform

import java.io.File

class JvmFileSystem : FileSystem {
    override fun exists(path: String) = File(path).exists()
    override fun isFile(path: String) = File(path).isFile
    override fun isDirectory(path: String) = File(path).isDirectory
    override fun readText(path: String) = File(path).readText()
    override fun writeText(path: String, text: String) {
        File(path).apply { parentFile?.mkdirs() }.writeText(text)
    }

    override fun readBytes(path: String) = File(path).readBytes()
    override fun writeBytes(path: String, bytes: ByteArray) {
        File(path).apply { parentFile?.mkdirs() }.writeBytes(bytes)
    }

    override fun mkdirs(path: String) {
        File(path).mkdirs()
    }

    override fun delete(path: String) {
        File(path).deleteRecursively()
    }

    override fun list(dir: String): List<String> = File(dir).list()?.sorted().orEmpty()
    override fun size(path: String): Long = File(path).takeIf { it.exists() }?.length() ?: -1

    override fun setExecutable(path: String) {
        File(path).setExecutable(true, false)
    }
}
