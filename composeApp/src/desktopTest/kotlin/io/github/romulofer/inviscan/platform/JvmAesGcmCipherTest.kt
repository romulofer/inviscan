package io.github.romulofer.inviscan.platform

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class JvmAesGcmCipherTest {
    private val cipher = JvmAesGcmCipher()
    private val key = cipher.newKey()
    private val plain = "ação secreta".encodeToByteArray()

    @Test
    fun decifraOQueCifrou() {
        assertContentEquals(plain, cipher.decrypt(key, cipher.encrypt(key, plain)))
        assertContentEquals(ByteArray(0), cipher.decrypt(key, cipher.encrypt(key, ByteArray(0))))
    }

    @Test
    fun mesmoTextoCifradoDuasVezesDaResultadosDiferentes() {
        assertFalse(cipher.encrypt(key, plain).contentEquals(cipher.encrypt(key, plain)))
        assertFalse(key.contentEquals(cipher.newKey()))
    }

    @Test
    fun qualquerByteAlteradoERecusado() {
        val data = cipher.encrypt(key, plain)
        for (i in data.indices) {
            val changed = data.copyOf().also { it[i] = (it[i].toInt() xor 1).toByte() }
            assertFailsWith<UndecryptableException>("byte $i") { cipher.decrypt(key, changed) }
        }
    }

    @Test
    fun conteudoCurtoOuChaveErradaERecusado() {
        val data = cipher.encrypt(key, plain)
        for (size in 0 until data.size) {
            assertFailsWith<UndecryptableException>("tamanho $size") { cipher.decrypt(key, data.copyOf(size)) }
        }
        assertFailsWith<UndecryptableException> { cipher.decrypt(cipher.newKey(), data) }
        assertFailsWith<UndecryptableException> { cipher.decrypt(ByteArray(5), data) }
    }
}
