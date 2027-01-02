package io.github.romulofer.inviscan.i18n

object StringsEn : Strings {
    override val appTitle: String =
        "Inviscan"
    override val homeTitle: String =
        "Scan"
    override val scanUrlLabel: String =
        "Enter the URL to start the scan"
    override val clearField: String =
        "Clear"
    override val scanButton: String =
        "Scan"
    override val settingsTitle: String =
        "Settings"
    override val previousScans: String =
        "Previous scans"
    override val refresh: String =
        "Refresh"
    override val clearHistory: String =
        "Clear history"
    override val clearHistoryQuestion: String =
        "Clear history?"
    override val clearHistoryConfirm: String =
        "This will remove all local records."
    override val cancel: String =
        "Cancel"
    override val clearAction: String =
        "Clear"
    override val historyCleared: String =
        "History cleared."
    override fun loadHistoryError(error: Any): String =
        "Failed to load history: ${error}"
    override val noScansYet: String =
        "No scans recorded yet."
    override val removeItemQuestion: String =
        "Remove this item?"
    override fun domainLabel(domain: String): String =
        "Domain: ${domain}"
    override val remove: String =
        "Remove"
    override fun scanListSubtitle(started: String, finished: String, count: Int): String =
        "Started: ${started}  •  Finished: ${finished}\nSubdomains: ${count}"
    override val scanSubdomainsTitle: String =
        "Subdomain scan"
    override val scanning: String =
        "Scanning..."
    override val verifyingHttprobe: String =
        "Checking which respond..."
    override val executionLog: String =
        "Execution log:"
    override val copyLogs: String =
        "Copy logs"
    override val saveLogsToFile: String =
        "Save logs to file"
    override val logsCopied: String =
        "Logs copied to clipboard"
    override val noLogsToSave: String =
        "No logs to save"
    override fun logsSavedAt(path: String): String =
        "Logs saved to: ${path}"
    override fun saveLogsFailed(error: Any): String =
        "Failed to save logs: ${error}"
    override val resultsTitle: String =
        "Scan results"
    override val exportMenu: String =
        "Export"
    override val exportTxtHosts: String =
        "TXT: in-scope hosts"
    override val exportTxtUrls: String =
        "TXT: live URLs"
    override fun reportTitle(domain: String): String =
        "Scan report: ${domain}"
    override val reportSummarySection: String =
        "Summary"
    override val reportStarted: String =
        "Started"
    override val reportFinished: String =
        "Finished"
    override val reportPreset: String =
        "Preset"
    override val reportHosts: String =
        "Subdomains"
    override val reportActiveHosts: String =
        "Live hosts"
    override val reportScopeSection: String =
        "Scope applied"
    override val reportNoProfile: String =
        "Scan without a program profile: no scope filter."
    override val reportProgram: String =
        "Program"
    override val reportIncluded: String =
        "In scope"
    override val reportExcluded: String =
        "Out of scope"
    override val reportOutOfScopeHosts: String =
        "Out-of-scope subdomains"
    override val reportSkippedStages: String =
        "Stages skipped because of the profile"
    override val reportFindingsSection: String =
        "Findings"
    override val reportNotesSection: String =
        "Favorites and notes"
    override val reportTimingColumns: List<String> =
        listOf("Stage", "Duration", "New subdomains")
    override val reportHostColumns: List<String> =
        listOf("Host", "URLs", "Status", "Title", "Tech", "IPs", "Tags")
    override val reportFindingColumns: List<String> =
        listOf("Severity", "Host", "Kind", "Evidence", "Source")
    override fun resultsExportedTo(path: String): String =
        "Results exported to: ${path}"
    override fun exportResultsError(error: Any): String =
        "Failed to export results: ${error}"
    override fun sectionWithCount(title: String, count: Int): String =
        "${title} (${count})"
    override val subdomainsFoundSection: String =
        "Subdomains found"
    override val activeSubdomainsSection: String =
        "Active subdomains"
    override val juicyTargetsSection: String =
        "Juicy Targets"
    override val scanDetailsTitle: String =
        "Scan details"
    override val openFolder: String =
        "Open folder"
    override val noOutputDir: String =
        "No output directory for this scan."
    override fun statusChip(status: String): String =
        "Status: ${status}"
    override fun startedChip(value: String): String =
        "Started: ${value}"
    override fun finishedChip(value: String): String =
        "Finished: ${value}"
    override fun subdomainsChip(count: Int): String =
        "Subdomains: ${count}"
    override fun directoryLabel(value: String): String =
        "Directory: ${value}"
    override val juicyTargetsTitle: String =
        "Juicy Targets"
    override fun foundCount(count: Int): String =
        "${count} found"
    override val noJuicyTargets: String =
        "No juicy targets identified."
    override val openScanFolder: String =
        "Open scan folder"
    override val juicyTargetDialogTitle: String =
        "Juicy Target"
    override val close: String =
        "Close"
    override val screenshotsTitle: String =
        "Screenshots (Gowitness)"
    override val noScreenshots: String =
        "No screenshots found in /gowitness."
    override val openScreenshotsFolder: String =
        "Open screenshots folder"
    override val textJsonFiles: String =
        "Text/JSON files"
    override val otherArtifacts: String =
        "Other artifacts"
    override fun largeFile(bytes: Int): String =
        "Large file (${bytes} bytes). Open it externally."
    override val openManually: String =
        "Open it manually via the file manager."
    override fun couldNotOpen(error: Any): String =
        "Could not open: ${error}"
    override val commandsSaved: String =
        "Commands saved."
    override val restoreDefault: String =
        "Restore default"
    override val ffufCommandLabel: String =
        "FFUF command"
    override val subfinderCommandLabel: String =
        "Subfinder command"
    override val assetfinderCommandLabel: String =
        "Assetfinder command"
    override val gowitnessCommandLabel: String =
        "Gowitness command"
    override val crtshCommandLabel: String =
        "CRT.sh URL"
    override val ffufCommandHelper: String =
        "Placeholders: FUZZ (subdomain position) and DOMAIN (target)."
    override val domainPlaceholderHelper: String =
        "Placeholder: DOMAIN (target)."
    override val assetfinderCommandHelper: String =
        "Placeholder: DOMAIN (target). No native -o; use redirection (> file) if you want to save."
    override val crtshCommandHelper: String =
        "Placeholder: DOMAIN (target). Use %25 for the % character."
    override val dnsSectionTitle: String =
        "DNS server"
    override val dnsSectionHelper: String =
        "DNS queries go to this server, not to the target. If it fails, the app uses the system DNS."
    override val dnsCustom: String =
        "Custom"
    override val dnsCustomUrlLabel: String =
        "DNS over HTTPS server URL"
    override val dnsCustomUrlHelper: String =
        "E.g. https://dns.example.com/dns-query. Until the URL is valid, the previous choice applies."
    override val dnsCustomUrlInvalid: String =
        "Invalid URL: use an https address. The previous choice still applies."
    override val sourceKeysSectionTitle: String =
        "Extra sources"
    override val sourceKeysSectionHelper: String =
        "External services that receive the scan domain and return known subdomains; none contacts the target. The ones turned on run in every scan type; in Custom, you choose which. Saved keys are encrypted on this device: this prevents accidental exposure, such as in backups, but does not protect against programs running as your user."
    override val sourceCertSpotterHelper: String =
        "Certificates issued for the domain. Few queries per hour without an account."
    override val sourceWaybackHelper: String =
        "Archived pages. Takes up to two and a half minutes and is sometimes offline."
    override val sourceCommonCrawlHelper: String =
        "Pages from the latest crawl. Takes about half a minute and sometimes fails."
    override val sourceSecurityTrailsHelper: String =
        "One query from your quota per scan."
    override val sourceShodanHelper: String =
        "1 to 5 query credits per scan."
    override val sourceVirusTotalHelper: String =
        "Up to 10 requests from your quota per scan, at the free API pace: up to two and a half minutes."
    override val sourceNeedsKey: String =
        "Add the key to turn this source on."
    override val takeoverRulesTitle: String =
        "Abandoned subdomain rules"
    override val takeoverRulesHelper: String =
        "They recognize hosts that point to a deleted resource of an external service, which someone else could register."
    override fun takeoverRulesBundled(version: String, providers: Int): String =
        "App version $version, with $providers services."
    override fun takeoverRulesImported(version: String, providers: Int): String =
        "Imported version $version, with $providers services."
    override val takeoverRulesImport: String =
        "Import rules"
    override val takeoverRulesReset: String =
        "Back to the app rules"
    override val takeoverRulesImportHint: String =
        "Paste a JSON in the takeover_fingerprints.json format. It replaces the app rules."
    override fun takeoverRulesInvalid(problem: String): String =
        "Invalid rules: $problem"
    override val sourceKeysUnreadable: String =
        "The saved keys could not be decrypted. Enter them again; saving replaces the old file."
    override val sourceKeyMissing: String =
        "No key"
    override val sourceKeySaved: String =
        "Saved, encrypted"
    override val sourceKeySession: String =
        "This session only"
    override val sourceKeyInvalid: String =
        "Invalid key: use at least 8 letters, digits, dots, hyphens, underscores or tildes."
    override val sourceKeySessionOnlyLabel: String =
        "Do not save: use in this session only"
    override val sourceKeySaveAction: String =
        "Set key"
    override val sourceKeyRemoveAction: String =
        "Remove key"
    override fun sourceKeyInputLabel(source: String): String =
        "$source key"
    override fun sourceKeyError(error: Any): String =
        "Could not access the keys: $error"
    override val saveAllButton: String =
        "Save all"
    override val languageLabel: String =
        "Language"
    override val languagePortuguese: String =
        "Português"
    override val languageEnglish: String =
        "English"
    override val themeLabel: String =
        "Theme"
    override val themeSystem: String =
        "System"
    override val themeLight: String =
        "Light"
    override val themeDark: String =
        "Dark"
    override val presetSectionTitle: String =
        "Scan type"
    override val presetPassive: String =
        "Passive"
    override val presetPassiveDesc: String =
        "Only queries public sources and the DNS server. Sends no traffic directly to the target."
    override val presetQuick: String =
        "Quick"
    override val presetQuickDesc: String =
        "Public sources plus a check of which addresses respond."
    override val presetComplete: String =
        "Complete"
    override val presetCompleteDesc: String =
        "Everything: name guessing (ffuf and DNS), liveness check, abandoned subdomains, favicons and screenshots. Slower and noisier."
    override val presetDiscreet: String =
        "Discreet"
    override val presetDiscreetDesc: String =
        "Like Quick, with few simultaneous connections to draw less attention."
    override val presetCustom: String =
        "Custom"
    override val presetCustomDesc: String =
        "You choose the steps."
    override fun presetExtraSources(names: String): String =
        "Extra sources on: $names."
    override val noiseNone: String =
        "Noise on target: none"
    override val noiseLow: String =
        "Noise on target: low"
    override val noiseHigh: String =
        "Noise on target: high"
    override val stageSubfinder: String =
        "subfinder: public sources"
    override val stageAssetfinder: String =
        "assetfinder: public sources"
    override val stageCrtsh: String =
        "crt.sh: SSL certificates"
    override val stageFfuf: String =
        "ffuf: name guessing"
    override val stageDns: String =
        "DNS: resolves names and detects wildcards"
    override fun stageSource(name: String): String =
        "$name: public source"
    override val stageCandidates: String =
        "Candidates: tests names similar to the found ones over DNS"
    override val stageVirtualHosts: String =
        "Sites without DNS: asks the servers for names that do not resolve"
    override fun stageVirtualHostsDetail(names: Int, addresses: Int): String =
        "Up to $names names on each of up to $addresses IP addresses of the target, over HTTP and HTTPS, with ffuf."
    override val stageHttprobe: String =
        "Liveness check: tests which respond"
    override val stageTakeover: String =
        "Abandoned subdomains: opens the pages that point to external services"
    override val stageGowitness: String =
        "gowitness: screenshots"
    override val stagePassiveTag: String =
        "passive"
    override val stageActiveTag: String =
        "active"
    override val customNeedsHttprobe: String =
        "Requires the liveness check."
    override val customNeedsDns: String =
        "Requires the DNS stage."
    override val customNoStages: String =
        "Pick at least one step."
    override val authDialogTitle: String =
        "Confirm authorization"
    override fun authDialogIntro(domain: String): String =
        "This scan will send traffic directly to ${domain} in the steps below:"
    override val authDialogCheckbox: String =
        "I have authorization to test this target"
    override val authDialogLegal: String =
        "Testing systems without permission may break the law. See the legal notice in the README."
    override val authDialogStart: String =
        "Start scan"
    override val homeProgramsTooltip: String =
        "Programs"
    override val programProfileLabel: String =
        "Program"
    override val programNoProfile: String =
        "No profile"
    override val programsTitle: String =
        "Programs"
    override val programsEmpty: String =
        "No programs yet. Create a profile to send identification headers, respect the scope and limit the request rate."
    override val programsAdd: String =
        "New program"
    override val programActive: String =
        "Active"
    override fun programSummaryLine(headers: Int, scope: Int): String =
        "${headers} header(s), ${scope} scope rule(s)"
    override val programDeleteQuestion: String =
        "Delete this program?"
    override val programDeleteConfirm: String =
        "The profile and the session's sensitive values will be removed."
    override val programNewTitle: String =
        "New program"
    override val programEditTitle: String =
        "Edit program"
    override val programNameLabel: String =
        "Program name"
    override val programNameRequired: String =
        "Enter a name."
    override val programPlatformLabel: String =
        "Platform"
    override val platformOther: String =
        "Other"
    override val programUsernameLabel: String =
        "Your platform username"
    override val programUsernameHelper: String =
        "Used in the header templates."
    override val programTemplateButton: String =
        "Apply header template"
    override val programTemplateNote: String =
        "Example. The required header varies by program: confirm it in the brief."
    override val programTemplateNone: String =
        "This platform has no fixed template. Read the program brief and add the requested header."
    override val programTemplateNeedsUser: String =
        "Enter your username to apply the template."
    override val headersSection: String =
        "HTTP headers"
    override val headersHelp: String =
        "Sent in requests to the target (ffuf, native prober, httpx, nuclei and, with restrictions, gowitness)."
    override val headerNameLabel: String =
        "Name"
    override val headerValueLabel: String =
        "Value"
    override val headerSensitiveLabel: String =
        "Sensitive"
    override val headerSensitiveHelp: String =
        "Not saved to disk: you must enter it again when reopening the app."
    override val headerAdd: String =
        "Add header"
    override val headerRemove: String =
        "Remove header"
    override fun headerLimit(max: Int): String =
        "Limit of ${max} headers."
    override val headerErrorEmptyName: String =
        "Enter the name."
    override val headerErrorInvalidName: String =
        "Invalid name."
    override val headerErrorForbidden: String =
        "This header controls the protocol and cannot be set."
    override val headerErrorInvalidValue: String =
        "The value cannot contain line breaks."
    override fun headerErrorTooLong(max: Int): String =
        "Value too long (max. ${max})."
    override val headerErrorDuplicate: String =
        "Duplicate header."
    override val userAgentLabel: String =
        "User-Agent (optional)"
    override val screenshotsHeadersLabel: String =
        "Also send headers in screenshots"
    override val screenshotsHeadersHelp: String =
        "The gowitness browser sends the headers to every resource on the page, including third parties. Sensitive headers are never sent."
    override val scopeSection: String =
        "Scope"
    override val scopeIncludeLabel: String =
        "In scope (one per line)"
    override val scopeExcludeLabel: String =
        "Out of scope (one per line)"
    override val scopeHelp: String =
        "Examples: example.com, *.example.com, 10.0.0.0/24. Out of scope wins."
    override val scopeImport: String =
        "Import scope"
    override val scopeImportHint: String =
        "Paste a list (one entry per line), the HackerOne scope CSV or the Bugcrowd scope JSON."
    override val scopeImportInclude: String =
        "In"
    override val scopeImportExclude: String =
        "Out"
    override val scopeImportNothing: String =
        "No entries recognized."
    override val scopeImportApply: String =
        "Add selected"
    override val scopeImportPartOfHost: String =
        "The program lists only part of this host, but the rule applies to the whole host."
    override val scopeImportUnsupported: String =
        "Cannot be a rule: not a host, wildcard, IPv4 or CIDR."
    override fun scopeImportPreview(valid: Int, invalid: Int): String =
        "${valid} valid, ${invalid} ignored"
    override fun scopeInvalidEntries(entries: String): String =
        "Invalid entries: ${entries}"
    override val rateSection: String =
        "Request limits"
    override val rateRpsLabel: String =
        "Requests per second"
    override val rateConcurrencyLabel: String =
        "Simultaneous connections"
    override val rateHelp: String =
        "Empty uses each tool's default. Where a tool cannot control the rate, it is not applied."
    override val rateInvalid: String =
        "Enter a positive whole number."
    override val notesLabel: String =
        "Notes"
    override val profileSave: String =
        "Save"
    override val profileSaved: String =
        "Program saved."
    override val summaryTitle: String =
        "What will be applied"
    override fun summaryHeadersLine(names: String): String =
        "Headers: ${names}"
    override val summaryNoHeaders: String =
        "No headers will be sent."
    override val summaryAffected: String =
        "Send headers: ffuf, native prober, abandoned subdomain check, httpx, nuclei and gowitness (without the sensitive ones)."
    override val summaryNotAffected: String =
        "Do not send headers: subfinder, assetfinder, crt.sh and extra sources (public queries), httprobe and nmap."
    override fun summaryScope(include: Int, exclude: Int): String =
        "Scope: ${include} rule(s) in, ${exclude} out."
    override val summaryNoScope: String =
        "No scope provided: nothing will be blocked."
    override fun summaryRate(rps: String, conc: String): String =
        "Limits: ${rps} req/s, ${conc} connections."
    override val summaryRateDefault: String =
        "default"
    override fun scopeBlockedSnack(domain: String, name: String): String =
        "${domain} is out of scope for ${name}."
    override fun authDialogProfile(name: String): String =
        "Program: ${name}"
    override fun sensitiveMissingNote(names: String): String =
        "Sensitive headers with no value in this session: ${names}. Edit the program to enter them."
    override fun errorGeneric(error: Any): String =
        "[-] Error: ${error}"
    override fun scanProfileNotFound(id: String): String =
        "[-] Profile not found: $id. The scan was not started."
    override fun logSubfinderRunning(command: String): String =
        "[*] Running subfinder: ${command}"
    override fun logSubfinderError(code: Int): String =
        "[-] subfinder exited with error (code ${code})."
    override fun logSubfinderFailed(error: Any): String =
        "[-] Failed to run subfinder: ${error}"
    override fun logSubfinderFound(count: Int): String =
        "[+] subfinder found ${count} subdomains."
    override fun logAssetfinderRunning(command: String): String =
        "[*] Running assetfinder: ${command}"
    override fun logAssetfinderError(code: Int): String =
        "[-] assetfinder exited with error (code ${code})."
    override fun logAssetfinderFailed(error: Any): String =
        "[-] Failed to run assetfinder: ${error}"
    override fun logAssetfinderFound(count: Int): String =
        "[+] assetfinder found ${count} subdomains."
    override fun logCrtshQuerying(url: String): String =
        "[*] Querying crt.sh: ${url}"
    override fun logCrtshStatus(status: Int): String =
        "[-] crt.sh responded with status ${status}."
    override val logCrtshBadJson: String =
        "[-] crt.sh: unexpected JSON response."
    override val logCrtshTimeout: String =
        "[-] crt.sh: timeout connecting or receiving data."
    override fun logCrtshError(error: Any): String =
        "[-] Error querying/parsing crt.sh: ${error}"
    override fun logCrtshAdded(count: Int): String =
        "[+] crt.sh added ${count} subdomains."
    override fun logSourceQuerying(name: String): String =
        "[*] Querying $name…"
    override fun logSourceNoKey(name: String): String =
        "[-] $name: no API key, source skipped. Add the key in Settings."
    override fun logSourceStatus(name: String, status: Int): String =
        "[-] $name responded with status $status."
    override fun logSourceRateLimited(name: String): String =
        "[-] $name: query limit reached (429). The scan goes on without the rest of this source."
    override fun logSourceKeyRejected(name: String, status: Int): String =
        "[-] $name rejected the API key, or the key has no access to this query ($status)."
    override fun logSourceBadResponse(name: String): String =
        "[-] $name: response in an unexpected format."
    override fun logSourceFailed(name: String, error: Any): String =
        "[-] Failed to query $name: $error"
    override fun logSourcePartial(name: String): String =
        "[*] $name had more results than the app reads per scan: the list is incomplete."
    override fun logSourceAdded(name: String, count: Int): String =
        "[+] $name added $count subdomains."
    override fun logSourcesOff(names: String): String =
        "[*] Sources turned off in Settings, skipped: $names."
    override val logFfufEmpty: String =
        "[-] FFUF command is empty."
    override fun logFfufRunning(command: String): String =
        "[*] Running FFUF with command: ${command}"
    override fun logFfufStartFailed(error: Any): String =
        "[-] Failed to start FFUF: ${error}"
    override fun logFfufError(code: Int): String =
        "[-] FFUF exited with error (code ${code})."
    override fun logFfufOutputNotFound(path: String): String =
        "[-] FFUF output file not found at: ${path}"
    override fun logFfufFound(count: Int): String =
        "[+] FFUF found ${count} subdomains."
    override fun logFfufJsonError(error: Any): String =
        "[-] Error processing FFUF JSON: ${error}"
    override fun logFfufAdded(count: Int): String =
        "[+] ffuf added ${count} subdomains."
    override fun logDnsStarting(count: Int): String =
        "[*] Resolving ${count} names over DNS…"
    override fun logDnsProgress(done: Int, total: Int): String =
        "[*] DNS: ${done} of ${total} names."
    override fun logDnsDone(resolved: Int, unresolved: Int, unanswered: Int): String =
        "[+] DNS: ${resolved} resolve, ${unresolved} do not resolve, ${unanswered} without a reliable answer."
    override fun logDnsForgotten(resolved: Int, unresolved: Int): String =
        "[+] Names only earlier scans knew: $resolved still resolve, $unresolved no longer resolve."
    override fun logDnsWildcard(zone: String, answers: String): String =
        "[!] Wildcard at *.${zone}: any name answers ${answers}."
    override fun logDnsWildcardUnknown(domain: String): String =
        "[!] Could not check whether ${domain} has a DNS wildcard."
    override fun logDnsWildcardHosts(count: Int): String =
        "[!] ${count} host(s) answer like the wildcard and were tagged wildcard."
    override fun logDnsFfufDropped(count: Int): String =
        "[!] ${count} ffuf result(s) dropped: they answer like the wildcard."
    override fun logDnsNetworks(identified: Int, total: Int, networks: Int): String =
        "[+] Network (ASN) identified for ${identified} of ${total} IPs, in ${networks} network(s)."
    override fun logDnsNotProbed(count: Int): String =
        "[*] ${count} host(s) do not resolve in DNS and will not be checked."
    override val logCandidatesNone: String =
        "[*] Candidates: nothing to test from the known names."
    override fun logCandidatesStarting(count: Int): String =
        "[*] Testing $count names similar to the found ones, over DNS…"
    override fun logCandidatesDone(found: Int, wildcard: Int, unanswered: Int): String =
        "[+] Candidates: $found new hosts, $wildcard discarded as possible wildcard, $unanswered without a reliable answer."
    override fun logCandidatesPatterns(patterns: String): String =
        "[+] Patterns with hits: $patterns."
    override val logVirtualHostsNone: String =
        "[*] Sites without DNS: no name or address to test."
    override fun logVirtualHostsStarting(names: Int, addresses: Int): String =
        "[*] Looking for sites without DNS: $names names on $addresses address(es)…"
    override fun logVirtualHostsNoisy(url: String, count: Int): String =
        "[!] $url: $count results dropped, the server answers differently to every request."
    override fun logVirtualHostFound(host: String, urls: String): String =
        "[+] $host answers on $urls, without DNS."
    override fun logVirtualHostsDone(count: Int): String =
        "[+] Sites without DNS: $count."
    override fun logDanglingCnames(count: Int): String =
        "[!] $count host(s) point to a target that no longer exists. See the findings."
    override val logTakeoverNone: String =
        "[*] Abandoned subdomains: no host to check."
    override fun logTakeoverStarting(count: Int): String =
        "[*] Looking for abandoned subdomains in $count host(s) that point to external services…"
    override fun logTakeoverDone(found: Int, pages: Int): String =
        "[+] Abandoned subdomains: $found finding(s) in $pages page(s)."
    override val logHttprobeNone: String =
        "[*] No subdomains to check with httprobe."
    override fun logHttprobeStarting(count: Int): String =
        "[*] Starting httprobe check… (${count} hosts)"
    override fun logHttprobeStartFailed(error: Any): String =
        "[-] Failed to start httprobe: ${error}"
    override fun logHttprobeDone(active: Int, total: Int): String =
        "[+] httprobe finished. Active: ${active}/${total}."
    override fun logHttprobeError(code: Int): String =
        "[-] httprobe exited with error (code ${code})."
    override val logGowitnessNone: String =
        "[*] No active subdomains to capture with gowitness."
    override fun logGowitnessTargetsSaved(path: String): String =
        "[+] Active URLs saved to ${path}"
    override fun logGowitnessRunning(command: String): String =
        "[*] Running gowitness: ${command}"
    override val logGowitnessSuccess: String =
        "[+] gowitness captured screenshots successfully."
    override fun logGowitnessError(code: Int): String =
        "[-] gowitness exited with error (code ${code})."
    override fun logGowitnessFailed(error: Any): String =
        "[-] Failed to run gowitness: ${error}"
    override fun logBaseDirCreated(path: String): String =
        "[+] Base directory created: ${path}"
    override fun logScanDirCreated(path: String): String =
        "[+] Scan directory created: ${path}"
    override fun logUniqueSaved(path: String): String =
        "[+] Unique subdomains saved to: ${path}"
    override fun logActiveSaved(path: String): String =
        "[+] Active subdomains saved to: ${path}"
    override fun logTotalUnique(count: Int): String =
        "[+] Total unique subdomains found: ${count}"
    override fun logJuicySaved(path: String): String =
        "[+] Juicy targets saved to: ${path}"
    override fun logJuicySaveFailed(error: Any): String =
        "[-] Failed to save juicy targets: ${error}"
    override val logSummaryHeader: String =
        "[Discovery summary]"
    override fun logSummaryUnique(count: Int): String =
        "→ Unique subdomains found: ${count}"
    override fun logSummaryActive(count: Int): String =
        "→ Active subdomains identified: ${count}"
    override fun logSummaryJuicy(count: Int): String =
        "→ Juicy Targets found: ${count}"
    override fun logSummaryScreenshots(value: String): String =
        "→ Screenshots saved: ${value}"
    override fun logSummaryDir(path: String): String =
        "→ Scan directory: ${path}"
    override val logNone: String =
        "none"
    override fun logProfileApplied(name: String, headers: String): String =
        "[*] Program profile: ${name}. Headers sent to the target: ${headers}"
    override fun logMissingSecret(name: String): String =
        "[!] Sensitive header ${name} has no value in this session and will not be sent."
    override val logScreenshotHeadersNote: String =
        "[!] The gowitness browser sends the profile headers to every resource on the pages, including third parties. Sensitive headers are not sent."
    override fun logScopeBlocked(domain: String, name: String): String =
        "[!] ${domain} is out of scope for program ${name}. Scan cancelled."
    override fun logOutOfScope(count: Int): String =
        "[!] ${count} out-of-scope subdomain(s) were kept in the list but skipped in the active steps."
    override fun logFfufSkippedScope(domain: String): String =
        "[!] ffuf skipped: the program scope does not cover every subdomain of ${domain}, and ffuf tests names in bulk."
    override fun logProberStarting(count: Int): String =
        "[*] Checking with the native prober… (${count} hosts)"
    override fun logProberFound(count: Int): String =
        "[+] ${count} addresses responded."
    override val yes: String =
        "Yes"
    override val no: String =
        "No"
    override val logHistoryUpdated: String =
        "[✓] History updated."
    override fun logHistoryFailed(error: Any): String =
        "[-] Failed to update history: ${error}"
    override fun logDownloadingTools(tools: String): String =
        "[*] Downloading tools: ${tools}"
    override fun logToolDownloaded(tool: String): String =
        "[+] ${tool} downloaded."
    override fun logToolDownloadFailed(tool: String, error: Any): String =
        "[-] Failed to download ${tool}: ${error}"
    override val toolsSectionTitle: String =
        "Tools"
    override val downloadToolsSubtitle: String =
        "Download/update binaries from releases"
    override val downloadToolsStarting: String =
        "Starting..."
    override fun downloadToolProgress(tool: String, percent: String): String =
        "${tool}: ${percent}%"
    override val downloadToolsDone: String =
        "All tools installed."
    override fun downloadToolsFailures(tools: String): String =
        "Failures: ${tools}"
    override val scanDetailTitle: String =
        "Scan details"
    override val screenshotsSection: String =
        "Screenshots"
    override val scanArtifactsMissing: String =
        "No saved results found for this scan."
    override fun logAuditFailed(error: Any): String =
        "[-] Failed to write the audit record: ${error}"
    override val auditVerify: String =
        "Verify audit"
    override val auditVerifiedTitle: String =
        "Scan intact"
    override val auditIncompleteTitle: String =
        "Verification incomplete"
    override val auditAlteredTitle: String =
        "Scan altered"
    override fun auditFilesIntact(count: Int): String =
        "${count} files unchanged since the scan ended."
    override fun auditFilesAltered(files: String): String =
        "Modified: ${files}"
    override fun auditFilesMissing(files: String): String =
        "Missing: ${files}"
    override fun auditFilesAdded(files: String): String =
        "Created after the scan, not counted as tampering: ${files}"
    override val auditChainFirst: String =
        "First audited scan of this domain."
    override fun auditChainIntact(count: Int): String =
        "Records of earlier scans of this domain intact: ${count}."
    override fun auditChainAltered(folder: String): String =
        "The record of the earlier scan in ${folder} was modified."
    override fun auditChainUnverifiable(folder: String): String =
        "The record of the earlier scan in ${folder} was not found or comes from another app version. Nothing before it was checked."
    override val auditRecordMissing: String =
        "The audit.json of this scan was not found."
    override val auditRecordAltered: String =
        "The audit.json of this scan was modified after it was written, so its hashes cannot be used to check the files."
    override val auditRecordUnsupported: String =
        "The audit.json is intact, but a newer version of the app wrote it."
    override fun auditReadError(error: Any): String =
        "Failed to read the audit: ${error}"
    override val repeatScan: String =
        "Repeat scan"
    override fun repeatPassiveIntro(domain: String): String =
        "Repeat the scan of ${domain}? No step sends traffic to the target."
    override val repeatDifferences: String =
        "Changed since the original scan:"
    override fun repeatAppChanged(before: String, now: String): String =
        "App: ${before}, now ${now}"
    override fun repeatToolChanged(tool: String, before: String, now: String): String =
        "${tool}: ${before}, now ${now}"
    override fun repeatToolRebuilt(tool: String, version: String): String =
        "${tool}: different executable (${version})"
    override val repeatToolUnknownVersion: String =
        "unknown version"
    override fun repeatProfileChanged(name: String): String =
        "Profile ${name}: the current scope, limits and headers apply"
    override fun repeatCommandChanged(stage: String): String =
        "${stage} command, changed in Settings"
    override fun repeatProfileMissing(name: String): String =
        "The profile ${name} of this scan was deleted. Without its scope and limits, the scan cannot be repeated."
    override val repeatUnreadable: String =
        "The audit record is missing, was modified or comes from another app version. The scan cannot be repeated."
    override val stageTimingsSection: String =
        "Time per stage"
    override fun stageHostsAdded(count: Int): String =
        "New subdomains: ${count}"
    override val exportFilteredMenu: String =
        "Export filtered"
    override fun reportFilteredNote(shown: Int, total: Int): String =
        "Filtered report: ${shown} of the ${total} hosts in the scan."
    override val hostsSection: String =
        "Hosts"
    override fun hostsShown(shown: Int, total: Int): String =
        "Hosts (${shown} of ${total})"
    override val hostsNoMatch: String =
        "No host matches the filters."
    override val hostSearchLabel: String =
        "Search by host or title"
    override val copyHosts: String =
        "Copy hosts"
    override val copyUrls: String =
        "Copy URLs"
    override fun hostsCopied(count: Int): String =
        "Items copied: ${count}"
    override val filterFavorites: String =
        "Favorites"
    override val filterActive: String =
        "Active"
    override val filterScope: String =
        "Scope"
    override val hostInScope: String =
        "In scope"
    override val hostOutOfScope: String =
        "Out of scope"
    override val filterStatus: String =
        "Status"
    override val filterTags: String =
        "Tags"
    override val filterSources: String =
        "Sources"
    override val filterTech: String =
        "Tech"
    override val filterSeverity: String =
        "Severity"
    override val filterClear: String =
        "Clear filters"
    override fun sortBy(order: String): String =
        "Sort: ${order}"
    override val sortHost: String =
        "host"
    override val sortStatus: String =
        "status"
    override val sortFirstSeen: String =
        "newest first"
    override val favoriteAdd: String =
        "Add to favorites"
    override val favoriteRemove: String =
        "Remove from favorites"
    override val hostNoteLabel: String =
        "Note"
    override val hostNoteHelp: String =
        "Applies to every scan of this domain. Saved on close."
    override fun annotationSaveError(error: Any): String =
        "Could not save the annotation: ${error}"
    override val hostTitleLabel: String =
        "Title"
    override val hostFinalUrlLabel: String =
        "Final URL"
    override val hostFindingsLabel: String =
        "Findings"
    override val findingsHelp: String =
        "Leads to confirm by hand. The app does not try to claim any resource."
    override val stageFavicon: String =
        "Favicons: downloads the icon of the live hosts"
    override val logFaviconNone: String =
        "[*] Favicons: no live host."
    override fun logFaviconStarting(count: Int): String =
        "[*] Downloading the favicon of $count host(s)…"
    override fun logFaviconDone(count: Int): String =
        "[+] Favicons: $count host(s) with an icon."
    override val hostFaviconLabel: String =
        "Favicon (hash)"
    override val hostAnalyticsLabel: String =
        "Analytics accounts"
    override val relatedSection: String =
        "Related"
    override val relatedHelp: String =
        "Domains that seem to have the same owner, from this scan and the last one of each other domain in the history. They are only suggestions, and the app does not scan them by itself. A shared favicon alone may be just the default icon of a common product."
    override val relatedCertificate: String =
        "Same certificate"
    override val relatedAnalytics: String =
        "Same analytics account"
    override val relatedFavicon: String =
        "Same favicon"
    override val relatedThere: String =
        "There"
    override val relatedHere: String =
        "Here"
    override val relatedScanAction: String =
        "Scan…"
    override fun relatedScopeTitle(domain: String): String =
        "Is $domain in scope?"
    override val relatedScopeBody: String =
        "Having the same owner does not put a domain in the program scope. Check the program rules first. The domain goes to the home screen, and the scan only starts when you ask for it."
    override val relatedScopeConfirm: String =
        "Checked, continue"
    override val queueTitle: String =
        "Scan queue"
    override val queueEmpty: String =
        "No scan in the queue."
    override val queueHeldHint: String =
        "These scans were pending when the app closed. They only run if you continue the queue."
    override val queueContinue: String =
        "Continue the queue"
    override val queueClearFinished: String =
        "Clear finished"
    override val queueOpenLog: String =
        "See log"
    override val jobHeld: String =
        "On hold"
    override val jobQueued: String =
        "Waiting"
    override val jobRunning: String =
        "Running"
    override val jobDone: String =
        "Finished"
    override val jobFailed: String =
        "Failed"
    override val jobCancelled: String =
        "Cancelled"
    override val jobResumes: String =
        "continues an interrupted scan"
    override val jobScopeBlocked: String =
        "The program scope does not allow this domain."
    override val scanCancel: String =
        "Cancel scan"
    override val scanResume: String =
        "Resume scan"
    override val scanCannotResume: String =
        "The progress of this scan was not saved, was lost or comes from another app version. It cannot be resumed."
    override val scanStatusInterrupted: String =
        "Interrupted"
    override val scanStatusRunning: String =
        "Running"
    override val resumeHelp: String =
        "This scan was interrupted. Resuming continues from the first unfinished stage and keeps what was already found."
    override fun resumeProfileMissing(name: String): String =
        "The profile ${name} of this scan was deleted. Without its scope and limits, the scan cannot be resumed."
    override fun logScanResumed(done: Int): String =
        "[*] Resuming the scan: $done stage(s) already done."
    override val logScanInterrupted: String =
        "[!] Scan interrupted. You can resume it from the history."
    override val monitorsTitle: String =
        "Monitors"
    override val monitorsEmpty: String =
        "No monitors. A monitor repeats the scan of a domain and tells you what changed."
    override val monitorsDesktopHint: String =
        "Monitors run while the app is open. To run them with the app closed, schedule the command `inviscan --monitors` in your system."
    override val monitorsAndroidHint: String =
        "Android decides the exact time and may delay or cut a scan to save battery. A scan that was cut continues the next time."
    override val monitorCreate: String =
        "New monitor"
    override val monitorSave: String =
        "Create monitor"
    override val monitorIntervalLabel: String =
        "Repeat"
    override val monitorNotifyLabel: String =
        "Notify me about"
    override val notifyNewHost: String =
        "A new host"
    override val notifyNewLiveHost: String =
        "A new live host"
    override val notifyNewFinding: String =
        "A new finding"
    override val notifyAnyChange: String =
        "Any change"
    override val monitorAuthNote: String =
        "The authorization covers every run of this monitor, until you pause or delete it."
    override val monitorPaused: String =
        "Paused"
    override val monitorPause: String =
        "Pause"
    override val monitorEnable: String =
        "Resume"
    override val monitorRunNow: String =
        "Run now"
    override val monitorOpenScan: String =
        "View scan"
    override val monitorScanDeleted: String =
        "This scan is no longer in the history."
    override val monitorDeleteQuestion: String =
        "Delete the monitor?"
    override val monitorDeleteBody: String =
        "It stops running and forgets what it has seen. The scans already made stay in the history."
    override val monitorNeverRan: String =
        "Has not run yet"
    override val monitorFirstRun: String =
        "First run: the next ones are compared with it."
    override val monitorNoChanges: String =
        "Nothing changed"
    override val monitorTag: String =
        "Monitor"
    override val monitorUnknownPreset: String =
        "The stages of this monitor belong to another version of the app. Create it again."
    override val monitorNoAuthorization: String =
        "The authorization for the active stages is missing. Create the monitor again."
    override val monitorNothingFound: String =
        "The scan found no hosts. The network or the sources may have failed, so nothing was compared."
    override val monitorResultMissing: String =
        "The result of the scan is not in the history."
    override val monitorStalled: String =
        "The scan was cut several times at the same stage. You can resume it from the history."
    override val notificationChannelName: String =
        "Monitor changes"
    override val alreadyRunning: String =
        "InviScan is already open or running a scheduled scan. This window continues as soon as it finishes."
    override val cliAlreadyRunning: String =
        "[!] InviScan is already open. Monitors run there."
    override val cliNeedsAuthorization: String =
        "This preset contacts the target. Repeat it with --authorized if you are authorized to test this domain."
    override val cliNoMonitorsDue: String =
        "[*] No monitor is due."
    override fun monitorEvery(hours: Int): String =
        if (hours % 24 == 0) (hours / 24).let { if (it == 1) "every day" else "every $it days" } else if (hours == 1) "every hour" else "every $hours h"
    override fun monitorNext(time: String): String =
        "Next: $time"
    override fun monitorLast(time: String, status: String): String =
        "Last: $time · $status"
    override fun monitorHosts(count: Int): String =
        "Hosts: $count"
    override fun changeNewHosts(count: Int): String =
        "New hosts: $count"
    override fun changeNewLive(count: Int): String =
        "New live hosts: $count"
    override fun changeNewFindings(count: Int): String =
        "Hosts with a new finding: $count"
    override fun changeGoneHosts(count: Int): String =
        "Hosts gone: $count"
    override fun changeGoneLive(count: Int): String =
        "No longer live: $count"
    override fun changeGoneFindings(count: Int): String =
        "Hosts with a finding gone: $count"
    override fun monitorNoticeTitle(domain: String): String =
        "InviScan: $domain"
    override fun monitorMissingHeaders(names: String): String =
        "The secret values of these profile headers are never saved and must be filled in while the app is open: $names. Without them the active stages do not run."
    override fun cliUnknownOption(option: String): String =
        "Unknown or incomplete option: $option"
    override fun cliUnknownPreset(name: String, known: String): String =
        "Unknown preset: $name. Use: $known."
    override fun cliUnknownProfile(name: String): String =
        "No profile, or more than one, with the id or name $name. See --list-profiles."
    override fun cliMonitorResult(domain: String, status: String, details: String): String =
        "[*] $domain: $status. $details"
    override val cliUsage: String =
        """
        Usage:
          inviscan                          open the app
          inviscan --monitors               run the monitors that are due, then exit
          inviscan --scan <domain>          scan a domain, then exit
              --profile <id or name>        program profile: scope, limits and headers
              --preset <preset>             passive (default), quick, complete or discreet
              --authorized                  confirm that you are authorized; required except with passive
              --outside-window              scan even outside the testing window of the profile
          inviscan --list-profiles          list the profiles
          inviscan --help                   show this help
        """.trimIndent()
    override val weekDays: List<String> =
        listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    override val windowSection: String =
        "Testing window"
    override val windowProfileEnable: String =
        "Only scan at certain times"
    override val windowProfileHelp: String =
        "Outside the window scans wait, and a running one pauses when it closes and continues in the next."
    override val windowMonitorEnable: String =
        "Only run at certain times"
    override val windowMonitorHelp: String =
        "Adds to the window of the profile: the monitor only runs while both are open."
    override val windowStartLabel: String =
        "Opens at"
    override val windowEndLabel: String =
        "Closes at"
    override val windowZoneLabel: String =
        "Time zone"
    override val windowNextDay: String =
        "Closes on the next day."
    override val windowNoDays: String =
        "Choose at least one day."
    override val windowBadTime: String =
        "Use HH:MM"
    override val windowBadZone: String =
        "Unknown time zone. Use an id such as America/Sao_Paulo."
    override val windowNeverOverlaps: String =
        "This window never overlaps the one of the profile."
    override val windowEveryDay: String =
        "Every day"
    override val windowNever: String =
        "The window never opens. Check its times and time zone."
    override val windowClosedTitle: String =
        "Outside the testing window"
    override val windowWaitHint: String =
        "If you wait, the scan stays in the queue and starts when the window opens, as long as the app is open."
    override val windowMonitorHint: String =
        "Otherwise the monitor runs by itself while the window is open, when it is due."
    override val windowOverrideCheckbox: String =
        "I am allowed to scan this target outside the window. This confirmation is kept in the audit of the scan."
    override val windowWait: String =
        "Wait"
    override val windowOverrideAction: String =
        "Scan now"
    override val jobWaiting: String =
        "Waiting for the window"
    override val jobWindowTooShort: String =
        "The window closed several times during the same stage, which needs more time than the window lasts. The scan can be resumed from the history."
    override fun windowLabel(days: String, start: String, end: String, zone: String): String =
        "$days, $start–$end ($zone)"
    override fun summaryWindow(window: String): String =
        "Window: $window."
    override fun windowOpens(time: String): String =
        "Opens: $time"
    override fun logWindowClosed(opening: String): String =
        "[!] The testing window closed. The scan continues by itself in the next one, if the app is open. $opening"
    override fun cliWindowClosed(window: String, opening: String): String =
        "Outside the testing window: $window. $opening. Use --outside-window if you are allowed to scan now."
    override val environmentsSection: String =
        "Environments"
    override val environmentsHelp: String =
        "Hosts whose names differ only in the environment, compared by the responses this scan collected. A name without an environment counts as production."
    override val environmentsNoDifference: String =
        "No differences in the collected responses."
    override val environmentHeadersLabel: String =
        "Headers"
    override val environmentRiskDebugHeader: String =
        "Debug header that production does not send"
    override val environmentRiskErrorTitle: String =
        "Error message in the title"
    override val environmentRiskNoLogin: String =
        "Opens without the login production asks for"
    override val hostFirstSeenLabel: String =
        "First seen"
    override val livenessSectionTitle: String =
        "Liveness check"
    override val livenessSectionHelper: String =
        "The native checker also collects title, technologies and certificate; httprobe only tells which addresses respond. With headers or a rate limit in the profile, the app always uses the native one."
    override val livenessNative: String =
        "Native"
    override val asnLookupLabel: String =
        "Identify the network (ASN) of the IPs"
    override val asnLookupHelper: String =
        "Queries the public Team Cymru database through the DNS server above, which receives the IPs found."
    override val hostNetworkLabel: String =
        "Network"
    override val hostCertificateLabel: String =
        "Certificate"
    override val certificateSubjectLabel: String =
        "Subject"
    override val certificateIssuerLabel: String =
        "Issuer"
    override val certificateValidityLabel: String =
        "Validity (UTC)"
    override val certificateNamesLabel: String =
        "Names"
    override val repeatNowHttprobe: String =
        "Liveness check: was native, now uses httprobe"
    override fun repeatRulesChanged(before: String, now: String): String =
        "Abandoned subdomain rules: before $before; now $now"
    override fun repeatSourcesChanged(before: String, now: String): String =
        "Extra sources: before $before; now $now"
    override val repeatNowNativeProber: String =
        "Liveness check: used httprobe, now is native"
    override val hostDnsUnresolved: String =
        "The name does not resolve in DNS"
    override val hostLastResolvedLabel: String =
        "Last resolved in the scan of"
    override val hostTlsInvalid: String =
        "Invalid certificate"
    override val hostRedirectBlocked: String =
        "Redirect to another host was not followed"
    override val copyList: String =
        "Copy"
    override val toolStatusInstalled: String =
        "Installed"
    override val toolStatusMissing: String =
        "Missing"
    override val toolStatusBundled: String =
        "Bundled with the app"
    override val toolStatusUnsupported: String =
        "Not supported on Android"
    override val toolInstallAction: String =
        "Install"
    override val toolInstallMissingAction: String =
        "Install missing"
    override val toolsAndroidBundledNote: String =
        "On Android the tools ship inside the app; nothing is downloaded."
    override fun toolErrorChecksum(tool: String): String =
        "${tool}: downloaded file failed the integrity check (checksum mismatch). Installation aborted."
    override fun toolErrorUnsupported(tool: String, platform: String): String =
        "${tool}: not available for this platform (${platform})."
    override fun toolErrorGeneric(tool: String, error: Any): String =
        "${tool}: installation failed (${error})."
    override val stageNaabu: String =
        "naabu: open ports"
    override val stageHttpx: String =
        "httpx: technologies and sites on other ports"
    override val stageNuclei: String =
        "nuclei: exposures and misconfigurations"
    override fun stageNaabuDetail(ports: String): String =
        "TCP connections to ports ${ports}. It sends no headers: with a profile that has headers or a User-Agent, it does not run."
    override fun stageNucleiDetail(tags: String): String =
        "Thousands of read-only requests (GET, HEAD, OPTIONS) per live URL. Official templates tagged ${tags}, of every severity (info to critical). No exploitation, brute force or denial of service."
    override val naabuPortsLabel: String =
        "naabu ports"
    override val naabuPortsHelper: String =
        "Ports and ranges separated by commas, up to 1000 in total. E.g. 80,443,8000-8010"
    override val hostPortsLabel: String =
        "Open ports"
    override fun logToolOwnDns(tool: String): String =
        "[!] ${tool}: the DNS server chosen in Settings did not answer; $tool will use the system and its own public ones"
    override fun logToolNotInstalled(tool: String): String =
        "[!] ${tool}: the tool is not installed. Stage skipped."
    override fun logToolRunning(tool: String, command: String): String =
        "[*] Running ${tool}: ${command}"
    override fun logToolError(tool: String, code: Int): String =
        "[-] ${tool} exited with error (code ${code})."
    override fun logToolFailed(tool: String, error: Any): String =
        "[-] Failed to run ${tool}: ${error}"
    override val logNaabuSkippedProfile: String =
        "[!] naabu skipped: it cannot send the headers or User-Agent of the profile."
    override val logNaabuNone: String =
        "[*] naabu: no address to scan."
    override fun logNaabuAddressesSkipped(count: Int): String =
        "[*] naabu: $count address(es) in local networks or out of scope will not be scanned."
    override fun logNaabuStarting(count: Int): String =
        "[*] naabu: looking for open ports on $count address(es)…"
    override fun logNaabuDone(ports: Int, hosts: Int): String =
        "[+] naabu: $ports open port(s), on $hosts host(s)."
    override val logHttpxNone: String =
        "[*] httpx: no live URL."
    override fun logHttpxStarting(count: Int): String =
        "[*] httpx: visiting $count address(es)…"
    override fun logHttpxDone(count: Int, new: Int): String =
        "[+] httpx: $count responded, $new on other ports."
    override val logNucleiNone: String =
        "[*] nuclei: no live URL."
    override fun logNucleiTemplates(version: String): String =
        "[*] nuclei: downloading templates $version…"
    override fun logNucleiTemplatesFailed(error: Any): String =
        "[-] nuclei: could not prepare the templates: ${error}. Stage skipped."
    override fun logNucleiStarting(count: Int): String =
        "[*] nuclei: testing $count URL(s). This may take a while…"
    override fun logNucleiDone(count: Int): String =
        "[+] nuclei: $count finding(s)."
}
