package io.github.romulofer.inviscan.platform

import kotlinx.coroutines.runBlocking
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class JvmProcessRunnerTest {
    private fun environmentOf(environment: Map<String, String>?): Map<String, String> = runBlocking {
        val lines = mutableListOf<String>()
        JvmProcessRunner().run("env", emptyList(), environment = environment, onStdout = lines::add)
        lines.filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }
    }

    @Test
    fun ambienteProprioNaoHerdaODoUsuario() {
        if (File.separatorChar == '\\') return
        val inherited = environmentOf(null)
        val own = environmentOf(mapOf("HOME" to "/x"))
        assertEquals(System.getenv("HOME"), inherited["HOME"])
        assertEquals("/x", own["HOME"])
        assertEquals(System.getenv("PATH"), own["PATH"])
        val basic = setOf("HOME", "PATH", "LANG", "TMPDIR", "TEMP", "TMP", "_", "PWD", "SHLVL")
        assertTrue(own.keys.all { it in basic || "PROXY" in it.uppercase() || it.startsWith("SSL_") }, "${own.keys}")
    }

    @Test
    fun unzipEntregaSoOsArquivosPedidos() {
        val zip = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { z ->
                for (name in listOf("d/", "d/a.txt", "d/b.bin")) {
                    z.putNextEntry(ZipEntry(name))
                    if (!name.endsWith("/")) z.write(name.toByteArray())
                }
            }
        }.toByteArray()
        val found = mutableMapOf<String, String>()
        JvmToolPlatform().unzip(zip, { it.endsWith(".txt") || it.endsWith("/") }) { path, content -> found[path] = content.decodeToString() }
        assertEquals(mapOf("d/a.txt" to "d/a.txt"), found)
    }
}
