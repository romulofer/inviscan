package io.github.romulofer.inviscan.util

import io.github.romulofer.inviscan.model.HttpHeader
import io.github.romulofer.inviscan.model.ProgramPlatform

/**
 * Modelos de cabeçalho por plataforma.
 *
 * São apenas sugestões: o cabeçalho exigido varia por programa e deve ser
 * confirmado no brief. Plataformas sem modelo fixo devolvem lista vazia.
 */
fun headerTemplatesFor(platform: ProgramPlatform, username: String): List<HttpHeader> {
    val user = username.trim()
    return when (platform) {
        ProgramPlatform.HackerOne -> listOf(HttpHeader("X-HackerOne-Research", user))
        ProgramPlatform.Bugcrowd -> listOf(HttpHeader("X-Bug-Bounty", user))
        ProgramPlatform.Intigriti, ProgramPlatform.YesWeHack, ProgramPlatform.Other -> emptyList()
    }
}
