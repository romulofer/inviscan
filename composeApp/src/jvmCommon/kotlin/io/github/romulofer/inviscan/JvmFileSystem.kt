package io.github.romulofer.inviscan.platform

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

class JvmFileSystem : FileSystem {
    override fun exists(path: String) = File(path).exists()
    override fun isFile(path: String) = File(path).isFile
    override fun isDirectory(path: String) = File(path).isDirectory
    override fun readText(path: String) = File(path).readText()
    override fun writeText(path: String, text: String) {
        File(path).apply { parentFile?.mkdirs() }.writeText(text)
    }

    override fun writeTextAtomic(path: String, text: String) =
        writeAtomic(path, text.encodeToByteArray(), private = false)

    override fun writePrivate(path: String, bytes: ByteArray) = writeAtomic(path, bytes, private = true)

    private fun writeAtomic(path: String, bytes: ByteArray, private: Boolean) {
        // Caminho real: trocar um link simbólico o substituiria por um arquivo comum.
        val target = File(path).canonicalFile
        target.parentFile?.mkdirs()
        val tmp = File(target.path + ".tmp")
        try {
            if (private) createPrivate(tmp)
            tmp.outputStream().use {
                it.write(bytes)
                it.fd.sync()
            }
            replace(tmp, target)
        } catch (e: IOException) {
            tmp.delete()
            throw e
        }
    }

    /** Cria [file] vazio e restringe o acesso antes de receber conteúdo. */
    private fun createPrivate(file: File) {
        file.delete()
        if (!file.createNewFile()) throw IOException("não foi possível criar ${file.path}")
        if (File.separatorChar == '\\') return
        val restricted = file.setReadable(false, false) && file.setWritable(false, false) &&
            file.setReadable(true, true) && file.setWritable(true, true)
        if (!restricted) throw IOException("não foi possível restringir o acesso a ${file.path}")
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
    override fun sha256(path: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        File(path).inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().toHex()
    }

    override fun size(path: String): Long = File(path).takeIf { it.exists() }?.length() ?: -1

    override fun setExecutable(path: String) {
        File(path).setExecutable(true, false)
    }
}
