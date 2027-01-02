package io.github.romulofer.inviscan.service.scan

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import io.github.romulofer.inviscan.DesktopEnv
import io.github.romulofer.inviscan.i18n.StringsEn
import io.github.romulofer.inviscan.model.HttpHeader
import io.github.romulofer.inviscan.model.ProgramProfile
import io.github.romulofer.inviscan.model.RateLimit
import io.github.romulofer.inviscan.platform.InMemoryKeyValueStore
import io.github.romulofer.inviscan.platform.JvmFileSystem
import io.github.romulofer.inviscan.platform.JvmProcessRunner
import io.github.romulofer.inviscan.platform.JvmToolPlatform
import io.github.romulofer.inviscan.platform.PlatformEnv
import io.github.romulofer.inviscan.service.ToolInstaller
import io.github.romulofer.inviscan.service.nuclei.TemplateStore
import io.github.romulofer.inviscan.util.Binaries
import io.github.romulofer.inviscan.util.ToolExtras
import io.github.romulofer.inviscan.util.httpxArgs
import io.github.romulofer.inviscan.util.naabuArgs
import io.github.romulofer.inviscan.util.nucleiArgs
import io.github.romulofer.inviscan.util.virtualHostArgs
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * As ferramentas de verdade, baixadas como o app baixa, contra um servidor local que também é o DNS.
 * Só roda com `INVISCAN_REAL_TOOLS` apontando para uma pasta, onde os downloads ficam guardados.
 */
class RealToolsTest {
    private val root = System.getenv("INVISCAN_REAL_TOOLS")
    private val executor = Executors.newCachedThreadPool()
    private val server = HttpServer.create(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0)
    private val port = server.address.port
    private val resolved = ConcurrentHashMap.newKeySet<String>()
    private val visited = ConcurrentHashMap.newKeySet<String>()
    private val withoutHeader = ConcurrentHashMap.newKeySet<String>()
    private val logs = mutableListOf<String>()

    init {
        server.executor = executor
        // Maiúsculas no caminho: o httpx muda para minúsculas o valor de `-r`.
        server.createContext("/Dns-Query", ::answerDns)
        server.createContext("/", ::answerWeb)
        server.start()
    }

    @AfterTest
    fun cleanUp() {
        server.stop(0)
        executor.shutdownNow()
    }

    private fun answerDns(exchange: HttpExchange) {
        val query = Base64.getUrlDecoder().decode(exchange.requestURI.rawQuery.substringAfter("dns=").substringBefore('&').trimEnd('='))
        var end = 12
        val labels = mutableListOf<String>()
        while (query[end].toInt() != 0) {
            labels += String(query, end + 1, query[end].toInt())
            end += 1 + query[end]
        }
        resolved += labels.joinToString(".").lowercase()
        val isA = query[end + 2].toInt() == 1
        val body = ByteArrayOutputStream().apply {
            write(query, 0, 2)
            write(byteArrayOf(0x81.toByte(), 0x80.toByte(), 0, 1, 0, if (isA) 1 else 0, 0, 0, 0, 0))
            write(query, 12, end + 5 - 12)
            if (isA) write(byteArrayOf(0xC0.toByte(), 12, 0, 1, 0, 1, 0, 0, 0, 60, 0, 4, 127, 0, 0, 1))
        }.toByteArray()
        exchange.responseHeaders["Content-Type"] = "application/dns-message"
        exchange.reply(200, body)
    }

    private fun answerWeb(exchange: HttpExchange) {
        val host = exchange.requestHeaders.getFirst("Host").orEmpty().substringBefore(':')
        visited += host
        if (exchange.requestHeaders.getFirst("X-Bug-Bounty") != "tester") withoutHeader += exchange.requestURI.toString()
        exchange.responseHeaders["Server"] = "nginx/1.18.0"
        exchange.responseHeaders["Content-Type"] = "text/html"
        if (host == REDIRECTS) {
            exchange.responseHeaders["Location"] = "http://$ELSEWHERE:$port/"
            exchange.reply(302, ByteArray(0))
        } else if (host == HIDDEN) {
            exchange.reply(401, "<title>forgotten panel</title>".encodeToByteArray())
        } else {
            exchange.reply(200, "<title>local marker</title>".encodeToByteArray())
        }
    }

    private fun HttpExchange.reply(code: Int, body: ByteArray) {
        sendResponseHeaders(code, if (body.isEmpty() || requestMethod == "HEAD") -1 else body.size.toLong())
        if (body.isNotEmpty() && requestMethod != "HEAD") responseBody.write(body)
        close()
    }

