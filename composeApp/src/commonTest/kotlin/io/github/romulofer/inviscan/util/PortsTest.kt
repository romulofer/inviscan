package io.github.romulofer.inviscan.util

import io.github.romulofer.inviscan.model.HostRecord
import io.github.romulofer.inviscan.service.probe.ProbeResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PortsTest {
    @Test
    fun aceitaPortasEFaixas() {
        assertEquals("80,443,8000-8010", normalizePorts(" 80, 443 ,8000-8010,"))
        assertEquals(DEFAULT_NAABU_PORTS, normalizePorts(DEFAULT_NAABU_PORTS))
        assertEquals("1-1000", normalizePorts("1-1000"))
    }

    @Test
    fun recusaOQueNaoEPorta() {
        for (bad in listOf("", ",", "0", "65536", "80 443", "10-5", "1-2-3", "-80", "80-", "http:80", "80 -top-ports", "full", "+80", "1-1001")) assertNull(normalizePorts(bad), bad)
    }

    @Test
    fun distingueEnderecosPublicos() {
        for (ip in listOf("8.8.8.8", "192.0.2.1", "172.32.0.1", "2606:4700::1111")) assertTrue(isPublicAddress(ip), ip)
        for (ip in listOf("0.0.0.0", "10.1.2.3", "100.64.0.1", "127.0.0.1", "169.254.169.254", "172.16.0.1", "192.168.1.1", "224.0.0.1", "255.255.255.255", "::1", "::", "fe80::1", "fd00::1", "ff02::1", "::ffff:127.0.0.1", "a.test", "")) {
            assertFalse(isPublicAddress(ip), ip)
        }
    }

    @Test
    fun tecnologiasDeOutraFerramentaSoSomamOQueFaltava() {
        val probe = ProbeResult("a.test", "https://a.test", 200, "https://a.test/", server = "nginx", tech = listOf("nginx/1.25", "PHP"))
        val host = HostRecord("a.test", probes = listOf(probe), extraTech = listOf("Nginx/1.25.3", "Nginx", "PHP/8.2", "jQuery", "jquery"))
        assertEquals(listOf("nginx/1.25", "PHP/8.2", "jQuery"), host.tech)
        assertEquals(listOf("Nginx/1.25.3"), HostRecord("a.test", extraTech = listOf("Nginx/1.25.3")).tech)
    }
}
