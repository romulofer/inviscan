package io.github.romulofer.inviscan.repository

import io.github.romulofer.inviscan.model.HostAnnotation
import io.github.romulofer.inviscan.support.FakeEnv
import io.github.romulofer.inviscan.support.FakeFileSystem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AnnotationsRepositoryTest {
    private val fs = FakeFileSystem()
    private val repo = AnnotationsRepository(FakeEnv(), fs)
    private val file = "/docs/annotations.json"

    @Test
    fun leituraSemArquivoNaoCriaNada() {
        assertEquals(emptyList(), repo.getAll())
        assertEquals(HostAnnotation("example.com", "www.example.com"), repo.get("example.com", "www.example.com"))
        assertFalse(fs.exists(file))
    }

    @Test
    fun favoritoENotaSobrevivemAUmaNovaInstancia() = runTest {
        repo.setFavorite("example.com", "api.example.com", true)
        repo.setNote("example.com", "api.example.com", "  testar IDOR\nem /v2  ")
        val saved = HostAnnotation("example.com", "api.example.com", favorite = true, note = "testar IDOR\nem /v2")
        assertEquals(listOf(saved), AnnotationsRepository(FakeEnv(), fs).getAll())
    }

    @Test
    fun chaveIgnoraCaixaEsquemaEPorta() = runTest {
        repo.setFavorite("Example.com", "https://API.example.com:8443/x", true)
        assertTrue(repo.get("example.com", "api.example.com.").favorite)
        assertEquals(1, repo.getAll().size)
    }

    @Test
    fun mesmoHostEmDominiosDiferentesNaoSeMistura() = runTest {
        repo.setNote("example.com", "a.dev.example.com", "um")
        repo.setNote("dev.example.com", "a.dev.example.com", "dois")
        assertEquals("um", repo.forDomain("example.com").getValue("a.dev.example.com").note)
        assertEquals("dois", repo.forDomain("dev.example.com").getValue("a.dev.example.com").note)
        assertEquals(emptyMap(), repo.forDomain("outro.com"))
    }

    @Test
    fun marcacaoVaziaSaiDoArquivo() = runTest {
        repo.setFavorite("example.com", "a.example.com", true)
        repo.setNote("example.com", "a.example.com", "x")
        repo.setFavorite("example.com", "a.example.com", false)
        assertEquals("x", repo.getAll().single().note)
        repo.setNote("example.com", "a.example.com", "   ")
        assertEquals(emptyList(), repo.getAll())
    }

    @Test
    fun revisionSoMudaQuandoHaMudanca() = runTest {
        repo.setFavorite("example.com", "a.example.com", false)
        assertEquals(0, repo.revision.value)
        assertFalse(fs.exists(file))
        repo.setFavorite("example.com", "a.example.com", true)
        repo.setFavorite("example.com", "a.example.com", true)
        assertEquals(1, repo.revision.value)
    }

    @Test
    fun arquivoCorrompidoEPreservadoAntesDeGravar() = runTest {
        for ((i, broken) in listOf("[{\"domain\":", "não é json").withIndex()) {
            fs.writeText(file, broken)
            assertEquals(emptyList(), repo.getAll())
            repo.setFavorite("example.com", "a.example.com", true)
            assertTrue(repo.get("example.com", "a.example.com").favorite)
            assertEquals(broken, fs.readText("/docs/annotations.corrupt-${i + 1}.json"))
        }
    }

    @Test
    fun mutacoesConcorrentesNaoSePerdem() = runTest {
        withContext(Dispatchers.Default) {
            repeat(50) { launch { repo.setFavorite("example.com", "h$it.example.com", true) } }
        }
        assertEquals(50, repo.getAll().size)
        assertEquals(50, repo.revision.value)
    }
}
