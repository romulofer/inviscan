package io.github.romulofer.inviscan.platform

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

class JvmFileSystem : FileSystem {
    override fun exists(path: String) = File(path).exists()
    override fun isFile(path: String) = File(path).isFile
    override fun isDirectory(path: String) = File(path).isDirectory
    override fun readText(path: String) = File(path).readText()
    override fun writeText(path: String, text: String) {
        File(path).apply { parentFile?.mkdirs() }.writeText(text)
    }

    override fun writeTextAtomic(path: String, text: String) {
        // Caminho real: trocar um link simbólico o substituiria por um arquivo comum.
        val target = File(path).canonicalFile
        target.parentFile?.mkdirs()
        val tmp = File(target.path + ".tmp")
        try {
            tmp.outputStream().use {
                it.write(text.encodeToByteArray())
                it.fd.sync()
            }
            replace(tmp, target)
        } catch (e: IOException) {
            tmp.delete()
            throw e
        }
    }

    /** `java.nio.file` só existe no Android 8+; `renameTo` só substitui o destino fora do Windows. */
    private fun replace(from: File, to: File) {
        if (File.separatorChar == '\\') {
            Files.move(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } else if (!from.renameTo(to)) {
            throw IOException("não foi possível substituir ${to.path}")
        }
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
