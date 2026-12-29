package io.github.romulofer.inviscan.service.monitor

import io.github.romulofer.inviscan.model.DnsInfo
import io.github.romulofer.inviscan.model.Finding
import io.github.romulofer.inviscan.model.HostRecord
import io.github.romulofer.inviscan.model.MonitorChanges
import io.github.romulofer.inviscan.model.NotifyRule
import io.github.romulofer.inviscan.model.ScanPreset
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.model.Severity
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MonitorStateTest {
    private val now = LocalDateTime(2026, 1, 2, 3, 4)
    private val takeover = Finding("takeover", Severity.High, "CNAME x: NXDOMAIN", "takeover")

    private fun host(name: String, live: Boolean = false, findings: List<Finding> = emptyList(), resolved: Boolean = true, inScope: Boolean = true) = HostRecord(
        name, inScope = inScope, dns = if (resolved) DnsInfo(true) else null, activeUrls = if (live) listOf("https://$name") else emptyList(),
        findings = findings, firstSeen = now,
    )

    private fun compare(previous: MonitorState?, vararg hosts: HostRecord) = MonitorState.compare(previous, "s", now, hosts.toList())
    private fun changes(previous: MonitorState?, vararg hosts: HostRecord) = compare(previous, *hosts)!!.changes!!

    @Test
    fun primeiraExecucaoSoServeDeBase() {
        assertNull(compare(null, host("a.com", live = true))!!.changes)
        assertNull(compare(null)!!.changes)
    }

    @Test
    fun ignoraHostsForaDoEscopo() {
        val base = compare(null, host("a.com"))
        assertTrue(changes(base, host("a.com"), host("fora.com", live = true, findings = listOf(takeover), inScope = false)).isEmpty)
    }

    @Test
    fun ativoNovoSoNaPrimeiraVez() {
        val base = compare(null, host("a.com"), host("b.com", live = true))
        val up = compare(base, host("a.com", live = true), host("b.com", live = true))!!
        assertEquals(listOf("a.com"), up.changes!!.newLive.hosts)
        val down = compare(up, host("a.com"), host("b.com", live = true))!!
        assertEquals(listOf("a.com"), down.changes!!.goneLive.hosts)
        assertTrue(changes(down, host("a.com", live = true), host("b.com", live = true)).isEmpty)
    }

    @Test
    fun semNenhumHostAtivoNaoAfirmaQueCairam() {
        val base = compare(null, host("a.com", live = true), host("b.com", live = true))
        assertTrue(changes(base, host("a.com"), host("b.com")).isEmpty)
    }

    @Test
    fun achadoSoSomeSeFoiConferido() {
        val base = compare(null, host("a.com"))
        val found = compare(base, host("a.com", findings = listOf(takeover)))!!
        assertEquals(listOf("a.com"), found.changes!!.newFindings.hosts)
        val unknown = compare(found, host("a.com", resolved = false))!!
        assertTrue(unknown.changes!!.isEmpty)
        val fixed = compare(unknown, host("a.com"))!!
        assertEquals(1, fixed.changes!!.goneFindings.count)
        // Voltou depois de resolvido: vale avisar de novo.
        assertEquals(1, changes(fixed, host("a.com", findings = listOf(takeover))).newFindings.count)
    }

    @Test
    fun semHostsNaoCompara() {
        assertNull(compare(compare(null, host("a.com"))))
    }

    @Test
    fun regrasDeAviso() {
        val base = compare(null, host("a.com"))
        val newHost = changes(base, host("a.com"), host("b.com"))
        assertTrue(NotifyRule.NewHost.matches(newHost) && NotifyRule.AnyChange.matches(newHost))
        assertFalse(NotifyRule.NewLiveHost.matches(newHost) || NotifyRule.NewFinding.matches(newHost))
        assertFalse(NotifyRule.AnyChange.matches(MonitorChanges()))
        assertEquals(listOf(NotifyRule.NewHost, NotifyRule.NewFinding, NotifyRule.AnyChange), NotifyRule.availableFor(ScanPreset.Passive))
        assertEquals(NotifyRule.NewFinding, NotifyRule.defaultFor(ScanPreset.Passive))
        assertEquals(NotifyRule.NewHost, NotifyRule.defaultFor(ScanPreset.custom(setOf(ScanStage.Crtsh))))
    }
}
