package io.github.romulofer.inviscan.util

import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.i18n.StringsEn
import io.github.romulofer.inviscan.i18n.StringsPt
import io.github.romulofer.inviscan.model.DnsInfo
import io.github.romulofer.inviscan.model.Finding
import io.github.romulofer.inviscan.model.HostAnnotation
import io.github.romulofer.inviscan.model.HostRecord
import io.github.romulofer.inviscan.model.NetworkInfo
import io.github.romulofer.inviscan.model.ScanRecord
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.model.Severity
import io.github.romulofer.inviscan.service.pipeline.StageTiming
import io.github.romulofer.inviscan.service.probe.ProbeResult
import io.github.romulofer.inviscan.support.certificate
import kotlinx.datetime.LocalDateTime
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Fixa cada formato de exportação. Mudança intencional: rode com
 * `UPDATE_GOLDEN=1` e revise o diff de `golden/export/`.
 */
class ScanReportGoldenTest {
    private val start = LocalDateTime(2026, 1, 2, 3, 4, 0)
    private val end = LocalDateTime(2026, 1, 2, 3, 9, 5)

    private val full = ScanReport(
        record = ScanRecord("id", "example.com", start, end, 4, outputDir = "/out", preset = "complete"),
        hosts = listOf(
            HostRecord(
                "admin.example.com", listOf("subfinder", "crtsh"),
                dns = DnsInfo(resolves = true, a = listOf("203.0.113.5"), aaaa = listOf("2001:db8::5")),
                networks = listOf(NetworkInfo(64500, "TEST-NET - Test, US")),
                activeUrls = listOf("https://admin.example.com", "http://admin.example.com"),
                probes = listOf(
                    // O título é controlado pelo alvo: tenta virar fórmula, imagem e coluna.
                    ProbeResult("admin.example.com", "https://admin.example.com", 200, "https://admin.example.com/", title = "=cmd|'x'!A1, ![i](http://evil.test/p.png)\n<b>\"oi\"</b>", server = "nginx", tech = listOf("nginx/1.25", "WordPress/6.4"), certificate = certificate("admin.example.com")),
                    ProbeResult("admin.example.com", "http://admin.example.com", 301, "https://admin.example.com/", server = "nginx", poweredBy = "PHP/8"),
                ),
                findings = listOf(
                    Finding("exposure", Severity.Low, "/.git/HEAD", "exposure"),
                    Finding("takeover", Severity.High, "CNAME sem dono", "takeover"),
                ),
                tags = listOf("juicy"),
                ports = listOf(80, 443, 8443),
                extraTech = listOf("Nginx/1.25", "jQuery"),
            ),
            HostRecord("quieto.example.com", listOf("crtsh")),
            HostRecord("www.example.com", activeUrls = listOf("https://www.example.com")),
            HostRecord("x.other.com", inScope = false),
        ),
        annotations = mapOf(
            "admin.example.com" to HostAnnotation("example.com", "admin.example.com", favorite = true, note = "Painel, ver | depois\nção"),
            "sumiu.example.com" to HostAnnotation("example.com", "sumiu.example.com", note = "de outro scan"),
        ),
        timings = listOf(StageTiming(ScanStage.Subfinder, start, end, 3), StageTiming(ScanStage.Httprobe, end, end)),
        profile = AppliedProfile("Prog_A", listOf("*.example.com"), listOf("old.example.com")),
        skippedStages = listOf("ffuf"),
    )

    private fun check(name: String, actual: String) {
        if (System.getenv("UPDATE_GOLDEN") == "1") {
            File("src/commonTest/resources/golden/export/$name").apply { parentFile.mkdirs() }.writeText(actual)
            return
        }
        assertEquals(javaClass.getResource("/golden/export/$name")!!.readText(), actual)
    }

    private fun check(name: String, format: ExportFormat, strings: Strings = StringsPt) = check(name, full.export(format, strings))

    @Test
    fun txt() {
        check("hosts.txt", ExportFormat.TxtHosts)
        check("urls.txt", ExportFormat.TxtUrls)
    }

    @Test
    fun csv() {
        check("scan.csv", ExportFormat.Csv)
        val rows = parseCsv(full.export(ExportFormat.Csv, StringsPt))
        assertEquals(listOf(20), rows.map { it.size }.distinct())
        assertEquals(5, rows.size)
    }

    @Test
    fun json() = check("scan.json", ExportFormat.Json)

    @Test
    fun markdown() {
        check("scan_pt.md", ExportFormat.Markdown)
        check("scan_en.md", ExportFormat.Markdown, StringsEn)
    }

    @Test
    fun relatorioDeScanVazioSemPerfil() =
        check("vazio.md", ScanReport(ScanRecord("id", "example.com", start), emptyList()).export(ExportFormat.Markdown, StringsPt))

    @Test
    fun exportacaoFiltradaDizQueEParcial() {
        val partial = full.copy(hosts = full.hosts.take(1), totalHosts = 4)
        assertTrue(StringsPt.reportFilteredNote(1, 4) in partial.export(ExportFormat.Markdown, StringsPt))
        assertTrue("\"filtered_from\": 4" in partial.export(ExportFormat.Json, StringsPt))
    }

    @Test
    fun mascaraSegredosEmTodosOsFormatos() {
        val secret = "tok-123"
        val host = full.hosts[0].let { h ->
            h.copy(
                probes = h.probes.map { it.copy(finalUrl = "https://a/?t=$secret", title = secret, server = secret, poweredBy = secret, contentType = secret, tech = listOf(secret)) },
                extraTech = listOf(secret),
                findings = h.findings.map { it.copy(evidence = "achou $secret") },
            )
        }
        val report = full.copy(hosts = listOf(host), annotations = mapOf(host.host to HostAnnotation("example.com", host.host, note = "usa $secret")))
        for (format in ExportFormat.entries) assertFalse(secret in report.redacted(listOf(secret)).export(format, StringsPt), format.name)
        assertTrue(secret in report.export(ExportFormat.Json, StringsPt))
    }
}
