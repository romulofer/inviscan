package io.github.romulofer.inviscan.service.pipeline

import io.github.romulofer.inviscan.i18n.StringsPt
import io.github.romulofer.inviscan.model.ProgramProfile
import io.github.romulofer.inviscan.model.RateLimit
import io.github.romulofer.inviscan.model.ScanPreset
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.model.ScopeRules
import io.github.romulofer.inviscan.util.TimeSource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime

class PipelineTest {
    private val ran = mutableListOf<String>()
    private var second = 0
    private val time = TimeSource { at(second++) }

    private fun at(s: Int) = LocalDateTime(2026, 1, 2, 3, 4, s)

    private fun stage(stage: ScanStage, body: (ScanContext) -> Unit = {}) = object : Stage {
        override val id = stage
        override suspend fun run(ctx: ScanContext) { ran += stage.storedName; body(ctx) }
    }

    private fun context(preset: ScanPreset, profile: ProgramProfile? = null) =
        ScanContext("example.com", StringsPt, preset, profile, startedAt = at(0))

    @Test
    fun rodaEmOrdemEPulaEtapasForaDoPreset() = runTest {
        val ctx = context(ScanPreset.Passive)
        Pipeline(
            listOf(Step { ran += "preparo" }, stage(ScanStage.Subfinder), stage(ScanStage.Ffuf), Step { ran += "meio" }, stage(ScanStage.Crtsh)),
            time,
        ).run(ctx)
        assertEquals(listOf("preparo", "subfinder", "meio", "crtsh"), ran)
        assertEquals(
            listOf(StageTiming(ScanStage.Subfinder, at(0), at(1)), StageTiming(ScanStage.Crtsh, at(2), at(3))),
            ctx.timings,
        )
    }

    @Test
    fun registraQuantosSubdominiosNovosCadaEtapaTrouxe() = runTest {
        val ctx = context(ScanPreset.Passive)
        Pipeline(
            listOf(
                stage(ScanStage.Subfinder) { it.subdomains += listOf("a.example.com", "b.example.com") },
                stage(ScanStage.Crtsh) { it.subdomains += listOf("b.example.com", "c.example.com") },
            ),
            time,
        ).run(ctx)
        assertEquals(listOf(2, 1), ctx.timings.map { it.hostsAdded })
    }

    @Test
    fun duracaoNaoFicaNegativaQuandoORelogioVolta() {
        assertEquals(5.seconds, StageTiming(ScanStage.Ffuf, at(10), at(15)).duration)
        assertEquals(Duration.ZERO, StageTiming(ScanStage.Ffuf, at(15), at(10)).duration)
    }

    @Test
    fun etapaPuladaPorUmPassoAnteriorNaoRoda() = runTest {
        val ctx = context(ScanPreset.Complete)
        Pipeline(listOf(Step { it.skip(ScanStage.Ffuf) }, stage(ScanStage.Ffuf)), time).run(ctx)
        assertTrue(ran.isEmpty())
        assertEquals(listOf(ScanStage.Ffuf), ctx.skipped)
    }

    @Test
    fun falhaInterrompeOPipelineSemRegistrarOTempo() = runTest {
        val ctx = context(ScanPreset.Passive)
        val pipeline = Pipeline(listOf(stage(ScanStage.Subfinder) { error("falhou") }, stage(ScanStage.Crtsh)), time)
        assertFailsWith<IllegalStateException> { pipeline.run(ctx) }
        assertEquals(listOf("subfinder"), ran)
        assertTrue(ctx.timings.isEmpty())
    }

    @Test
    fun recusaDependenciaForaDeOrdemEEtapaRepetida() {
        assertFailsWith<IllegalArgumentException> { Pipeline(listOf(stage(ScanStage.Gowitness), stage(ScanStage.Httprobe)), time) }
        assertFailsWith<IllegalArgumentException> { Pipeline(listOf(stage(ScanStage.Ffuf), stage(ScanStage.Ffuf)), time) }
    }

    @Test
    fun proberNativoEOPadraoEComCabecalhosOuTaxaEObrigatorio() {
        assertTrue(usesNativeProber(ScanPreset.Quick.stages, null, prefersHttprobe = false))
        assertFalse(usesNativeProber(ScanPreset.Passive.stages, null, prefersHttprobe = false))

        fun uses(profile: ProgramProfile?, preset: ScanPreset = ScanPreset.Quick) = usesNativeProber(preset.stages, profile, prefersHttprobe = true)
        assertFalse(uses(null))
        assertFalse(uses(ProgramProfile("p", "P", rateLimit = RateLimit(concurrency = 5))))
        assertFalse(uses(ProgramProfile("p", "P", rateLimit = RateLimit(requestsPerSecond = 0))))
        assertTrue(uses(ProgramProfile("p", "P", rateLimit = RateLimit(requestsPerSecond = 5))))
        assertFalse(uses(ProgramProfile("p", "P", rateLimit = RateLimit(requestsPerSecond = 5)), ScanPreset.Passive))
    }

    @Test
    fun semRegrasNaoHaEscopo() {
        assertEquals(null, context(ScanPreset.Quick, ProgramProfile("p", "P")).scope)
        assertTrue(context(ScanPreset.Quick, ProgramProfile("p", "P", scope = ScopeRules(exclude = listOf("x.example.com")))).scope != null)
    }
}
