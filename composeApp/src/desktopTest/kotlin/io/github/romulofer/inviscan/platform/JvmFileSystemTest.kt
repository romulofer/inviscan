package io.github.romulofer.inviscan.platform

import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFails

class JvmFileSystemTest {
    private val fs = JvmFileSystem()
    private val dir: File = Files.createTempDirectory("inviscan-fs").toFile()

    @AfterTest
    fun limpa() {
        dir.deleteRecursively()
    }

    @Test
    fun escritaAtomicaCriaPastaESubstituiSemDeixarSobras() {
        val path = joinPath(dir.path, "sub", "a.json")
        fs.writeTextAtomic(path, "conteúdo antigo e mais longo")
        fs.writeTextAtomic(path, "ação")
        assertEquals("ação", fs.readText(path))
        assertEquals(listOf("a.json"), fs.list(joinPath(dir.path, "sub")))
    }

    @Test
    fun falhaAoSubstituirMantemODestinoELimpaOTemporario() {
        // Uma pasta não vazia no destino impede a troca.
        val target = joinPath(dir.path, "a.json")
        fs.writeText(joinPath(target, "dentro.txt"), "intacto")
        assertFails { fs.writeTextAtomic(target, "novo") }
        assertEquals("intacto", fs.readText(joinPath(target, "dentro.txt")))
        assertEquals(listOf("a.json"), fs.list(dir.path))
    }

    @Test
    fun escritaAtomicaSegueLinkSimbolico() {
        if (File.separatorChar == '\\') return
        val real = joinPath(dir.path, "real", "a.json")
        fs.writeText(real, "antigo")
        val link = File(dir, "a.json")
        Files.createSymbolicLink(link.toPath(), File(real).toPath())
        fs.writeTextAtomic(link.path, "novo")
        assertEquals("novo", fs.readText(real))
        assertEquals(true, Files.isSymbolicLink(link.toPath()))
    }

    @Test
    fun escritaPrivadaSoDaAcessoAoDonoMesmoSobreArquivoAberto() {
        if (File.separatorChar == '\\') return
        val path = joinPath(dir.path, "sub", "chave")
        fs.writeText(path, "legível por todos")
        // Sobra de uma gravação interrompida, com permissões abertas.
        fs.writeText("$path.tmp", "resto")
        fs.writePrivate(path, byteArrayOf(1, 2, 3))
        assertContentEquals(byteArrayOf(1, 2, 3), fs.readBytes(path))
        assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(File(path).toPath())))
        assertEquals(listOf("chave"), fs.list(joinPath(dir.path, "sub")))
    }

    @Test
    fun sha256ConfereComOVetorConhecidoEComArquivosMaioresQueOBuffer() {
        val path = joinPath(dir.path, "a.txt")
        fs.writeText(path, "abc")
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", fs.sha256(path))
        val big = ByteArray(200_000) { it.toByte() }
        fs.writeBytes(path, big)
        assertEquals(JvmToolPlatform().sha256Hex(big), fs.sha256(path))
    }
}
