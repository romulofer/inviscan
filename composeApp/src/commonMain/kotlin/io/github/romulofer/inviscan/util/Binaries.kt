package io.github.romulofer.inviscan.util

import io.github.romulofer.inviscan.platform.FileSystem
import io.github.romulofer.inviscan.platform.Os
import io.github.romulofer.inviscan.platform.PlatformEnv
import io.github.romulofer.inviscan.platform.isAndroid
import io.github.romulofer.inviscan.platform.isWindows
import io.github.romulofer.inviscan.platform.joinPath

/** Resolve o caminho dos executáveis das ferramentas. */
class Binaries(private val env: PlatformEnv, private val fs: FileSystem) {
    /** Diretório dos binários baixados em runtime. `null` quando ainda não definido. */
    var downloadedBinDir: String? = null

    private val platformDir: String
        get() = when (env.os) {
            Os.Windows -> "windows"
            Os.Macos -> "macos"
            else -> "linux"
        }

    private val ext: String get() = if (env.isWindows) ".exe" else ""

    /** Caminho da ferramenta empacotada como `lib<baseName>.so`, ou `null` se não existir / fora do Android. */
    fun androidBundledPath(baseName: String): String? {
        val dir = env.androidNativeLibDir ?: return null
        val path = joinPath(dir, "lib$baseName.so")
        return path.takeIf { fs.exists(it) }
    }

    /**
     * Caminho do executável de [baseName]. Ordem: nativeLibraryDir (Android),
     * binário baixado em runtime, binário empacotado e, por fim, o nome simples
     * para o sistema resolver pelo PATH.
     */
    fun binPath(baseName: String): String {
        // Scripts mantêm a extensão própria; executáveis recebem o sufixo da plataforma.
        val hasOwnExt = baseName.endsWith(".sh") || baseName.endsWith(".bat") || baseName.endsWith(".py")
        val fileName = if (hasOwnExt) baseName else "$baseName$ext"

        // Android: só executa a partir do nativeLibraryDir (lib<tool>.so).
        if (env.isAndroid) androidBundledPath(baseName)?.let { return it }

        // Prioridade máxima: binário baixado em runtime para a plataforma+arch atual.
        downloadedBinDir?.let { dir ->
            val downloaded = joinPath(dir, fileName)
            if (fs.exists(downloaded)) return downloaded
        }

        // Depois, o binário empacotado ao lado do executável (distribuição portátil).
        env.executableDir?.let { dir ->
            val bundled = joinPath(dir, "binaries", platformDir, fileName)
            if (fs.exists(bundled)) return bundled
        }

        // Depois, relativo ao diretório de trabalho (execução em desenvolvimento).
        val inCwd = joinPath(env.workingDir, "binaries", platformDir, fileName)
        if (fs.exists(inCwd)) return inCwd

        // Por último, o nome simples: o sistema resolve pelo PATH.
        return if (hasOwnExt) baseName else "$baseName$ext"
    }

    /**
     * Resolve o executável do primeiro token de um comando.
     *
     * Se o token contém [toolName] (ex.: `ffuf`, `ffuf.exe`), resolve via
     * [binPath] para preferir o binário baixado/empacotado; caso o usuário tenha
     * trocado o executável, usa o token como veio.
     */
    fun resolveExec(firstToken: String, toolName: String): String =
        if (toolName in firstToken.lowercase()) binPath(toolName) else firstToken
}
