package io.github.romulofer.inviscan.platform

import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** AES-256-GCM. Formato: versão (1 byte), nonce (12 bytes), texto cifrado com o tag de 128 bits no fim. */
class JvmAesGcmCipher : SecretCipher {
    private val random = SecureRandom()

    override fun newKey() = ByteArray(KEY_BYTES).also(random::nextBytes)

    override fun encrypt(key: ByteArray, plain: ByteArray): ByteArray {
        // Nonce novo a cada gravação: repetir um com a mesma chave quebra o GCM.
        val nonce = ByteArray(NONCE_BYTES).also(random::nextBytes)
        return byteArrayOf(VERSION) + nonce + cipher(Cipher.ENCRYPT_MODE, key, nonce).doFinal(plain)
    }

    override fun decrypt(key: ByteArray, data: ByteArray): ByteArray {
        if (key.size != KEY_BYTES || data.size < HEADER_BYTES || data[0] != VERSION) throw UndecryptableException()
        return try {
            cipher(Cipher.DECRYPT_MODE, key, data.copyOfRange(1, HEADER_BYTES))
                .doFinal(data, HEADER_BYTES, data.size - HEADER_BYTES)
        } catch (e: GeneralSecurityException) {
            throw UndecryptableException(e)
        }
    }

    private fun cipher(mode: Int, key: ByteArray, nonce: ByteArray): Cipher {
        require(key.size == KEY_BYTES) { "a chave precisa ter $KEY_BYTES bytes" }
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
            updateAAD(byteArrayOf(VERSION))
        }
    }

    private companion object {
        const val VERSION: Byte = 1
        const val KEY_BYTES = 32
        const val NONCE_BYTES = 12
        const val HEADER_BYTES = 1 + NONCE_BYTES
        const val TAG_BITS = 128
    }
}
