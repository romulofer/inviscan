package io.github.romulofer.inviscan

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException

/**
 * Garante um único InviScan por usuário: a janela e a linha de comando gravam os mesmos arquivos,
 * e cada uma daria por interrompidos os scans da outra. O sistema libera a trava se o processo morrer.
 */
class InstanceLock(supportDir: String) {
    private val file = File(supportDir, "inviscan.lock")
    private var lock: FileLock? = null

    /** Falso se outro processo a tem. */
    fun tryAcquire(): Boolean {
        if (lock != null) return true
        file.parentFile.mkdirs()
        val access = RandomAccessFile(file, "rw")
        lock = try {
            access.channel.tryLock()
        } catch (_: OverlappingFileLockException) {
            null
        } catch (e: IOException) {
            access.close()
            throw e
        }
        if (lock == null) access.close()
        return lock != null
    }

    fun release() {
        lock?.channel()?.close()
        lock = null
    }
}
