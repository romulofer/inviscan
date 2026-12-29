package io.github.romulofer.inviscan.util

import kotlin.test.Test
import kotlin.test.assertEquals

class Murmur3Test {
    @Test
    fun valoresConhecidos() {
        assertEquals(0, murmur3(ByteArray(0)))
        assertEquals(0x248bfa47, murmur3("hello".encodeToByteArray()))
        assertEquals(0x2e4ff723, murmur3("The quick brown fox jumps over the lazy dog".encodeToByteArray()))
    }

    /** Valores da receita do Shodan em Python: `mmh3.hash(base64.encodebytes(icone))`. */
    @Test
    fun faviconSegueAConvencaoDoShodan() {
        assertEquals(-1874651529, faviconHash(ByteArray(200) { it.toByte() }))
        assertEquals(1355950459, faviconHash("icon".encodeToByteArray()))
    }
}
