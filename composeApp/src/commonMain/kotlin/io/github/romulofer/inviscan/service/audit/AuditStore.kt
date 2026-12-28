package io.github.romulofer.inviscan.service.audit

import io.github.romulofer.inviscan.model.AuditFile
import io.github.romulofer.inviscan.model.AuditLink
import io.github.romulofer.inviscan.model.AuditRecord
import io.github.romulofer.inviscan.model.ScanRecord
import io.github.romulofer.inviscan.platform.FileSystem
import io.github.romulofer.inviscan.platform.joinPath
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Resultado de abrir um `audit.json` cujo sha256 já se conhece. */
sealed interface AuditRead {
    class Valid(val audit: AuditRecord) : AuditRead

    data object Missing : AuditRead

    /** O conteúdo não é o que foi gravado: nada nele merece confiança. */
    data object Altered : AuditRead

    /** Íntegro, mas gravado por uma versão mais nova do app. */
    data object Unsupported : AuditRead
}

/** Estado da ligação de um scan com os anteriores do mesmo domínio. */
sealed interface AuditChain {
    /** Todos os [previous] registros anteriores estão íntegros. */
    data class Intact(val previous: Int) : AuditChain

    /** O registro em [folder] mudou depois de gravado. */
    data class Altered(val folder: String) : AuditChain

    /** Não há como conferir de [folder] para trás: o registro sumiu ou é de outra versão do app. */
    data class Unverifiable(val folder: String) : AuditChain
}

/** O que mudou na pasta de um scan desde que ele terminou. */
data class AuditCheck(
    val files: Int,
    val altered: List<String>,
    val missing: List<String>,
    /** Arquivos que não existiam no fim do scan. Não invalidam os outros. */
    val added: List<String>,
    val chain: AuditChain,
) {
    val isAltered: Boolean get() = altered.isNotEmpty() || missing.isNotEmpty() || chain is AuditChain.Altered
    val isComplete: Boolean get() = !isAltered && chain is AuditChain.Intact
}

sealed interface AuditVerdict {
    class Checked(val check: AuditCheck) : AuditVerdict

    /** O próprio `audit.json` não pôde ser usado; [reason] nunca é [AuditRead.Valid]. */
    class Unusable(val reason: AuditRead) : AuditVerdict
}

/**
 * Grava e confere os registros de auditoria. Bloqueante.
 *
 * O sha256 de cada `audit.json` fica no histórico e no registro do scan seguinte
 * do mesmo domínio. Isso revela edições, mas não é uma assinatura: quem reescrever
 * a pasta, os scans seguintes e o histórico não é detectado.
 */
class AuditStore(private val fs: FileSystem) {
    /** Grava [audit] com os hashes dos arquivos de [scanDir] e devolve o sha256 do registro. */
    suspend fun save(scanDir: String, audit: AuditRecord): String {
        val files = filesOf(scanDir).map {
            currentCoroutineContext().ensureActive()
            AuditFile(it, fs.sha256(joinPath(scanDir, it)))
        }
        val path = joinPath(scanDir, FILE_NAME)
        fs.writeTextAtomic(path, json.encodeToString(audit.copy(files = files)))
        return fs.sha256(path)
    }

    /** Registro de [scan], ou `null` se o scan é anterior à auditoria. */
    fun read(scan: ScanRecord): AuditRead? {
        val sha256 = scan.auditSha256 ?: return null
        return read(scan.outputDir.orEmpty(), sha256)
    }

    /** Ligação para [scan], a guardar no próximo scan do mesmo domínio. */
    fun linkTo(scan: ScanRecord): AuditLink? {
        val sha256 = scan.auditSha256 ?: return null
        return AuditLink(scan.id, folderName(scan.outputDir ?: return null), sha256)
    }

    /** Confere os arquivos de [scan] e os registros anteriores, ou `null` se ele é anterior à auditoria. */
    suspend fun verify(scan: ScanRecord): AuditVerdict? {
        val read = read(scan) ?: return null
        val audit = (read as? AuditRead.Valid)?.audit ?: return AuditVerdict.Unusable(read)
        val dir = scan.outputDir.orEmpty()
        val present = filesOf(dir).toSet()
        val (kept, missing) = audit.files.partition { it.path in present }
        val altered = kept.filter {
            currentCoroutineContext().ensureActive()
            fs.sha256(joinPath(dir, it.path)) != it.sha256
        }
        return AuditVerdict.Checked(
            AuditCheck(
                files = audit.files.size,
                altered = altered.map { it.path },
                missing = missing.map { it.path },
                added = (present - audit.files.mapTo(hashSetOf()) { it.path }).sorted(),
                chain = verifyChain(dir, audit.previous),
            ),
        )
    }

    private suspend fun verifyChain(dir: String, first: AuditLink?): AuditChain {
        var link = first
        var count = 0
        while (link != null) {
            currentCoroutineContext().ensureActive()
            when (val read = read(joinPath(parentOf(dir), link.folder), link.sha256)) {
                is AuditRead.Valid -> link = read.audit.previous
                AuditRead.Altered -> return AuditChain.Altered(link.folder)
                AuditRead.Missing, AuditRead.Unsupported -> return AuditChain.Unverifiable(link.folder)
            }
            count++
        }
        return AuditChain.Intact(count)
    }

    private fun read(dir: String, sha256: String): AuditRead {
        val path = joinPath(dir, FILE_NAME)
        if (dir.isBlank() || !fs.isFile(path)) return AuditRead.Missing
        if (fs.sha256(path) != sha256) return AuditRead.Altered
        return try {
            val audit = json.decodeFromString<AuditRecord>(fs.readText(path))
            if (audit.formatVersion > AuditRecord.CURRENT_FORMAT) AuditRead.Unsupported else AuditRead.Valid(audit)
        } catch (_: SerializationException) {
            // O hash confere, então foi o app que gravou assim: só outra versão dele.
            AuditRead.Unsupported
        }
    }

    /** Caminhos relativos de todos os arquivos em [dir], menos o próprio registro. */
    private fun filesOf(dir: String): List<String> {
        fun walk(prefix: String): List<String> = fs.list(joinPath(dir, prefix).trimEnd('/')).flatMap { name ->
            val path = prefix + name
            if (fs.isDirectory(joinPath(dir, path))) walk("$path/") else listOf(path)
        }
        return walk("").filter { it != FILE_NAME }
    }

    private fun folderName(dir: String) = dir.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\')

    private fun parentOf(dir: String) = dir.trimEnd('/', '\\').dropLast(folderName(dir).length).trimEnd('/', '\\')

    private companion object {
        const val FILE_NAME = "audit.json"

        /** Grava também os valores padrão: sem a versão do formato no arquivo, a leitura suporia a atual. */
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }
    }
}
