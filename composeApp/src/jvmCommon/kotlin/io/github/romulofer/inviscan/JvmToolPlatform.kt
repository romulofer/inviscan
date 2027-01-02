package io.github.romulofer.inviscan.platform

import io.github.romulofer.inviscan.util.ArchiveType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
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
            val out = ByteArrayOutputStream()
            var attempt = 1
            while (true) {
                try {
                    fetchInto(out, url, maxBytes) { received, total ->
                        // A leitura bloqueia: sem isto, cancelar só teria efeito no fim do download.
                        ensureActive()
                        onProgress(received, total)
                    }
                    break
                } catch (e: DownloadRefusedException) {
                    throw e
                } catch (e: IOException) {
                    // A conexão caiu no meio: continua de onde parou. Sem nada recebido, falha logo.
                    if (out.size() == 0 || attempt++ == MAX_ATTEMPTS) throw e
                    delay(RETRY_DELAY_MS)
                }
            }
            out.toByteArray()
        }
        // IOException, e não a exceção de timeout das corrotinas: essa é um cancelamento e encerraria o scan inteiro.
    } ?: throw IOException("Tempo esgotado ao baixar $url")

    /** Baixa para [out] o que falta de [url]. O que já chegou fica em [out] mesmo quando lança. */
    private fun fetchInto(out: ByteArrayOutputStream, url: String, maxBytes: Long, onProgress: (Long, Long) -> Unit) {
        val conn = java.net.URI.create(url).toURL().openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 30_000
            conn.readTimeout = 30_000
            conn.instanceFollowRedirects = true
            if (out.size() > 0) conn.setRequestProperty("Range", "bytes=${out.size()}-")
            val code = conn.responseCode
            when {
                code == 206 && conn.getHeaderField("Content-Range").orEmpty().startsWith("bytes ${out.size()}-") -> {}
                // O servidor não continua downloads: o arquivo vem inteiro de novo.
                code == 200 -> out.reset()
                else -> throw DownloadRefusedException("HTTP $code ao baixar $url")
            }
            val total = conn.contentLengthLong.let { if (it < 0) it else it + out.size() }
            val tooLarge = "Asset excede o limite de ${maxBytes / (1024 * 1024)} MB: $url"
            if (total > maxBytes) throw DownloadRefusedException(tooLarge)
            val buf = ByteArray(64 * 1024)
            conn.inputStream.use {
                while (true) {
                    val n = it.read(buf)
                    if (n < 0) break
                    if (out.size().toLong() + n > maxBytes) throw DownloadRefusedException(tooLarge)
                    out.write(buf, 0, n)
                    onProgress(out.size().toLong(), total)
                }
            }
            if (out.size() < total) throw IOException("Download incompleto, ${out.size()} de $total bytes: $url")
        } finally {
            conn.disconnect()
        }
    }

    /** Erro que se repetiria numa nova tentativa. */
    private class DownloadRefusedException(message: String) : IOException(message)

    private companion object {
        const val MAX_ATTEMPTS = 5
        const val RETRY_DELAY_MS = 1_000L
    }
}
