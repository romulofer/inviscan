package io.github.romulofer.inviscan.platform

/** Cifra com autenticação: um conteúdo alterado ou aberto com outra chave é recusado. */
interface SecretCipher {
    /** Chave nova e aleatória. */
    fun newKey(): ByteArray

    fun encrypt(key: ByteArray, plain: ByteArray): ByteArray

    /** @throws UndecryptableException se a chave não servir ou [data] tiver sido alterado. */
    fun decrypt(key: ByteArray, data: ByteArray): ByteArray
}

class UndecryptableException(cause: Throwable? = null) : Exception("conteúdo cifrado ilegível", cause)
