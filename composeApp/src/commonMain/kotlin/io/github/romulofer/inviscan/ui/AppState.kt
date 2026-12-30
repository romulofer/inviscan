package io.github.romulofer.inviscan.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.romulofer.inviscan.AppContainer
import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.i18n.StringsEn
import io.github.romulofer.inviscan.i18n.StringsPt
import io.github.romulofer.inviscan.model.AuthorizationAck
import io.github.romulofer.inviscan.model.HostAnnotation
import io.github.romulofer.inviscan.model.Monitor
import io.github.romulofer.inviscan.model.ProgramProfile
import io.github.romulofer.inviscan.model.ScanPreset
import io.github.romulofer.inviscan.model.ScanRecord
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.model.WindowOverride
import io.github.romulofer.inviscan.platform.isAndroid
import io.github.romulofer.inviscan.repository.KeyedSource
import io.github.romulofer.inviscan.repository.SourceKeysStatus
import io.github.romulofer.inviscan.service.ChecksumMismatchException
import io.github.romulofer.inviscan.service.ScanRequest
import io.github.romulofer.inviscan.service.UnsupportedPlatformException
import io.github.romulofer.inviscan.service.audit.AuditVerdict
import io.github.romulofer.inviscan.service.audit.ReplayPlan
import io.github.romulofer.inviscan.service.checkpoint.ResumePlan
import io.github.romulofer.inviscan.service.queue.JobStatus
import io.github.romulofer.inviscan.service.window.ClosedWindow
import io.github.romulofer.inviscan.util.ExportFormat
import io.github.romulofer.inviscan.util.RelatedAsset
import io.github.romulofer.inviscan.util.TimeSource
import io.github.romulofer.inviscan.util.androidUnsupportedTools
import io.github.romulofer.inviscan.util.toolManifest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ToolState { Installed, Missing, Bundled, Unsupported }

/** Estado de uma ferramenta de scan para a tela de Configurações. */
class ToolStatus(val name: String, val state: ToolState)

enum class ThemeChoice { System, Light, Dark }

enum class Lang(val code: String) { Pt("pt"), En("en") }

/** Estado da UI: preferências, scan em andamento e histórico. */
class AppState(val container: AppContainer, private val scope: CoroutineScope) {
    private val prefs = container.prefs

    var lang by mutableStateOf(if (prefs.getString(AppContainer.LOCALE_KEY) == "en") Lang.En else Lang.Pt)
        private set
    var theme by mutableStateOf(
        ThemeChoice.entries.firstOrNull { it.name == prefs.getString("theme_mode") } ?: ThemeChoice.System,
    )
        private set

    val strings: Strings get() = if (lang == Lang.En) StringsEn else StringsPt

    fun changeLang(value: Lang) {
        lang = value
        prefs.putString(AppContainer.LOCALE_KEY, value.code)
    }

    fun changeTheme(value: ThemeChoice) {
        theme = value
        prefs.putString("theme_mode", value.name)
    }

    // Preset e perfil
    var preset by mutableStateOf(container.presets.load())
        private set
    var customStages by mutableStateOf(
        if (preset.id == ScanPreset.CustomId) preset.stages else ScanPreset.Quick.stages,
    )
        private set
    var profiles by mutableStateOf(container.profiles.getAll())
        private set
    var activeProfileId by mutableStateOf(container.profiles.activeId())
        private set

    val activeProfile: ProgramProfile? get() = container.profiles.getActive()

    fun selectPreset(p: ScanPreset) {
        preset = p
        container.presets.save(p)
    }

    fun changeCustomStages(stages: Set<ScanStage>) {
        customStages = stages
        selectPreset(ScanPreset.custom(stages))
    }

    /** Fontes passivas opcionais ligadas nas Configurações. */
    var enabledSources by mutableStateOf(container.sourceSettings.enabled)
        private set

    fun setSource(source: ScanStage, on: Boolean) {
        container.sourceSettings.set(source, on)
        enabledSources = container.sourceSettings.enabled
    }

