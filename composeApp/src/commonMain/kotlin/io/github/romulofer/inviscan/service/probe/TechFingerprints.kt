package io.github.romulofer.inviscan.service.probe

import io.github.romulofer.inviscan.platform.bundledText
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Sinais de uma tecnologia; basta um deles. Todos são expressões regulares, e o
 * primeiro grupo de qualquer uma, se houver, captura a versão. O corpo vem do
 * alvo: não use repetição sem limite, que deixaria uma página maliciosa travar o scan.
 */
@Serializable
class TechRule(
    val name: String,
    /** Por nome de cabeçalho, em minúsculas. Vazio aceita qualquer valor. */
    val headers: Map<String, String> = emptyMap(),
    val cookies: List<String> = emptyList(),
    /** Conteúdo de `<meta name="generator">`. */
    val generator: String? = null,
    /** Diferencia maiúsculas: assim a busca é várias vezes mais rápida. */
    val body: List<String> = emptyList(),
)

/** Reconhece tecnologias pela resposta HTTP. */
class TechFingerprints(rules: List<TechRule>) {
    private class Compiled(rule: TechRule) {
        val name = rule.name
        val headers = rule.headers.map { (header, pattern) -> header to Regex(pattern, RegexOption.IGNORE_CASE) }
        val cookies = rule.cookies.map { Regex(it, RegexOption.IGNORE_CASE) }
        val generator = rule.generator?.let { Regex(it, RegexOption.IGNORE_CASE) }
        val body = rule.body.map(::Regex)
    }

    private val rules = rules.map(::Compiled)

    /** Nomes encontrados, na ordem das regras, com a versão quando a resposta a informa (`nginx/1.25`). */
    fun detect(headers: Map<String, List<String>>, cookieNames: List<String> = emptyList(), html: String? = null): List<String> {
        val generators = html?.let(::generators).orEmpty()
        return rules.mapNotNull { rule ->
            val matches = rule.headers.flatMap { (name, regex) -> headers[name].orEmpty().mapNotNull(regex::find) } +
                rule.cookies.flatMap { cookieNames.mapNotNull(it::find) } +
                generators.mapNotNull { rule.generator?.find(it) } +
                rule.body.mapNotNull { regex -> html?.let(regex::find) }
            if (matches.isEmpty()) return@mapNotNull null
            val version = matches.firstNotNullOfOrNull { it.groupValues.getOrNull(1)?.trimEnd('.')?.ifEmpty { null } }
            if (version == null) rule.name else "${rule.name}/$version"
        }
    }

    private fun generators(html: String): List<String> = metaTag.findAll(html).map { it.value }
        .filter(generatorName::containsMatchIn)
        .mapNotNull { metaContent.find(it)?.groupValues?.get(1) }
        .toList()

    companion object {
        private val metaTag = Regex("<meta\\s[^<>]{1,500}>", RegexOption.IGNORE_CASE)
        private val generatorName = Regex("name=[\"']?generator\\b", RegexOption.IGNORE_CASE)
        private val metaContent = Regex("content=[\"']([^\"']+)", RegexOption.IGNORE_CASE)

        /** Regras que vêm com o app. */
        val bundled: TechFingerprints by lazy { TechFingerprints(parse(bundledText("fingerprints/tech.json"))) }

        fun parse(json: String): List<TechRule> = Json.decodeFromString(json)
    }
}
