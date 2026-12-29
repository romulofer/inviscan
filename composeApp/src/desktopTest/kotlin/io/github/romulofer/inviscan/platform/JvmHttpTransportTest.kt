package io.github.romulofer.inviscan.platform

import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withContext
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.async
import kotlinx.coroutines.Dispatchers
import com.sun.net.httpserver.HttpServer
import com.sun.net.httpserver.HttpsConfigurator
import com.sun.net.httpserver.HttpsServer
import kotlinx.coroutines.test.runTest
import java.io.File
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.nio.file.Files
import java.security.KeyStore
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Servidor local, com um certificado autoassinado gerado na hora. */
class JvmHttpTransportTest {
    private val dir = Files.createTempDirectory("inviscan-tls").toFile()
    private var server: HttpServer? = null

    @AfterTest
    fun cleanUp() {
        server?.stop(0)
        dir.deleteRecursively()
    }

    private fun start(created: HttpServer): Int {
        server = created
        created.createContext("/") { exchange ->
            exchange.sendResponseHeaders(200, 2)
            exchange.responseBody.use { it.write("oi".encodeToByteArray()) }
        }
        created.start()
        return created.address.port
    }

    private fun selfSigned(): SSLContext {
        val file = File(dir, "test.p12")
        val exit = ProcessBuilder(
            File(System.getProperty("java.home"), "bin/keytool").path, "-genkeypair", "-alias", "t", "-keyalg", "EC", "-validity", "30",
            "-dname", "CN=Host.example.com,O=Prova", "-ext", "SAN=dns:Host.example.com,ip:127.0.0.1",
            "-keystore", file.path, "-storetype", "PKCS12", "-storepass", "changeit",
        ).redirectErrorStream(true).redirectOutput(File(dir, "log")).start().waitFor()
        check(exit == 0) { File(dir, "log").readText() }
        val store = KeyStore.getInstance("PKCS12").apply { file.inputStream().use { load(it, "changeit".toCharArray()) } }
        val keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply { init(store, "changeit".toCharArray()) }
        return SSLContext.getInstance("TLS").apply { init(keys.keyManagers, null, null) }
    }

    @Test
    fun certificadoInvalidoELidoESinalizado() = runTest {
        val port = start(HttpsServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply { httpsConfigurator = HttpsConfigurator(selfSigned()) })
        val response = JvmHttpTransport().get("https://127.0.0.1:$port/", allowInvalidTls = true)
        assertTrue(response.tlsInvalid)
        assertEquals("oi", response.body.decodeToString())
        val certificate = assertNotNull(response.certificate)
        assertEquals("CN=Host.example.com,O=Prova", certificate.subject)
        assertEquals(certificate.subject, certificate.issuer)
        assertEquals(listOf("host.example.com", "127.0.0.1"), certificate.names)
        assertTrue(certificate.notBefore < certificate.notAfter)
        assertTrue(Regex("[0-9a-f]{64}").matches(certificate.sha256))
        assertFailsWith<SSLException> { JvmHttpTransport().get("https://127.0.0.1:$port/") }
    }

    @Test
    fun httpNaoTemCertificado() = runTest {
        val port = start(HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0))
        assertNull(JvmHttpTransport().get("http://127.0.0.1:$port/").certificate)
    }

    /** Manda uma linha e trava, como um índice lento. */
    @Test
    fun limiteDeDuracaoDevolveOQueChegou() = runTest {
        val created = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val release = CountDownLatch(1)
        created.executor = Executors.newCachedThreadPool()
        created.createContext("/lento") { exchange ->
            exchange.sendResponseHeaders(200, 0)
            exchange.responseBody.write("linha\n".encodeToByteArray())
            exchange.responseBody.flush()
            release.await(10, TimeUnit.SECONDS)
            exchange.close()
        }
        val port = start(created)
        try {
            val url = "http://127.0.0.1:$port/lento"
            val partial = JvmHttpTransport().get(url, timeoutMs = 300, maxDurationMs = 200)
            assertEquals("linha\n", partial.body.decodeToString())
            assertTrue(partial.truncated)
            assertFailsWith<SocketTimeoutException> { JvmHttpTransport().get(url, timeoutMs = 300) }
            assertFalse(JvmHttpTransport().get("http://127.0.0.1:$port/").truncated)
            assertTrue(JvmHttpTransport().get("http://127.0.0.1:$port/", maxBodyBytes = 1).truncated)
        } finally {
            release.countDown()
            (created.executor as ExecutorService).shutdown()
        }
    }

    @Test
    fun cancelarNaoEsperaOServidorQueNaoResponde() = runBlocking {
        java.net.ServerSocket(0).use { server ->
            val accepted = async(Dispatchers.IO) { server.accept() }
            val request = launch { JvmHttpTransport().get("http://127.0.0.1:${server.localPort}/", timeoutMs = 60_000) }
            val socket = accepted.await()
            socket.soTimeout = 5_000
            // Leu o pedido: o cliente já espera a resposta.
            assertTrue(socket.getInputStream().read() >= 0)
            withTimeout(5_000) { request.cancelAndJoin() }
            // A conexão foi fechada, não abandonada.
            withContext(Dispatchers.IO) { while (socket.getInputStream().read() >= 0) Unit }
            socket.close()
        }
    }
}
