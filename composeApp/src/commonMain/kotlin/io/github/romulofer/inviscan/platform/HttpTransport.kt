package io.github.romulofer.inviscan.platform

import io.github.romulofer.inviscan.model.TlsCertificate

/** Resposta HTTP já lida (corpo limitado) e sem redirecionamento seguido. */
class HttpResponse(
    val statusCode: Int,
    /** Cabeçalhos com nome em minúsculas; um nome pode ter vários valores (ex.: set-cookie). */
    val headers: Map<String, List<String>>,
    val body: ByteArray,
    /** O certificado do servidor foi rejeitado pela validação padrão (e aceito mesmo assim). */
    val tlsInvalid: Boolean,
    /** Do servidor, sem a cadeia. Nulo em `http`. */
    val certificate: TlsCertificate? = null,
    /** O corpo foi cortado por um dos limites da requisição e pode estar incompleto. */
    val truncated: Boolean = false,
) {
    fun header(name: String): String? = headers[name.lowercase()]?.firstOrNull()
}

/** Cliente HTTP mínimo usado pelas fontes passivas, pelo DNS e pelo prober. */
interface HttpTransport {
    /**
     * GET sem seguir redirecionamentos. Lê no máximo [maxBodyBytes] do corpo.
     * Com [allowInvalidTls], aceita certificados inválidos e marca
     * [HttpResponse.tlsInvalid]. [keepAlive] reaproveita a conexão: só para
     * muitas requisições ao mesmo servidor. Com [maxDurationMs], a leitura do corpo para
     * depois desse tempo e devolve o que chegou. Lança em erro de rede ou timeout.
     */
    suspend fun get(
        url: String,
        headers: List<Pair<String, String>> = emptyList(),
        userAgent: String? = null,
        timeoutMs: Int = 30_000,
        maxBodyBytes: Int = 64 * 1024,
        allowInvalidTls: Boolean = false,
        keepAlive: Boolean = false,
        maxDurationMs: Int? = null,
    ): HttpResponse
}
