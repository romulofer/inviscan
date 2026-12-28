package io.github.romulofer.inviscan.util

import io.github.romulofer.inviscan.platform.DnsException

/** Tipos de registro que o app lê. */
enum class DnsType(val code: Int) { A(1), Cname(5), Txt(16), Aaaa(28) }

/** Registro da resposta. [value] é o IP, o texto (TXT) ou, em CNAME, o nome de destino em minúsculas. */
data class DnsRecord(val name: String, val type: DnsType, val value: String)

data class DnsAnswer(val rcode: Int, val records: List<DnsRecord>) {
    companion object {
        const val NO_ERROR = 0

        /** Em geral, os servidores da zona do nome não respondem. */
        const val SERVER_FAILURE = 2
        const val NX_DOMAIN = 3
    }
}

/** Pergunta DNS (RFC 1035) por [name]. Id zero, como pede a RFC 8484 para permitir cache. */
fun encodeDnsQuery(name: String, type: DnsType): ByteArray {
    val out = mutableListOf<Byte>()
    fun u16(v: Int) { out += (v shr 8).toByte(); out += v.toByte() }
    u16(0)
    u16(0x0100) // Recursão desejada.
    u16(1); u16(0); u16(0); u16(0)
    val labels = name.trimEnd('.').split('.')
    for (label in labels) {
        if (label.isEmpty() || label.length > 63 || label.any { it.code !in 0x21..0x7e }) {
            throw DnsException("nome inválido: $name", onlyThisHost = true)
        }
        out += label.length.toByte()
        label.forEach { out += it.code.toByte() }
    }
    out += 0
    if (labels.sumOf { it.length + 1 } + 1 > 255) throw DnsException("nome longo demais: $name", onlyThisHost = true)
    u16(type.code)
    u16(1) // Classe IN.
    return out.toByteArray()
}

/** Lê uma resposta DNS. Lança [DnsException] se estiver truncada ou malformada. */
fun decodeDnsAnswer(bytes: ByteArray): DnsAnswer = try {
    DnsReader(bytes).answer()
} catch (e: IndexOutOfBoundsException) {
    throw DnsException("resposta DNS malformada", e)
}

private class DnsReader(private val b: ByteArray) {
    private var pos = 0

    private fun u8(at: Int) = b[at].toInt() and 0xff
    private fun u16(): Int { val v = (u8(pos) shl 8) or u8(pos + 1); pos += 2; return v }

    fun answer(): DnsAnswer {
        pos = 2
        val flags = u16()
        if (flags and 0x8000 == 0) throw DnsException("não é uma resposta DNS")
        if (flags and 0x0200 != 0) throw DnsException("resposta DNS truncada")
        val questions = u16()
        val answers = u16()
        pos = 12
        repeat(questions) { name(); pos += 4 }

        val records = buildList {
            repeat(answers) {
                val owner = name()
                val code = u16()
                pos += 6 // Classe e TTL.
                val length = u16()
                val end = pos + length
                if (end > b.size) throw DnsException("resposta DNS malformada")
                when (val type = DnsType.entries.firstOrNull { it.code == code }) {
                    DnsType.A, DnsType.Aaaa -> {
                        if (length != if (type == DnsType.A) 4 else 16) throw DnsException("resposta DNS malformada")
                        add(DnsRecord(owner, type, formatIp(b.copyOfRange(pos, end))))
                    }
                    DnsType.Cname -> add(DnsRecord(owner, type, name()))
                    DnsType.Txt -> add(DnsRecord(owner, type, text(end)))
                    null -> Unit
                }
                pos = end
            }
        }
        return DnsAnswer(flags and 0x0f, records)
    }

    /** Um registro TXT é dividido em partes de até 255 bytes, cada uma com o tamanho na frente. */
    private fun text(end: Int): String {
        val out = mutableListOf<Byte>()
        while (pos < end) {
            val len = u8(pos++)
            if (pos + len > end) throw DnsException("resposta DNS malformada")
            out += b.slice(pos until pos + len)
            pos += len
        }
        return out.toByteArray().decodeToString()
    }

    /** Lê um nome, seguindo ponteiros de compressão, e deixa [pos] logo depois dele. */
    private fun name(): String {
        val labels = mutableListOf<String>()
        var at = pos
        var after = -1
        var jumps = 0
        while (true) {
            val len = u8(at)
            if (len and 0xc0 == 0xc0) {
                // Ponteiros em ciclo travariam a leitura.
                if (++jumps > 64) throw DnsException("resposta DNS malformada")
                if (after < 0) after = at + 2
                at = ((len and 0x3f) shl 8) or u8(at + 1)
                continue
            }
            at++
            if (len == 0) break
            if (at + len > b.size) throw DnsException("resposta DNS malformada")
            labels += b.decodeToString(at, at + len)
            at += len
        }
        pos = if (after >= 0) after else at
        return labels.joinToString(".").lowercase()
    }
}

/** Texto de um IPv4 (4 bytes) ou IPv6 (16 bytes, forma curta da RFC 5952). */
fun formatIp(bytes: ByteArray): String {
    if (bytes.size == 4) return bytes.joinToString(".") { (it.toInt() and 0xff).toString() }
    require(bytes.size == 16)
    val groups = List(8) { ((bytes[it * 2].toInt() and 0xff) shl 8) or (bytes[it * 2 + 1].toInt() and 0xff) }
    var bestStart = -1
    var bestLen = 1 // Um zero isolado não é abreviado.
    var i = 0
    while (i < 8) {
        var j = i
        while (j < 8 && groups[j] == 0) j++
        if (j - i > bestLen) { bestStart = i; bestLen = j - i }
        i = maxOf(j, i + 1)
    }
    fun hex(part: List<Int>) = part.joinToString(":") { it.toString(16) }
    if (bestStart < 0) return hex(groups)
    return hex(groups.subList(0, bestStart)) + "::" + hex(groups.subList(bestStart + bestLen, 8))
}
