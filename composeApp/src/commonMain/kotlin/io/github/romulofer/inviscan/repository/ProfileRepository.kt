package io.github.romulofer.inviscan.repository

import io.github.romulofer.inviscan.model.ProgramProfile
import io.github.romulofer.inviscan.platform.KeyValueStore
import kotlinx.serialization.json.Json

/**
 * Persiste os perfis de programa e o perfil ativo.
 *
 * O JSON em disco nunca contém valores sensíveis: eles ficam no
 * [SecretStore], apenas em memória.
 */
class ProfileRepository(
    private val prefs: KeyValueStore,
    private val secrets: SecretStore = InMemorySecretStore(),
) {
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

    private fun secretKey(profileId: String, headerName: String) =
        "$profileId::${headerName.trim().lowercase()}"

    fun getAll(): List<ProgramProfile> {
        val raw = prefs.getString(PROFILES_KEY)
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            json.decodeFromString<List<ProgramProfile>>(raw)
        } catch (_: Exception) {
            // Dado corrompido: não derruba o app, apenas começa sem perfis.
            emptyList()
        }
    }

    private fun saveAll(profiles: List<ProgramProfile>) =
        prefs.putString(PROFILES_KEY, json.encodeToString(profiles))

    /** Insere ou atualiza o perfil. Valores sensíveis vão para o [SecretStore]. */
    fun save(profile: ProgramProfile) {
        secrets.deleteWithPrefix("${profile.id}::")
        for (h in profile.headers) {
            if (h.sensitive && h.value.isNotEmpty()) secrets.write(secretKey(profile.id, h.name), h.value)
        }
        val all = getAll().toMutableList()
        val i = all.indexOfFirst { it.id == profile.id }
        if (i >= 0) all[i] = profile else all += profile
        saveAll(all)
    }

    fun delete(id: String) {
        secrets.deleteWithPrefix("$id::")
        saveAll(getAll().filterNot { it.id == id })
        if (activeId() == id) setActive(null)
    }

    fun activeId(): String? = prefs.getString(ACTIVE_KEY)

    fun setActive(id: String?) {
        if (id == null) prefs.remove(ACTIVE_KEY) else prefs.putString(ACTIVE_KEY, id)
    }

    /** Perfil ativo com os valores sensíveis da sessão preenchidos, ou `null`. */
    fun getActive(): ProgramProfile? = activeId()?.let(::getById)

    /** Perfil [id] com os valores sensíveis da sessão preenchidos, ou `null`. */
    fun getById(id: String): ProgramProfile? = getAll().firstOrNull { it.id == id }?.let(::withSecrets)

    /**
     * Preenche os valores sensíveis a partir da sessão. Cabeçalhos sensíveis
     * sem valor guardado ficam com valor vazio (e não são enviados).
     */
    fun withSecrets(profile: ProgramProfile): ProgramProfile = profile.copy(
        headers = profile.headers.map { h ->
            if (h.sensitive) h.copy(value = secrets.read(secretKey(profile.id, h.name)) ?: "") else h
        },
    )

    private companion object {
        const val PROFILES_KEY = "program_profiles"
        const val ACTIVE_KEY = "active_program_id"
    }
}
