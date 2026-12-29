package io.github.romulofer.inviscan

import io.github.romulofer.inviscan.platform.DnsResolver
import io.github.romulofer.inviscan.platform.FileSystem
import io.github.romulofer.inviscan.platform.HttpTransport
import io.github.romulofer.inviscan.platform.KeyValueStore
import io.github.romulofer.inviscan.platform.PlatformEnv
import io.github.romulofer.inviscan.platform.ProcessRunner
import io.github.romulofer.inviscan.platform.SecretCipher
import io.github.romulofer.inviscan.platform.ToolPlatform
import io.github.romulofer.inviscan.repository.AnnotationsRepository
import io.github.romulofer.inviscan.repository.DnsSettings
import io.github.romulofer.inviscan.repository.KeyedSource
import io.github.romulofer.inviscan.repository.LivenessSettings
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
import io.github.romulofer.inviscan.service.queue.ScanQueue
import io.github.romulofer.inviscan.service.related.RelatedAssetFinder
import io.github.romulofer.inviscan.service.scan.CommandKeys
import io.github.romulofer.inviscan.service.scan.CrtshStage
import io.github.romulofer.inviscan.service.scan.SubprocessStages
import io.github.romulofer.inviscan.service.source.PassiveSources
import io.github.romulofer.inviscan.util.Binaries
import io.github.romulofer.inviscan.util.secretValues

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
) {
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

    private val subprocess = SubprocessStages(env, fs, RecordingProcessRunner(processes), prefs, binaries)
    val subprocessStages: SubprocessStages get() = subprocess

    val scanService = ScanService(
        env, fs,
        DefaultStageRunners(
            subprocess, CrtshStage(http, prefs), http,
            PassiveSources(http, keyOf = { stage -> KeyedSource.of(stage)?.let(sourceKeys::get) }),
            dnsSettings::asnLookup, takeoverRules::load, ::newDnsResolver,
        ),
        installer, history, secrets = sourceKeys::secrets, customCommands = { CommandKeys.customized(prefs) },
        prefersHttprobe = livenessSettings::prefersHttprobe, enabledSources = sourceSettings::enabled,
    )

    val scanRunner = ScanRunner(scanService, profiles, sourceKeys::secrets)

    val checkpoints = CheckpointStore(env, fs)
    val resumes = ResumePlanner(checkpoints, profiles)

    /** Todo scan passa por ela: só um roda por vez. */
    val queue = ScanQueue(QueueRepository(env, fs), scanRunner)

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

    /** Resolvedor para uma etapa, com o servidor escolhido nas Configurações. A auditoria registra o servidor, não cada consulta. */
    private suspend fun newDnsResolver(): DnsResolver {
        val endpoint = dnsSettings.endpoint
        CommandRecorder.record(listOf("GET", endpoint))
        return FallbackResolver(DohResolver(http, endpoint), systemDns)
    }

    init {
        installer.registerBinDir()
    }
}
