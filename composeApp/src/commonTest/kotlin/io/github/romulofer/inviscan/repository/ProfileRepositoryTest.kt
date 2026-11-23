package io.github.romulofer.inviscan.repository

import io.github.romulofer.inviscan.model.HttpHeader
import io.github.romulofer.inviscan.model.ProgramProfile
import io.github.romulofer.inviscan.platform.InMemoryKeyValueStore
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProfileRepositoryTest {
    private val prefs = InMemoryKeyValueStore()
    private val secrets = InMemorySecretStore()
    private val repo = ProfileRepository(prefs, secrets)

    private fun profile(id: String, token: String = "s3cret") = ProgramProfile(
        id = id,
        name = "P $id",
        headers = listOf(
            HttpHeader("X-Bounty", "researcher", sensitive = false),
            HttpHeader("Authorization", token, sensitive = true),
        ),
    )

    @Test
    fun saveEGetAll() {
        assertTrue(repo.getAll().isEmpty())
        repo.save(profile("a"))
        repo.save(profile("b"))
        assertEquals(listOf("a", "b"), repo.getAll().map { it.id })
    }

    @Test
    fun saveComMesmoIdAtualiza() {
        repo.save(profile("a"))
        repo.save(profile("a").copy(name = "Novo"))
        val all = repo.getAll()
        assertEquals(1, all.size)
        assertEquals("Novo", all.single().name)
    }

    @Test
    fun valorSensivelNaoVaiParaOJsonMasVoltaPeloSecretStore() {
        repo.save(profile("a", token = "s3cret"))

        val raw = prefs.getString("program_profiles")!!
        assertFalse("s3cret" in raw)
        assertTrue("researcher" in raw)

        // Sem preencher segredos, o valor sensível fica vazio.
        assertEquals("", repo.getAll().single().headers.first { it.sensitive }.value)

        repo.setActive("a")
        val active = repo.getActive()!!
        assertEquals("s3cret", active.headers.first { it.sensitive }.value)
        assertEquals("researcher", active.headers.first { !it.sensitive }.value)
        assertEquals("s3cret", repo.withSecrets(repo.getAll().single()).headers.first { it.sensitive }.value)
    }

    @Test
    fun saveSubstituiSegredosAntigos() {
        repo.save(profile("a", token = "velho"))
        repo.save(profile("a").copy(headers = listOf(HttpHeader("Authorization", "", sensitive = true))))
        assertNull(secrets.read("a::authorization"))
        repo.save(profile("a", token = "novo"))
        assertEquals("novo", secrets.read("a::authorization"))
    }

    @Test
    fun deleteRemovePerfilESegredos() {
        repo.save(profile("a"))
        repo.save(profile("b"))
        repo.delete("a")
        assertEquals(listOf("b"), repo.getAll().map { it.id })
        assertNull(secrets.read("a::authorization"))
        assertEquals("s3cret", secrets.read("b::authorization"))
    }

    @Test
    fun deleteDoPerfilAtivoLimpaAtivo() {
        repo.save(profile("a"))
        repo.save(profile("b"))
        repo.setActive("a")
        repo.delete("b")
        assertEquals("a", repo.activeId())
        repo.delete("a")
        assertNull(repo.activeId())
        assertNull(repo.getActive())
    }

    @Test
    fun setActiveNullRemove() {
        repo.setActive("x")
        assertEquals("x", repo.activeId())
        repo.setActive(null)
        assertNull(repo.activeId())
    }

    @Test
    fun getActiveComIdInexistenteDevolveNull() {
        repo.setActive("fantasma")
        assertNull(repo.getActive())
    }

    @Test
    fun jsonCorrompidoDevolveListaVazia() {
        prefs.putString("program_profiles", "{não é json")
        assertTrue(repo.getAll().isEmpty())
    }
}