    /** O app com a pasta de dados em [root], num caminho com espaço e acento, como o de muitos usuários. */
    private fun toolsWith(tool: String, prefs: InMemoryKeyValueStore = InMemoryKeyValueStore()): IsolatedTools {
        assumeTrue("INVISCAN_REAL_TOOLS não definida", root != null)
        val env = object : PlatformEnv by DesktopEnv() {
            override val supportDir = File(root, "Pasta João/$tool").path
        }
        val fs = JvmFileSystem()
        val binaries = Binaries(env, fs)
        val installer = ToolInstaller(env, fs, JvmToolPlatform(), binaries)
        binaries.downloadedBinDir = installer.binDir()
        if (installer.resolve(tool) == null) runBlocking { installer.install(tool) }
        return IsolatedTools(env, fs, JvmProcessRunner(), prefs, binaries, TemplateStore(env, fs, JvmToolPlatform())) { "http://127.0.0.1:$port/Dns-Query" }
    }

    private fun assertOnlyTargetsReached(vararg targets: String) {
        val expected = targets.toSet()
        assertEquals(expected, resolved.toSet(), "$logs")
        assertEquals(expected, visited.toSet(), "$logs")
        assertEquals(emptySet(), withoutHeader.toSet())
    }

    @Test
    fun naabuAchaSoAPortaAberta() {
        val closed = ServerSocket(0).use { it.localPort }
        val prefs = InMemoryKeyValueStore().apply { putString(CommandKeys.NAABU_PORTS, "$port,$closed") }
        val tools = toolsWith("naabu", prefs)
        val found = runBlocking { tools.naabu(listOf("127.0.0.1"), StringsEn, ToolExtras(naabuArgs(null)), logs::add) }
        assertEquals(listOf(OpenPort("127.0.0.1", port)), assertNotNull(found, "$logs").items)
    }

    @Test
    fun httpxUsaODnsEscolhidoENaoSegueRedirecionamento() {
        val tools = toolsWith("httpx")
        // Uma configuração que ficou na pasta da ferramenta, em qualquer sistema, não muda o scan.
        for (config in listOf(".config", "AppData/Roaming", "Library/Application Support")) {
            File(root, "Pasta João/httpx/tool-home/$config/httpx/config.yaml").apply { parentFile.mkdirs() }.writeText("follow-redirects: true\n")
        }
        val targets = listOf("http://$SITE:$port", "$REDIRECTS:$port")
        val found = runBlocking { tools.httpx(targets, StringsEn, ToolExtras(httpxArgs(profile)), logs::add) }
        val byHost = assertNotNull(found, "$logs").items.associateBy { it.host.substringBefore(':') }
        assertEquals(mapOf(SITE to 200, REDIRECTS to 302), byHost.mapValues { it.value.statusCode })
        assertEquals("local marker", byHost[SITE]?.title)
        assertOnlyTargetsReached(SITE, REDIRECTS)
    }

    @Test
    fun nucleiUsaODnsEscolhidoEOsTemplatesDoApp() {
        val tools = toolsWith("nuclei")
        val found = runBlocking { tools.nuclei(listOf("http://$SITE:$port"), StringsEn, ToolExtras(nucleiArgs(profile)), logs::add) }
        val items = assertNotNull(found, "$logs").items
        assertTrue(items.any { it.tech.any { tech -> "nginx" in tech.lowercase() } }, "$items $logs")
        assertFalse(items.any { it.host.substringBefore(':') != SITE }, "$items")
        assertOnlyTargetsReached(SITE)
    }

    @Test
    fun ffufAchaOSiteSemDnsPeloCabecalhoHost() {
        val tools = toolsWith("ffuf")
        val closed = ServerSocket(0).use { it.localPort }
        val urls = listOf("http://127.0.0.1:$closed/", "http://127.0.0.1:$port/")
        val names = listOf(HIDDEN, SITE, REDIRECTS)
        val found = runBlocking { tools.virtualHosts(urls, names, "inviscan.invalid", StringsEn, ToolExtras(virtualHostArgs(profile)), logs::add) }
        assertEquals(mapOf(HIDDEN to urls.drop(1)), found, "$logs")
        assertTrue(visited.containsAll(names), "$visited")
        assertEquals(emptySet(), resolved.toSet())
        assertEquals(emptySet(), withoutHeader.toSet())
        assertFalse(File(root, "Pasta João/ffuf/tool-home/.config/ffuf").exists())
    }

    private companion object {
        const val HIDDEN = "hidden.inviscan.invalid"
        const val SITE = "site.inviscan.invalid"
        const val REDIRECTS = "redirects.inviscan.invalid"
        const val ELSEWHERE = "elsewhere.inviscan.invalid"

        /** Limites altos: o servidor é local. */
        val profile = ProgramProfile(
            "p", "Local",
            headers = listOf(HttpHeader("X-Bug-Bounty", "tester")),
            rateLimit = RateLimit(requestsPerSecond = 500, concurrency = 25),
        )
    }
}
