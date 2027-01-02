package io.github.romulofer.inviscan.service

import io.github.romulofer.inviscan.model.AuditTool
import io.github.romulofer.inviscan.platform.FileSystem
import io.github.romulofer.inviscan.platform.PlatformEnv
import io.github.romulofer.inviscan.platform.ToolPlatform
import io.github.romulofer.inviscan.platform.isAndroid
import io.github.romulofer.inviscan.platform.isWindows
import io.github.romulofer.inviscan.platform.joinPath
import io.github.romulofer.inviscan.util.Abi
import io.github.romulofer.inviscan.util.Binaries
import io.github.romulofer.inviscan.util.ToolAsset
import io.github.romulofer.inviscan.util.androidUnsupportedTools
import io.github.romulofer.inviscan.util.toolManifest
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Lançada quando o sha256 do asset baixado não confere. */
class ChecksumMismatchException(val tool: String, val expected: String, val actual: String) :
    Exception("Checksum inválido para $tool: esperado $expected, obtido $actual")

/** Lançada quando não há asset para a plataforma+arquitetura atual. */
class UnsupportedPlatformException(val tool: String, val abi: Abi) :
    Exception("Ferramenta $tool indisponível para $abi")

/** Versão de um binário instalado e o hash que ele tinha ao ser instalado. */
@Serializable
private data class InstalledVersion(val version: String, val sha256: String)

/**
 * Garante que os binários das ferramentas estejam instalados no disco,
 * baixando-os das releases fixadas no [toolManifest].
 */
