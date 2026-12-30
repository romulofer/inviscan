package io.github.romulofer.inviscan.platform

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

class JvmProcessRunner : ProcessRunner {
    override suspend fun run(
        exec: String,
        args: List<String>,
        workingDir: String?,
        stdin: List<String>?,
        environment: Map<String, String>?,
        onStdinWritten: (Int) -> Unit,
        onStdout: (String) -> Unit,
        onStderr: (String) -> Unit,
    ): Int = withContext(Dispatchers.IO) {
        // Sem shell: exec e args vão direto ao sistema.
        val builder = ProcessBuilder(listOf(exec) + args)
        if (workingDir != null) builder.directory(File(workingDir))
        if (environment != null) {
            builder.environment().apply {
                keys.retainAll { it.uppercase() in basicVariables }
                putAll(environment)
            }
        }
        val process = builder.start()

        coroutineScope {
            // Drena stdout e stderr em paralelo para evitar deadlock de pipe cheio.
            val out = launch { process.inputStream.bufferedReader().forEachLine(onStdout) }
            val err = launch { process.errorStream.bufferedReader().forEachLine(onStderr) }
            val writer = launch {
                if (stdin == null) return@launch
                try {
                    process.outputStream.bufferedWriter().use { w ->
                        stdin.forEachIndexed { i, line ->
                            w.write(line)
                            w.newLine()
                            onStdinWritten(i + 1)
                        }
                    }
                } catch (_: IOException) {
                    // O processo encerrou antes de ler tudo (pipe quebrado): o código de saída conta o que houve.
                }
            }

            val code = try {
                runInterruptible { process.waitFor() }
            } catch (e: CancellationException) {
                process.destroyForcibly()
                throw e
            }
            out.join()
            err.join()
            writer.join()
            code
        }
    }

    private companion object {
        /** O que um processo com ambiente próprio ainda herda. */
        val basicVariables = setOf(
            "PATH", "LANG", "TMPDIR", "TEMP", "TMP", "SYSTEMROOT", "WINDIR", "SYSTEMDRIVE", "COMSPEC", "PATHEXT",
            "HTTP_PROXY", "HTTPS_PROXY", "ALL_PROXY", "NO_PROXY", "SSL_CERT_FILE", "SSL_CERT_DIR",
        )
    }
}
