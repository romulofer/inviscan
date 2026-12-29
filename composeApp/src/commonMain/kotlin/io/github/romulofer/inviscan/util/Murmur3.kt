package io.github.romulofer.inviscan.util

import kotlin.io.encoding.Base64

/** MurmurHash3 x86 de 32 bits, com semente zero. */
internal fun murmur3(data: ByteArray): Int {
    fun byteAt(i: Int) = data[i].toInt() and 0xff
    fun mix(k: Int) = (k * -0x3361d2af).rotateLeft(15) * 0x1b873593

    var hash = 0
    val tail = data.size and 3.inv()
    for (i in 0 until tail step 4) {
        val block = byteAt(i) or (byteAt(i + 1) shl 8) or (byteAt(i + 2) shl 16) or (byteAt(i + 3) shl 24)
        hash = (hash xor mix(block)).rotateLeft(13) * 5 - 0x19ab949c
    }
    var rest = 0
    for (i in data.size - 1 downTo tail) rest = (rest shl 8) or byteAt(i)
    hash = hash xor mix(rest) xor data.size
    hash = (hash xor (hash ushr 16)) * -0x7a143595
    hash = (hash xor (hash ushr 13)) * -0x3d4d51cb
    return hash xor (hash ushr 16)
}

/**
 * Hash de um favicon na convenção do Shodan (`http.favicon.hash`): sobre o Base64 em linhas de 76
 * caracteres, todas terminadas em `\n`.
 */
internal fun faviconHash(icon: ByteArray): Int =
    murmur3(Base64.encode(icon).chunked(76).joinToString("") { "$it\n" }.encodeToByteArray())
