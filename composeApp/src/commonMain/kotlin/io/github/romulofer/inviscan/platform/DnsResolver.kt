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

    /** Registros TXT de [name]; vazio se não houver. Lança [DnsException] se não deu para saber. */
    suspend fun txt(name: String): List<String> = throw DnsException("este resolvedor não consulta TXT")
}

/** [onlyThisHost]: o problema é do nome consultado, e o servidor DNS continua funcionando. */
class DnsException(message: String, cause: Throwable? = null, val onlyThisHost: Boolean = false) : Exception(message, cause)
