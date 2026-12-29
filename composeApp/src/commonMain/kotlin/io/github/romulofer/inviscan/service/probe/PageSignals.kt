package io.github.romulofer.inviscan.service.probe

/*
 * O que a página diz sobre o dono do site. O HTML vem do alvo: as expressões não podem ter
 * repetição sem limite dentro de outra.
 */

private const val MAX_IDS = 20

private val analyticsRegex = Regex(
    """(?<![\w-])(?:UA-\d{4,10}-\d{1,4}|G-[A-Z0-9]{10}|GTM-[A-Z0-9]{5,9}|AW-\d{8,12}|ca-pub-\d{10,20})(?![\w-])""",
)
private val pixelRegex = Regex("""fbq\(\s{0,5}['"]init['"]\s{0,5},\s{0,5}['"](\d{8,20})['"]""")

/**
 * Contas de medição e anúncios que a página usa: Google Analytics, Tag Manager, Ads, AdSense e o
 * pixel da Meta. De `UA-123456-7` fica só a conta (`UA-123456`): o resto muda de um site para outro.
 */
internal fun analyticsIds(html: String): List<String> {
    val google = analyticsRegex.findAll(html).map { if (it.value.startsWith("UA-")) it.value.substringBeforeLast('-') else it.value }
    val pixels = pixelRegex.findAll(html).map { "fb-${it.groupValues[1]}" }
    return (google + pixels).filterNot(::isPlaceholder).distinct().take(MAX_IDS).toList().sorted()
}

/** `G-XXXXXXXXXX` e `UA-000000` vêm de exemplos copiados e ligariam sites sem relação. */
private fun isPlaceholder(id: String): Boolean {
    val key = id.substringAfterLast('-')
    return key.toSet().size == 1 || "12345678901234567890".startsWith(key)
}

private val linkTag = Regex("""<link\s[^<>]{1,1000}>""", RegexOption.IGNORE_CASE)
private val iconRel = Regex("""\brel\s?=\s?["']?(?:shortcut\s)?icon(?![\w-])""", RegexOption.IGNORE_CASE)
private val hrefValue = Regex("""\bhref\s?=\s?(?:"([^"]+)"|'([^']+)'|([^\s"'>]+))""", RegexOption.IGNORE_CASE)

/** Endereço do primeiro `<link rel="icon">`, como escrito. Nulo sem um, ou se o ícone vem embutido na página. */
internal fun declaredIcon(html: String): String? = linkTag.findAll(html).map { it.value }
    .filter(iconRel::containsMatchIn)
    .mapNotNull { tag -> hrefValue.find(tag)?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() } }
    .firstOrNull()
    ?.replace("&amp;", "&")?.trim()
    ?.takeUnless { it.startsWith("data:", ignoreCase = true) }
