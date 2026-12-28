package io.github.romulofer.inviscan.platform

import io.github.romulofer.inviscan.model.TlsCertificate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.Date
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager
import kotlin.time.Instant
import kotlin.time.TimeSource

class JvmHttpTransport : HttpTransport {
    override suspend fun get(
        url: String,
        headers: List<Pair<String, String>>,
        userAgent: String?,
        timeoutMs: Int,
        maxBodyBytes: Int,
        allowInvalidTls: Boolean,
        keepAlive: Boolean,
        maxDurationMs: Int?,
    ): HttpResponse = withContext(Dispatchers.IO) {
        try {
            fetch(url, headers, userAgent, timeoutMs, maxBodyBytes, keepAlive, maxDurationMs, trustAll = false)
        } catch (e: SSLException) {
            if (!allowInvalidTls) throw e
            // Certificado inválido (autoassinado, expirado, nome divergente): tenta de novo sem validar e marca.
            fetch(url, headers, userAgent, timeoutMs, maxBodyBytes, keepAlive, maxDurationMs, trustAll = true).let {
                HttpResponse(it.statusCode, it.headers, it.body, tlsInvalid = true, it.certificate, it.truncated)
            }
        }
    }

    private fun fetch(
        url: String,
        headers: List<Pair<String, String>>,
        userAgent: String?,
        timeoutMs: Int,
        maxBodyBytes: Int,
        keepAlive: Boolean,
        maxDurationMs: Int?,
        trustAll: Boolean,
    ): HttpResponse {
        val conn = java.net.URI.create(url).toURL().openConnection() as HttpURLConnection
        var reusable = false
        try {
            conn.instanceFollowRedirects = false
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.requestMethod = "GET"
            if (trustAll && conn is HttpsURLConnection) {
                conn.sslSocketFactory = trustAllContext.socketFactory
                conn.hostnameVerifier = javax.net.ssl.HostnameVerifier { _, _ -> true }
            }
            if (userAgent != null) conn.setRequestProperty("User-Agent", userAgent)
            for ((name, value) in headers) conn.setRequestProperty(name, value)

            val status = conn.responseCode
            val certificate = (conn as? HttpsURLConnection)?.let(::certificateOf)
            val responseHeaders = buildMap<String, List<String>> {
                for ((k, v) in conn.headerFields) if (k != null) put(k.lowercase(), v)
            }
            val stream = if (status >= 400) conn.errorStream else conn.inputStream
            val body = ByteArrayOutputStream()
            val complete = stream == null || readLimited(stream, body, maxBodyBytes, maxDurationMs)
            reusable = keepAlive
            return HttpResponse(status, responseHeaders, body.toByteArray(), tlsInvalid = false, certificate, truncated = !complete)
        } finally {
            // Sem disconnect, a conexão lida até o fim volta para o pool da plataforma.
            if (!reusable) conn.disconnect()
        }
    }

    /** Nulo se o certificado não puder ser lido: os metadados não valem perder a resposta. */
    private fun certificateOf(conn: HttpsURLConnection): TlsCertificate? = try {
        (conn.serverCertificates.firstOrNull() as? X509Certificate)?.let { cert ->
            TlsCertificate(
                subject = cert.subjectX500Principal.name,
                issuer = cert.issuerX500Principal.name,
                // Cada item é um par de tipo e valor; os textuais são DNS (2) e IP (7).
                names = cert.subjectAlternativeNames.orEmpty().filter { it[0] == 2 || it[0] == 7 }.map { it[1].toString().lowercase() },
                notBefore = utc(cert.notBefore),
                notAfter = utc(cert.notAfter),
                sha256 = MessageDigest.getInstance("SHA-256").digest(cert.encoded).joinToString("") { "%02x".format(it) },
            )
        }
    } catch (_: SSLException) {
        null
    } catch (_: CertificateException) {
        null
    }

    private fun utc(date: Date) = Instant.fromEpochMilliseconds(date.time).toLocalDateTime(TimeZone.UTC)

    /**
     * Lê até [max] bytes, por até [maxDurationMs], e interrompe a transferência.
     * Devolve se chegou ao fim; ao parar exatamente em [max] bytes, supõe que não.
     */
    private fun readLimited(input: InputStream, out: ByteArrayOutputStream, max: Int, maxDurationMs: Int?): Boolean {
        val start = TimeSource.Monotonic.markNow()
        val buf = ByteArray(8192)
        input.use {
            while (out.size() < max) {
                if (maxDurationMs != null && start.elapsedNow().inWholeMilliseconds >= maxDurationMs) return false
                val n = try {
                    it.read(buf, 0, minOf(buf.size, max - out.size()))
                } catch (e: SocketTimeoutException) {
                    // Com limite de duração, quem chama aceita uma resposta parcial.
                    if (maxDurationMs == null || out.size() == 0) throw e
                    return false
                }
                if (n < 0) return true
                out.write(buf, 0, n)
            }
        }
        return false
    }

    private companion object {
        val trustAllContext: SSLContext by lazy {
            val tm = object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
                override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            }
            SSLContext.getInstance("TLS").apply { init(null, arrayOf<TrustManager>(tm), SecureRandom()) }
        }
    }
}
