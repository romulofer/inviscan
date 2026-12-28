package io.github.romulofer.inviscan.util

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** Hora local atual. Isolada para os testes poderem fixar o tempo. */
fun interface TimeSource {
    fun now(): LocalDateTime

    companion object {
        val System = TimeSource { Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()) }
    }
}

@OptIn(ExperimentalUuidApi::class)
fun newId(): String = Uuid.random().toString()

private fun Int.pad(n: Int = 2) = toString().padStart(n, '0')

/** `ddMMyyyy_HHmmss`, nome da pasta de cada scan. */
fun LocalDateTime.folderStamp(): String = "${day.pad()}${(month.ordinal + 1).pad()}${year.pad(4)}_${hour.pad()}${minute.pad()}${second.pad()}"

/** `<1 s`, `42 s`, `3 min 05 s` ou `1 h 02 min`. As unidades valem para todos os idiomas do app. */
fun Duration.display(): String = toComponents { hours, minutes, seconds, _ ->
    when {
        hours > 0 -> "$hours h ${minutes.pad()} min"
        minutes > 0 -> "$minutes min ${seconds.pad()} s"
        seconds > 0 -> "$seconds s"
        else -> "<1 s"
    }
}

/** `yyyy-MM-dd HH:mm`, exibição nas listas. */
fun LocalDateTime.display(): String = "${year.pad(4)}-${(month.ordinal + 1).pad()}-${day.pad()} ${hour.pad()}:${minute.pad()}"
