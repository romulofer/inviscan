package io.github.romulofer.inviscan.platform

import io.github.romulofer.inviscan.util.ArchiveType

/** Operações de baixo nível usadas pelo instalador de ferramentas. */
interface ToolPlatform {
    fun sha256Hex(bytes: ByteArray): String

    /** Extrai o arquivo [wanted] de um zip ou tar.gz; para `Raw` devolve [bytes]. */
    fun extract(type: ArchiveType, bytes: ByteArray, wanted: String?): ByteArray

    /** Baixa [url] para memória, falhando se passar de [maxBytes]. */
    suspend fun download(url: String, maxBytes: Long, timeoutMs: Long, onProgress: (received: Long, total: Long) -> Unit): ByteArray
}
