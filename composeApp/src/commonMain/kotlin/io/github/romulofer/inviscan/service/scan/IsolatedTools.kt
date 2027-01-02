package io.github.romulofer.inviscan.service.scan

import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.platform.FileSystem
import io.github.romulofer.inviscan.platform.KeyValueStore
import io.github.romulofer.inviscan.platform.PlatformEnv
import io.github.romulofer.inviscan.platform.ProcessRunner
import io.github.romulofer.inviscan.platform.joinPath
import io.github.romulofer.inviscan.service.nuclei.TemplateStore
import io.github.romulofer.inviscan.service.probe.ProbeResult
import io.github.romulofer.inviscan.util.Binaries
import io.github.romulofer.inviscan.util.DEFAULT_NAABU_PORTS
import io.github.romulofer.inviscan.util.ToolExtras
import io.github.romulofer.inviscan.util.normalizePorts
import kotlinx.coroutines.CancellationException

/** Portas que o naabu varre: as das Configurações, se válidas, ou as do app. */
fun naabuPorts(prefs: KeyValueStore): String = prefs.getString(CommandKeys.NAABU_PORTS)?.let(::normalizePorts) ?: DEFAULT_NAABU_PORTS

/**
 * naabu, httpx, nuclei e o ffuf que procura sites sem DNS. Os comandos não são editáveis: deles dependem o escopo, os limites e a
 * segurança. Todos leem configurações da pasta pessoal, que poderiam mudar o que é enviado e a
 * quem, então rodam com uma pasta do app no lugar. O binário é sempre o do app: há outro programa
 * chamado `httpx`, e versões diferentes podem não ter as mesmas opções.
 *
 * O httpx e o nuclei resolvem nomes por conta própria, e recebem [dohEndpoint]: o servidor DNS
 * escolhido nas Configurações, ou `null` se ele não responde.
 *
 * Devolvem `null` se a ferramenta não rodou até o fim.
 */
