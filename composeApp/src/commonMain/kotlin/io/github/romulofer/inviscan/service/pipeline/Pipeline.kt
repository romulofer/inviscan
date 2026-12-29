package io.github.romulofer.inviscan.service.pipeline

import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.service.audit.CommandRecorder
import io.github.romulofer.inviscan.util.TimeSource
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.time.Duration

/** Passo do scan. Passos que não são [Stage] sempre rodam (preparo, filtros, gravação). */
fun interface Step {
    suspend fun run(ctx: ScanContext)

    /** Se vale gravar o progresso do scan logo depois deste passo. */
    val isCheckpoint: Boolean get() = false
}

/**
 * Etapa escolhida pelo preset. [id] diz se ela é ativa e de quais outras
 * depende. Lê e preenche a tabela de hosts em [ScanContext].
 */
interface Stage : Step {
    val id: ScanStage

    override val isCheckpoint: Boolean get() = true

    /** Ferramentas externas que a etapa vai usar neste scan. */
    fun tools(ctx: ScanContext): Set<String> = setOfNotNull(id.tool)
}

/** Início e fim de uma etapa que terminou, e quantos subdomínios novos ela trouxe. */
data class StageTiming(
    val id: ScanStage,
    val startedAt: LocalDateTime,
    val finishedAt: LocalDateTime,
    val hostsAdded: Int = 0,
) {
    /** Nunca negativa: a hora é local e pode voltar durante a etapa (fim do horário de verão). */
    val duration: Duration
        get() = (finishedAt.toInstant(TimeZone.UTC) - startedAt.toInstant(TimeZone.UTC)).coerceAtLeast(Duration.ZERO)
}

/**
 * Roda os passos em ordem, pulando as etapas que não estão em [ScanContext.stages] e as que já
 * terminaram antes de o scan ser retomado. Os demais passos sempre rodam: precisam poder se repetir.
 */
class Pipeline(private val steps: List<Step>, private val time: TimeSource) {
    init {
        val before = mutableSetOf<ScanStage>()
        for (stage in steps.filterIsInstance<Stage>()) {
            require(before.containsAll(stage.id.requires)) { "${stage.id} precisa vir depois de ${stage.id.requires}" }
            require(before.add(stage.id)) { "${stage.id} repetida" }
        }
    }

    /** Chama [onCheckpoint] depois de cada passo que muda o que se sabe do alvo. */
    suspend fun run(ctx: ScanContext, onCheckpoint: suspend () -> Unit = {}) {
        for (step in steps) {
            if (step !is Stage) {
                step.run(ctx)
            } else if (step.id in ctx.stages && !ctx.isDone(step.id)) {
                val startedAt = time.now()
                val hostsBefore = ctx.subdomains.size
                withContext(CommandRecorder(step.id, ctx.commands)) { step.run(ctx) }
                ctx.timings += StageTiming(step.id, startedAt, time.now(), (ctx.subdomains.size - hostsBefore).coerceAtLeast(0))
            } else {
                continue
            }
            if (step.isCheckpoint) onCheckpoint()
        }
    }
}
