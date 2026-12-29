package io.github.romulofer.inviscan.ui

import io.github.romulofer.inviscan.model.ScanRecord
import io.github.romulofer.inviscan.support.FakeFileSystem
import io.github.romulofer.inviscan.util.HostFilter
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
    fun scanAntigoSemTabelaDeHostsVemDosArquivosDeTexto() {
        val fs = FakeFileSystem()
        fs.mkdirs("/out")
        fs.writeText("/out/subdominios_unicos.txt", "b.example.com\n\n a.example.com \n")
        fs.writeText("/out/subdominios_unicos_ativos.txt", "https://a.example.com\nhttp://a.example.com")
        fs.writeText("/out/juicy_targets.txt", "\nhttps://a.example.com\n")
        val a = loadScanArtifacts(fs, record("/out"))
        assertEquals(listOf("a.example.com", "b.example.com"), a.hosts.query(HostFilter()).map { it.host })
        assertEquals(listOf("https://a.example.com", "http://a.example.com"), a.hosts["a.example.com"]?.activeUrls)
        assertEquals(mapOf("juicy" to 1), a.hosts.facets.tags)
        assertTrue(a.screenshots.isEmpty())
    }

    @Test
    fun leOsTemposDasEtapasESobreviveSemEles() {
        val fs = FakeFileSystem()
        fs.mkdirs("/out")
        assertTrue(loadScanArtifacts(fs, record("/out")).timings.isEmpty())
        val time = "2025-01-01T00:00:00"
        fs.writeText("/out/meta.json", """{"stages":[{"id":"crtsh","startedAt":"$time","finishedAt":"$time","hostsAdded":3}]}""")
        assertEquals(listOf(3), loadScanArtifacts(fs, record("/out")).timings.map { it.hostsAdded })
    }

    @Test
    fun comparaOsAmbientesDoScan() {
        val fs = FakeFileSystem()
        fs.mkdirs("/out")
        val probes = listOf("api", "api-dev").joinToString { """{"host":"$it.example.com","url":"https://$it.example.com","statusCode":200,"finalUrl":""}""" }
        fs.writeText("/out/probe.json", "[$probes]")
        assertEquals(listOf("api.example.com"), loadScanArtifacts(fs, record("/out")).environments.map { it.name })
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
