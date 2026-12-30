package io.github.romulofer.inviscan.service.nuclei

/**
 * Decide quais templates oficiais do nuclei o app aceita rodar: só os que fazem requisições de
 * leitura (`GET`, `HEAD`, `OPTIONS`) ao próprio alvo e têm um assunto permitido. Um template com algo
 * que as regras não conhecem é recusado. Eles são copiados sem alteração: o nuclei confere a assinatura.
 */
object TemplateFilter {
    /** Aumente ao mudar qualquer regra, para que os templates sejam selecionados de novo. */
    const val VERSION = 1

    val allowedTags = setOf("tech", "exposure", "misconfig", "takeover")

    /** Exploração, força bruta, negação de serviço e tudo o que envia texto de ataque ou usa outro servidor. */
    private val blockedTags = setOf(
        "intrusive", "fuzz", "fuzzing", "dos", "bruteforce", "brute-force", "default-login", "rce", "sqli", "xss", "ssrf", "lfi", "xxe", "ssti",
        "injection", "oast", "oob", "file-upload", "fileupload", "headless", "code", "deserialization", "traversal", "redirect", "crlf",
        "creds-stuffing", "credential-stuffing", "self-contained", "osint", "token-spray", "auth-bypass", "race", "waf", "cve",
    )
    private val sections = setOf("id", "info", "http", "variables")
    private val methods = setOf("GET", "HEAD", "OPTIONS")

    /** Sem `raw`, `body`, `payloads` nem `attack`: não dá para saber ao certo o que eles enviam. */
    private val requestKeys = setOf(
        "method", "path", "headers", "matchers", "matchers-condition", "extractors", "redirects", "host-redirects", "max-redirects",
        "stop-at-first-match", "max-size", "cookie-reuse", "disable-cookie", "req-condition", "skip-variables-check", "iterate-all", "name", "id",
        "disable-path-automerge",
    )
    private val sectionLine = Regex("""^([a-z-]+):""")
    private val requestLine = Regex("""^(?: {2}- | {4})([a-z-]+):\s*(.*)$""")

    /** O alvo seguido de `/`, `?` ou nada: outra porta ou outro endereço não vale. */
    private val targetPath = Regex("""^ {6}- (["']?)\{\{(?:BaseURL|RootURL)\}\}(?:[/?].*)?$""")

    fun accepts(template: String): Boolean {
        // Servidor de terceiros que recebe conexões do alvo.
        if ("interactsh" in template) return false
        var section: String? = null
        var key: String? = null
        var tags = emptySet<String>()
        var signed = false
        var paths = 0
        for (line in template.lineSequence().map { it.removeSuffix("\r") }) {
            if (line.startsWith("# digest: ")) signed = true
            val text = line.trimStart(' ')
            if (text.isBlank() || text.startsWith('#')) continue
            val indent = line.length - text.length
            if (indent == 0) {
                section = sectionLine.find(line)?.groupValues?.get(1)?.takeIf { it in sections } ?: return false
                key = null
            } else if (section == "info" && line.startsWith("  tags:")) {
                tags = line.substringAfter(':').trim().trim('"', '\'').split(',').mapTo(hashSetOf()) { it.trim().lowercase() }
            } else if (section == "http" && indent <= 4) {
                val (name, value) = requestLine.find(line)?.destructured ?: return false
                if (name !in requestKeys) return false
                if (name == "method" && value.trim('"', '\'') !in methods) return false
                if (name == "path" && value.isNotEmpty()) return false
                key = name
            } else if (section == "http" && key == "path") {
                if (!isTargetPath(line)) return false
                paths++
            }
        }
        return signed && paths > 0 && tags.any { it in allowedTags } && tags.none { it in blockedTags }
    }

    private fun isTargetPath(line: String): Boolean {
        val quote = line.trimStart().removePrefix("- ").firstOrNull()?.takeIf { it == '"' || it == '\'' }
        return targetPath.matches(if (quote == null) line else line.trimEnd().removeSuffix("$quote"))
    }
}
