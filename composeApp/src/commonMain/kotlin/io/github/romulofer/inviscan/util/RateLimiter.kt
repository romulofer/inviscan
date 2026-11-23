package io.github.romulofer.inviscan.util

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.microseconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * Limita a taxa de operações por segundo espaçando-as no tempo.
 *
 * Cada chamada a [acquire] reserva o próximo horário livre e espera até ele.
 */
class RateLimiter(
    perSecond: Int,
    private val now: () -> Duration = { origin.elapsedNow() },
    private val sleep: suspend (Duration) -> Unit = { delay(it) },
) {
    init {
        require(perSecond > 0)
    }

    private val interval = (1_000_000L / perSecond).microseconds
    private val mutex = Mutex()
    private var next: Duration? = null

    suspend fun acquire() {
        val wait = mutex.withLock {
            val t = now()
            val slot = next?.takeIf { it > t } ?: t
            next = slot + interval
            slot - t
        }
        if (wait > Duration.ZERO) sleep(wait)
    }

    private companion object {
        val origin: TimeMark = TimeSource.Monotonic.markNow()
    }
}
