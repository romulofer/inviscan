package io.github.romulofer.inviscan.util

import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.model.HostAnnotation
import io.github.romulofer.inviscan.model.HostRecord
import io.github.romulofer.inviscan.model.ScanRecord
import io.github.romulofer.inviscan.i18n.presetName
import io.github.romulofer.inviscan.service.pipeline.StageTiming
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** Formatos de exportação. [suffix] encerra o nome do arquivo. */
enum class ExportFormat(val suffix: String) {
    /** Só os hosts dentro do escopo: a lista costuma alimentar outras ferramentas. */
    TxtHosts("_hosts.txt"),
    TxtUrls("_urls.txt"),
    Csv(".csv"),
    Json(".json"),
    Markdown(".md"),
}

/** Tudo o que uma exportação mostra de um scan. [hosts] pode ser só uma parte dos hosts dele. */
data class ScanReport(
    val record: ScanRecord,
    val hosts: List<HostRecord>,
    /** Favoritos e notas, indexados pelo host. */
    val annotations: Map<String, HostAnnotation> = emptyMap(),
    val timings: List<StageTiming> = emptyList(),
    val profile: AppliedProfile? = null,
    val skippedStages: List<String> = emptyList(),
    /** Quantos hosts o scan tem. Maior que [hosts] quando a exportação é filtrada. */
    val totalHosts: Int = hosts.size,
) {
    private val isFiltered get() = totalHosts > hosts.size

    /** Mascara [secrets] nos textos que vieram do alvo ou foram digitados pelo usuário. */
    fun redacted(secrets: List<String>): ScanReport {
        if (secrets.isEmpty()) return this
        fun clean(text: String) = redactSecrets(text, secrets)
        return copy(
            hosts = hosts.map { host ->
                host.copy(
                    probes = host.probes.map {
                        it.copy(
                            finalUrl = clean(it.finalUrl),
                            redirectTo = it.redirectTo?.let(::clean),
                            title = it.title?.let(::clean),
                            server = it.server?.let(::clean),
                            poweredBy = it.poweredBy?.let(::clean),
                            contentType = it.contentType?.let(::clean),
                            tech = it.tech.map(::clean),
                        )
                    },
                    extraTech = host.extraTech.map(::clean),
                    findings = host.findings.map { it.copy(evidence = clean(it.evidence)) },
                )
            },
            annotations = annotations.mapValues { (_, a) -> a.copy(note = clean(a.note)) },
        )
    }

    /** [strings] só afeta o Markdown; os demais formatos são lidos por programas. */
    fun export(format: ExportFormat, strings: Strings): String = when (format) {
        ExportFormat.TxtHosts -> hosts.filter { it.inScope }.joinToString("") { "${it.host}\n" }
        ExportFormat.TxtUrls -> activeUrls.joinToString("") { "$it\n" }
        ExportFormat.Csv -> toCsv()
        ExportFormat.Json -> toJson()
        ExportFormat.Markdown -> toMarkdown(strings)
    }

    private val activeUrls get() = hosts.flatMap { it.activeUrls }.sorted()

    private fun toCsv(): String {
        val header = listOf(
            "host", "in_scope", "active", "urls", "status", "title", "tech", "ips", "tags", "findings", "sources", "favorite", "note",
            "networks", "cert_subject", "cert_issuer", "cert_not_after", "cert_names", "last_resolved", "ports",
        )
        val rows = hosts.map { h ->
            val annotation = annotations[h.host]
            listOf(
                h.host, "${h.inScope}", "${h.isActive}", h.activeUrls.joined(), h.statuses.joined(), h.titles.joined(),
                h.tech.joined(), h.ips.joined(), h.tags.joined(),
                h.findings.map { "${it.severity.name.lowercase()} ${it.kind}: ${it.evidence}" }.joined(),
                h.sources.joined(), "${annotation?.favorite ?: false}", annotation?.note.orEmpty(),
                h.networks.map { it.label }.joined(), h.certificates.map { it.subject }.joined(), h.certificates.map { it.issuer }.joined(),
                h.certificates.map { it.notAfter.toString() }.joined(), h.certificates.flatMap { it.names }.distinct().joined(),
                h.lastResolved?.toString().orEmpty(), h.ports.joinToString("; "),
            )
        }
        // O BOM faz o Excel reconhecer UTF-8.
        return (listOf(header) + rows).joinToString("", prefix = "\uFEFF") { row -> row.joinToString(",", postfix = "\r\n", transform = ::csvCell) }
    }

    private fun toJson(): String {
        val json = buildJsonObject {
            put("domain", record.domain)
            put("preset", record.preset)
            put("started_at", record.startedAt.toString())
            put("finished_at", record.finishedAt?.toString())
            put("total_subdomains", hosts.size)
            if (isFiltered) put("filtered_from", totalHosts)
            putJsonArray("active_subdomains") { activeUrls.forEach { add(JsonPrimitive(it)) } }
            putJsonArray("juicy_targets") { identifyJuicyTargets(activeUrls).forEach { add(JsonPrimitive(it)) } }
            put("profile", profile?.let {
                buildJsonObject {
                    put("name", it.name)
                    putJsonArray("include") { it.include.forEach { rule -> add(JsonPrimitive(rule)) } }
                    putJsonArray("exclude") { it.exclude.forEach { rule -> add(JsonPrimitive(rule)) } }
                }
            } ?: JsonNull)
            put("hosts", Json.encodeToJsonElement(ListSerializer(HostRecord.serializer()), hosts))
            put("annotations", Json.encodeToJsonElement(ListSerializer(HostAnnotation.serializer()), hosts.mapNotNull { annotations[it.host] }))
        }
        return prettyJson.encodeToString(JsonObject.serializer(), json)
    }

    private fun toMarkdown(s: Strings): String = buildString {
        appendLine("# ${md(s.reportTitle(record.domain))}")

        fun section(title: String) {
            appendLine()
            appendLine("## ${md(title)}")
            appendLine()
        }

        fun fact(label: String, value: Any?) {
            if (value != null) appendLine("- **${md(label)}:** ${md(value.toString())}")
        }

        fun table(columns: List<String>, rows: List<List<String>>) {
            (listOf(columns, columns.map { null }) + rows).forEach { row ->
                appendLine(row.joinToString(" | ", "| ", " |") { cell -> cell?.let(::md) ?: "---" })
            }
        }

        section(s.reportSummarySection)
        if (isFiltered) {
            appendLine(md(s.reportFilteredNote(hosts.size, totalHosts)))
            appendLine()
        }
        fact(s.reportStarted, record.startedAt.display())
        fact(s.reportFinished, record.finishedAt?.display())
        fact(s.reportPreset, record.preset?.let { presetName(s, it) })
        fact(s.reportHosts, hosts.size)
        fact(s.reportActiveHosts, hosts.count { it.isActive })
        fact(s.reportFindingsSection, hosts.sumOf { it.findings.size })

        if (timings.isNotEmpty()) {
            section(s.stageTimingsSection)
            table(s.reportTimingColumns, timings.map { listOf(it.id.storedName, it.duration.display(), if (it.id.findsHosts) "${it.hostsAdded}" else "") })
        }

        section(s.reportScopeSection)
        if (profile == null) {
            appendLine(md(s.reportNoProfile))
        } else {
            fact(s.reportProgram, profile.name)
            fact(s.reportIncluded, profile.include.joinToString(", ").ifEmpty { "-" })
            fact(s.reportExcluded, profile.exclude.joinToString(", ").ifEmpty { "-" })
            fact(s.reportOutOfScopeHosts, hosts.count { !it.inScope })
        }
        if (skippedStages.isNotEmpty()) fact(s.reportSkippedStages, skippedStages.joinToString(", "))

        val live = hosts.filter { it.isActive }
        if (live.isNotEmpty()) {
            section(s.reportActiveHosts)
            table(
                s.reportHostColumns,
                live.map { listOf(it.host, it.activeUrls.joined(), it.statuses.joined(), it.titles.joined(), it.tech.joined(), it.ips.joined(), it.tags.joined()) },
            )
        }

        val findings = hosts.flatMap { h -> h.findings.map { h.host to it } }.sortedByDescending { (_, f) -> f.severity }
        if (findings.isNotEmpty()) {
            section(s.reportFindingsSection)
            table(s.reportFindingColumns, findings.map { (host, f) -> listOf(f.severity.name.lowercase(), host, f.kind, f.evidence, f.source) })
        }

        val notes = hosts.mapNotNull { annotations[it.host] }.filterNot { it.isEmpty }
        if (notes.isNotEmpty()) {
            section(s.reportNotesSection)
            for (a in notes) appendLine("- ${if (a.favorite) "★ " else ""}**${md(a.host)}**${if (a.note.isBlank()) "" else ": ${md(a.note)}"}")
        }
    }
}

private fun List<String>.joined() = joinToString("; ")

private val markdownSpecial = Regex("""[\\`*_{}\[\]<>#|!~&]""")
private val whitespace = Regex("""\s+""")

/**
 * Texto literal em Markdown, numa linha só. Títulos e cabeçalhos vêm do alvo:
 * sem isso, poderiam inserir links, imagens ou HTML no relatório.
 */
private fun md(text: String) = markdownSpecial.replace(whitespace.replace(text, " ").trim()) { "\\${it.value}" }
