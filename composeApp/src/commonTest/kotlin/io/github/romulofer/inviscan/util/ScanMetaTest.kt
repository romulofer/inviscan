package io.github.romulofer.inviscan.util

import io.github.romulofer.inviscan.model.ProgramProfile
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.model.ScopeRules
import io.github.romulofer.inviscan.service.pipeline.StageTiming
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class ScanMetaTest {
    private val start = LocalDateTime(2026, 1, 2, 3, 4, 0)
    private val end = LocalDateTime(2026, 1, 2, 3, 5, 7, 250_000_000)

    @Test
    fun temposGravadosSaoLidosDeVolta() {
        val timings = listOf(StageTiming(ScanStage.Subfinder, start, end, hostsAdded = 12), StageTiming(ScanStage.Httprobe, end, end))
        val meta = buildScanMeta("example.com", "quick", start, end, timings)
        assertEquals(timings, parseStageTimings(meta.toString()))
    }

    @Test
    fun ignoraFormatoAntigoEtapaDesconhecidaECamposInvalidos() {
        fun stage(id: String, startedAt: String) = """{"id":"$id","startedAt":"$startedAt","finishedAt":"$end"}"""
        val json = """{"stages":["subfinder",${stage("nova", "$start")},${stage("ffuf", "ontem")},{"id":"crtsh"},${stage("crtsh", "$start")}]}"""
        assertEquals(listOf(StageTiming(ScanStage.Crtsh, start, end)), parseStageTimings(json))
    }

    @Test
    fun lePerfilEEtapasPuladas() {
        val profile = ProgramProfile("p", "Prog", scope = ScopeRules(include = listOf("*.example.com"), exclude = listOf("x.example.com")))
        val meta = buildScanMeta("example.com", "quick", start, end, emptyList(), profile, skippedStages = listOf("ffuf")).toString()
        assertEquals(AppliedProfile("Prog", listOf("*.example.com"), listOf("x.example.com")), parseAppliedProfile(meta))
        assertEquals(listOf("ffuf"), parseSkippedStages(meta))
        val withoutProfile = buildScanMeta("example.com", "quick", start, end, emptyList()).toString()
        for (json in listOf(withoutProfile, "{", "{}")) {
            assertEquals(null, parseAppliedProfile(json))
            assertEquals(emptyList(), parseSkippedStages(json))
        }
    }

    @Test
    fun metadadosIlegiveisNaoTemTempos() {
        for (json in listOf("", "{", "[]", "{}", """{"stages":null}""", """{"stages":{}}""")) {
            assertEquals(emptyList(), parseStageTimings(json), json)
        }
    }

    @Test
    fun formataDuracao() {
        assertEquals("<1 s", 400.milliseconds.display())
        assertEquals("42 s", 42.9.seconds.display())
        assertEquals("3 min 05 s", (3.minutes + 5.seconds).display())
        assertEquals("26 h 02 min", (26.hours + 2.minutes + 59.seconds).display())
    }
}
