# InviScan: implementation plan

Status: phases 0 to 5 done; phase 6 waits for the release and for tests on real devices. Implements `SPEC.md`.
Sizes are rough: S under 1 day, M 1 to 3 days, L 3 to 6 days, XL more.
Each task ends with unit tests on fakes and `./gradlew :composeApp:desktopTest` green. Each phase ends with a
tagged, shippable build; phases can be reordered only where the dependency table allows it.

## Feature map

| ID | Feature | Needs | Size | Phase |
| --- | --- | --- | --- | --- |
| P | Foundations (host record, stage pipeline, DNS, annotations, keys, headless runner) | none | XL | 0 |
| F8 | Import and export formats | P (host record) | M | 1 |
| F9 | Search, filter, favorites, notes | P | L | 1 |
| F7a | Per-stage timing | P (pipeline) | S | 1 |
| U6 | Replay and audit | P (pipeline), F7a | L | 1 |
| F5 | DNS resolution and wildcard | P (DNS) | M | 2 |
| F4 | Live-host enrichment | P | L | 2 |
| F2 | More passive sources | P (keys) | L | 3 |
| U1 | Naming-convention candidates | F5 | M | 3 |
| F3 | Takeover detection | F5, F4 | M | 3 |
| U2 | Ghost hosts | F5, F2 | S | 3 |
| U3 | Environment fingerprint | F4 | M | 4 |
| U4 | Related assets | F4 | L | 4 |
| F7b | Resume and queue | P (pipeline) | L | 5 |
| F1 | Scheduled scans and monitoring | F7b, P (headless) | XL | 5 |
| U5 | Maintenance windows | F7b, F1 | M | 5 |
| F6 | httpx, naabu, nuclei | P (pipeline), F4 | XL | 6 |

## Phase 0: Foundations

Goal: change the shape of the code, not behavior. The existing 20+ test files must pass unchanged.

1. **Host record and storage (M). Done.** `HostRecord`, `DnsInfo`, `Finding` in `model/`; `HostStore` reads and writes
   `hosts.json` and rebuilds it from the text files when absent. Extend `ScanRecord` with defaulted fields.
   Tests: round trip, old-record loading, rebuild from text files.
2. **Stage pipeline (L). Done.** `Stage`, `ScanContext`, and a `Pipeline` that runs ordered stages. Wrap the six
   existing stages first, keep `ScanService` public API, keep log output and result files byte-identical in the
   existing `ScanServiceTest`. Then move the scope, profile and tool-install preamble into `ScanContext`.
   Risk: `ScanService` is 323 lines of interleaved concerns; do it as small extractions, tests green at each step.
3. **DnsResolver (M). Done.** Interface, DoH (RFC 8484) implementation over `HttpTransport`, system-resolver fallback,
   fake for tests, concurrency and rate limiting. Setting for the resolver endpoint.
4. **Annotations store (S). Done.** `AnnotationsRepository` with atomic writes, like `ScanHistoryRepository`.
5. **Source credentials (M). Done.** `SourceKeys` repository on top of `KeyValueStore` with the policy chosen in Q1,
   masked in logs, a Settings section skeleton. Tests assert keys never appear in any exported or logged text.
6. **Headless runner (M). Done.** Extract the scan start logic from `AppState.startScan` into `ScanRunner` used by
   the UI. A desktop CLI entry (`--scan`) comes later in Phase 5.

Exit criteria: all existing tests pass; a scan writes `hosts.json`; coverage of the new classes.

## Phase 1: Value from data we already have

1. **F7a timing (S). Done.** Stage start and end in `meta.json`; shown in scan detail.
2. **F8 export (M). Done.** `Exporter` with TXT, CSV, JSON, Markdown; export menu on the scan detail screen and on
   the results screen; golden-file tests. Scope import for HackerOne and Bugcrowd on top of `ScopeImport`, with a
   preview dialog in the profile editor.