class ToolInstaller(
    private val env: PlatformEnv,
    private val fs: FileSystem,
    private val platform: ToolPlatform,
    private val binaries: Binaries,
    private val binDirOverride: String? = null,
) {
    /** Nome do arquivo do binário instalado (com `.exe` no Windows). */
    private fun installedName(tool: String) = if (env.isWindows) "$tool.exe" else tool

    /** Diretório onde os binários ficam, por Abi. */
    fun binDir(): String {
        binDirOverride?.let { return it }
        val dir = joinPath(env.supportDir, "binaries", env.abi.toString())
        if (!fs.exists(dir)) fs.mkdirs(dir)
        return dir
    }

    /**
     * Path do binário se já instalado, senão `null`. No Android, as ferramentas
     * vêm empacotadas no APK (nativeLibraryDir); não há download.
     */
    fun resolve(tool: String): String? {
        if (env.isAndroid) return binaries.androidBundledPath(tool)
        val path = joinPath(binDir(), installedName(tool))
        return path.takeIf { fs.exists(it) }
    }

    /**
     * Ferramentas do manifesto ainda não instaladas. No Android só considera as
     * empacotáveis: [androidUnsupportedTools] (ex.: gowitness) são ignoradas.
     */
    fun missing(): List<String> = toolManifest.keys.filter { tool ->
        !(env.isAndroid && tool in androidUnsupportedTools) && resolve(tool) == null
    }

    /** Baixa e instala [tool]. Lança em erro de rede, checksum ou plataforma. */
    suspend fun install(tool: String, onProgress: (received: Long, total: Long) -> Unit = { _, _ -> }): String {
        val spec = requireNotNull(toolManifest[tool]) { "Ferramenta desconhecida: $tool" }
        val asset = spec.assetForAbi(env.abi) ?: throw UnsupportedPlatformException(tool, env.abi)
        val bytes = platform.download(spec.downloadUrl(asset), MAX_DOWNLOAD_BYTES, DOWNLOAD_TIMEOUT_MS, onProgress)
        return installFromBytes(tool, asset, bytes)
    }

    /**
     * Instala [tool] a partir de bytes já em memória. Verifica sha256, extrai
     * conforme [ToolAsset.type], grava o binário e marca executável.
     *
     * Separado de [install] para ser testável sem rede.
     */
    fun installFromBytes(tool: String, asset: ToolAsset, bytes: ByteArray): String {
        val actual = platform.sha256Hex(bytes)
        if (actual != asset.sha256) throw ChecksumMismatchException(tool, asset.sha256, actual)

        val binary = platform.extract(asset.type, bytes, asset.pathInArchive)
        val dest = joinPath(binDir(), installedName(tool))
        fs.writeBytes(dest, binary)
        fs.setExecutable(dest)
        rememberVersion(tool, asset, dest)
        return dest
    }

    /** Guarda de qual versão veio o binário em [path]: nem toda ferramenta sabe informar a própria. */
    private fun rememberVersion(tool: String, asset: ToolAsset, path: String) {
        val version = asset.tag ?: toolManifest[tool]?.tag ?: return
        try {
            val all = installedVersions() + (tool to InstalledVersion(version, fs.sha256(path)))
            fs.writeTextAtomic(versionsFile(), Json.encodeToString(all))
        } catch (_: Exception) {
            // Só informativo: sem isso a auditoria registra o hash, sem a versão.
        }
    }

    private fun versionsFile() = joinPath(binDir(), "versions.json")

    private fun installedVersions(): Map<String, InstalledVersion> {
        val path = versionsFile()
        if (!fs.isFile(path)) return emptyMap()
        return try {
            Json.decodeFromString(fs.readText(path))
        } catch (_: SerializationException) {
            emptyMap()
        }
    }

    /**
     * Identifica o executável [exec] de [tool]. A versão só é informada se o conteúdo
     * é o que o app instalou: um binário trocado à mão fica com versão nula.
     */
    fun identify(tool: String, exec: String): AuditTool {
        if (!fs.isFile(exec)) return AuditTool(tool)
        val sha256 = fs.sha256(exec)
        return AuditTool(tool, installedVersions()[tool]?.takeIf { it.sha256 == sha256 }?.version, sha256)
    }

    /**
     * O que o próximo scan usaria no lugar de [exec], o executável de um scan passado.
     * Uma ferramenta ausente conta como a versão fixada no manifesto, que o scan baixa.
     */
    fun current(tool: String, exec: String): AuditTool {
        val now = binaries.resolveExec(exec, tool)
        if (!fs.isFile(now) && !env.isAndroid) return AuditTool(tool, toolManifest[tool]?.tag)
        return identify(tool, now)
    }

    /** Instala todas as ferramentas faltantes. Retorna erros por ferramenta. */
    suspend fun installMissing(
        only: Set<String>? = null,
        onProgress: (tool: String, received: Long, total: Long) -> Unit = { _, _, _ -> },
    ): Map<String, Throwable> {
        val errors = mutableMapOf<String, Throwable>()
        for (tool in missing()) {
            if (only != null && tool !in only) continue
            try {
                install(tool) { r, t -> onProgress(tool, r, t) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                errors[tool] = e
            }
        }
        return errors
    }

    /**
     * Re-baixa todas as ferramentas (item "Ferramentas" das Configurações). No
     * Android não há o que baixar: as ferramentas vêm empacotadas no APK.
     */
    suspend fun installAll(
        onProgress: (tool: String, received: Long, total: Long) -> Unit = { _, _, _ -> },
    ): Map<String, Throwable> {
        if (env.isAndroid) return emptyMap()
        val errors = mutableMapOf<String, Throwable>()
        for (tool in toolManifest.keys) {
            try {
                install(tool) { r, t -> onProgress(tool, r, t) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                errors[tool] = e
            }
        }
        return errors
    }

    /** Injeta o diretório resolvido em [Binaries] (chamar no startup). */
    fun registerBinDir() {
        binaries.downloadedBinDir = binDir()
    }

    private companion object {
        /** Teto de tamanho do download. Protege contra respostas gigantes (o corpo é acumulado em memória). */
        const val MAX_DOWNLOAD_BYTES = 256L * 1024 * 1024

        /** Tempo máximo total para baixar um asset. Uma conexão parada cai antes, pelo limite de cada leitura. */
        const val DOWNLOAD_TIMEOUT_MS = 30L * 60 * 1000
    }
}
