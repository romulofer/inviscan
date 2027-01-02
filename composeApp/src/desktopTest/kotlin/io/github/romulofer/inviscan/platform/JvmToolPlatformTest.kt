package io.github.romulofer.inviscan.platform

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.Collections
import java.util.concurrent.Executors
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

class JvmToolPlatformTest {
    private val executor = Executors.newCachedThreadPool()
    private val server = HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0)
    private val platform = JvmToolPlatform()
    private val ranges = Collections.synchronizedList(mutableListOf<String?>())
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
        // Cai no meio das duas primeiras vezes. Com `/resume` continua de onde parou, com `/restart` recomeça.
        for (path in listOf("/resume", "/restart")) server.createContext(path) { exchange ->
            val range = exchange.requestHeaders.getFirst("Range")
            ranges += range
            val from = if (path == "/resume") range?.removePrefix("bytes=")?.removeSuffix("-")?.toInt() ?: 0 else 0
            if (from > 0) exchange.responseHeaders["Content-Range"] = "bytes $from-${CONTENT.size - 1}/${CONTENT.size}"
            exchange.sendResponseHeaders(if (from > 0) 206 else 200, (CONTENT.size - from).toLong())
            val end = if (ranges.size < 3) from + 50_000 else CONTENT.size
            exchange.responseBody.write(CONTENT, from, end - from)
            exchange.responseBody.flush()
            exchange.close()
        }
        server.createContext("/missing") { exchange ->
            ranges += null
            exchange.sendResponseHeaders(404, -1)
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
    fun conexaoQueCaiContinuaDeOndeParou() = runBlocking {
        val progress = mutableListOf<Long>()
        assertContentEquals(CONTENT, platform.download("$url/resume", 1_000_000, 30_000) { r, total ->
            progress += r
            assertEquals(CONTENT.size.toLong(), total)
        })
        assertEquals(listOf(null, "bytes=50000-", "bytes=100000-"), ranges.toList())
        assertEquals(progress.sorted(), progress)
    }

    @Test
    fun servidorQueNaoContinuaMandaOArquivoDeNovo() = runBlocking {
        assertContentEquals(CONTENT, platform.download("$url/restart", 1_000_000, 30_000) { _, _ -> })
        assertEquals(3, ranges.size)
    }

    @Test
    fun respostaDeErroETamanhoAcimaDoLimiteNaoRepetem() {
        assertFailsWith<IOException> { runBlocking { platform.download("$url/missing", 1_000, 30_000) { _, _ -> } } }
        assertEquals(1, ranges.size)
        assertFailsWith<IOException> { runBlocking { platform.download("$url/restart", 1_000, 30_000) { _, _ -> } } }
        assertEquals(2, ranges.size)
    }

    @Test
    fun tempoEsgotadoEhErroDeRedeENaoCancelamento() = runBlocking {
        val start = TimeSource.Monotonic.markNow()
        val error = runCatching { platform.download("$url/slow", 1_000, 300) { _, _ -> } }.exceptionOrNull()
        assertIs<IOException>(error)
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
