package io.github.romulofer.inviscan.service.scan

import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.platform.FileSystem
import io.github.romulofer.inviscan.platform.KeyValueStore
import io.github.romulofer.inviscan.platform.PlatformEnv
import io.github.romulofer.inviscan.platform.ProcessRunner
import io.github.romulofer.inviscan.platform.joinPath
import io.github.romulofer.inviscan.util.Binaries
import io.github.romulofer.inviscan.util.ToolExtras
import io.github.romulofer.inviscan.util.tokenizeCommand
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

typealias LogSink = (String) -> Unit

const val DEFAULT_SUBFINDER_COMMAND = "subfinder -d DOMAIN -silent -all"
const val DEFAULT_ASSETFINDER_COMMAND = "assetfinder --subs-only DOMAIN"

/**
 * Placeholders `TARGETS` (arquivo de alvos) e `SCREENSHOTS` (diretório de
 * saída) são injetados em runtime: o app controla esses caminhos.
 */
const val DEFAULT_GOWITNESS_COMMAND = "gowitness scan file -f TARGETS --screenshot-path SCREENSHOTS --write-none"

private val urlWithoutPort = Regex("""^(https?)://(\[[^\]]*]|[^/?#:]+)(?=[/?#]|$)""", RegexOption.IGNORE_CASE)

/** [url] com a porta do esquema, se não traz nenhuma. Sem ela, o gowitness visita as portas 80 e 443 com os dois esquemas. */
internal fun withExplicitPort(url: String): String =
    urlWithoutPort.replace(url) { "${it.value}:${if (it.groupValues[1].equals("https", ignoreCase = true)) 443 else 80}" }

/** Chaves das preferências onde o usuário edita o comando de cada ferramenta. */
object CommandKeys {
    const val SUBFINDER = "subfinder_command"
    const val ASSETFINDER = "assetfinder_command"
    const val FFUF = "ffuf_command"
    const val GOWITNESS = "gowitness_command"
    const val CRTSH = "crtsh_command"

    /** Só a lista de portas: ver [naabuPorts]. */
    const val NAABU_PORTS = "naabu_ports"

    private val byStage = mapOf(
        ScanStage.Subfinder to SUBFINDER,
        ScanStage.Assetfinder to ASSETFINDER,
        ScanStage.Crtsh to CRTSH,
        ScanStage.Ffuf to FFUF,
        ScanStage.Gowitness to GOWITNESS,
        ScanStage.Naabu to NAABU_PORTS,
    )

    /** Comandos que o usuário trocou. As etapas ausentes usam o padrão do app. */
    fun customized(prefs: KeyValueStore): Map<ScanStage, String> =
        byStage.mapNotNull { (stage, key) -> prefs.getString(key)?.let { stage to it } }.toMap()
}

/**
 * Etapas que executam uma ferramenta externa. Cada comando vem das preferências
 * (editável nas Configurações), com `DOMAIN` substituído por um valor já
 * validado e executado sem shell.
 */
