package io.github.romulofer.inviscan

import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.i18n.StringsEn
import io.github.romulofer.inviscan.i18n.StringsPt
import io.github.romulofer.inviscan.platform.DnsException
import io.github.romulofer.inviscan.platform.DnsResolver
import io.github.romulofer.inviscan.platform.FileSystem
import io.github.romulofer.inviscan.platform.HttpTransport
import io.github.romulofer.inviscan.platform.KeyValueStore
import io.github.romulofer.inviscan.platform.Notifier
import io.github.romulofer.inviscan.platform.PlatformEnv
import io.github.romulofer.inviscan.platform.ProcessRunner
import io.github.romulofer.inviscan.platform.SecretCipher
import io.github.romulofer.inviscan.platform.ToolPlatform
import io.github.romulofer.inviscan.repository.AnnotationsRepository
import io.github.romulofer.inviscan.repository.DnsSettings
import io.github.romulofer.inviscan.repository.KeyedSource
import io.github.romulofer.inviscan.repository.LivenessSettings
import io.github.romulofer.inviscan.repository.MonitorRepository
import io.github.romulofer.inviscan.repository.ProfileRepository
import io.github.romulofer.inviscan.repository.QueueRepository
import io.github.romulofer.inviscan.repository.ScanHistoryRepository
import io.github.romulofer.inviscan.repository.ScanPresetRepository
import io.github.romulofer.inviscan.repository.SourceKeys
import io.github.romulofer.inviscan.repository.SourceSettings
import io.github.romulofer.inviscan.repository.TakeoverRulesStore
import io.github.romulofer.inviscan.service.DefaultStageRunners
import io.github.romulofer.inviscan.service.ScanExporter
import io.github.romulofer.inviscan.service.ScanRunner
import io.github.romulofer.inviscan.service.ScanService
import io.github.romulofer.inviscan.service.ToolInstaller
import io.github.romulofer.inviscan.service.audit.AuditStore
import io.github.romulofer.inviscan.service.audit.CommandRecorder
import io.github.romulofer.inviscan.service.audit.RecordingProcessRunner
import io.github.romulofer.inviscan.service.audit.ScanReplayer
import io.github.romulofer.inviscan.service.checkpoint.CheckpointStore
import io.github.romulofer.inviscan.service.checkpoint.ResumePlanner
import io.github.romulofer.inviscan.service.dns.DohResolver
import io.github.romulofer.inviscan.service.dns.FallbackResolver
import io.github.romulofer.inviscan.service.monitor.MonitorService
import io.github.romulofer.inviscan.service.nuclei.TemplateStore
import io.github.romulofer.inviscan.service.queue.ScanQueue
import io.github.romulofer.inviscan.service.related.RelatedAssetFinder
import io.github.romulofer.inviscan.service.scan.CommandKeys
import io.github.romulofer.inviscan.service.scan.CrtshStage
import io.github.romulofer.inviscan.service.scan.IsolatedTools
import io.github.romulofer.inviscan.service.scan.SubprocessStages
import io.github.romulofer.inviscan.service.source.PassiveSources
import io.github.romulofer.inviscan.service.window.ScanWindows
import io.github.romulofer.inviscan.ui.LiveScan
import io.github.romulofer.inviscan.util.Binaries
import io.github.romulofer.inviscan.util.secretValues
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Dependências do app, montadas uma vez pelo ponto de entrada de cada plataforma. */
class AppContainer(
    val env: PlatformEnv,
    val fs: FileSystem,
    val processes: ProcessRunner,
    val http: HttpTransport,
    toolPlatform: ToolPlatform,
    val prefs: KeyValueStore,
    private val systemDns: DnsResolver,
    cipher: SecretCipher,
    notifier: Notifier = Notifier.None,
) {
    /** Vive tanto quanto o app: um scan não pode parar porque uma tela fechou. */
    val scope = CoroutineScope(
        // Uma falha inesperada (disco cheio, arquivo ilegível) não pode derrubar o app.
        SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, error -> error.printStackTrace() },
    )

    val binaries = Binaries(env, fs)
    val installer = ToolInstaller(env, fs, toolPlatform, binaries)
    val history = ScanHistoryRepository(env, fs)
    val annotations = AnnotationsRepository(env, fs)
    val profiles = ProfileRepository(prefs)
    val presets = ScanPresetRepository(prefs)
    val dnsSettings = DnsSettings(prefs)
    val livenessSettings = LivenessSettings(prefs)
    val sourceKeys = SourceKeys(env, fs, cipher)
    val sourceSettings = SourceSettings(prefs)
    val takeoverRules = TakeoverRulesStore(env, fs)

    private val recorded = RecordingProcessRunner(processes)
    private val subprocess = SubprocessStages(env, fs, recorded, prefs, binaries)
    val subprocessStages: SubprocessStages get() = subprocess

    val scanService = ScanService(
        env, fs,
        DefaultStageRunners(
            subprocess, IsolatedTools(env, fs, recorded, prefs, binaries, TemplateStore(env, fs, toolPlatform), ::toolDohEndpoint), CrtshStage(http, prefs), http,
            PassiveSources(http, keyOf = { stage -> KeyedSource.of(stage)?.let(sourceKeys::get) }),
            dnsSettings::asnLookup, takeoverRules::load, ::newDnsResolver,
        ),
        installer, history, secrets = sourceKeys::secrets, customCommands = { CommandKeys.customized(prefs) },
        prefersHttprobe = livenessSettings::prefersHttprobe, enabledSources = sourceSettings::enabled,
    )

    val scanRunner = ScanRunner(scanService, profiles, sourceKeys::secrets)

    val checkpoints = CheckpointStore(env, fs)
    val resumes = ResumePlanner(checkpoints, profiles)

    val windows = ScanWindows(profiles)

    /** Todo scan passa por ela: só um roda por vez. */
    val queue = ScanQueue(QueueRepository(env, fs), scanRunner, windows)

    val liveScan = LiveScan().also(queue::addListener)

    val monitors = MonitorService(
        MonitorRepository(env, fs), queue, scanRunner, profiles, history, windows, fs, notifier, ::strings, startQueue = ::startQueue,
    ).also(queue::addListener)

    /** Scan que o usuário pediu para ver fora do app, num aviso. A interface o abre e volta a `null`. */
    val scanToOpen = MutableStateFlow<String?>(null)

    val audits = AuditStore(fs)
    val relatedAssets = RelatedAssetFinder(fs, history)
    val replayer = ScanReplayer(
        fs, installer, profiles, { CommandKeys.customized(prefs) }, sourceKeys::secrets,
        livenessSettings::prefersHttprobe, sourceSettings::enabled, takeoverRules::load,
    )

    /** Mascara as chaves de API e os cabeçalhos sigilosos de todos os perfis. */
    val exporter = ScanExporter(env, fs, annotations, secrets = {
        sourceKeys.secrets() + profiles.getAll().flatMap { secretValues(profiles.withSecrets(it).headers) }
    })

    /** Textos no idioma escolhido, também para quem roda sem interface. */
    fun strings(): Strings = stringsOf(prefs)

    /** Roda o que a fila puder rodar agora, sem esperar por ela. */
    fun startQueue() {
        scope.launch { queue.drain(::strings) }
    }

    /** Faz a fila andar quando uma janela abre, enquanto o app estiver aberto. Chame uma vez. */
    fun watchWindows() {
        scope.launch { queue.watchWindows(::startQueue) }
    }

    /** Interrompe o que estiver rodando e espera o progresso ser gravado, por no máximo [timeout]. */
    suspend fun shutdown(timeout: Duration = 5.seconds) {
        withTimeoutOrNull(timeout) { scope.coroutineContext.job.cancelAndJoin() }
    }

    /** Resolvedor para uma etapa, com o servidor escolhido nas Configurações. A auditoria registra o servidor, não cada consulta. */
    private suspend fun newDnsResolver(): DnsResolver {
        val endpoint = dnsSettings.endpoint
        CommandRecorder.record(listOf("GET", endpoint))
        return FallbackResolver(DohResolver(http, endpoint), systemDns)
    }

    /** Servidor DNS para as ferramentas que resolvem nomes sozinhas, ou `null` se ele não responde. */
    private suspend fun toolDohEndpoint(): String? {
        val endpoint = dnsSettings.endpoint
        CommandRecorder.record(listOf("GET", endpoint))
        return try {
            DohResolver(http, endpoint).resolve("example.com")
            endpoint
        } catch (_: DnsException) {
            null
        }
    }

    init {
        installer.registerBinDir()
    }

    companion object {
        const val LOCALE_KEY = "locale"

        fun stringsOf(prefs: KeyValueStore): Strings = if (prefs.getString(LOCALE_KEY) == "en") StringsEn else StringsPt
    }
}
