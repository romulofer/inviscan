package io.github.romulofer.inviscan.platform

import io.github.romulofer.inviscan.util.ArchiveType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

internal fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

class JvmToolPlatform : ToolPlatform {
    override fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).toHex()

    override fun extract(type: ArchiveType, bytes: ByteArray, wanted: String?): ByteArray = when (type) {
        ArchiveType.Raw -> bytes
        ArchiveType.Zip -> fromZip(bytes, requireNotNull(wanted))
        ArchiveType.TarGz -> fromTar(GZIPInputStream(ByteArrayInputStream(bytes)).readBytes(), requireNotNull(wanted))
    }

    override fun unzip(bytes: ByteArray, wanted: (path: String) -> Boolean, onFile: (path: String, content: ByteArray) -> Unit) {
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory && wanted(entry.name)) onFile(entry.name, zip.readBytes())
            }
        }
    }

    private fun fromZip(bytes: ByteArray, wanted: String): ByteArray {
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory && (entry.name == wanted || baseName(entry.name) == wanted)) return zip.readBytes()
            }
        }
        throw IOException("Binário \"$wanted\" não encontrado no arquivo")
    }

    /** Leitor mínimo de tar (ustar/GNU): cabeçalhos de 512 bytes, tamanho em octal. */
    private fun fromTar(tar: ByteArray, wanted: String): ByteArray {
        var pos = 0
        while (pos + 512 <= tar.size) {
            if (tar[pos].toInt() == 0) break // bloco zerado = fim do arquivo
            val name = cString(tar, pos, 100)
            val prefix = cString(tar, pos + 345, 155)
            val size = cString(tar, pos + 124, 12).trim().ifEmpty { "0" }.toInt(8)
            val type = tar[pos + 156].toInt().toChar()
            val dataStart = pos + 512
            val full = if (prefix.isEmpty()) name else "$prefix/$name"
            val isFile = type == '0' || type == '\u0000'
            if (isFile && (full == wanted || baseName(full) == wanted)) {
                return tar.copyOfRange(dataStart, dataStart + size)
            }
            pos = dataStart + (size + 511) / 512 * 512
        }
        throw IOException("Binário \"$wanted\" não encontrado no arquivo")
    }

    private fun cString(buf: ByteArray, off: Int, len: Int): String {
        var end = off
        while (end < off + len && buf[end].toInt() != 0) end++
        return String(buf, off, end - off, Charsets.UTF_8)
    }

    override suspend fun download(
        url: String,
        maxBytes: Long,
        timeoutMs: Long,
        onProgress: (received: Long, total: Long) -> Unit,
    ): ByteArray = withTimeoutOrNull(timeoutMs) {
        withContext(Dispatchers.IO) {
            val conn = java.net.URI.create(url).toURL().openConnection() as HttpURLConnection
            try {
                conn.connectTimeout = 30_000
                conn.readTimeout = 30_000
                conn.instanceFollowRedirects = true
                if (conn.responseCode != 200) throw IOException("HTTP ${conn.responseCode} ao baixar $url")
                val total = conn.contentLengthLong
                if (total > maxBytes) throw IOException("Asset excede o limite de ${maxBytes / (1024 * 1024)} MB: $url")
                readCounting(conn.inputStream, maxBytes, total, url) { received, size ->
                    // A leitura bloqueia: sem isto, cancelar só teria efeito no fim do download.
                    ensureActive()
                    onProgress(received, size)
                }
            } finally {
                conn.disconnect()
            }
        }
        // IOException, e não a exceção de timeout das corrotinas: essa é um cancelamento e encerraria o scan inteiro.
    } ?: throw IOException("Tempo esgotado ao baixar $url")

    private fun readCounting(
        input: InputStream,
        maxBytes: Long,
        total: Long,
        url: String,
        onProgress: (Long, Long) -> Unit,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(64 * 1024)
        var received = 0L
        input.use {
            while (true) {
                val n = it.read(buf)
                if (n < 0) break
                received += n
                if (received > maxBytes) throw IOException("Asset excede o limite de ${maxBytes / (1024 * 1024)} MB: $url")
                out.write(buf, 0, n)
                onProgress(received, total)
            }
        }
        return out.toByteArray()
    }
}