class SubprocessStages(
    private val env: PlatformEnv,
    private val fs: FileSystem,
    private val processes: ProcessRunner,
    private val prefs: KeyValueStore,
    private val binaries: Binaries,
) {
    /** Roda uma ferramenta que imprime um subdomínio por linha e acumula em [accumulator]. */
    private suspend fun runLineTool(
        defaultCommand: String,
        prefKey: String,
        toolName: String,
        domain: String,
        accumulator: MutableSet<String>,
        extras: ToolExtras,
        onRunning: (String) -> String,
        onError: (Int) -> String,
        onFailed: (Throwable) -> String,
        onLog: LogSink,
    ): Int {
        val saved = prefs.getString(prefKey) ?: defaultCommand
        val parts = tokenizeCommand(saved.replace("DOMAIN", domain))
        if (parts.isEmpty()) return 0

        val exec = binaries.resolveExec(parts.first(), toolName)
        val args = parts.drop(1) + extras.args
        onLog(onRunning(extras.redact("$exec ${args.joinToString(" ")}")))

        val initial = accumulator.size
        val stderr = StringBuilder()
        try {
            val code = processes.run(
                exec,
                args,
                onStdout = { line -> line.trim().takeIf { it.isNotEmpty() }?.let(accumulator::add) },
                onStderr = { stderr.appendLine(it) },
            )
            if (code != 0) {
                onLog(onError(code))
                stderr.toString().trim().takeIf { it.isNotEmpty() }?.let(onLog)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onLog(onFailed(e))
        }
        return accumulator.size - initial
    }

    suspend fun subfinder(
        domain: String,
        accumulator: MutableSet<String>,
        strings: Strings,
        extras: ToolExtras = ToolExtras.None,
        onLog: LogSink = {},
    ): Int = runLineTool(
        DEFAULT_SUBFINDER_COMMAND, CommandKeys.SUBFINDER, "subfinder", domain, accumulator, extras,
        strings::logSubfinderRunning, strings::logSubfinderError, strings::logSubfinderFailed, onLog,
    )

    suspend fun assetfinder(
        domain: String,
        accumulator: MutableSet<String>,
        strings: Strings,
        onLog: LogSink = {},
    ): Int = runLineTool(
        DEFAULT_ASSETFINDER_COMMAND, CommandKeys.ASSETFINDER, "assetfinder", domain, accumulator, ToolExtras.None,
        strings::logAssetfinderRunning, strings::logAssetfinderError, strings::logAssetfinderFailed, onLog,
    )

    /** Comando ffuf padrão; saída temporária em `ffuf_output.json`. */
    fun defaultFfufCommand(): String {
        val output = joinPath(env.tempDir, "ffuf_output.json")
        return "ffuf -w \"${defaultWordlistPath()}\" -u http://FUZZ.DOMAIN -mc 200 -of json -o \"$output\""
    }

    /** Wordlist empacotada ao lado do executável; senão a do projeto (execução em desenvolvimento). */
    fun defaultWordlistPath(): String {
        val inExec = env.executableDir?.let { joinPath(it, "wordlists", "ffuf", "wordlist.txt") }
        val inCwd = joinPath(env.workingDir, "appResources", "common", "wordlists", "ffuf", "wordlist.txt")
        return when {
            inExec != null && fs.exists(inExec) -> inExec
            fs.exists(inCwd) -> inCwd
            else -> inExec ?: inCwd
        }
    }

    suspend fun ffuf(
        domain: String,
        strings: Strings,
        extras: ToolExtras = ToolExtras.None,
        onLog: LogSink = {},
    ): Set<String> {
        val found = linkedSetOf<String>()

        val defaultOutput = joinPath(env.tempDir, "ffuf_output.json")
        val saved = prefs.getString(CommandKeys.FFUF) ?: defaultFfufCommand()
        val parts = tokenizeCommand(saved.replace("DOMAIN", domain))
        if (parts.isEmpty()) {
            onLog(strings.logFfufEmpty)
            return found
        }

        val exec = binaries.resolveExec(parts.first(), "ffuf")
        // Cabeçalhos e taxa do perfil entram como itens separados da lista, depois
        // de tokenizar o comando, então valores com espaços não quebram nem injetam opções.
        val args = (parts.drop(1) + extras.args).toMutableList()

        // Localiza o argumento -o para saber de onde ler o JSON.
        var outputPath: String? = null
        for (i in args.indices) {
            if (args[i] == "-o" && i + 1 < args.size) {
                outputPath = args[i + 1]
                break
            }
        }
        // Sem -o no comando, injeta um apontando para a pasta temporária.
        if (outputPath == null) {
            outputPath = defaultOutput
            args += listOf("-of", "json", "-o", outputPath)
        }

        onLog(strings.logFfufRunning(extras.redact("$exec ${args.joinToString(" ")}")))

        val stderr = StringBuilder()
        val code = try {
            processes.run(exec, args, onStderr = { stderr.appendLine(it) })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onLog(strings.logFfufStartFailed(e))
            return found
        }
        if (code != 0) {
            onLog(strings.logFfufError(code))
            stderr.toString().trim().takeIf { it.isNotEmpty() }?.let(onLog)
            return found
        }

        if (!fs.exists(outputPath)) {
            onLog(strings.logFfufOutputNotFound(outputPath))
            return found
        }

        try {
            val data = Json.parseToJsonElement(fs.readText(outputPath))
            val results = ((data as? JsonObject)?.get("results") as? JsonArray).orEmpty()
            val schemeRegex = Regex("^https?://", RegexOption.IGNORE_CASE)
            for (r in results) {
                val url = ((r as? JsonObject)?.get("url") as? JsonPrimitive)?.takeIf { it.isString }?.content ?: continue
                val host = url.replace(schemeRegex, "").substringBefore('/')
                if (host == domain || host.endsWith(".$domain")) found += host
            }
            onLog(strings.logFfufFound(found.size))
        } catch (e: Exception) {
            onLog(strings.logFfufJsonError(e))
        }

        // Limpa o arquivo temporário de saída.
        runCatching { if (fs.exists(outputPath)) fs.delete(outputPath) }
        return found
    }

    suspend fun httprobe(
        subdomains: Set<String>,
        strings: Strings,
        concurrency: Int? = null,
        onLog: LogSink = {},
        onStart: () -> Unit = {},
        onProgress: (current: Int, total: Int) -> Unit = { _, _ -> },
        onEnd: () -> Unit = {},
    ): Set<String> {
        val active = linkedSetOf<String>()
        val total = subdomains.size

        if (total == 0) {
            onLog(strings.logHttprobeNone)
            onStart()
            onProgress(0, 0)
            onEnd()
            return active
        }

        val exec = binaries.binPath("httprobe")
        onLog(strings.logHttprobeStarting(total))
        onStart()

        val stderr = StringBuilder()
        val code = try {
            processes.run(
                exec,
                if (concurrency == null) emptyList() else listOf("-c", "$concurrency"),
                stdin = subdomains.toList(),
                onStdinWritten = { onProgress(it, total) },
                onStdout = { line -> line.trim().takeIf { it.isNotEmpty() }?.let(active::add) },
                onStderr = { stderr.appendLine(it) },
            )
        } catch (e: CancellationException) {
            onEnd()
            throw e
        } catch (e: Exception) {
            onLog(strings.logHttprobeStartFailed(e))
            onEnd()
            return active
        }

        if (code == 0) {
            onLog(strings.logHttprobeDone(active.size, total))
        } else {
            onLog(strings.logHttprobeError(code))
            stderr.toString().trim().takeIf { it.isNotEmpty() }?.let(onLog)
        }
        onEnd()
        return active
    }

    suspend fun gowitness(
        activeSubdomains: List<String>,
        scanDirectory: String,
        strings: Strings,
        extras: ToolExtras = ToolExtras.None,
        onLog: LogSink = {},
    ) {
        if (activeSubdomains.isEmpty()) {
            onLog(strings.logGowitnessNone)
            return
        }

        val gowitnessDir = joinPath(scanDirectory, "gowitness")
        fs.mkdirs(gowitnessDir)

        val targetsFile = joinPath(scanDirectory, "gowitness_targets.txt")
        val saved = prefs.getString(CommandKeys.GOWITNESS) ?: DEFAULT_GOWITNESS_COMMAND
        val parts = tokenizeCommand(saved.replace("TARGETS", targetsFile).replace("SCREENSHOTS", gowitnessDir))
        // Com a porta na URL, o gowitness ignora as portas pedidas no comando: se o usuário escolheu alguma, vale a dele.
        val choosesPorts = parts.any { it.startsWith("-p") || it.startsWith("--port") }
        fs.writeText(targetsFile, (if (choosesPorts) activeSubdomains else activeSubdomains.map(::withExplicitPort)).joinToString("\n"))
        onLog(strings.logGowitnessTargetsSaved(targetsFile))

        if (parts.isEmpty()) {
            onLog(strings.logGowitnessFailed("empty command"))
            return
        }

        val exec = binaries.resolveExec(parts.first(), "gowitness")
        val args = parts.drop(1) + extras.args
        onLog(strings.logGowitnessRunning(extras.redact("$exec ${args.joinToString(" ")}")))

        val out = StringBuilder()
        val err = StringBuilder()
        try {
            val code = processes.run(
                exec,
                args,
                workingDir = scanDirectory,
                onStdout = { out.appendLine(it) },
                onStderr = { err.appendLine(it) },
            )
            if (code == 0) {
                onLog(strings.logGowitnessSuccess)
                out.toString().trim().takeIf { it.isNotEmpty() }?.let(onLog)
            } else {
                onLog(strings.logGowitnessError(code))
                err.toString().trim().takeIf { it.isNotEmpty() }?.let(onLog)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onLog(strings.logGowitnessFailed(e))
        }
    }
}
