package io.github.romulofer.inviscan.platform

import io.github.romulofer.inviscan.util.Abi

enum class Os { Linux, Macos, Windows, Android }

/** Ambiente em que o app roda: sistema, arquitetura e pastas conhecidas. */
interface PlatformEnv {
    val os: Os
    val abi: Abi

    /** Pasta Documentos do usuário (histórico e resultados). */
    val documentsDir: String

    /** Pasta de dados privados do app (binários baixados). */
    val supportDir: String

    val tempDir: String

    /** Pasta onde o app está instalado, se conhecida (binários e wordlists empacotados). */
    val executableDir: String?

    /** Diretório de trabalho (execução em desenvolvimento). */
    val workingDir: String

    /**
     * `nativeLibraryDir` do app Android, onde as ferramentas são empacotadas como
     * `lib<tool>.so`. É o único local executável no Android 10+: o storage
     * gravável do app tem `noexec`.
     */
    val androidNativeLibDir: String?
}

val PlatformEnv.isWindows: Boolean get() = os == Os.Windows
val PlatformEnv.isAndroid: Boolean get() = os == Os.Android

/** Une segmentos de caminho com `/` (aceito por todas as plataformas JVM). */
fun joinPath(first: String, vararg rest: String): String {
    var out = first
    for (r in rest) out = if (out.endsWith("/") || out.endsWith("\\")) out + r else "$out/$r"
    return out
}

fun baseName(path: String): String = path.substringAfterLast('/').substringAfterLast('\\')
