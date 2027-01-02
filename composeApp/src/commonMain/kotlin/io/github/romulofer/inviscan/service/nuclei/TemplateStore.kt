package io.github.romulofer.inviscan.service.nuclei

import io.github.romulofer.inviscan.platform.FileSystem
import io.github.romulofer.inviscan.platform.PlatformEnv
import io.github.romulofer.inviscan.platform.ToolPlatform
import io.github.romulofer.inviscan.platform.baseName
import io.github.romulofer.inviscan.platform.joinPath
import io.github.romulofer.inviscan.service.ChecksumMismatchException

/** Templates do nuclei: baixa a versão fixada e guarda só os que [TemplateFilter] aceita. */
class TemplateStore(
    env: PlatformEnv,
    private val fs: FileSystem,
    private val platform: ToolPlatform,
    private val sha256: String = SHA256,
) {
    private val root = joinPath(env.supportDir, "nuclei-templates")
    private val name = "$TAG-${TemplateFilter.VERSION}"
    private val dir = joinPath(root, name)

    /** Só existe com a seleção completa: uma queda no meio não deixa uma pasta pela metade em uso. */
    private val marker = joinPath(root, "$name.ready")

    /** Pasta dos templates. Baixa se preciso, avisando antes em [onDownload]. Lança se não conseguir. */
    suspend fun ensure(onDownload: (version: String) -> Unit = {}): String {
        if (fs.isFile(marker) && fs.isDirectory(dir)) return dir
        onDownload(TAG)
        val bytes = platform.download(URL, MAX_DOWNLOAD_BYTES, DOWNLOAD_TIMEOUT_MS) { _, _ -> }
        val actual = platform.sha256Hex(bytes)
        if (actual != sha256) throw ChecksumMismatchException("nuclei-templates", sha256, actual)

        // Inclusive as seleções de versões antigas.
        fs.delete(root)
        fs.mkdirs(dir)
        var kept = 0
        platform.unzip(bytes, { templatePath.matches(it) }) { path, content ->
            if (TemplateFilter.accepts(content.decodeToString())) {
                fs.writeBytes(joinPath(dir, baseName(path)), content)
                kept++
            }
        }
        check(kept > 0) { "nenhum template aceito" }
        fs.writeText(marker, "$kept")
        return dir
    }

    companion object {
        const val TAG = "v10.5.5"
        private const val URL = "https://github.com/projectdiscovery/nuclei-templates/archive/refs/tags/$TAG.zip"

        /** O GitHub gera este arquivo e não promete que ele nunca mude; se mudar, a etapa é pulada. */
        private const val SHA256 = "626b64bed58004ba2595e140a4aab5f27da2276177afd35382ecedfee2eaf342"
        private const val MAX_DOWNLOAD_BYTES = 64L * 1024 * 1024
        private const val DOWNLOAD_TIMEOUT_MS = 30L * 60 * 1000

        /** `nuclei-templates-10.5.5/http/.../nome.yaml`. O nome vira o do arquivo gravado. */
        private val templatePath = Regex("""[^/]+/http/(?:[^/]+/)*[A-Za-z0-9][A-Za-z0-9._-]*\.yaml""")
    }
}
