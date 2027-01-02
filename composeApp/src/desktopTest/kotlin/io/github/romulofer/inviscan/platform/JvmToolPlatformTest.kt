package io.github.romulofer.inviscan.platform

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.Executors
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

class JvmToolPlatformTest {
    private val executor = Executors.newCachedThreadPool()
    private val server = HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0)
    private val platform = JvmToolPlatform()
    private val url = "http://127.0.0.1:${server.address.port}"

    init {
        server.executor = executor
        server.createContext("/fast") { exchange ->
            exchange.sendResponseHeaders(200, CONTENT.size.toLong())
            exchange.responseBody.use { it.write(CONTENT) }
        }
        // Um byte a cada 20 ms durante 10 s: nunca para, mas demora.
        server.createContext("/slow") { exchange ->
            exchange.sendResponseHeaders(200, 500)
            runCatching {
                repeat(500) {
                    exchange.responseBody.write(1)
                    exchange.responseBody.flush()
                    Thread.sleep(20)
                }
            }
            exchange.close()
        }
        server.start()
    }

    @AfterTest
    fun cleanUp() {
        server.stop(0)
        executor.shutdownNow()
    }

    @Test
    fun baixaOConteudoInteiro() = runBlocking {
        assertContentEquals(CONTENT, platform.download("$url/fast", 1_000_000, 10_000) { _, _ -> })
    }

    @Test
    fun tempoEsgotadoEhErroDeRedeENaoCancelamento() = runBlocking {
        val start = TimeSource.Monotonic.markNow()
        val error = runCatching { platform.download("$url/slow", 1_000, 300) { _, _ -> } }.exceptionOrNull()
        assertIs<IOException>(error)
        assertFalse(error is CancellationException)
        assertTrue(start.elapsedNow() < 5.seconds, "${start.elapsedNow()}")
    }

    @Test
    fun cancelarInterrompeODownload() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val download = async(Dispatchers.Default) { platform.download("$url/slow", 1_000, 60_000) { _, _ -> started.complete(Unit) } }
        started.await()
        val start = TimeSource.Monotonic.markNow()
        download.cancelAndJoin()
        assertTrue(start.elapsedNow() < 5.seconds, "${start.elapsedNow()}")
    }

    private companion object {
        val CONTENT = ByteArray(200_000) { (it % 251).toByte() }
    }
}
