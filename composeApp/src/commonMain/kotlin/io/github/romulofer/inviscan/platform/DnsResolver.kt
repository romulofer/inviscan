package io.github.romulofer.inviscan.platform

import io.github.romulofer.inviscan.model.DnsInfo

/** Resolve nomes. As consultas vão ao servidor DNS, nunca ao alvo. */
interface DnsResolver {
    /**
     * Endereços e cadeia de CNAME de [host]. `resolves = false` só quando o
     * servidor afirmou que não há endereço; se não deu para saber (rede,
     * SERVFAIL), lança [DnsException].
     */
    suspend fun resolve(host: String): DnsInfo
}

class DnsException(message: String, cause: Throwable? = null) : Exception(message, cause)
