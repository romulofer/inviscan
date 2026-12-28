package io.github.romulofer.inviscan.repository

import io.github.romulofer.inviscan.platform.FileSystem
import io.github.romulofer.inviscan.platform.PlatformEnv
import io.github.romulofer.inviscan.platform.joinPath
import io.github.romulofer.inviscan.service.takeover.TakeoverRules

/** Regras de subdomínio abandonado: as do app ou as que o usuário importou. Bloqueante. */
class TakeoverRulesStore(env: PlatformEnv, private val fs: FileSystem) {
    private val path = joinPath(env.supportDir, "takeover_fingerprints.json")

    /** As importadas, se houver e ainda forem válidas; senão, as do app. */
    fun load(): TakeoverRules = imported() ?: TakeoverRules.bundled

    /** Passa a usar [json]. Lança [io.github.romulofer.inviscan.service.takeover.InvalidTakeoverRulesException] sem mudar nada. */
    fun import(json: String): TakeoverRules {
        TakeoverRules.parse(json)
        fs.writeTextAtomic(path, json)
        return load()
    }

    /** Volta às regras do app. */
    fun reset() {
        if (fs.isFile(path)) fs.delete(path)
    }

    private fun imported(): TakeoverRules? = try {
        if (fs.isFile(path)) TakeoverRules.parse(fs.readText(path), fs.sha256(path)) else null
    } catch (_: Exception) {
        // Um arquivo estragado não pode impedir o scan; as Configurações mostram qual versão vale.
        null
    }
}
