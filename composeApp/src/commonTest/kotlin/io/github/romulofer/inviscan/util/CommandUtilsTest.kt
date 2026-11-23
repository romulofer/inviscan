package io.github.romulofer.inviscan.util

import io.github.romulofer.inviscan.support.FakeEnv
import io.github.romulofer.inviscan.support.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CommandUtilsTest {
    @Test
    fun separaPorEspacosSimples() {
        assertEquals(listOf("ffuf", "-w", "list.txt", "-mc", "200"), tokenizeCommand("ffuf -w list.txt -mc 200"))
    }

    @Test
    fun preservaArgumentoEntreAspasDuplasComEspacos() {
        assertEquals(listOf("ffuf", "-w", "my wordlist.txt", "-mc", "200"), tokenizeCommand("ffuf -w \"my wordlist.txt\" -mc 200"))
    }

    @Test
    fun preservaArgumentoEntreAspasSimplesComEspacos() {
        assertEquals(listOf("cmd", "-o", "out dir/file.json"), tokenizeCommand("cmd -o 'out dir/file.json'"))
    }

    @Test
    fun aspasSimplesDentroDeDuplasSaoLiterais() {
        assertEquals(listOf("cmd", "it's here"), tokenizeCommand("cmd \"it's here\""))
    }

    @Test
    fun aspasDuplasDentroDeSimplesSaoLiterais() {
        assertEquals(listOf("cmd", "a\"b"), tokenizeCommand("cmd 'a\"b'"))
    }

    @Test
    fun colapsaMultiplosEspacosConsecutivos() {
        assertEquals(listOf("a", "b", "c"), tokenizeCommand("a    b   c"))
    }

    @Test
    fun vaziaOuSoEspacosRetornaListaVazia() {
        assertTrue(tokenizeCommand("").isEmpty())
        assertTrue(tokenizeCommand("     ").isEmpty())
    }

    @Test
    fun concatenaSegmentosEntreAspasColadosSemEspaco() {
        // -w"a b" vira um único token "-wa b" (aspas removidas, sem separador).
        assertEquals(listOf("-wa b"), tokenizeCommand("-w\"a b\""))
    }

    private val binaries = Binaries(FakeEnv(), FakeFileSystem()).apply { downloadedBinDir = "/inexistente" }

    @Test
    fun tokenComONomeDaToolResolveViaBinPath() {
        assertEquals("ffuf", binaries.resolveExec("ffuf", "ffuf"))
        assertEquals("ffuf", binaries.resolveExec("FFUF", "ffuf"))
        assertEquals("ffuf", binaries.resolveExec("ffuf.exe", "ffuf"))
    }

    @Test
    fun tokenDiferenteEUsadoComoVeio() {
        assertEquals("/opt/custom/scanner", binaries.resolveExec("/opt/custom/scanner", "ffuf"))
    }

    @Test
    fun prefereBinarioBaixadoQuandoExiste() {
        val fs = FakeFileSystem().apply { writeText("/bins/ffuf", "x") }
        val b = Binaries(FakeEnv(), fs).apply { downloadedBinDir = "/bins" }
        assertEquals("/bins/ffuf", b.binPath("ffuf"))
    }
}