3. **F9 search and filter (L). Done.** `HostFilter` (pure, tested on 100k generated hosts), filter chips and a search
   field in scan detail, sort options, favorites and notes through the annotations store, a host detail sheet.
4. **U6 audit (L). Done.** `AuditRecorder` collecting versions, masked commands, profile snapshot, hashes, timings;
   `audit.json` with the hash chain; verification function and a "verify" action in scan detail; "repeat this
   scan" action. Tests for tamper detection and secret masking.

Exit criteria: exports open in a spreadsheet and render as Markdown; audit verification passes on a fresh
scan and fails after editing an output file.

## Phase 2: DNS and enrichment

1. **F5 DNS stage (M). Done.** `DnsStage` after discovery: resolve all hosts, detect wildcards, drop wildcard noise
   from ffuf results, tag hosts, log counts. The prober only receives hosts that resolve.
2. **F4 enrichment (L). Done.** Extend `ProbeResult` and the transport to expose the peer certificate; tech
   fingerprints (header and body rules in a resource file); IP and ASN fields behind the Q4 decision; make the
   prober the default liveness path while keeping httprobe selectable; result list columns and host detail.

Exit criteria: a scan of a wildcard test zone produces no false positives; enrichment fields appear in
`hosts.json` and the CSV export.

## Phase 3: Sources and detection

1. **F2 passive sources (L). Done.** `PassiveSource` interface and stage; implement CT extras, Wayback CDX and
   CommonCrawl first (no keys), then SecurityTrails, Shodan and VirusTotal. Per-source fixtures, error isolation,
   Settings section with switches and keys.
2. **U1 candidates (M). Done,** including the sites without DNS that ffuf finds from them. Pure `CandidateGenerator` with deterministic output; stage that feeds the resolver (and
   optionally ffuf); log of productive patterns.
3. **F3 takeover (M). Done.** Fingerprint resource file and loader, CNAME and HTTP checks, finding severity rules,
   a Findings tab in scan detail.
4. **U2 ghosts (S). Done.** Tagging rule over host table plus history (`lastSeen`); ghosts with provider CNAMEs go to F3.

Exit criteria: fixtures for each source parse; takeover fixtures for five providers; ghost tag appears for a
host seen in an earlier scan that no longer resolves.

## Phase 4: Correlation

1. **U3 environment diff (M). Done.** Grouping by base name and environment token, diff and risk flags, a comparison
   view. No new network traffic.
2. **U4 related assets (L). Done.** Favicon fetch and hash, analytics ID extraction, certificate SAN linking, a
   "Related assets" view with suggestion-only behavior and a scope reminder.

Exit criteria: fixture-driven tests for both; related assets are never scanned without user action.

## Phase 5: Automation

1. **F7b resume and queue (L). Done.** Stage checkpoints, `interrupted` status in history, resume action, persisted
   job queue with one worker, queue screen.
2. **F1 monitoring (XL). Done.** `Monitor` model and repository, change detection against the previous run, notify
   rules; Android WorkManager worker with notification channel and deep link; desktop in-app scheduler plus
   CLI mode and docs for systemd, cron and launchd; Monitors screen; acknowledgement stored per monitor.
3. **U5 windows (M). Done.** `MaintenanceWindow` with time zone arithmetic (kotlinx-datetime), enforcement in the
   queue, pause and resume at window edges, override flow with audit entry.

Exit criteria: with a fake clock, a monitor runs on schedule, respects windows, resumes after a forced stop,
and notifies for new hosts only.

## Phase 6: More tools (in progress)

1. **Tool manifest entries (M). Done on desktop.** httpx, naabu, nuclei: pinned versions, sha256 for desktop assets, and the
   decision from Q6 for Android builds in `tool/build_android_tools.sh`.
2. **Stages and parsers (L). Done.** One stage per tool, command builders that carry scope, rate limit and profile
   headers, output parsers into `HostRecord` and `Finding`. nuclei uses the tag allowlist from the spec.
