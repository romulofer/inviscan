package io.github.romulofer.inviscan.repository

import io.github.romulofer.inviscan.platform.JvmAesGcmCipher
import io.github.romulofer.inviscan.support.FakeEnv
import io.github.romulofer.inviscan.support.FakeFileSystem
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SourceKeysTest {
    private val fs = FakeFileSystem()
    private val keys = open()
    private val data = "/support/source_keys.enc"
    private val cipherKey = "/support/source_keys.key"

    /** Nova instância sobre os mesmos arquivos, como ao reabrir o app. */
    private fun open() = SourceKeys(FakeEnv(), fs, JvmAesGcmCipher())

    private fun state(source: KeyedSource, from: SourceKeys = keys) = from.status().states.getValue(source)

    private fun onDisk(text: String) = fs.files.values.any { text in it.decodeToString() }

    @Test
    fun semChavesNaoCriaArquivos() = runTest {
        assertNull(keys.get(KeyedSource.Shodan))
        assertEquals(SourceKeyState.Missing, state(KeyedSource.Shodan))
        assertFalse(keys.status().unreadable)
        keys.remove(KeyedSource.Shodan)
        assertEquals(emptySet(), fs.files.keys.toSet())
    }

    @Test
    fun chaveSalvaSobreviveAReaberturaCifradaEPrivada() = runTest {
        assertTrue(keys.set(KeyedSource.Shodan, "  shodan-key-123 ", sessionOnly = false))
        assertTrue(keys.set(KeyedSource.VirusTotal, "vt-key-456789", sessionOnly = false))
        assertEquals("shodan-key-123", open().get(KeyedSource.Shodan))
        assertEquals("vt-key-456789", open().get(KeyedSource.VirusTotal))
        assertEquals(SourceKeyState.Saved, state(KeyedSource.Shodan, open()))
        assertFalse(onDisk("shodan-key-123") || onDisk("shodan"))
        assertEquals(setOf(data, cipherKey), fs.privates.toSet())
        assertEquals(fs.files.keys.toSet(), fs.privates.toSet())
    }

    @Test
    fun chaveDeSessaoNaoTocaODiscoESomeAoReabrir() = runTest {
        keys.set(KeyedSource.Shodan, "shodan-key-123", sessionOnly = true)
        assertEquals("shodan-key-123", keys.get(KeyedSource.Shodan))
        assertEquals(SourceKeyState.SessionOnly, state(KeyedSource.Shodan))
        assertEquals(emptySet(), fs.files.keys.toSet())
        assertNull(open().get(KeyedSource.Shodan))
    }

    @Test
    fun passarParaSoSessaoApagaACopiaEmDisco() = runTest {
        keys.set(KeyedSource.Shodan, "shodan-antiga", sessionOnly = false)
        keys.set(KeyedSource.VirusTotal, "vt-key-456789", sessionOnly = false)
        keys.set(KeyedSource.Shodan, "shodan-nova-1", sessionOnly = true)
        assertEquals("shodan-nova-1", keys.get(KeyedSource.Shodan))
        assertNull(open().get(KeyedSource.Shodan))
        assertEquals("vt-key-456789", open().get(KeyedSource.VirusTotal))
    }

    @Test
    fun salvarSubstituiAChaveDeSessao() = runTest {
        keys.set(KeyedSource.Shodan, "shodan-sessao", sessionOnly = true)
        keys.set(KeyedSource.Shodan, "shodan-salva-1", sessionOnly = false)
        assertEquals("shodan-salva-1", keys.get(KeyedSource.Shodan))
        assertEquals(SourceKeyState.Saved, state(KeyedSource.Shodan))
        assertEquals(listOf("shodan-salva-1"), keys.secrets())
    }

    @Test
    fun removerRegravaOArquivoEAUltimaApagaTudo() = runTest {
        keys.set(KeyedSource.Shodan, "shodan-key-123", sessionOnly = false)
        keys.set(KeyedSource.VirusTotal, "vt-key-456789", sessionOnly = false)
        val before = fs.readBytes(data)
        keys.remove(KeyedSource.Shodan)
        assertFalse(before.contentEquals(fs.readBytes(data)))
        assertNull(open().get(KeyedSource.Shodan))
        assertEquals("vt-key-456789", open().get(KeyedSource.VirusTotal))
        keys.remove(KeyedSource.VirusTotal)
        assertEquals(emptySet(), fs.files.keys.toSet())
    }

    @Test
    fun valorQueNaoPareceChaveERecusadoSemMudarNada() = runTest {
        keys.set(KeyedSource.Shodan, "shodan-key-123", sessionOnly = false)
        for (bad in listOf("", "   ", "curta", "com espaço 123", "quebra\nde-linha", "a&b=c?12345")) {
            assertFalse(keys.set(KeyedSource.Shodan, bad, sessionOnly = false), bad)
            assertFalse(keys.set(KeyedSource.Shodan, bad, sessionOnly = true), bad)
        }
        assertEquals("shodan-key-123", keys.get(KeyedSource.Shodan))
    }

    @Test
    fun arquivoIndecifravelEAvisadoESubstituidoAoSalvar() = runTest {
        val damages = listOf<() -> Unit>(
            { fs.delete(cipherKey) },
            { fs.writeBytes(cipherKey, ByteArray(3)) },
            { fs.writeBytes(data, byteArrayOf(1, 2, 3)) },
        )
        for (damage in damages) {
            keys.set(KeyedSource.Shodan, "shodan-key-123", sessionOnly = false)
            damage()
            assertTrue(keys.status().unreadable)
            assertNull(keys.get(KeyedSource.Shodan))
            assertEquals(emptyList(), keys.secrets())
            val broken = fs.readBytes(data)
            keys.remove(KeyedSource.Shodan)
            assertContentEquals(broken, fs.readBytes(data))
            keys.set(KeyedSource.VirusTotal, "vt-key-456789", sessionOnly = false)
            assertFalse(keys.status().unreadable)
            assertEquals("vt-key-456789", open().get(KeyedSource.VirusTotal))
        }
    }
}
