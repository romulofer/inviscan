package io.github.romulofer.inviscan.service.window

import io.github.romulofer.inviscan.model.MaintenanceWindow
import io.github.romulofer.inviscan.repository.ProfileRepository
import io.github.romulofer.inviscan.util.openPeriod
import kotlinx.coroutines.delay
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** Por que um scan não pode rodar agora. */
class ClosedWindow(
    val windows: List<MaintenanceWindow>,
    /** Nulo se nunca abre: ver [openPeriod]. */
    val opensAt: Instant?,
)

/**
 * Diz quando um scan pode rodar. Vale a janela atual do perfil e, num monitor, também a dele: com
 * as duas, só quando ambas estão abertas.
 */
class ScanWindows(private val profiles: ProfileRepository, private val clock: Clock = Clock.System) {
    private fun of(profileId: String?, own: MaintenanceWindow?) = listOfNotNull(profileId?.let(profiles::getById)?.window, own)

    /** Nulo se o scan pode rodar em [at]. */
    fun closed(profileId: String?, own: MaintenanceWindow? = null, at: Instant = clock.now()): ClosedWindow? {
        val windows = of(profileId, own).ifEmpty { return null }
        val period = windows.openPeriod(at)
        return if (period != null && period.opensAt <= at) null else ClosedWindow(windows, period?.opensAt)
    }

    fun hasWindow(profileId: String?, own: MaintenanceWindow? = null): Boolean = of(profileId, own).isNotEmpty()

    /** Volta quando o scan não pode mais rodar. Percebe se o usuário mudar a janela no meio. */
    suspend fun awaitClose(profileId: String?, own: MaintenanceWindow? = null) {
        while (true) {
            val now = clock.now()
            val windows = of(profileId, own)
            val period = if (windows.isEmpty()) null else windows.openPeriod(now)
            if (windows.isNotEmpty() && (period == null || period.opensAt > now)) return
            delay(minOf(MAX_SLEEP, period?.let { it.closesAt - now } ?: MAX_SLEEP))
        }
    }

    suspend fun sleepUntil(at: Instant) {
        while (true) {
            val left = at - clock.now()
            if (!left.isPositive()) return
            delay(minOf(MAX_SLEEP, left))
        }
    }

    private companion object {
        /** O relógio de [delay] para enquanto o computador dorme: confere a hora de verdade de vez em quando. */
        val MAX_SLEEP = 30.seconds
    }
}