3. **Authorization and presets (S). Done.** Dialog text for the new active stages, noise levels, opt-in in custom.
4. **Release (M). Prepared, not published.** Manifest and release workflow updates; bundle size check for installers and
   the APK.

Exit criteria: parsers pass on recorded outputs; commands tested for scope and rate flags; refusal path
tested when a tool cannot express the profile.

### Phase 6 progress (2026-12-30)

Tasks 1 to 3 are done, with httpx also enabled on Android. The release and an arm64 device run are open.

Versions, with the sha256 of each asset in `toolManifest`: httpx v1.13.1, naabu v2.8.0, nuclei v3.11.1. None of the
three has a Windows arm64 asset. The Linux x64 naabu does not need libpcap to be installed.

**Android spike.** Stripped arm64 builds with NDK 28 and Go 1.27.4: httpx is 57 MB (17.6 MB compressed), nuclei is
143 MB (42.9 MB compressed). nuclei is over the 40 MB limit, so it stays desktop only, like naabu: both are in
`androidUnsupportedTools`, which hides their stages on Android.

**httpx on Android.** Tested inside the app on an Android 16 emulator, with an x86_64 build of the same version: name
resolution, TLS, profile headers and the parser work, and redirects are not followed. The arm64 binary itself has
not run: the arm64 translator of the emulator crashes with all five tools, including the four of v1.0.0.
`tool/build_android_tools.sh` builds it with NDK 28 and `-trimpath`, and two builds gave the same sha256.

**Android binaries.** The five tools are in the `android-tools-1` release, separate from the app releases. All are
built with NDK 28 and Go 1.27.5, aligned to 16 KB pages, with the same versions as on desktop except httprobe,
which is a commit after v0.2.

How it works:

- Stages `Naabu`, `Httpx` and `Nuclei`, only in the custom preset. naabu needs the DNS stage; httpx and nuclei need
  the liveness check. naabu and nuclei count as high noise.
- `IsolatedTools` runs the three with a home folder that belongs to the app and a minimal environment, without
  standard input. Before each run it deletes the configuration folder that the tools use on each system. They never
  fall back to the `PATH`: the Python package `httpx` installs a command with the same name. Their commands are not
  editable, except for the naabu port list.
- naabu does a connect scan of the addresses that the DNS stage found, because it uses its own resolvers and ignores
  the one chosen in the settings. Addresses outside the public internet are skipped unless the scope lists them: the
  DNS of a target can point to the network of the user. CDN addresses only get ports 80 and 443 (`-ec`). It cannot
  identify itself, so it is skipped when the profile has headers or a User-Agent.
- httpx visits the live URLs and the open ports that can be a site. What answers joins the live URLs.
- httpx and nuclei resolve names only with the DNS server chosen in the settings (`-r` with a `doh:` address). Before
  each run the app asks that server for `example.com`; if it does not answer, the log says so and the tool uses the
  servers of the system and its own public ones. The tools do not verify the certificate of the DNS server, which
  the app does in its own queries.
- Without limits in the profile, the three use 50 requests per second and a concurrency of 10.
- `TemplateStore` downloads the pinned template archive (v10.5.5) on the first use and keeps what `TemplateFilter`
  accepts: signed HTTP templates with an allowed tag, no blocked tag, only GET, HEAD or OPTIONS, and only paths of
  the target. Anything that the filter does not know is refused. It keeps 2514 templates; one URL got about 2270
  requests in a local test. GitHub does not promise that the archive never changes: with another sha256, the stage is
  skipped.
- Informational results tagged `tech` become technologies, except for end-of-life products; the others become
  findings. Results that only differ in the matcher become one finding.
- The scan folder gets `naabu.jsonl`, `httpx.jsonl` and `nuclei.jsonl`. The nuclei output is saved without
  `curl-command` (it contains the profile headers), `template-path` and, except for technologies, `extracted-results`
  (it can contain credentials of the target).

Tested with the real tools against a local server: no request to another address, no redirect followed, and the
profile headers in every request.

