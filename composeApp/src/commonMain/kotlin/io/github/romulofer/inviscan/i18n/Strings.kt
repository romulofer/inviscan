package io.github.romulofer.inviscan.i18n

/** Textos da interface. Uma implementação por idioma (pt-BR e en). */
interface Strings {
    val appTitle: String
    val homeTitle: String
    val scanUrlLabel: String
    val clearField: String
    val scanButton: String
    val settingsTitle: String
    val previousScans: String
    val refresh: String
    val clearHistory: String
    val clearHistoryQuestion: String
    val clearHistoryConfirm: String
    val cancel: String
    val clearAction: String
    val historyCleared: String
    fun loadHistoryError(error: Any): String
    val noScansYet: String
    val removeItemQuestion: String
    fun domainLabel(domain: String): String
    val remove: String
    fun scanListSubtitle(started: String, finished: String, count: Int): String
    val scanSubdomainsTitle: String
    val scanning: String
    val verifyingHttprobe: String
    val executionLog: String
    val copyLogs: String
    val saveLogsToFile: String
    val logsCopied: String
    val noLogsToSave: String
    fun logsSavedAt(path: String): String
    fun saveLogsFailed(error: Any): String
    val resultsTitle: String
    val exportMenu: String
    val exportTxtHosts: String
    val exportTxtUrls: String
    fun reportTitle(domain: String): String
    val reportSummarySection: String
    val reportStarted: String
    val reportFinished: String
    val reportPreset: String
    val reportHosts: String
    val reportActiveHosts: String
    val reportScopeSection: String
    val reportNoProfile: String
    val reportProgram: String
    val reportIncluded: String
    val reportExcluded: String
    val reportOutOfScopeHosts: String
    val reportSkippedStages: String
    val reportFindingsSection: String
    val reportNotesSection: String
    /** Etapa, duração, subdomínios novos. */
    val reportTimingColumns: List<String>
    /** Host, URLs, status, título, tecnologias, IPs, rótulos. */
    val reportHostColumns: List<String>
    /** Severidade, host, tipo, evidência, fonte. */
    val reportFindingColumns: List<String>
    fun resultsExportedTo(path: String): String
    fun exportResultsError(error: Any): String
    fun sectionWithCount(title: String, count: Int): String
    val subdomainsFoundSection: String
    val activeSubdomainsSection: String
    val juicyTargetsSection: String
    val scanDetailsTitle: String
    val openFolder: String
    val noOutputDir: String
    fun statusChip(status: String): String
    fun startedChip(value: String): String
    fun finishedChip(value: String): String
    fun subdomainsChip(count: Int): String
    fun directoryLabel(value: String): String
    val juicyTargetsTitle: String
    fun foundCount(count: Int): String
    val noJuicyTargets: String
    val openScanFolder: String
    val juicyTargetDialogTitle: String
    val close: String
    val screenshotsTitle: String
    val noScreenshots: String
    val openScreenshotsFolder: String
    val textJsonFiles: String
    val otherArtifacts: String
    fun largeFile(bytes: Int): String
    val openManually: String
    fun couldNotOpen(error: Any): String
    val commandsSaved: String
    val restoreDefault: String
    val ffufCommandLabel: String
    val subfinderCommandLabel: String
    val assetfinderCommandLabel: String
    val gowitnessCommandLabel: String
    val crtshCommandLabel: String
    val ffufCommandHelper: String
    val domainPlaceholderHelper: String
    val assetfinderCommandHelper: String
    val crtshCommandHelper: String
    val dnsSectionTitle: String
    val dnsSectionHelper: String
    val dnsCustom: String
    val dnsCustomUrlLabel: String
    val dnsCustomUrlHelper: String
    val dnsCustomUrlInvalid: String
    val sourceKeysSectionTitle: String
    val sourceKeysSectionHelper: String
    val sourceCertSpotterHelper: String
    val sourceWaybackHelper: String
    val sourceCommonCrawlHelper: String
    val sourceSecurityTrailsHelper: String
    val sourceShodanHelper: String
    val sourceVirusTotalHelper: String
    val sourceNeedsKey: String
    val takeoverRulesTitle: String
    val takeoverRulesHelper: String
    fun takeoverRulesBundled(version: String, providers: Int): String
    fun takeoverRulesImported(version: String, providers: Int): String
    val takeoverRulesImport: String
    val takeoverRulesReset: String
    val takeoverRulesImportHint: String
    fun takeoverRulesInvalid(problem: String): String
    val sourceKeysUnreadable: String
    val sourceKeyMissing: String
    val sourceKeySaved: String
    val sourceKeySession: String
    val sourceKeyInvalid: String
    val sourceKeySessionOnlyLabel: String
    val sourceKeySaveAction: String
    val sourceKeyRemoveAction: String
    fun sourceKeyInputLabel(source: String): String
    fun sourceKeyError(error: Any): String
    val saveAllButton: String
    val languageLabel: String
    val languagePortuguese: String
    val languageEnglish: String
    val themeLabel: String
    val themeSystem: String
    val themeLight: String
    val themeDark: String
    val presetSectionTitle: String
    val presetPassive: String
    val presetPassiveDesc: String
    val presetQuick: String
    val presetQuickDesc: String
    val presetComplete: String
    val presetCompleteDesc: String
    val presetDiscreet: String
    val presetDiscreetDesc: String
    val presetCustom: String
    val presetCustomDesc: String
    fun presetExtraSources(names: String): String
    val noiseNone: String
    val noiseLow: String
    val noiseHigh: String
    val stageSubfinder: String
    val stageAssetfinder: String
    val stageCrtsh: String
    val stageFfuf: String
    val stageDns: String
    fun stageSource(name: String): String
    val stageCandidates: String
    val stageVirtualHosts: String
    fun stageVirtualHostsDetail(names: Int, addresses: Int): String
    val stageHttprobe: String
    val stageTakeover: String
    val stageGowitness: String
    val stagePassiveTag: String
    val stageActiveTag: String
    val customNeedsHttprobe: String
    val customNeedsDns: String
    val customNoStages: String
    val authDialogTitle: String
    fun authDialogIntro(domain: String): String
    val authDialogCheckbox: String
    val authDialogLegal: String
    val authDialogStart: String
    val homeProgramsTooltip: String
    val programProfileLabel: String
    val programNoProfile: String
    val programsTitle: String
    val programsEmpty: String
    val programsAdd: String
    val programActive: String
    fun programSummaryLine(headers: Int, scope: Int): String
    val programDeleteQuestion: String
    val programDeleteConfirm: String
    val programNewTitle: String
    val programEditTitle: String
    val programNameLabel: String
    val programNameRequired: String
    val programPlatformLabel: String
    val platformOther: String
    val programUsernameLabel: String
    val programUsernameHelper: String
    val programTemplateButton: String
    val programTemplateNote: String
    val programTemplateNone: String
    val programTemplateNeedsUser: String
    val headersSection: String
    val headersHelp: String
    val headerNameLabel: String
    val headerValueLabel: String
    val headerSensitiveLabel: String
    val headerSensitiveHelp: String
    val headerAdd: String
    val headerRemove: String
    fun headerLimit(max: Int): String
    val headerErrorEmptyName: String
    val headerErrorInvalidName: String
    val headerErrorForbidden: String
    val headerErrorInvalidValue: String
    fun headerErrorTooLong(max: Int): String
    val headerErrorDuplicate: String
    val userAgentLabel: String
    val screenshotsHeadersLabel: String
    val screenshotsHeadersHelp: String
    val scopeSection: String
    val scopeIncludeLabel: String
    val scopeExcludeLabel: String
    val scopeHelp: String
    val scopeImport: String
    val scopeImportHint: String
    val scopeImportInclude: String
    val scopeImportExclude: String
    val scopeImportNothing: String
    val scopeImportApply: String
    val scopeImportPartOfHost: String
    val scopeImportUnsupported: String
    fun scopeImportPreview(valid: Int, invalid: Int): String
    fun scopeInvalidEntries(entries: String): String
    val rateSection: String
    val rateRpsLabel: String
    val rateConcurrencyLabel: String
    val rateHelp: String
    val rateInvalid: String
    val notesLabel: String
    val profileSave: String
    val profileSaved: String
    val summaryTitle: String
    fun summaryHeadersLine(names: String): String
    val summaryNoHeaders: String
    val summaryAffected: String
    val summaryNotAffected: String
    fun summaryScope(include: Int, exclude: Int): String
    val summaryNoScope: String
    fun summaryRate(rps: String, conc: String): String
    val summaryRateDefault: String
    fun scopeBlockedSnack(domain: String, name: String): String
    fun authDialogProfile(name: String): String
    fun sensitiveMissingNote(names: String): String
    fun errorGeneric(error: Any): String
    fun scanProfileNotFound(id: String): String
    fun logSubfinderRunning(command: String): String
    fun logSubfinderError(code: Int): String
    fun logSubfinderFailed(error: Any): String
    fun logSubfinderFound(count: Int): String
    fun logAssetfinderRunning(command: String): String
    fun logAssetfinderError(code: Int): String
    fun logAssetfinderFailed(error: Any): String
    fun logAssetfinderFound(count: Int): String
    fun logCrtshQuerying(url: String): String
    fun logCrtshStatus(status: Int): String
    val logCrtshBadJson: String
    val logCrtshTimeout: String
    fun logCrtshError(error: Any): String
    fun logCrtshAdded(count: Int): String
    fun logSourceQuerying(name: String): String
    fun logSourceNoKey(name: String): String
    fun logSourceStatus(name: String, status: Int): String
    fun logSourceRateLimited(name: String): String
    fun logSourceKeyRejected(name: String, status: Int): String
    fun logSourceBadResponse(name: String): String
    fun logSourceFailed(name: String, error: Any): String
    fun logSourcePartial(name: String): String
    fun logSourceAdded(name: String, count: Int): String
    fun logSourcesOff(names: String): String
    val logFfufEmpty: String
    fun logFfufRunning(command: String): String
    fun logFfufStartFailed(error: Any): String
    fun logFfufError(code: Int): String
    fun logFfufOutputNotFound(path: String): String
    fun logFfufFound(count: Int): String
    fun logFfufJsonError(error: Any): String
    fun logFfufAdded(count: Int): String
    fun logDnsStarting(count: Int): String
    fun logDnsProgress(done: Int, total: Int): String
    fun logDnsDone(resolved: Int, unresolved: Int, unanswered: Int): String
    fun logDnsForgotten(resolved: Int, unresolved: Int): String
    fun logDnsWildcard(zone: String, answers: String): String
    fun logDnsWildcardUnknown(domain: String): String
    fun logDnsWildcardHosts(count: Int): String
    fun logDnsFfufDropped(count: Int): String
    fun logDnsNotProbed(count: Int): String
    val logCandidatesNone: String
    fun logCandidatesStarting(count: Int): String
    fun logCandidatesDone(found: Int, wildcard: Int, unanswered: Int): String
    fun logCandidatesPatterns(patterns: String): String
    val logVirtualHostsNone: String
    fun logVirtualHostsStarting(names: Int, addresses: Int): String
    fun logVirtualHostsNoisy(url: String, count: Int): String
    fun logVirtualHostFound(host: String, urls: String): String
    fun logVirtualHostsDone(count: Int): String
    fun logDanglingCnames(count: Int): String
    val logTakeoverNone: String
    fun logTakeoverStarting(count: Int): String
    fun logTakeoverDone(found: Int, pages: Int): String
    fun logDnsNetworks(identified: Int, total: Int, networks: Int): String
    val logHttprobeNone: String
    fun logHttprobeStarting(count: Int): String
    fun logHttprobeStartFailed(error: Any): String
    fun logHttprobeDone(active: Int, total: Int): String
    fun logHttprobeError(code: Int): String
    val logGowitnessNone: String
    fun logGowitnessTargetsSaved(path: String): String
    fun logGowitnessRunning(command: String): String
    val logGowitnessSuccess: String
    fun logGowitnessError(code: Int): String
    fun logGowitnessFailed(error: Any): String
    fun logBaseDirCreated(path: String): String
    fun logScanDirCreated(path: String): String
    fun logUniqueSaved(path: String): String
    fun logActiveSaved(path: String): String
    fun logTotalUnique(count: Int): String
    fun logJuicySaved(path: String): String
    fun logJuicySaveFailed(error: Any): String
    val logSummaryHeader: String
    fun logSummaryUnique(count: Int): String
    fun logSummaryActive(count: Int): String
    fun logSummaryJuicy(count: Int): String
    fun logSummaryScreenshots(value: String): String
    fun logSummaryDir(path: String): String
    val logNone: String
    fun logProfileApplied(name: String, headers: String): String
    fun logMissingSecret(name: String): String
    val logScreenshotHeadersNote: String
    fun logScopeBlocked(domain: String, name: String): String
    fun logOutOfScope(count: Int): String
    fun logFfufSkippedScope(domain: String): String
    fun logProberStarting(count: Int): String
    fun logProberFound(count: Int): String
    val yes: String
    val no: String
    val logHistoryUpdated: String
    fun logHistoryFailed(error: Any): String
    fun logDownloadingTools(tools: String): String
    fun logToolDownloaded(tool: String): String
    fun logToolDownloadFailed(tool: String, error: Any): String
    val toolsSectionTitle: String
    val downloadToolsSubtitle: String
    val downloadToolsStarting: String
    fun downloadToolProgress(tool: String, percent: String): String
    val downloadToolsDone: String
    fun downloadToolsFailures(tools: String): String
    val scanDetailTitle: String
    val screenshotsSection: String
    val scanArtifactsMissing: String
    fun logAuditFailed(error: Any): String
    val auditVerify: String
    val auditVerifiedTitle: String
    val auditIncompleteTitle: String
    val auditAlteredTitle: String
    fun auditFilesIntact(count: Int): String
    fun auditFilesAltered(files: String): String
    fun auditFilesMissing(files: String): String
    fun auditFilesAdded(files: String): String
    val auditChainFirst: String
    fun auditChainIntact(count: Int): String
    fun auditChainAltered(folder: String): String
    fun auditChainUnverifiable(folder: String): String
    val auditRecordMissing: String
    val auditRecordAltered: String
    val auditRecordUnsupported: String
    fun auditReadError(error: Any): String
    val repeatScan: String
    fun repeatPassiveIntro(domain: String): String
    val repeatDifferences: String
    fun repeatAppChanged(before: String, now: String): String
    fun repeatToolChanged(tool: String, before: String, now: String): String
    fun repeatToolRebuilt(tool: String, version: String): String
    val repeatToolUnknownVersion: String
    fun repeatProfileChanged(name: String): String
    fun repeatCommandChanged(stage: String): String
    fun repeatProfileMissing(name: String): String
    val repeatUnreadable: String
    val stageTimingsSection: String
    fun stageHostsAdded(count: Int): String
    val exportFilteredMenu: String
    fun reportFilteredNote(shown: Int, total: Int): String
    val hostsSection: String
    fun hostsShown(shown: Int, total: Int): String
    val hostsNoMatch: String
    val hostSearchLabel: String
    val copyHosts: String
    val copyUrls: String
    fun hostsCopied(count: Int): String
    val filterFavorites: String
    val filterActive: String
    val filterScope: String
    val hostInScope: String
    val hostOutOfScope: String
    val filterStatus: String
    val filterTags: String
    val filterSources: String
    val filterTech: String
    val filterSeverity: String
    val filterClear: String
    fun sortBy(order: String): String
    val sortHost: String
    val sortStatus: String
    val sortFirstSeen: String
    val favoriteAdd: String
    val favoriteRemove: String
    val hostNoteLabel: String
    val hostNoteHelp: String
    fun annotationSaveError(error: Any): String
    val hostTitleLabel: String
    val hostFinalUrlLabel: String
    val hostFindingsLabel: String
    val findingsHelp: String
    val stageFavicon: String
    val logFaviconNone: String
    fun logFaviconStarting(count: Int): String
    fun logFaviconDone(count: Int): String
    val hostFaviconLabel: String
    val hostAnalyticsLabel: String
    val relatedSection: String
    val relatedHelp: String
    val relatedCertificate: String
    val relatedAnalytics: String
    val relatedFavicon: String
    val relatedThere: String
    val relatedHere: String
    val relatedScanAction: String
    fun relatedScopeTitle(domain: String): String
    val relatedScopeBody: String
    val relatedScopeConfirm: String
    val queueTitle: String
    val queueEmpty: String
    val queueHeldHint: String
    val queueContinue: String
    val queueClearFinished: String
    val queueOpenLog: String
    val jobHeld: String
    val jobQueued: String
    val jobRunning: String
    val jobDone: String
    val jobFailed: String
    val jobCancelled: String
    val jobResumes: String
    val jobScopeBlocked: String
    val scanCancel: String
    val scanResume: String
    val scanCannotResume: String
    val scanStatusInterrupted: String
    val scanStatusRunning: String
    val resumeHelp: String
    fun resumeProfileMissing(name: String): String
    fun logScanResumed(done: Int): String
    val logScanInterrupted: String
    val monitorsTitle: String
    val monitorsEmpty: String
    val monitorsDesktopHint: String
    val monitorsAndroidHint: String
    val monitorCreate: String
    val monitorSave: String
    val monitorIntervalLabel: String
    val monitorNotifyLabel: String
    val notifyNewHost: String
    val notifyNewLiveHost: String
    val notifyNewFinding: String
    val notifyAnyChange: String
    val monitorAuthNote: String
    val monitorPaused: String
    val monitorPause: String
    val monitorEnable: String
    val monitorRunNow: String
    val monitorOpenScan: String
    val monitorScanDeleted: String
    val monitorDeleteQuestion: String
    val monitorDeleteBody: String
    val monitorNeverRan: String
    val monitorFirstRun: String
    val monitorNoChanges: String
    val monitorTag: String
    val monitorUnknownPreset: String
    val monitorNoAuthorization: String
    val monitorNothingFound: String
    val monitorResultMissing: String
    val monitorStalled: String
    val notificationChannelName: String
    val alreadyRunning: String
    val cliAlreadyRunning: String
    val cliNeedsAuthorization: String
    val cliNoMonitorsDue: String
    fun monitorEvery(hours: Int): String
    fun monitorNext(time: String): String
    fun monitorLast(time: String, status: String): String
    fun monitorHosts(count: Int): String
    fun changeNewHosts(count: Int): String
    fun changeNewLive(count: Int): String
    fun changeNewFindings(count: Int): String
    fun changeGoneHosts(count: Int): String
    fun changeGoneLive(count: Int): String
    fun changeGoneFindings(count: Int): String
    fun monitorNoticeTitle(domain: String): String
    fun monitorMissingHeaders(names: String): String
    fun cliUnknownOption(option: String): String
    fun cliUnknownPreset(name: String, known: String): String
    fun cliUnknownProfile(name: String): String
    fun cliMonitorResult(domain: String, status: String, details: String): String
    val cliUsage: String
    /** Nomes curtos, a partir de segunda-feira. */
    val weekDays: List<String>
    val windowSection: String
    val windowProfileEnable: String
    val windowProfileHelp: String
    val windowMonitorEnable: String
    val windowMonitorHelp: String
    val windowStartLabel: String
    val windowEndLabel: String
    val windowZoneLabel: String
    val windowNextDay: String
    val windowNoDays: String
    val windowBadTime: String
    val windowBadZone: String
    val windowNeverOverlaps: String
    val windowEveryDay: String
    val windowNever: String
    val windowClosedTitle: String
    val windowWaitHint: String
    val windowMonitorHint: String
    val windowOverrideCheckbox: String
    val windowWait: String
    val windowOverrideAction: String
    val jobWaiting: String
    val jobWindowTooShort: String
    fun windowLabel(days: String, start: String, end: String, zone: String): String
    fun summaryWindow(window: String): String
    fun windowOpens(time: String): String
    fun logWindowClosed(opening: String): String
    fun cliWindowClosed(window: String, opening: String): String
    val environmentsSection: String
    val environmentsHelp: String
    val environmentsNoDifference: String
    val environmentHeadersLabel: String
    val environmentRiskDebugHeader: String
    val environmentRiskErrorTitle: String
    val environmentRiskNoLogin: String
    val hostFirstSeenLabel: String
    val hostDnsUnresolved: String
    val hostLastResolvedLabel: String
    val livenessSectionTitle: String
    val livenessSectionHelper: String
    val livenessNative: String
    val asnLookupLabel: String
    val asnLookupHelper: String
    val hostNetworkLabel: String
    val hostCertificateLabel: String
    val certificateSubjectLabel: String
    val certificateIssuerLabel: String
    val certificateValidityLabel: String
    val certificateNamesLabel: String
    val repeatNowHttprobe: String
    fun repeatRulesChanged(before: String, now: String): String
    fun repeatSourcesChanged(before: String, now: String): String
    val repeatNowNativeProber: String
    val hostTlsInvalid: String
    val hostRedirectBlocked: String
    val copyList: String
    val toolStatusInstalled: String
    val toolStatusMissing: String
    val toolStatusBundled: String
    val toolStatusUnsupported: String
    val toolInstallAction: String
    val toolInstallMissingAction: String
    val toolsAndroidBundledNote: String
    fun toolErrorChecksum(tool: String): String
    fun toolErrorUnsupported(tool: String, platform: String): String
    fun toolErrorGeneric(tool: String, error: Any): String
    val stageNaabu: String
    val stageHttpx: String
    val stageNuclei: String
    fun stageNaabuDetail(ports: String): String
    fun stageNucleiDetail(tags: String): String
    val naabuPortsLabel: String
    val naabuPortsHelper: String
    val hostPortsLabel: String
    fun logToolNotInstalled(tool: String): String
    fun logToolOwnDns(tool: String): String
    fun logToolRunning(tool: String, command: String): String
    fun logToolError(tool: String, code: Int): String
    fun logToolFailed(tool: String, error: Any): String
    val logNaabuSkippedProfile: String
    val logNaabuNone: String
    fun logNaabuAddressesSkipped(count: Int): String
    fun logNaabuStarting(count: Int): String
    fun logNaabuDone(ports: Int, hosts: Int): String
    val logHttpxNone: String
    fun logHttpxStarting(count: Int): String
    fun logHttpxDone(count: Int, new: Int): String
    val logNucleiNone: String
    fun logNucleiTemplates(version: String): String
    fun logNucleiTemplatesFailed(error: Any): String
    fun logNucleiStarting(count: Int): String
    fun logNucleiDone(count: Int): String
}