    fun setActiveProfile(id: String?) {
        container.profiles.setActive(id)
        activeProfileId = id
    }

    /** Perfil para edição, com os valores sensíveis da sessão preenchidos. */
    fun profileForEdit(id: String): ProgramProfile? =
        container.profiles.getAll().firstOrNull { it.id == id }?.let(container.profiles::withSecrets)

    fun addProfile(profile: ProgramProfile) {
        container.profiles.save(profile)
        profiles = container.profiles.getAll()
        // A janela dele pode ter mudado.
        inApp { container.startQueue() }
    }

    fun updateProfile(profile: ProgramProfile) = addProfile(profile)

    fun deleteProfile(id: String) {
        container.profiles.delete(id)
        profiles = container.profiles.getAll()
        activeProfileId = container.profiles.activeId()
        inApp { container.startQueue() }
    }

    // Histórico
    var history by mutableStateOf<List<ScanRecord>>(emptyList())
        private set

    fun reloadHistory() {
        scope.launch {
            history = withContext(Dispatchers.IO) { runCatching { container.history.getAll() }.getOrDefault(emptyList()) }
        }
    }

    fun removeRecord(id: String) = scope.launch {
        withContext(Dispatchers.IO) {
            container.history.removeById(id)
            container.checkpoints.delete(id)
        }
        reloadHistory()
    }

    fun clearHistory() = scope.launch {
        withContext(Dispatchers.IO) {
            container.history.clear()
            container.checkpoints.keepOnly(emptySet())
        }
        reloadHistory()
    }

    var selectedRecord by mutableStateOf<ScanRecord?>(null)
        private set
    var selectedArtifacts by mutableStateOf<ScanArtifacts?>(null)
        private set
    /** Calculados depois de [selectedArtifacts]: dependem de outros scans. */
    var selectedRelated by mutableStateOf<List<RelatedAsset>>(emptyList())
        private set
    private var artifactsJob: Job? = null
    /** Favoritos e notas do domínio selecionado, indexados pelo host. */
    var selectedAnnotations by mutableStateOf<Map<String, HostAnnotation>>(emptyMap())
        private set
    var annotationError by mutableStateOf<String?>(null)
        private set
    private var annotationsJob: Job? = null

