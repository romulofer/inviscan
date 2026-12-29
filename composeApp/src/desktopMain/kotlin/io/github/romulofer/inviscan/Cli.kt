package io.github.romulofer.inviscan

import io.github.romulofer.inviscan.i18n.changesSummary
import io.github.romulofer.inviscan.i18n.monitorRunStatusName
import io.github.romulofer.inviscan.model.AuthorizationAck
import io.github.romulofer.inviscan.model.MonitorRunStatus
import io.github.romulofer.inviscan.service.ScanRequest
import io.github.romulofer.inviscan.service.ScanRunOutcome
import io.github.romulofer.inviscan.service.queue.QueueListener
import io.github.romulofer.inviscan.service.queue.ScanJob
import io.github.romulofer.inviscan.ui.ScanTarget
import io.github.romulofer.inviscan.ui.checkScanTarget
import io.github.romulofer.inviscan.util.TimeSource
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.seconds

/** Códigos de saída, documentados em `docs/MONITORS.md`. */
object ExitCode {
    const val OK = 0

    /** Um scan falhou ou foi interrompido. */
    const val FAILED = 1
    const val USAGE = 2

    /** Outro InviScan está aberto. Em `--monitors` não é erro: os monitores rodam nele. */
    const val BUSY = 3
}

/** Uso sem janela, por cron, systemd ou launchd. Quem chama responde pela autorização. */
class Cli(
    private val container: AppContainer,
    private val lock: InstanceLock,
    private val notifier: DesktopNotifier,
    private val out: (String) -> Unit = ::println,
) {
    private val s get() = container.strings()

    /** Roda [command] e devolve o código de saída. */
    suspend fun run(command: CliCommand): Int = when (command) {
        CliCommand.Help -> ExitCode.OK.also { out(s.cliUsage) }
        is CliCommand.Invalid -> usageError(command.message)
        CliCommand.ListProfiles -> ExitCode.OK.also { container.profiles.getAll().forEach { out("${it.id}  ${it.name}") } }
        CliCommand.Monitors -> if (lock.tryAcquire()) runMonitors() else ExitCode.OK.also { out(s.cliAlreadyRunning) }
        is CliCommand.Scan -> scan(command)
    }

    private fun usageError(message: String): Int {
        out(message)
        out(s.cliUsage)
        return ExitCode.USAGE
    }

    private suspend fun scan(command: CliCommand.Scan): Int {
        val profile = command.profile?.let { wanted ->
            val all = container.profiles.getAll()
            // Sem o perfil não há escopo nem limites: na dúvida, não escaneia.
            all.firstOrNull { it.id == wanted } ?: all.filter { it.name == wanted }.singleOrNull() ?: return usageError(s.cliUnknownProfile(wanted))
        }
        val domain = when (val target = checkScanTarget(s, command.domain, command.preset, profile)) {
            is ScanTarget.Ok -> target.domain
            is ScanTarget.Invalid -> return usageError(target.error)
        }
        if (!command.preset.isPassiveOnly && !command.authorized) return usageError(s.cliNeedsAuthorization)
        if (!lock.tryAcquire()) return ExitCode.BUSY.also { out(s.cliAlreadyRunning) }

        val authorization = if (command.preset.isPassiveOnly) null else AuthorizationAck("--authorized", TimeSource.System.now())
        var code = ExitCode.FAILED
        container.queue.addListener(object : QueueListener {
            override fun onLog(line: String) = out(line)
            override suspend fun onFinish(job: ScanJob, outcome: ScanRunOutcome?) {
                if ((outcome as? ScanRunOutcome.Completed)?.result?.record != null) code = ExitCode.OK
            }
        })
        container.queue.add(ScanRequest(domain, command.preset, profile?.id, authorization))
        container.queue.drain(container::strings)
        return code
    }

    private suspend fun runMonitors(): Int {
        val ran = linkedSetOf<String>()
        container.queue.addListener(object : QueueListener {
            override fun onStart(job: ScanJob) { ran += job.id }
            override fun onLog(line: String) = out(line)
        })
        val startedAt = kotlin.time.Clock.System.now()
        container.monitors.runDue()
        val finished = container.monitors.monitors.value.mapNotNull { monitor ->
            // Uma execução recusada antes de virar scan também precisa aparecer.
            monitor.lastRun?.takeIf { it.scanId in ran || it.startedAt >= startedAt }?.let { monitor to it }
        }
        if (finished.isEmpty()) out(s.cliNoMonitorsDue)
        for ((monitor, run) in finished) {
            val details = run.message ?: run.changes?.let { changesSummary(s, it) } ?: s.monitorFirstRun
            out(s.cliMonitorResult(monitor.domain, monitorRunStatusName(s, run.status), details))
        }
        if (notifier.vanishesOnExit) delay(5.seconds)
        return if (finished.all { (_, run) -> run.status == MonitorRunStatus.Done }) ExitCode.OK else ExitCode.FAILED
    }
}
