package io.github.romulofer.inviscan.service.scan

import io.github.romulofer.inviscan.i18n.StringsPt
import io.github.romulofer.inviscan.model.HttpHeader
import io.github.romulofer.inviscan.model.ProgramProfile
import io.github.romulofer.inviscan.model.RateLimit
import io.github.romulofer.inviscan.platform.InMemoryKeyValueStore
import io.github.romulofer.inviscan.service.nuclei.TemplateStore
import io.github.romulofer.inviscan.support.FakeEnv
import io.github.romulofer.inviscan.support.FakeFileSystem
import io.github.romulofer.inviscan.support.FakeProcessRunner
import io.github.romulofer.inviscan.support.OfflineTools
import io.github.romulofer.inviscan.util.Binaries
import io.github.romulofer.inviscan.util.DEFAULT_NAABU_PORTS
import io.github.romulofer.inviscan.util.ToolExtras
import io.github.romulofer.inviscan.util.httpxArgs
import io.github.romulofer.inviscan.util.naabuArgs
import io.github.romulofer.inviscan.util.nucleiArgs
import io.github.romulofer.inviscan.util.secretValues
import io.github.romulofer.inviscan.util.virtualHostArgs
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IsolatedToolsTest {
    private val fs = FakeFileSystem()
    private val processes = FakeProcessRunner()
    private val prefs = InMemoryKeyValueStore()
    private val binaries = Binaries(FakeEnv(), fs).apply { downloadedBinDir = "/bin" }
    private val tools = IsolatedTools(FakeEnv(), fs, processes, prefs, binaries, TemplateStore(FakeEnv(), fs, OfflineTools)) { doh }
    private val logs = mutableListOf<String>()
    private var doh: String? = "https://dns.test/Q"
    private val profile = ProgramProfile(
        "p", "Prog",
        headers = listOf(HttpHeader("X-Bug", "a, b"), HttpHeader("Authorization", "segredo", sensitive = true)),
        rateLimit = RateLimit(requestsPerSecond = 5, concurrency = 3),
    )
    private val extras = { args: (ProgramProfile?) -> List<String> -> ToolExtras(args(profile), secretValues(profile.headers)) }

    init {
        for (tool in listOf("naabu", "httpx", "nuclei", "ffuf")) fs.writeText("/bin/$tool", "x")
    }

    private fun templatesReady() {
        fs.writeText("/support/nuclei-templates/v10.5.5-1/a.yaml", "x")
        fs.writeText("/support/nuclei-templates/v10.5.5-1.ready", "1")
    }

    private fun value(option: String) = processes.calls.last().args.let { it[it.indexOf(option) + 1] }

    @Test
    fun rodamIsoladasDaConfiguracaoDoUsuarioESemEntradaPadrao() = runTest {
        templatesReady()
        var targets = ""
        processes.responder = { call ->
            targets = fs.readText(call.args[call.args.indexOf("-l") + 1])
            FakeProcessRunner.Response()
        }
        val configs = listOf(".config", "AppData/Roaming", "Library/Application Support").map { "/support/tool-home/$it" }
        for (dir in configs) fs.writeText("$dir/httpx/config.yaml", "follow-redirects: true")
        assertNotNull(tools.naabu(listOf("192.0.2.1", "192.0.2.2"), StringsPt, ToolExtras.None, logs::add))
        assertEquals("192.0.2.1\n192.0.2.2\n", targets)
        assertNotNull(tools.httpx(listOf("https://a.test"), StringsPt, ToolExtras.None, logs::add))
        assertNotNull(tools.nuclei(listOf("https://a.test"), StringsPt, ToolExtras.None, logs::add))
        assertEquals(listOf("/bin/naabu", "/bin/httpx", "/bin/nuclei"), processes.calls.map { it.exec })
        for (call in processes.calls) {
            assertTrue(call.args.containsAll(listOf("-no-stdin", "-duc", "-silent")), call.exec)
            assertEquals("/support/tool-home", call.environment?.get("HOME"))
            assertEquals("/support/tool-home/.config", call.environment?.get("XDG_CONFIG_HOME"))
            assertFalse(call.args.any { it.startsWith("-fr") || it.startsWith("-follow") || it.startsWith("-fhr") }, call.exec)
        }
        for (dir in configs) assertFalse(fs.exists(dir), dir)
        assertFalse(fs.files.keys.any { "targets" in it })
    }

    @Test
    fun limitesECabecalhosDoPerfilVaoNasOpcoesDeCadaFerramenta() = runTest {
        templatesReady()
        tools.httpx(listOf("https://a.test"), StringsPt, extras(::httpxArgs), logs::add)
        assertEquals(listOf("5", "3"), listOf(value("-rl"), value("-t")))
        val headers = listOf("-H", "X-Bug: a, b", "-H", "Authorization: segredo", "-H", "User-Agent: Mozilla/5.0 (Compose; Inviscan)")
        assertEquals(headers, processes.calls.last().args.takeLast(6))

        tools.nuclei(listOf("https://a.test"), StringsPt, extras(::nucleiArgs), logs::add)
        assertEquals(listOf("5", "3", "1", "1"), listOf(value("-rl"), value("-c"), value("-bs"), value("-pc")))
        assertEquals(headers, processes.calls.last().args.takeLast(6))
        assertTrue(processes.calls.last().args.containsAll(listOf("-dr", "-ni", "-dut", "-or", "-ot")))
        assertEquals("/support/nuclei-templates/v10.5.5-1", value("-t"))

        tools.naabu(listOf("192.0.2.1"), StringsPt, extras(::naabuArgs), logs::add)
        assertEquals(listOf("5", "3", "c"), listOf(value("-rate"), value("-c"), value("-s")))
        assertFalse("-H" in processes.calls.last().args)

        assertFalse(logs.any { "segredo" in it }, "$logs")
        assertTrue(logs.any { "Authorization: ****" in it }, "$logs")
    }

    @Test
    fun semPerfilUsaLimitesModestos() {
        assertEquals(listOf("-rl", "50", "-t", "10", "-H", "User-Agent: Mozilla/5.0 (Compose; Inviscan)"), httpxArgs(null))
        val own = ProgramProfile("p", "P", headers = listOf(HttpHeader("user-agent", "meu")), rateLimit = RateLimit(requestsPerSecond = 0))
        assertEquals(listOf("-rl", "50", "-t", "10", "-H", "user-agent: meu"), httpxArgs(own))
    }

    @Test
    fun naoUsaOutroProgramaDoPathComOMesmoNome() = runTest {
        fs.delete("/bin/httpx")
        assertNull(tools.httpx(listOf("https://a.test"), StringsPt, ToolExtras.None, logs::add))
        assertTrue(processes.calls.isEmpty())
        assertEquals(listOf(StringsPt.logToolNotInstalled("httpx")), logs)
    }

    @Test
    fun semTemplatesONucleiNaoRoda() = runTest {
        assertNull(tools.nuclei(listOf("https://a.test"), StringsPt, ToolExtras.None, logs::add))
        assertTrue(processes.calls.isEmpty())
        assertEquals(StringsPt.logNucleiTemplates("v10.5.5"), logs.first())
        assertTrue("sem rede" in logs.last())
    }

    @Test
    fun httpxENucleiUsamSoOServidorDnsEscolhido() = runTest {
        templatesReady()
        val resolvers = mutableListOf<String>()
        processes.responder = { call ->
            resolvers += fs.readText("${call.workingDir}/${call.args[call.args.indexOf("-r") + 1]}")
            FakeProcessRunner.Response()
        }
        tools.httpx(listOf("https://a.test"), StringsPt, ToolExtras.None, logs::add)
        tools.nuclei(listOf("https://a.test"), StringsPt, ToolExtras.None, logs::add)
        assertEquals(listOf("doh:https://dns.test/Q:get\n", "doh:https://dns.test/Q:get\n"), resolvers)
        for (call in processes.calls) {
            // O httpx passa o valor para minúsculas.
            assertEquals(value("-r").lowercase(), value("-r"))
            assertFalse(fs.exists(assertNotNull(call.environment?.get("RESOLVERS_PATH"))))
        }
        assertFalse(fs.files.keys.any { "resolvers" in it })
    }

    @Test
    fun seOServidorDnsNaoRespondeAvisaEUsaOsDaFerramenta() = runTest {
        doh = null
        assertNotNull(tools.httpx(listOf("https://a.test"), StringsPt, ToolExtras.None, logs::add))
        assertFalse("-r" in processes.calls.last().args)
        assertNull(processes.calls.last().environment?.get("RESOLVERS_PATH"))
        assertTrue(StringsPt.logToolOwnDns("httpx") in logs)
        logs.clear()
        processes.responder = { FakeProcessRunner.Response() }
        tools.naabu(listOf("192.0.2.1"), StringsPt, ToolExtras.None, logs::add)
        assertFalse(StringsPt.logToolOwnDns("naabu") in logs)
    }

    @Test
    fun falhasVaoParaOLogSemSegredos() = runTest {
        processes.responder = { FakeProcessRunner.Response(code = 1, stdout = listOf("{}"), stderr = listOf("falhou com segredo")) }
        assertNull(tools.httpx(listOf("https://a.test"), StringsPt, extras(::httpxArgs), logs::add))
        assertTrue(StringsPt.logToolError("httpx", 1) in logs && "falhou com ****" in logs, "$logs")
        processes.responder = { FakeProcessRunner.Response(failToStart = java.io.IOException("segredo inválido")) }
        assertNull(tools.httpx(listOf("https://a.test"), StringsPt, extras(::httpxArgs), logs::add))
        assertTrue("**** inválido" in logs.last(), "$logs")
        assertFalse(fs.files.keys.any { "targets" in it })
    }

    private val urls = listOf("http://192.0.2.1/", "https://192.0.2.1/")

    private suspend fun virtualHosts(names: List<String> = listOf("a.example.com", "b.c.example.com")) =
        tools.virtualHosts(urls, names, "example.com", StringsPt, extras(::virtualHostArgs), logs::add)

    @Test
    fun sitesSemDnsSaoPedidosPeloCabecalhoHost() = runTest {
        var list = ""
        processes.responder = { call ->
            list = fs.readText("${call.workingDir}/${call.args[call.args.indexOf("-w") + 1]}")
            fs.writeText("/support/tool-home/.config/ffuf/history/1/options", "Authorization: segredo")
            FakeProcessRunner.Response(stdout = listOf("""{"url":"http://192.0.2.1/","host":"A.example.com"}""", """{"host":"outro.example.com"}""", "ruído"))
        }
        assertEquals(mapOf("a.example.com" to urls), virtualHosts())
        assertEquals("a\nb.c\n", list)
        assertEquals(urls, processes.calls.map { it.args[it.args.indexOf("-u") + 1] })
        for (call in processes.calls) {
            assertEquals("/bin/ffuf", call.exec)
            assertEquals("/support/tool-home", call.environment?.get("HOME"))
            // Um `Host` no perfil não pode mudar o que é pedido.
            val headers = call.args.indices.filter { call.args[it] == "-H" }.map { call.args[it + 1] }
            assertEquals(listOf("X-Bug: a, b", "Authorization: segredo", "User-Agent: Mozilla/5.0 (Compose; Inviscan)", "Host: FUZZ.example.com"), headers)
            assertFalse("-r" in call.args)
        }
        assertEquals(listOf("5", "3", "example.com"), listOf(value("-rate"), value("-t"), value("-sni")))
        // O histórico do ffuf guarda os cabeçalhos.
        assertFalse(fs.files.keys.any { "ffuf/history" in it || "vhosts" in it })
        assertFalse(logs.any { "segredo" in it }, "$logs")
    }

    @Test
    fun servidorQueRespondeDiferenteATudoNaoGeraSites() = runTest {
        val names = (1..60).map { "n$it.example.com" }
        processes.responder = { FakeProcessRunner.Response(stdout = names.map { """{"host":"$it"}""" }) }
        assertEquals(emptyMap(), virtualHosts(names))
        assertTrue(StringsPt.logVirtualHostsNoisy(urls[0], 60) in logs, "$logs")
    }

    @Test
    fun umServidorComFalhaNaoImpedeOsOutros() = runTest {
        processes.responder = { if ("http://192.0.2.1/" in it.args) FakeProcessRunner.Response(code = 1) else FakeProcessRunner.Response(stdout = listOf("""{"host":"a.example.com"}""")) }
        assertEquals(mapOf("a.example.com" to urls.drop(1)), virtualHosts())
        processes.responder = { FakeProcessRunner.Response(code = 1) }
        assertNull(virtualHosts())
        processes.calls.clear()
        fs.delete("/bin/ffuf")
        assertNull(virtualHosts())
        assertTrue(processes.calls.isEmpty())
    }

    @Test
    fun portasVemDasConfiguracoesSeForemValidas() = runTest {
        tools.naabu(listOf("192.0.2.1"), StringsPt, ToolExtras.None, logs::add)
        assertEquals(DEFAULT_NAABU_PORTS, value("-p"))
        prefs.putString(CommandKeys.NAABU_PORTS, "80, 8000-8010")
        tools.naabu(listOf("192.0.2.1"), StringsPt, ToolExtras.None, logs::add)
        assertEquals("80,8000-8010", value("-p"))
        prefs.putString(CommandKeys.NAABU_PORTS, "1-65535")
        assertEquals(DEFAULT_NAABU_PORTS, naabuPorts(prefs))
    }
}