    /** Seleciona [record] e carrega seus artefatos fora da thread principal. */
    fun selectRecord(record: ScanRecord) {
        clearSelectedRecord()
        selectedRecord = record
        artifactsJob = scope.launch {
            val loaded = withContext(Dispatchers.IO) { loadScanArtifacts(container.fs, record) }
            selectedArtifacts = loaded
            selectedRelated = try {
                withContext(Dispatchers.IO) { container.relatedAssets.find(record, loaded.hosts.hosts) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                // Sem o histórico, o resto do scan continua disponível.
                emptyList()
            }
        }
        annotationsJob = scope.launch {
            container.annotations.revision.collect {
                selectedAnnotations = withContext(Dispatchers.IO) {
                    runCatching { container.annotations.forDomain(record.domain) }.getOrDefault(emptyMap())
                }
            }
        }
    }

    fun setFavorite(host: String, favorite: Boolean) = annotate { container.annotations.setFavorite(it, host, favorite) }

    fun setNote(host: String, note: String) = annotate { container.annotations.setNote(it, host, note) }

    /** Roda [change] no domínio selecionado. Continua mesmo que a tela feche logo depois. */
    private fun annotate(change: suspend (domain: String) -> Unit) {
        val domain = selectedRecord?.domain ?: return
        val s = strings
        scope.launch {
            try {
                withContext(Dispatchers.IO) { change(domain) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                annotationError = s.annotationSaveError(e.message ?: e)
            }
        }
    }

    fun dismissAnnotationError() {
        annotationError = null
    }

    /**
     * Exporta [record], ou só os hosts de [only], e devolve a mensagem para o
     * usuário, de sucesso ou de falha.
     */
    suspend fun exportScan(record: ScanRecord, format: ExportFormat, only: Set<String>? = null): String {
        val s = strings
        return try {
            s.resultsExportedTo(withContext(Dispatchers.IO) { container.exporter.export(record, format, s, only) })
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            s.exportResultsError(e.message ?: e)
        }
    }

    /** Confere os arquivos de [record], ou `null` se ele é anterior à auditoria. */
    suspend fun verifyAudit(record: ScanRecord): AuditVerdict? = withContext(Dispatchers.IO) { container.audits.verify(record) }

    suspend fun planRepeat(record: ScanRecord): ReplayPlan = withContext(Dispatchers.IO) { container.replayer.plan(record) }

    /** Confirmação dada agora no diálogo de autorização. */
    fun acknowledgeAuthorization() = AuthorizationAck(strings.authDialogCheckbox, TimeSource.System.now())

    fun clearSelectedRecord() {
        artifactsJob?.cancel()
        annotationsJob?.cancel()
        selectedRecord = null
        selectedArtifacts = null
        selectedRelated = emptyList()
        selectedAnnotations = emptyMap()
        annotationError = null
    }

    // Scan
    val live get() = container.liveScan
    val queue get() = container.queue

    /** Lê a fila, os monitores e o que ficou interrompido, e acompanha o histórico. Chame ao abrir a tela. Não inicia nenhum scan. */
    fun restoreQueue() {
        scope.launch(Dispatchers.IO) {
            queue.restore()
            // Também lê o histórico pela primeira vez.
            container.history.revision.collect { reloadHistory() }
        }
        inApp { container.monitors.restore() }
    }

    /** Scan de [domain] com o preset e o perfil selecionados. */
    fun requestFor(domain: String, authorization: AuthorizationAck? = null) = ScanRequest(domain, preset, activeProfile?.id, authorization)

    /** Nulo se a janela deixa [request] rodar agora. */
    fun closedWindow(request: ScanRequest): ClosedWindow? = container.windows.closed(request.profileId, request.window)

    /** Confirmação dada agora no diálogo da janela fechada. */
    fun confirmOutsideWindow() = WindowOverride(strings.windowOverrideCheckbox, TimeSource.System.now())

    /** Deixa o pedido [id] da fila, que espera a janela, rodar já. */
    fun overrideJobWindow(id: String) = inApp {
        queue.overrideWindow(id, confirmOutsideWindow())
        container.startQueue()
    }

    /** Põe [request] na fila. Devolve se ele roda já, sem esperar outro scan. */
    fun startScan(request: ScanRequest): Boolean = enqueue { queue.add(request) }

    suspend fun planResume(record: ScanRecord): ResumePlan = withContext(Dispatchers.IO) { container.resumes.plan(record) }

    /** Continua o scan interrompido [scanId]. Devolve o mesmo que [startScan]. */
    fun resumeScan(scanId: String, request: ScanRequest): Boolean = enqueue { queue.resume(scanId, request) }

    fun continueQueue() {
        enqueue { queue.releaseHeld() }
    }

    private fun enqueue(add: suspend () -> Unit): Boolean {
        val runsNow = queue.jobs.value.none { it.status == JobStatus.Queued || it.status == JobStatus.Running }
        inApp {
            add()
            container.startQueue()
        }
        return runsNow
    }

    fun cancelJob(id: String) {
        inApp { queue.cancel(id) }
    }

    fun clearFinishedJobs() {
        inApp { queue.clearFinished() }
    }

    fun cancelScan() {
        queue.jobs.value.firstOrNull { it.status == JobStatus.Running }?.let { cancelJob(it.id) }
    }

    /** Continua mesmo que a tela feche logo depois. */
    private fun inApp(block: suspend () -> Unit) {
        container.scope.launch { block() }
    }

    // Monitores
    val monitors get() = container.monitors.monitors

    /** Cria um monitor, que já roda pela primeira vez. */
    fun addMonitor(monitor: Monitor) = inApp {
        container.monitors.add(monitor)
        container.monitors.tick()
    }

    fun setMonitorEnabled(id: String, enabled: Boolean) = inApp { container.monitors.setEnabled(id, enabled) }

    fun runMonitor(id: String, windowOverride: WindowOverride? = null) = inApp { container.monitors.runNow(id, windowOverride) }

    fun removeMonitor(id: String) = inApp { container.monitors.remove(id) }

    /** Scan [id] do histórico, ou `null` se foi apagado. */
    suspend fun findRecord(id: String): ScanRecord? =
        withContext(Dispatchers.IO) { runCatching { container.history.getAll() }.getOrDefault(emptyList()).firstOrNull { it.id == id } }

    // Chaves de API
    var sourceKeys by mutableStateOf<SourceKeysStatus?>(null)
        private set
    var sourceKeysError by mutableStateOf<String?>(null)
        private set

    fun refreshSourceKeys() = changeSourceKeys {}

    fun saveSourceKey(source: KeyedSource, value: String, sessionOnly: Boolean) =
        changeSourceKeys { container.sourceKeys.set(source, value, sessionOnly) }

    /** Sem a chave, a fonte não roda: também a desliga. */
    fun removeSourceKey(source: KeyedSource) {
        ScanStage.fromName(source.id)?.let { setSource(it, false) }
        changeSourceKeys { container.sourceKeys.remove(source) }
    }

    private fun changeSourceKeys(change: suspend () -> Unit) {
        val s = strings
        scope.launch(Dispatchers.IO) {
            sourceKeysError = try {
                change()
                null
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                s.sourceKeyError(e.message ?: e)
            }
            // Mesmo após uma falha, mostra o que de fato ficou guardado.
            runCatching { container.sourceKeys.status() }
                .onSuccess { sourceKeys = it }
                .onFailure { sourceKeysError = s.sourceKeyError(it.message ?: it) }
        }
    }

    // Ferramentas
    var tools by mutableStateOf<List<ToolStatus>>(emptyList())
        private set
    var toolProgress by mutableStateOf<Map<String, Float?>>(emptyMap())
        private set
    var toolErrors by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    var isInstallingTools by mutableStateOf(false)
        private set

    private val onAndroid get() = container.env.isAndroid

    /** `false` se a etapa depende de uma ferramenta que não existe nesta plataforma. */
    fun canRun(stage: ScanStage): Boolean = !onAndroid || stage.tool !in androidUnsupportedTools

    fun refreshTools() {
        val installer = container.installer
        tools = toolManifest.keys.map { name ->
            val unsupported = onAndroid && name in androidUnsupportedTools
            val installed = !unsupported && runCatching { installer.resolve(name) != null }.getOrDefault(false)
            ToolStatus(
                name,
                when {
                    unsupported -> ToolState.Unsupported
                    installed && onAndroid -> ToolState.Bundled
                    installed -> ToolState.Installed
                    else -> ToolState.Missing
                },
            )
        }
    }

    fun install(tool: String) = runToolInstall(listOf(tool))

    fun installMissing() = runToolInstall(null)

    private fun runToolInstall(only: List<String>?) {
        if (onAndroid || isInstallingTools) return
        val s = strings
        isInstallingTools = true
        scope.launch(Dispatchers.IO) {
            try {
                val targets = only ?: container.installer.missing()
                toolErrors = toolErrors - targets.toSet()
                for (tool in targets) {
                    toolProgress = toolProgress + (tool to 0f)
                    try {
                        container.installer.install(tool) { r, t ->
                            toolProgress = toolProgress + (tool to if (t > 0) (r.toFloat() / t).coerceIn(0f, 1f) else null)
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        toolErrors = toolErrors + (tool to toolErrorMessage(s, tool, e))
                    } finally {
                        toolProgress = toolProgress - tool
                    }
                }
            } finally {
                isInstallingTools = false
                refreshTools()
            }
        }
    }

    private fun toolErrorMessage(s: Strings, tool: String, e: Exception): String = when (e) {
        is ChecksumMismatchException -> s.toolErrorChecksum(tool)
        is UnsupportedPlatformException -> s.toolErrorUnsupported(tool, e.abi.toString())
        else -> s.toolErrorGeneric(tool, e.message ?: e)
    }
}
