package io.github.romulofer.inviscan.ui

import io.github.romulofer.inviscan.model.ScanRecord
import io.github.romulofer.inviscan.support.FakeFileSystem
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ScanDetailArtifactsTest {
    private fun record(dir: String?) = ScanRecord("1", "example.com", LocalDateTime(2025, 1, 1, 0, 0), outputDir = dir)

    @Test
    fun nullOrMissingOutputDirGivesEmpty() {
        val fs = FakeFileSystem()
        assertTrue(loadScanArtifacts(fs, record(null)).isEmpty)
        assertTrue(loadScanArtifacts(fs, record("/nope")).isEmpty)
    }

    @Test
    fun parsesTextFilesDroppingBlanksAndSorting() {
        val fs = FakeFileSystem()
        fs.mkdirs("/out")
        fs.writeText("/out/subdominios_unicos.txt", "b.example.com\n\n a.example.com \n")
        fs.writeText("/out/subdominios_unicos_ativos.txt", "https://z.example.com\nhttps://y.example.com")
        fs.writeText("/out/juicy_targets.txt", "\nadmin.example.com\n")
        val a = loadScanArtifacts(fs, record("/out"))
        assertEquals(listOf("a.example.com", "b.example.com"), a.subdomains)
        assertEquals(listOf("https://y.example.com", "https://z.example.com"), a.active)
        assertEquals(listOf("admin.example.com"), a.juicy)
        assertTrue(a.screenshots.isEmpty())
    }

    @Test
    fun listsOnlyImagesFromGowitnessDir() {
        val fs = FakeFileSystem()
        fs.mkdirs("/out/gowitness")
        fs.writeText("/out/gowitness/a.png", "x")
        fs.writeText("/out/gowitness/b.JPG", "x")
        fs.writeText("/out/gowitness/notes.txt", "x")
        val a = loadScanArtifacts(fs, record("/out"))
        assertEquals(listOf("/out/gowitness/a.png", "/out/gowitness/b.JPG"), a.screenshots)
    }
}