**Signed APK on an emulator (2027-01-02).** The release APK, signed locally, was installed on an Android 16 emulator.
It showed three defects, now fixed: the system back button left the app from any screen, the keyboard covered the
buttons and fields at the bottom, and the status bar icons were white on the light theme. No scan was run there,
because the emulator cannot run the arm64 tools.

Open:

- Run the five arm64 binaries on a device. They are published in the `android-tools-1` release, which
  `ANDROID_HOST_TAG` names, and have not run on a device yet.
- Test the three tools on macOS and on a real Windows, with `RealToolsTest` (see "Testing approach"). On 2027-01-01
  it passed on Linux and on Wine 9 with the Windows x64 binaries and Java 17.
- Release (task 4): 2.0.0 published on 2027-01-02. The Android key stays off GitHub: the workflow makes a draft release, and
  `tool/add_apk_to_release.sh` signs the APK locally and adds it. The `.msi` and `.dmg` have not been installed yet.
  Version 1.0.0 was the Flutter app: its `.deb` has the same package name and is replaced, but its APK has another
  application ID and a debug signature, so the new one installs next to it. Sizes measured on 2026-12-30: the unsigned
  release APK has 49.3 MB, 17.6 MB of them for httpx; the `.deb` has 94 MB and does not grow, because the tools are
  downloaded on the first use.

## Testing approach

- Reuse `FakeFileSystem`, `FakeEnv`, fake `StageRunners`, fake `HttpTransport`; add `FakeDnsResolver`,
  fake clock (`TimeSource`) and fake notifier.
- Recorded fixtures under `commonTest/resources` for each source, tool output and fingerprint.
- Large-data tests (100k hosts) kept to pure functions with a time budget, not UI.
- `RealToolsTest` runs the pinned naabu, httpx, nuclei and ffuf through the code of the app, against a local server that is
  also the DNS server. It is skipped unless `INVISCAN_REAL_TOOLS` names a folder, where it keeps the downloads (about
  250 MB): `INVISCAN_REAL_TOOLS=/some/folder ./gradlew :composeApp:desktopTest --rerun --tests '*RealToolsTest'`.
- No CI for now (the test workflow was removed); run `./gradlew :composeApp:desktopTest` locally before each commit.

## Risks

- **Pipeline refactor regressions (high).** Mitigation: keep existing tests as the contract, extract in small
  steps, golden comparison of result files before and after.
- **Third-party source terms and rate limits (medium).** Mitigation: per-source limits, off by default,
  keys required where terms demand them, clear UI about what is sent.
- **Android background limits (medium).** WorkManager minimum interval and battery restrictions mean
  monitoring is best-effort; say so in the UI.
- **Binary size (medium).** nuclei and httpx are large; measure before bundling on Android.
- **False positives in takeover and tech detection (medium).** Severity levels and "evidence" text on every
  finding; never claim a vulnerability without the matching signature.
- **Scope creep (high).** Each phase ships on its own; features move between phases only through this file.

## Decisions

Q1, Q2, Q3, Q4 and Q6 are decided (see `SPEC.md`, section 6). Q5 and Q7 use their stated defaults until changed.
Consequences for the plan:

- Phase 0 task 5 builds the encrypted `source_keys.enc` store (AES-GCM, separate key file, session-only
  toggle) instead of a plain `KeyValueStore` entry. Phase 3 task 1 uses the keys.
- Phase 0 task 3 ships Cloudflare as the default endpoint with a selector for Google and custom URLs. Quad9 was
  dropped: it only accepts HTTP/2 and the app transport speaks HTTP/1.1.
- Phase 2 task 2 gets the Team Cymru ASN lookup (TXT queries over the resolver, per-scan cache, off switch).
- Phase 3 task 3 bundles `takeover_fingerprints.json` and adds the override import with schema validation.
- Phase 6 task 1 becomes a spike first: Android builds of httpx and nuclei, APK growth measured against the
  40 MB limit, a template run on a device; the result decides whether nuclei is exposed on Android.
