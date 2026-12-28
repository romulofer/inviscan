package io.github.romulofer.inviscan.repository

import io.github.romulofer.inviscan.model.DnsInfo
import io.github.romulofer.inviscan.model.Finding
import io.github.romulofer.inviscan.model.HostRecord
import io.github.romulofer.inviscan.model.NetworkInfo
import io.github.romulofer.inviscan.model.ScanRecord
import io.github.romulofer.inviscan.model.Severity
import io.github.romulofer.inviscan.service.probe.ProbeResult
import io.github.romulofer.inviscan.support.FakeFileSystem
import io.github.romulofer.inviscan.support.certificate
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HostStoreTest {
    private val fs = FakeFileSystem()
    private val store = HostStore(fs)
    private val at = LocalDateTime(2026, 1, 2, 3, 4, 5)
    private val probe = ProbeResult("a.example.com", "https://a.example.com", 200, "https://a.example.com/", title = "Olá")

    @Test
    fun gravaELeTodosOsCampos() {
        val full = HostRecord(
            host = "a.example.com",
            sources = listOf("subfinder", "crtsh"),
            inScope = false,
            dns = DnsInfo(true, listOf("192.0.2.1"), listOf("2001:db8::1"), listOf("x.example.net"), wildcard = true),
            activeUrls = listOf("https://a.example.com"),
            networks = listOf(NetworkInfo(4_200_000_000, "TEST-NET - Test, US"), NetworkInfo(64500)),
            probes = listOf(probe.copy(tech = listOf("nginx/1.25"), certificate = certificate("a.example.com"))),
            findings = listOf(Finding("takeover", Severity.High, "CNAME sem destino", "takeover")),
            tags = listOf("juicy"),
            firstSeen = at,
            lastSeen = at,
        )
        val hosts = listOf(full, HostRecord("b.example.com"))
        store.save("/out", hosts)
        assertEquals(hosts, store.load("/out"))
    }

    @Test
    fun ignoraCamposDesconhecidos() {
        fs.writeText("/out/hosts.json", """[{"host":"a.example.com","futuro":1}]""")
        assertEquals(listOf(HostRecord("a.example.com")), store.load("/out"))
    }

    private fun writeOldScan() {
        fs.writeText("/out/subdominios_unicos.txt", "A.example.com\n\nadmin.example.com\nx.other.com")
        fs.writeText("/out/subdominios_unicos_ativos.txt", "https://a.example.com\nhttp://a.example.com")
        fs.writeText("/out/fora_do_escopo.txt", "x.other.com")
        fs.writeText("/out/juicy_targets.txt", "https://admin.example.com")
        fs.writeText("/out/probe.json", """[{"host":"a.example.com","url":"https://a.example.com","statusCode":200,"finalUrl":"https://a.example.com/","title":"Olá"}]""")
    }

    private fun assertRebuilt() {
        val hosts = store.load("/out", at)
        assertEquals(listOf("a.example.com", "admin.example.com", "x.other.com"), hosts.map { it.host })
        val (a, admin, x) = hosts
        assertEquals(listOf("https://a.example.com", "http://a.example.com"), a.activeUrls)
        assertEquals(listOf(probe), a.probes)
        assertTrue(a.isActive && a.inScope && a.sources.isEmpty())
        assertEquals(at, a.firstSeen)
        assertEquals(listOf("juicy"), admin.tags)
        assertFalse(admin.isActive)
        assertFalse(x.inScope)
    }

    @Test
    fun semHostsJsonReconstroiDosTextosSemGravar() {
        writeOldScan()
        assertRebuilt()
        assertFalse(fs.exists("/out/hosts.json"))
    }

    @Test
    fun hostsJsonCorrompidoTambemReconstroi() {
        writeOldScan()
        fs.writeText("/out/hosts.json", """[{"host":"a.exam""")
        assertRebuilt()
    }

    @Test
    fun pastaInexistenteDevolveVazio() = assertTrue(store.load("/nada").isEmpty())

    @Test
    fun registroAntigoDoHistoricoAindaCarrega() {
        val old = """[{"id":"1","domain":"example.com","startedAt":"2025-01-02T03:04:05","subdomainsFound":3}]"""
        val record = ScanRecord.listFromJson(old).single()
        assertNull(record.hostCount)
        assertNull(record.activeCount)
        assertNull(record.findingCount)
        assertEquals(1, record.schemaVersion)
    }
}
