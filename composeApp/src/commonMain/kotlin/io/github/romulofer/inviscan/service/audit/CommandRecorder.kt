package io.github.romulofer.inviscan.service.audit

import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.platform.ProcessRunner
import kotlinx.coroutines.currentCoroutineContext
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/** Comando como foi executado. Pode conter segredos: mascare antes de gravar ou mostrar. */
class ExecutedCommand(val stage: ScanStage, val command: List<String>)

/**
 * Anota em [commands] o que a etapa [stage] executa. Vai no contexto da corrotina
 * para que nenhuma etapa, atual ou futura, precise lembrar de registrar.
 */
class CommandRecorder(private val stage: ScanStage, private val commands: MutableList<ExecutedCommand>) :
    AbstractCoroutineContextElement(CommandRecorder) {
    companion object Key : CoroutineContext.Key<CommandRecorder> {
        /** Sem efeito fora de um scan. */
        suspend fun record(command: List<String>) {
            currentCoroutineContext()[Key]?.let { it.commands += ExecutedCommand(it.stage, command) }
        }
    }
}

/** Registra no scan em andamento cada processo iniciado por [inner]. */
class RecordingProcessRunner(private val inner: ProcessRunner) : ProcessRunner {
    override suspend fun run(
        exec: String,
        args: List<String>,
        workingDir: String?,
        stdin: List<String>?,
        environment: Map<String, String>?,
        onStdinWritten: (Int) -> Unit,
        onStdout: (String) -> Unit,
        onStderr: (String) -> Unit,
    ): Int {
        CommandRecorder.record(listOf(exec) + args)
        return inner.run(exec, args, workingDir, stdin, environment, onStdinWritten, onStdout, onStderr)
    }
}
