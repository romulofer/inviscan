package io.github.romulofer.inviscan.service.candidates

import io.github.romulofer.inviscan.util.normalizeFoundHost

/** Nome que pode existir, montado a partir dos conhecidos. [pattern] é a forma dele, como `<name>-<env>`. */
data class Candidate(val host: String, val pattern: String)

/**
 * Gera nomes parecidos com os já conhecidos de um domínio.
 *
 * Cada host vira uma sequência de trechos (`api-dev-2` são `api`, `dev` e `2`), e cada
 * candidato troca **um** trecho: um ambiente por outro, uma região por outra, um número
 * por um vizinho ou uma palavra por outra já vista. Quanto mais hosts conhecidos diferem do
 * candidato em um só trecho, mais alto ele fica na lista. O resultado só depende da entrada,
 * não da ordem dela.
 */
class CandidateGenerator(private val domain: String, private val limit: Int = DEFAULT_LIMIT) {

    /** No máximo [limit] candidatos aceitos por [accepts], do mais ao menos provável, sem os [known]. */
    fun generate(known: Collection<String>, accepts: (String) -> Boolean = { true }): List<Candidate> {
        val hosts = known.mapNotNullTo(sortedSetOf()) { normalizeFoundHost(it, domain) }
        val names = hosts.filter { it != domain }.mapNotNull { parse(it.removeSuffix(".$domain")) }
        if (names.isEmpty()) return emptyList()

        val seen = hashMapOf<Kind, HashMap<String, Int>>()
        for (parts in names) {
            for (part in parts.distinctBy { it.text }) seen.getOrPut(part.kind) { hashMapOf() }.merge(part.text, 1)
        }
        val commonNames = seen[Kind.Name].orEmpty().entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(MAX_NAMES).map { it.key }
        val scores = hashMapOf<String, Int>()
        for (kind in Kind.entries) {
            val frames = framesOf(kind, names)
            for (frame in frames) {
                for (value in fillings(kind, frame, commonNames)) {
                    if (value in frame.values) continue
                    // Um ambiente ou uma região que o domínio já usa vale mais do que um só do vocabulário.
                    val bonus = if (kind == Kind.Name) 0 else VOCABULARY_BONUS + minOf(seen[kind]?.get(value) ?: 0, VOCABULARY_BONUS)
                    scores.merge(frame.prefix + value + frame.suffix, frame.values.size + bonus)
                }
            }
        }

        val patterns = names.groupingBy(::patternOf).eachCount()
        return scores.entries.asSequence()
            .map { (prefix, score) -> Scored("$prefix.$domain", score, parse(prefix)?.let(::patternOf).orEmpty()) }
            .sortedWith(compareByDescending<Scored> { it.score }.thenByDescending { patterns[it.pattern] ?: 0 }.thenBy { it.host })
            .filter { it.host !in hosts && normalizeFoundHost(it.host, domain) == it.host && accepts(it.host) }
            .take(limit)
            .map { Candidate(it.host, it.pattern) }
            .toList()
    }

    private class Scored(val host: String, val score: Int, val pattern: String)

    private enum class Kind(val placeholder: String) { Env("<env>"), Region("<region>"), Number("<n>"), Name("<name>") }

    /** [separator] vem antes do trecho; vazio entre letras e dígitos vizinhos. */
    private class Part(val separator: String, val text: String, val kind: Kind)

    /** Host com um trecho em branco, e os [values] já vistos no lugar dele. */
    private class Frame(val prefix: String, val suffix: String) {
        val values = sortedSetOf<String>()
    }

    /** Nulo para nomes com trechos demais: identificadores aleatórios não ensinam nada. */
    private fun parse(prefix: String): List<Part>? {
        val parts = partRegex.findAll(prefix).map { match ->
            val text = match.groupValues[2]
            Part(
                match.groupValues[1], text,
                when {
                    text[0].isDigit() -> Kind.Number
                    text in ENVIRONMENTS -> Kind.Env
                    text in REGIONS -> Kind.Region
                    else -> Kind.Name
                },
            )
        }.toList()
        return parts.takeIf { it.isNotEmpty() && it.size <= MAX_PARTS && prefix.length == it.sumOf { p -> p.separator.length + p.text.length } }
    }

    private fun patternOf(parts: List<Part>) = parts.joinToString("") { it.separator + it.kind.placeholder }

    /** Molduras com um trecho [kind] em branco, das mais às menos comuns. */
    private fun framesOf(kind: Kind, names: List<List<Part>>): List<Frame> {
        val frames = hashMapOf<Pair<String, String>, Frame>()
        for (parts in names) {
            for ((i, part) in parts.withIndex()) {
                if (part.kind != kind) continue
                val prefix = parts.take(i).joinToString("") { it.separator + it.text } + part.separator
                val suffix = parts.drop(i + 1).joinToString("") { it.separator + it.text }
                frames.getOrPut(prefix to suffix) { Frame(prefix, suffix) }.values += part.text
            }
        }
        return frames.values
            // Uma palavra vista uma única vez num lugar não indica que outras caibam ali.
            .filter { kind != Kind.Name || it.values.size > 1 }
            .sortedWith(compareByDescending<Frame> { it.values.size }.thenBy { it.prefix }.thenBy { it.suffix })
            .take(MAX_FRAMES)
    }

    private fun fillings(kind: Kind, frame: Frame, commonNames: List<String>): Collection<String> = when (kind) {
        Kind.Env -> ENVIRONMENTS
        Kind.Region -> REGIONS.filter { (it in DIRECTIONS) == (frame.values.first() in DIRECTIONS) }
        Kind.Number -> frame.values.flatMapTo(sortedSetOf(), ::neighbors)
        Kind.Name -> commonNames
    }

    /** Números próximos de [number], com a mesma quantidade de dígitos quando há zeros à esquerda. */
    private fun neighbors(number: String): List<String> {
        val value = number.toIntOrNull() ?: return emptyList()
        return (maxOf(0, value - 1)..value + NUMBERS_AHEAD).map { "$it".padStart(if (number[0] == '0') number.length else 1, '0') }
    }

    private fun MutableMap<String, Int>.merge(key: String, weight: Int) {
        put(key, (get(key) ?: 0) + weight)
    }

    companion object {
        const val DEFAULT_LIMIT = 5_000
        private const val MAX_PARTS = 8

        // Limitam o trabalho em domínios enormes: o que é comum aparece bem antes disso.
        private const val MAX_FRAMES = 1_000
        private const val MAX_NAMES = 200
        private const val NUMBERS_AHEAD = 3

        /** Vantagem de trocar ambiente, região ou número: rende mais do que combinar palavras soltas. */
        private const val VOCABULARY_BONUS = 10

        private val partRegex = Regex("""([._-]*)([a-z]+|\d+)""")

        private val ENVIRONMENTS = setOf(
            "dev", "develop", "development", "stg", "stage", "staging", "qa", "uat", "test", "tst", "testing", "hml", "hom", "homolog",
            "homologacao", "pre", "preprod", "prd", "prod", "production", "sandbox", "sbx", "demo", "beta", "canary", "preview", "int", "lab",
        )
        private val DIRECTIONS = setOf("east", "west", "north", "south", "central")
        private val REGIONS = setOf("us", "eu", "ap", "sa", "br", "ca", "uk", "de", "fr", "jp", "au", "sg") + DIRECTIONS
    }
}
