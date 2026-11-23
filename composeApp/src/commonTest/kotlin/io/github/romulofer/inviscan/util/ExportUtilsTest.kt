package io.github.romulofer.inviscan.util

import io.github.romulofer.inviscan.support.FakeEnv
import io.github.romulofer.inviscan.support.FakeFileSystem
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ExportUtilsTest {
    private val time = TimeSource { LocalDateTime(2025, 3, 4, 5, 6, 7) }

    @Test
    fun savesLogsWithSafeDomainName() {
        val fs = FakeFileSystem()
        val path = saveLogsFile(fs, FakeEnv(), time, listOf("[+] a", "[-] b"), "ex ample/com")
        assertEquals("/docs/inviscan/logs/scan_logs_ex_ample_com_04032025_050607.txt", path)
        assertEquals("[+] a\n[-] b", fs.readText(path))
    }

    @Test
    fun nullDomainFallsBackToScan() {
        val path = saveLogsFile(FakeFileSystem(), FakeEnv(), time, listOf("x"), null)
        assertTrue(path.endsWith("scan_logs_scan_04032025_050607.txt"))
    }

    @Test
    fun resultsJsonShape() {
        val json = resultsJson(listOf("a.com", "b.com"), listOf("https://a.com"), listOf("admin.a.com"))
        assertEquals(
            "{\n  \"total_subdomains\": 2,\n  \"active_subdomains\": [\n    \"https://a.com\"\n  ],\n  \"juicy_targets\": [\n    \"admin.a.com\"\n  ]\n}",
            json,
        )
    }

    @Test
    fun exportsResultsFile() {
        val fs = FakeFileSystem()
        val path = exportResultsFile(fs, FakeEnv(), time, "{}")
        assertEquals("/docs/inviscan/scan_results_04032025_050607.json", path)
        assertEquals("{}", fs.readText(path))
    }
}
