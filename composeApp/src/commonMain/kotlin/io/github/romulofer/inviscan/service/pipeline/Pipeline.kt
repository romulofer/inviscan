package io.github.romulofer.inviscan.service.pipeline

import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.util.TimeSource
import kotlinx.datetime.LocalDateTime

/** Passo do scan. Passos que não são [Stage] sempre rodam (preparo, filtros, gravação). */
fun interface Step {
    suspend fun run(ctx: ScanContext)
}

/**
 * Etapa escolhida pelo preset. [id] diz se ela é ativa e de quais outras
 * depende. Lê e preenche a tabela de hosts em [ScanContext].
 */
interface Stage : Step {
    val id: ScanStage

    /** Ferramentas externas que a etapa vai usar neste scan. */
    fun tools(ctx: ScanContext): Set<String> = setOfNotNull(id.tool)
}

/** Início e fim de uma etapa que terminou. */
data class StageTiming(val id: ScanStage, val startedAt: LocalDateTime, val finishedAt: LocalDateTime)

/** Roda os passos em ordem, pulando as etapas que não estão em [ScanContext.stages]. */
class Pipeline(private val steps: List<Step>, private val time: TimeSource) {
    init {
        val before = mutableSetOf<ScanStage>()
        for (stage in steps.filterIsInstance<Stage>()) {
            require(before.containsAll(stage.id.requires)) { "${stage.id} precisa vir depois de ${stage.id.requires}" }
            require(before.add(stage.id)) { "${stage.id} repetida" }
        }
    }

    suspend fun run(ctx: ScanContext) {
        for (step in steps) {
            if (step !is Stage) {
                step.run(ctx)
            } else if (step.id in ctx.stages) {
                val startedAt = time.now()
                step.run(ctx)
                ctx.timings += StageTiming(step.id, startedAt, time.now())
            }
        }
    }
}
