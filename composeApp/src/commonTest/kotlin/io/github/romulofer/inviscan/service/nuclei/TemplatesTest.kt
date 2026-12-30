package io.github.romulofer.inviscan.service.nuclei

import io.github.romulofer.inviscan.platform.ToolPlatform
import io.github.romulofer.inviscan.service.ChecksumMismatchException
import io.github.romulofer.inviscan.support.FakeEnv
import io.github.romulofer.inviscan.support.FakeFileSystem
import io.github.romulofer.inviscan.util.ArchiveType
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private val gitConfig = object {}.javaClass.getResource("/tools/git-config.yaml")!!.readText()

class TemplateFilterTest {
    private fun rejects(old: String, new: String) {
        assertTrue(old in gitConfig, old)
        assertFalse(TemplateFilter.accepts(gitConfig.replaceFirst(old, new)), new)
    }

    @Test
    fun aceitaLeituraNoProprioAlvo() {
        assertTrue(TemplateFilter.accepts(gitConfig))
        assertTrue(TemplateFilter.accepts(gitConfig.replace("\n", "\r\n")))
        for (path in listOf("\"{{BaseURL}}\"", "'{{RootURL}}/x'", "{{BaseURL}}/?a=1")) {
            assertTrue(TemplateFilter.accepts(gitConfig.replace("\"{{BaseURL}}/.git/config\"", path)), path)
        }
    }

    @Test
    fun recusaOutrosAlvosEPortas() {
        val path = "\"{{BaseURL}}/.git/config\""
        for (other in listOf("https://api.test/x", "\"{{BaseURL}}:9091/x\"", "\"{{BaseURL}}.evil.test/\"", "\"{{BaseURL}}@evil.test/\"", "\"{{BaseURL}}{{path}}\"", "\"http://{{Hostname}}/\"")) {
            rejects(path, other)
        }
        rejects("    path:\n      - $path", "    path: [\"https://evil.test\"]")
    }

    @Test
    fun recusaRequisicoesQueNaoSaoDeLeitura() {
        for (method in listOf("POST", "PUT", "DELETE", "*m")) rejects("method: GET", "method: $method")
        rejects("    matchers-condition: and", "    body: x=1")
        rejects("    matchers-condition: and", "    \"body\": x=1")
        rejects("    matchers-condition: and", "    payloads:\n      p: [a]")
        rejects("  - method: GET", "  - raw:\n      - |\n        POST / HTTP/1.1\n    method: GET")
        rejects("\nhttp:", "\nflow: http(1)\n\nhttp:")
        rejects("\nhttp:", "\ncode:\n  - engine: sh\n\nhttp:")
        rejects("- \"[core]\"", "- \"{{interactsh-url}}\"")
    }

    @Test
    fun recusaEtiquetasProibidasESemAssinatura() {
        rejects("tags: config,git,exposure,vuln", "tags: config,git,vuln")
        rejects("tags: config,git,exposure,vuln", "tags: exposure,intrusive")
        rejects("tags: config,git,exposure,vuln", "tags: exposure, DoS")
        rejects("# digest: ", "# ")
    }
}

class TemplateStoreTest {
    private val fs = FakeFileSystem()
    private var downloads = 0
    private val entries = mapOf(
        "nuclei-templates-10.5.5/http/exposures/configs/git-config.yaml" to gitConfig,
        "nuclei-templates-10.5.5/http/exposures/post.yaml" to gitConfig.replace("method: GET", "method: POST"),
        "nuclei-templates-10.5.5/http/../../..yaml" to gitConfig,
        "nuclei-templates-10.5.5/network/x.yaml" to gitConfig,
        "nuclei-templates-10.5.5/http/README.md" to gitConfig,
    )
    private val platform = object : ToolPlatform {
        override fun sha256Hex(bytes: ByteArray) = "ok"
        override fun extract(type: ArchiveType, bytes: ByteArray, wanted: String?) = bytes
        override fun unzip(bytes: ByteArray, wanted: (String) -> Boolean, onFile: (String, ByteArray) -> Unit) =
            entries.filterKeys(wanted).forEach { (path, text) -> onFile(path, text.encodeToByteArray()) }

        override suspend fun download(url: String, maxBytes: Long, timeoutMs: Long, onProgress: (Long, Long) -> Unit): ByteArray {
            downloads++
            return ByteArray(1)
        }
    }

    private fun store(sha256: String = "ok") = TemplateStore(FakeEnv(), fs, platform, sha256)

    @Test
    fun guardaSoOsAceitosEBaixaUmaVez() = runTest {
        fs.writeText("/support/nuclei-templates/v1.0.0-1/velho.yaml", "x")
        val dir = store().ensure()
        assertEquals("/support/nuclei-templates/v10.5.5-1", dir)
        assertEquals(listOf("$dir.ready", "$dir/git-config.yaml"), fs.files.keys.sorted())
        assertEquals(gitConfig, fs.readText("$dir/git-config.yaml"))
        assertEquals(dir, store().ensure())
        assertEquals(1, downloads)
    }

    @Test
    fun selecaoIncompletaERefeita() = runTest {
        fs.writeText("/support/nuclei-templates/v10.5.5-1/parcial.yaml", "x")
        val dir = store().ensure()
        assertEquals(listOf("git-config.yaml"), fs.list(dir))
    }

    @Test
    fun arquivoDiferenteDoEsperadoNaoEUsado() = runTest {
        assertFailsWith<ChecksumMismatchException> { store("outro").ensure() }
        assertTrue(fs.files.isEmpty())
    }
}
