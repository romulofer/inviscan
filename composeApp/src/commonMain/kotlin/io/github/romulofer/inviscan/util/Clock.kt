package io.github.romulofer.inviscan.util

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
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

/** `yyyy-MM-dd HH:mm`, exibição nas listas. */
fun LocalDateTime.display(): String = "${year.pad(4)}-${(month.ordinal + 1).pad()}-${day.pad()} ${hour.pad()}:${minute.pad()}"
