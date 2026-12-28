package io.github.romulofer.inviscan.platform

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

class JvmHttpTransport : HttpTransport {
    override suspend fun get(
        url: String,
        headers: List<Pair<String, String>>,
        userAgent: String?,
        timeoutMs: Int,
        maxBodyBytes: Int,
        allowInvalidTls: Boolean,
        keepAlive: Boolean,
    ): HttpResponse = withContext(Dispatchers.IO) {
        try {
            fetch(url, headers, userAgent, timeoutMs, maxBodyBytes, keepAlive, trustAll = false)
        } catch (e: SSLException) {
            if (!allowInvalidTls) throw e
            // Certificado inválido (autoassinado, expirado, nome divergente): tenta de novo sem validar e marca.
            fetch(url, headers, userAgent, timeoutMs, maxBodyBytes, keepAlive, trustAll = true).let {
                HttpResponse(it.statusCode, it.headers, it.body, tlsInvalid = true)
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
            val responseHeaders = buildMap<String, List<String>> {
                for ((k, v) in conn.headerFields) if (k != null) put(k.lowercase(), v)
            }
            val stream = if (status >= 400) conn.errorStream else conn.inputStream
            val body = stream?.let { readLimited(it, maxBodyBytes) } ?: ByteArray(0)
            reusable = keepAlive
            return HttpResponse(status, responseHeaders, body, tlsInvalid = false)
        } finally {
            // Sem disconnect, a conexão lida até o fim volta para o pool da plataforma.
            if (!reusable) conn.disconnect()
        }
    }

    /** Lê até [max] bytes e interrompe a transferência. */
    private fun readLimited(input: InputStream, max: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        input.use {
            while (out.size() < max) {
                val n = it.read(buf, 0, minOf(buf.size, max - out.size()))
                if (n < 0) break
                out.write(buf, 0, n)
            }
        }
        return out.toByteArray()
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
