package io.github.romulofer.inviscan.util

import io.github.romulofer.inviscan.platform.DnsException
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@OptIn(ExperimentalStdlibApi::class)
class DnsMessageTest {
    private fun bytes(hex: String) = hex.replace(" ", "").hexToByteArray()

    /** www.example.com CNAME example.com, com ponteiros de compressão, e example.com A 192.0.2.1. */
    private val answer = "0000 8180 0001 0002 0000 0000" +
        "03777777 076578616d706c65 03636f6d 00 0001 0001" +
        "c00c 0005 0001 0000003c 0002 c010" +
        "c010 0001 0001 0000003c 0004 c0000201"

    @Test
    fun codificaAPergunta() {
        assertContentEquals(
            bytes("0000 0100 0001 0000 0000 0000 03777777 076578616d706c65 03636f6d 00 001c 0001"),
            encodeDnsQuery("www.example.com.", DnsType.Aaaa),
        )
    }

    @Test
    fun recusaNomesInvalidos() {
        for (name in listOf("", "a..b", "a".repeat(64) + ".com", "olá.com", "a b.com", List(60) { "abcd" }.joinToString("."))) {
            assertFailsWith<DnsException>(name) { encodeDnsQuery(name, DnsType.A) }
        }
    }

    @Test
    fun leRespostaComCompressao() {
        assertEquals(
            DnsAnswer(0, listOf(DnsRecord("www.example.com", DnsType.Cname, "example.com"), DnsRecord("example.com", DnsType.A, "192.0.2.1"))),
            decodeDnsAnswer(bytes(answer)),
        )
    }

    @Test
    fun juntaAsPartesDoTxt() {
        fun txt(length: String, data: String) = bytes("0000 8180 0000 0001 0000 0000 00 0010 0001 00000000 $length $data")
        assertEquals("abcç", decodeDnsAnswer(txt("0007", "02 6162 03 63c3a7")).records.single().value)
        assertFailsWith<DnsException> { decodeDnsAnswer(txt("0003", "05 6162")) }
    }

    @Test
    fun ignoraTiposDesconhecidos() {
        val soa = "0000 8183 0000 0001 0000 0000 00 0006 0001 00000000 0003 aabbcc"
        assertEquals(DnsAnswer(DnsAnswer.NX_DOMAIN, emptyList()), decodeDnsAnswer(bytes(soa)))
    }

    @Test
    fun respostaCortadaEmQualquerPontoNuncaTravaNemEscapaOutroErro() {
        val full = bytes(answer)
        for (n in 0 until full.size) assertFailsWith<DnsException>("$n bytes") { decodeDnsAnswer(full.copyOf(n)) }
    }

    @Test
    fun recusaPonteiroEmCicloPerguntaETruncada() {
        assertFailsWith<DnsException> { decodeDnsAnswer(bytes("0000 8180 0001 0000 0000 0000 c00c 0001 0001")) }
        assertFailsWith<DnsException> { decodeDnsAnswer(encodeDnsQuery("example.com", DnsType.A)) }
        assertFailsWith<DnsException> { decodeDnsAnswer(bytes("0000 8380 0000 0000 0000 0000")) }
    }

    @Test
    fun formataIpv6NaFormaCurta() {
        fun v6(hex: String) = formatIp(bytes(hex))
        assertEquals("2001:db8::1", v6("20010db8 00000000 00000000 00000001"))
        assertEquals("::", v6("00000000 00000000 00000000 00000000"))
        assertEquals("::1", v6("00000000 00000000 00000000 00000001"))
        assertEquals("fe80::", v6("fe800000 00000000 00000000 00000000"))
        // Só a maior sequência é abreviada, e um zero isolado não é.
        assertEquals("1:0:0:2::3", v6("00010000 00000002 00000000 00000003"))
        assertEquals("1:0:2:3:4:5:6:7", v6("00010000 00020003 00040005 00060007"))
    }
}