class IsolatedTools(
    env: PlatformEnv,
    private val fs: FileSystem,
    private val processes: ProcessRunner,
    private val prefs: KeyValueStore,
    private val binaries: Binaries,
    private val templates: TemplateStore,
    private val dohEndpoint: suspend () -> String? = { null },
) {
    private val home = joinPath(env.supportDir, "tool-home")
    private val environment = mapOf(
        "HOME" to home,
        "USERPROFILE" to home,
        "XDG_CONFIG_HOME" to joinPath(home, ".config"),
        "XDG_CACHE_HOME" to joinPath(home, ".cache"),
        "XDG_DATA_HOME" to joinPath(home, ".local", "share"),
        "APPDATA" to joinPath(home, "AppData", "Roaming"),
        "LOCALAPPDATA" to joinPath(home, "AppData", "Local"),
    )
    private val resolvers = joinPath(home, RESOLVERS_FILE)

    /** Onde as ferramentas guardam configurações no Linux e no Android, no Windows e no macOS. */
    private val configDirs = listOf(
        joinPath(home, ".config"),
        joinPath(home, "AppData", "Roaming"),
        joinPath(home, "Library", "Application Support"),
    )

    /** Procura portas abertas nos IPs [addresses], por conexão TCP comum. */
    suspend fun naabu(addresses: List<String>, strings: Strings, extras: ToolExtras, onLog: LogSink): ToolOutput<OpenPort>? =
        // Os endereços de CDN só têm as portas 80 e 443 testadas: as demais são da CDN, não do alvo.
        run("naabu", addresses, listOf("-p", naabuPorts(prefs), "-s", "c", "-ec", "-json"), strings, extras, onLog)
            ?.let { parseNaabu(it, extras.secrets) }

    /** Visita [targets]: URLs, ou `host:porta` para descobrir o esquema. Não segue redirecionamentos. */
    suspend fun httpx(targets: List<String>, strings: Strings, extras: ToolExtras, onLog: LogSink): ToolOutput<ProbeResult>? =
        run("httpx", targets, listOf("-json", "-sc", "-title", "-server", "-ct", "-td", "-ob", "-timeout", "8"), strings, extras, onLog, resolvesNames = true)
            ?.let { parseHttpx(it, extras.secrets) }

    /** Roda em [urls] os templates que o app aceita. Não segue redirecionamentos nem usa servidores de terceiros. */
    suspend fun nuclei(urls: List<String>, strings: Strings, extras: ToolExtras, onLog: LogSink): ToolOutput<NucleiResult>? {
        if (binaries.ownPath("nuclei") == null) {
            onLog(strings.logToolNotInstalled("nuclei"))
            return null
        }
        val dir = try {
            templates.ensure { onLog(strings.logNucleiTemplates(it)) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onLog(strings.logNucleiTemplatesFailed(e))
            return null
        }
        // `-dut` recusa templates sem a assinatura oficial, inclusive os alterados depois de baixados.
        val args = listOf("-t", dir, "-pt", "http", "-dut", "-ni", "-dr", "-jsonl", "-or", "-ot", "-timeout", "8", "-retries", "0")
        return run("nuclei", urls, args, strings, extras, onLog, resolvesNames = true)?.let { parseNuclei(it, extras.secrets) }
    }

    /**
     * Pede a cada uma das [urls], que são endereços IP, os sites [names], subdomínios de [domain], pelo cabeçalho `Host`.
     * Devolve os que respondem diferente de um nome inexistente, com as URLs onde cada um respondeu.
     */
    suspend fun virtualHosts(
        urls: List<String>, names: List<String>, domain: String, strings: Strings, extras: ToolExtras, onLog: LogSink,
    ): Map<String, List<String>>? {
        val exec = binaries.ownPath("ffuf")
        if (exec == null) {
            onLog(strings.logToolNotInstalled("ffuf"))
            return null
        }
        val wanted = names.toSet()
        val list = joinPath(home, VHOSTS_FILE)
        val found = linkedMapOf<String, MutableList<String>>()
        var completed = 0
        try {
            configDirs.forEach(fs::delete)
            fs.mkdirs(home)
            fs.writeText(list, names.joinToString("\n", postfix = "\n") { it.removeSuffix(".$domain") })
            for (url in urls) {
                // O `Host` vem depois dos cabeçalhos do perfil: entre repetidos, vale o último.
                // `-ac` descobre o que o servidor responde a nomes aleatórios, e `-se` desiste de quem não responde.
                val args = listOf("-w", VHOSTS_FILE, "-u", url, "-sni", domain) + extras.args +
                    listOf("-H", "Host: FUZZ.$domain", "-mc", "200-299,401,403", "-ac", "-se", "-timeout", "8", "-json", "-s", "-noninteractive")
                onLog(strings.logToolRunning("ffuf", extras.redact("$exec ${args.joinToString(" ")}")))
                val out = mutableListOf<String>()
                val err = mutableListOf<String>()
                val code = processes.run(exec, args, workingDir = home, environment = environment, onStdout = out::add, onStderr = err::add)
                if (code != 0) {
                    onLog(strings.logToolError("ffuf", code))
                    err.takeLast(MAX_ERROR_LINES).joinToString("\n").trim().takeIf { it.isNotEmpty() }?.let { onLog(extras.redact(it)) }
                    continue
                }
                completed++
                val hits = parseVirtualHosts(out).filter { it in wanted }
                // Respostas que mudam a cada pedido enganam o `-ac`: um servidor não tem tantos sites esquecidos.
                if (hits.size > MAX_VHOSTS) onLog(strings.logVirtualHostsNoisy(url, hits.size))
                else for (host in hits) found.getOrPut(host) { mutableListOf() } += url
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onLog(strings.logToolFailed("ffuf", extras.redact("$e")))
        } finally {
            runCatching { fs.delete(list) }
            // O ffuf guarda um histórico dos comandos, com os cabeçalhos do perfil.
            for (dir in configDirs) runCatching { fs.delete(dir) }
        }
        return found.takeIf { completed > 0 }
    }

    /** Linhas da saída padrão, ou `null` se a ferramenta não existe ou falhou. */
    private suspend fun run(
        tool: String, targets: List<String>, args: List<String>, strings: Strings, extras: ToolExtras, onLog: LogSink,
        resolvesNames: Boolean = false,
    ): List<String>? {
        val exec = binaries.ownPath(tool)
        if (exec == null) {
            onLog(strings.logToolNotInstalled(tool))
            return null
        }
        val list = joinPath(home, "$tool-targets.txt")
        val out = mutableListOf<String>()
        val err = mutableListOf<String>()
        return try {
            // O que a ferramenta gravou antes também não pode mudar o próximo scan.
            configDirs.forEach(fs::delete)
            fs.mkdirs(home)
            fs.writeText(list, targets.joinToString("\n", postfix = "\n"))
            val doh = if (resolvesNames) dohEndpoint() else null
            if (resolvesNames && doh == null) onLog(strings.logToolOwnDns(tool))
            if (doh != null) fs.writeText(resolvers, "doh:$doh:get\n")
            // Só o nome do arquivo, relativo à pasta de trabalho: o httpx passa o valor de `-r` para minúsculas.
            val dns = if (doh != null) listOf("-r", RESOLVERS_FILE) else emptyList()
            // O nuclei soma os servidores do sistema aos de `-r`, a não ser que não encontre a lista deles.
            val env = if (doh != null) environment + ("RESOLVERS_PATH" to joinPath(home, "no-system-resolvers")) else environment
            val all = listOf("-l", list) + args + dns + listOf("-silent", "-no-stdin", "-duc", "-nc") + extras.args
            onLog(strings.logToolRunning(tool, extras.redact("$exec ${all.joinToString(" ")}")))
            val code = processes.run(exec, all, workingDir = home, environment = env, onStdout = out::add, onStderr = err::add)
            if (code == 0) return out
            onLog(strings.logToolError(tool, code))
            err.takeLast(MAX_ERROR_LINES).joinToString("\n").trim().takeIf { it.isNotEmpty() }?.let { onLog(extras.redact(it)) }
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onLog(strings.logToolFailed(tool, extras.redact("$e")))
            null
        } finally {
            runCatching { fs.delete(list) }
            runCatching { fs.delete(resolvers) }
        }
    }

    private companion object {
        const val MAX_ERROR_LINES = 10
        const val MAX_VHOSTS = 50
        const val VHOSTS_FILE = "vhosts.txt"
        const val RESOLVERS_FILE = "resolvers.txt"
    }
}
