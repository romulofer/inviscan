# InviScan: feature specification

Status: implemented. Covers every feature in `ROADMAP.md`. What is still open is in `PLAN.md`, and each section says
what was left out.
The implementation order, sizing and progress are in `PLAN.md`.

## 1. Context and invariants

Today the scan is a single function, `ScanService.scanDomainWithProgress`, that runs a fixed set of stages
(`ScanStage`: subfinder, assetfinder, crt.sh, ffuf, httprobe, gowitness) and returns
`ScanOutcome(subdomains, active)`. Results are files in a per-scan folder (`subdominios_unicos.txt`,
`subdominios_unicos_ativos.txt`, `probe.json`, `juicy_targets.txt`, `meta.json`, `fora_do_escopo.txt`).
The history (`ScanRecord`) only stores counts and the output folder.

Every new feature must keep these rules, which already hold today:

1. **Passive vs active.** A stage is passive only if it sends no traffic to the target. Passive stages run
   without the authorization dialog. Anything that contacts the target (HTTP, TLS, port connect, templates)
   is active and must appear in the authorization dialog and in the preset's noise level.
2. **Scope first.** Active stages only touch hosts accepted by `ScopeMatcher`. Passive stages may discover
   out-of-scope names, but those go to `fora_do_escopo.txt` and are never contacted.
3. **Profile applies.** Active HTTP requests use the profile headers, User-Agent and rate limit. A tool
   that cannot honor the rate limit or the headers is not used when the profile sets them (as httprobe today).
4. **Secrets never persist or leak.** Sensitive header values stay session-only and are masked in logs,
   exports and audit records. API keys for data sources are secrets too (see 3.2).
5. **Testable without network.** Every stage sits behind an interface with a fake (`StageRunners`,
   `HttpTransport`, `FileSystem`, `ProcessRunner`), and every feature ships with unit tests on fakes.
6. **Android parity unless stated.** Desktop and Android arm64 are both supported. A feature that cannot
   run on Android says so and is hidden there.

## 2. Foundations (required by several features)

### 2.1 Host record

Introduce `HostRecord`, persisted per scan as `hosts.json` (alongside the existing text files, which stay for
compatibility):

| Field | Meaning |
| --- | --- |
| `host` | Normalized lowercase name. |
| `sources` | Stages or data sources that found it (`subfinder`, `crtsh`, `wayback`, `ffuf`, ...). |
| `inScope` | Result of `ScopeMatcher` at scan time. |
| `dns` | `DnsInfo`: A/AAAA, CNAME chain, resolves yes/no, wildcard flag (see F5). |
| `probe` | Existing `ProbeResult` fields, plus `tech` and `tls` details (see F4). |
| `ports` | Open TCP ports found by naabu. |
| `extraTech` | Technologies found by httpx and nuclei, besides those of the probe. |
| `findings` | List of `Finding` (takeover, nuclei, exposure), each with severity, evidence and source. |
| `tags` | Free labels (`juicy`, `ghost`, `wildcard`, `new`). |
| `firstSeen` / `lastSeen` | Scan timestamps, used by monitoring and ghost detection. `firstSeen` is the earliest one among the scans of the same domain still in the history. `lastSeen` stops advancing for a host that only earlier scans knew and no longer resolves. |
| `lastResolved` | Last earlier scan in which the name resolved. Empty while it resolves (see U2). |

`ScanRecord` gains optional `hostCount`, `activeCount`, `findingCount`, `schemaVersion`. All new fields are
nullable or defaulted so old history files still load (`ignoreUnknownKeys` is already on).

### 2.2 Stage pipeline

`ScanService` becomes an ordered list of `Stage` objects sharing a `ScanContext` (domain, profile, scope, host
table, logger, clock, cancellation). Each stage declares: id, `isActive`, required tools, dependencies,
`run(ctx)`, and the host fields it fills. Existing stages are wrapped without behavior change first; new
stages are added after. `ScanStage` keeps its stored names so presets and history stay valid. A stage
reports start and end times, which feeds per-stage timing (F7) and the audit record (U6).

### 2.3 DNS resolver (decision Q2)

New `DnsResolver` interface in `platform/` with `resolve(host): DnsInfo`. The default implementation uses
DNS-over-HTTPS in the standard binary format (RFC 8484, over `HttpTransport`) because the JVM cannot query CNAME or TXT records and the same code then
works on Android. The default endpoint is Cloudflare (`https://cloudflare-dns.com/dns-query`);
Google (`https://dns.google/dns-query`) is selectable, and a custom `https` URL is allowed. Quad9 is not offered
because it requires HTTP/2, which the app transport does not speak. DNS queries
count as passive, since they go to the resolver, not to the target; the UI says so. A system-resolver
fallback gives A/AAAA only.

### 2.4 Annotations store

Favorites and notes belong to a host across scans, so they live in `annotations.json` keyed by
`domain` + `host`, not in a scan folder. Same atomic-write approach as `ScanHistoryRepository`: write to a temporary file, then
replace. An unreadable file is copied to `annotations.corrupt-N.json` before the first new write.

### 2.5 Credentials for data sources (decision Q1)

API keys (SecurityTrails, Shodan, VirusTotal) need persistence, unlike profile header values. The app manages
them itself, with no dependency on the OS keychain:

- Keys are typed in Settings and kept in `source_keys.enc` in the app support directory (private app storage
  on Android), owner-only permissions on desktop.
- The file is encrypted with AES-256-GCM using a random key generated on first use and kept in a separate
  owner-only file. Limits, stated in the UI help: this protects against accidental disclosure (backups, copying
  the data folder alone, screenshots), not against malware running as the same user.
- Keys never appear in exports, logs, audit records or the Markdown report. A "session only" toggle keeps a key
  in memory without writing it.
- Deleting a key rewrites the file without the entry; deleting the last one removes both files.
- The encryption key is in `source_keys.key`, next to the data file. If the data cannot be decrypted, Settings says
  so and the next save replaces both files.
- A key must have at least 8 characters from `A-Z a-z 0-9 . _ ~ -`. These do not change inside a URL, so log
  masking also catches keys sent as query parameters.
- On Windows the files rely on the access rules of the user's `%APPDATA%` folder.

### 2.6 Headless entry point

Scheduling (F1) and queues (F7) need to run a scan without the UI: a `ScanRunner` in `commonMain` that
the queue calls for `AppState`, the desktop CLI (`--scan <domain> --profile <id>`) and the Android worker. The runner does not ask
for authorization: each caller is responsible for it. A request that names a missing profile fails without scanning,
because the profile carries the scope and the rate limit.

## 3. Traditional features

### F1. Scheduled scans and monitoring (implemented)

- **Behavior:** A `Monitor` is (domain, profile, preset, interval, notify rule), saved in `monitors.json`. When it is due
  it puts a normal scan in the queue (F7) and compares the result with its earlier runs. What it has seen is kept in
  `monitors/<id>.json`, so deleting the history does not make known hosts look new.
  - The first run is only the baseline. Out-of-scope hosts are ignored.
  - A host is new if this monitor never saw it and no earlier scan of the domain did (`firstSeen`). A host that
    disappears and comes back is not new, and neither is a live host that was live before: sources fail often.
  - A finding is new if the previous run that could check it did not have it. Without a DNS answer, the findings of a
    host stay as they were.
  - A scan with no hosts at all, or with no live host when there were some, says more about the network than about the
    target: the first is a failed run, the second does not change what is known to be live.
- **Notify rule:** new host, new live host, new finding (default), or any change, which also covers hosts, live hosts and
  findings that disappeared. A rule that depends on a stage outside the preset is not offered. The notification has
  only the domain and the counts; the hosts are in the Monitors screen.
- **Interval:** 1 hour to 7 days, counted from the start of the last run. Missed runs do not pile up.
- **Android:** one WorkManager periodic job (30 min, network required) runs the monitors that are due; the notification
  opens the scan. **Desktop:** in-app check once a minute while the app is open, and `inviscan --monitors` for systemd,
  cron or launchd (see `MONITORS.md`). Notifications use `notify-send` on Linux and the AWT tray elsewhere.
- **Forced stop:** a run cut by the system or by closing the app continues from its checkpoint at the next check, with
  the authorization of the monitor. After a few cuts without finishing a new stage it is marked as failed. A run the
  user cancelled is not continued.
- **Single instance:** on the desktop a lock file allows one InviScan at a time, because the window and the command line
  write the same files.
- **Rules:** the dialog acknowledgement is stored per monitor when created, with its text and time (feeds U6). Active
  presets do not run without it, nor when a secret header of the profile has no value, which is always the case after a
  restart. The windows of U5 apply: a monitor that is due outside its window runs when it opens.
- **UI:** Monitors screen (list, create, pause, run now, delete, last result), a mark with the changes on the history list.
- **Acceptance:** with a fake clock and fake runners, a monitor fires once per interval, never overlaps with
  itself, and notifies exactly for the hosts that are new. It does not run outside its window.

### F2. More passive sources

- **Sources:** extra Certificate Transparency endpoints, Wayback Machine CDX, CommonCrawl index, and keyed
  APIs (SecurityTrails, Shodan, VirusTotal). Each is a `PassiveSource` stage with its own id.
- **Behavior:** query the source for the base domain, extract hostnames ending in the domain, add to the host
  table with `sources` set. Failures of one source never fail the scan; the log says which source failed and why.
- **Rules:** passive. Pagination and rate limits per source documented in code. Keyed sources are off until a
  key exists; keys come from 2.5.
- **Selection:** every source starts off. The built-in presets run all the sources that are on; the custom preset lists
  them as stages and runs only the chosen ones. "Repeat this scan" uses the sources that are on now and warns when they
  differ from the original scan.
- **Limits per scan:**

  | Source | Reads at most | Notes |
  | --- | --- | --- |
  | Cert Spotter | 10 pages of valid certificates | No key; few queries per hour. |
  | Wayback Machine | 100k URLs or 90 s of transfer | Skips the pages of the root domain and `www`, which the index sorts first. |
  | CommonCrawl | 100k URLs or 90 s of transfer | Latest crawl only; same filter. |
  | SecurityTrails | 1 request | Key in a header. |
  | Shodan | 5 pages, 1 credit each | Key in the URL (the API has no other way), masked in the log and the audit record. |
  | VirusTotal | 10 pages of 40 names, 4 requests per minute | Key in a header. |

  A list cut by a limit is reported in the log. Names found before a failure are kept.
- **UI:** an "Extra sources" section in Settings with an on/off switch and key field per source; the custom preset
  lists them as stages.
- **Acceptance:** recorded-response fixtures per source parse to the expected hosts; a 429 or timeout is
  logged and skipped.

### F3. Subdomain takeover detection

- **Behavior:** for each host with a CNAME (from F5), compare the CNAME target and the HTTP response body
  against a fingerprint list (provider, CNAME pattern, body signature, whether verification needs
  unclaimed-resource evidence). Output a `Finding` of kind `takeover` with provider, CNAME and the matching
  evidence. Dangling CNAME (target does not resolve, NXDOMAIN) with a known provider is `high`, signature
  match on a live page is `medium`, everything else is informational.
- **Rules:** DNS part is passive. The HTTP check is active, in scope only, rate limited, one request per host.
  The app never tries to claim the resource.
- **Data (decision Q3):** fingerprints ship inside the app as a versioned resource file (`takeover_fingerprints.json`,
  with a `version` field shown in Settings and written to the audit record). No download at runtime, so there
  is no network trust to manage and scans stay reproducible. The user can import an override file; an imported
  file is validated against the schema and its sha256 is recorded in the audit record.
- **Implemented:** the dangling check runs whenever the DNS stage ran, even in passive scans, because it only
  reads answers already received. The `Takeover` stage (active, requires DNS) opens the page of hosts whose CNAME
  belongs to a listed provider; the Complete preset runs it and the custom preset offers it. It sends the profile
  headers, prefers `http`, and makes one request per host, or two when the host only redirects to its own `https`.
  With the liveness check on, only URLs that answered are opened. A `429` answer (bot challenge) counts as not
  checked.
- **Severity details:** `high` needs a provider marked `dangling`, where a deleted name can be created again by
  anyone (Azure, Elastic Beanstalk, Discourse). A missing target of any other provider, or of none, is `info`.
  Providers marked `protected` (Fastly, Google Cloud Storage, Zendesk) ask for proof of domain ownership, so their
  signature is `info` instead of `medium`.
- **Rules format:** `{version, credits, providers: [{name, cname, signatures, dangling, protected}]}`. `cname` holds
  regular expressions, `signatures` literal text of at least 6 characters. Unknown fields are refused. An imported
  file replaces the bundled rules; if it becomes unreadable the bundled ones are used. "Repeat this scan" warns when
  the rules changed.
- **Credits:** the provider list is based on
  [can-i-take-over-xyz](https://github.com/EdOverflow/can-i-take-over-xyz) (CC BY 4.0), with changed patterns,
  signatures and classification.
- **Acceptance:** fixtures for at least S3, GitHub Pages, Heroku, Azure and Fastly produce the expected
  severity; a healthy CNAME produces nothing.

### F4. Live-host enrichment

- **Behavior:** extend the native prober output. Keep `title`, `server`, `poweredBy`, `cookieNames`,
  `tlsInvalid`, and add `tech` (header and body based fingerprints), certificate subject, issuer, SAN list,
  validity dates and SHA-256 fingerprint, resolved IPs, ASN and organization.
- **Rules:** the prober is already the path used with a profile; this feature makes it the default for
  enrichment even without a profile (httprobe stays available for plain liveness). IP to ASN uses Team Cymru's
  DNS service (`origin.asn.cymru.com` and `asn.cymru.com` TXT records) through the DoH resolver (decision Q4):
  no database to bundle or update, no new service to configure, and passive. Results are cached per scan, and a
  setting turns ASN lookup off. TLS details need a transport that exposes the
  peer certificate (JVM `HttpsURLConnection` does).
- **Fingerprints:** rules live in `composeApp/src/commonMain/resources/fingerprints/tech.json`: regular expressions over
  headers, cookie names, the `generator` meta tag and the HTML body, with an optional capture group for the version.
  Body rules must not have unbounded repetition, since the body comes from the target. A `Server` or `X-Powered-By`
  value that no rule recognizes is still shown as a technology.
- **Certificate:** the one from the probed host itself, even when the probe follows a redirect to another host.
- **Network:** one origin query per /24 (IPv4) or /48 (IPv6) block; the most specific announcement wins. The lookup runs
  inside the DNS stage, so it needs that stage.
- **Liveness tool:** the native prober by default, httprobe selectable in Settings. A profile with headers or a rate limit
  always uses the native prober. "Repeat this scan" warns when the tool differs from the original scan.
- **UI:** columns in the results list, and a host detail sheet. The CSV export has `networks` and `cert_*` columns after the note.
- **Acceptance:** fixtures for headers and bodies produce the expected `tech`; certificate fields round-trip
  through `hosts.json`.

### F5. DNS resolution and wildcard handling

- **Behavior:** resolve every discovered host (A, AAAA, CNAME) through 2.3. Wildcard detection: query two
  random labels under the base domain (and under each parent that looks like a wildcard zone); if they resolve,
  record the wildcard answer set and flag hosts whose answers are a subset as `wildcard`. ffuf results that
  match the wildcard answer are dropped, and the log reports how many.
- **Rules:** passive classification, with a concurrency and rate limit of its own so a public resolver is not
  hammered. Unresolvable hosts are kept with `dns.resolves = false` (they feed U2) and are not sent to the liveness
  check. A host without a reliable answer (network error, SERVFAIL) has no `dns` and is still checked.
- **Presets:** the stage is part of every built-in preset, and opt-in in the custom one.
- **Which zones are tested:** the base domain always; a zone below it only if two or more hosts under it, not
  explained by the base wildcard, gave the same answer.
- **What counts as a match:** for a host with a CNAME, its chain must be part of the wildcard's chain, because the
  addresses behind an alias change between queries. Without a CNAME, its addresses must be a subset.
- **Limits:** only results found by ffuf alone are dropped. A real virtual host that shares the wildcard's address and
  was found only by ffuf is dropped too, since DNS cannot tell them apart. A wildcard that answers with random
  addresses from a large pool, without a CNAME, may be missed.
- **Acceptance:** with a fake resolver, a wildcard zone removes brute-force noise and keeps a real,
  differently-answering host.

### F6. More pipeline tools

- **Tools:** httpx (richer probing), naabu (port scan), nuclei (templates). Added to `toolManifest` with
  pinned versions and sha256, like the current tools, and to `build_android_tools.sh` where Android builds are
  viable.
- **Android (decision Q6):** yes, with a gate. httpx and nuclei are Go and build with the same NDK flow as the
  current tools. Phase 6 starts with a spike: build both for arm64 with stripped symbols, measure the APK growth
  and run a template on a device. nuclei ships on Android only if the APK grows by 40 MB or less and it runs
  with the profile flags; otherwise it is hidden on Android and documented. Android cannot execute downloaded
  binaries, so there is no download fallback. naabu stays desktop only (connect scan on a short port list; no
  raw sockets on Android). Result of the spike: nuclei would add 43 MB, so it is desktop only; httpx adds 18 MB
  and is available on Android.
- **Policy:** naabu runs a connect scan on a short, configurable port list. nuclei runs only an allowlist of template tags (`tech`, `exposure`, `misconfig`, `takeover`) and
  never intrusive, fuzzing or denial-of-service tags; severity and tags are shown in the authorization dialog.
  Both obey scope, rate limit and profile headers through the tool's own flags, and are skipped (with a log
  line) if the flags cannot express the profile. httpx and nuclei resolve names with the DNS server chosen in Settings.
- **Output:** parsed into `HostRecord` (open ports, findings), raw output kept in the scan folder.
- **Acceptance:** parsers tested on recorded tool output; command construction tested for scope and rate flags.

### F7. Operations

- **Resume (implemented):** after each stage the scan writes `checkpoints/<scan id>.json` in the app support
  folder: finished stages, masked commands and everything found so far. It holds no secrets and is deleted when
  the scan finishes. An interrupted scan (app killed, crash, cancel, stage failure) is listed as `interrupted`;
  "Resume" reruns from the first incomplete stage, and partial results of that stage are dropped. The output
  folder is only created after discovery, so a resumed run reuses it if it already exists.
  - The current profile applies: a narrower scope also filters what was already found. If the profile was
    deleted, the scan cannot be resumed. Sources turned off since then are not queried.
  - Remaining active stages need a new authorization.
  - `audit.json` lists each resumption (time, stages already done, profile and authorization from then on).
    Commands of a stage cut by cancel or failure are kept; those of a stage cut by killing the app are lost.
- **Queue (implemented):** a FIFO of (domain, profile, preset) jobs run one at a time, saved in
  `scan_queue.json`, with per-job status and cancel. Every scan goes through it. Leaving the scan screen no
  longer cancels the scan; there is a cancel button. Jobs pending when the app closed come back on hold and only
  run when the user continues the queue. Jobs of monitors are dropped instead: the monitor asks for them again. Used by
  F1 and U5.
- **Timing (implemented):** `meta.json` has `stages: [{id, startedAt, finishedAt, status,
  hostsAdded}]`; the scan detail screen shows it, and so does the Markdown report (F8). `status` is
  always `done`, because a stage that did not finish is not recorded; stages skipped by the profile stay in `skippedStages`. Older scans have
  only stage names in `stages`, so their detail shows no timing.
- **Acceptance:** cancelling mid-stage then resuming produces the same host set as an uninterrupted run (fake
  runners); the queue survives restart.

### F8. Import and export formats

- **Export:** from a scan or a filtered view: TXT (one host or URL per line), CSV (host, status, title, tech,
  IPs, tags, findings), JSON (existing, extended), Markdown report (summary, timing, scope applied, tables of
  live hosts and findings, notes). Sensitive values never appear.
  - Files go to `Documents/inviscan/scan_results_<domain>_<timestamp>`. The TXT host list has only in-scope hosts,
    since it usually feeds other tools; the CSV and JSON mark the scope of each host.
  - Page titles and server headers come from the target. The CSV neutralizes spreadsheet formulas and the Markdown
    escapes links, images and HTML.
  - `tech` has the recognized technologies; scans older than F4 have the `Server` and `X-Powered-By` headers.
- **Import scope:** parse HackerOne and Bugcrowd scope exports (CSV and JSON) into a profile's include and
  exclude rules, with a preview and a per-row accept before saving. The existing `ScopeImport` is the base.
  - Accepted text, pasted into the profile editor: the CSV that HackerOne offers on the scope page, the JSON of its
    `structured_scopes` API, the JSON of a Bugcrowd engagement brief (Bugcrowd offers no CSV), or a plain list.
  - A HackerOne asset with `eligible_for_submission` false is out of scope.
  - Out-of-scope entries that cannot become rules (for example `wfh*.example.com`) are shown in red: the user must
    respect them by hand.
  - Apps, source code, hardware and similar asset types never become rules, even when the entry is a URL: a
    repository URL must not put `github.com` in scope.
  - An entry for a path or port of a host is flagged, since a rule covers the whole host. It starts unselected when
    in scope and selected when out of scope.
- **Acceptance:** golden-file tests for each format; scope import fixtures for both platforms.

### F9. Search, filter, favorites and notes

- **Filter:** by status code class, tech, tag, source, finding severity, in-scope, favorite, and free text
  (host, title). Combinable, with the filter shown as chips. Sort by host, status, first seen.
  - Values of one criterion are alternatives; different criteria must all match. Every word of the text must appear.
    `tech` ignores versions: `nginx/1.18` counts as `nginx`.
  - Sorting by status uses the lowest code of the host. Sorting by first seen puts the newest hosts first.
  - Copy and export act on the filtered list. A filtered JSON or Markdown export states the size of the full scan.
- **Favorites and notes:** star a host, add a text note; both persist via 2.4 and show in later scans of the
  same domain. The note is edited in the host detail sheet and saved when the sheet closes.
- **Scale:** in-memory filtering over `hosts.json`; must stay responsive at 100,000 hosts (lazy list, indexed
  lowercase text). Q5 covers when to move to SQLite.
- **Acceptance:** filter logic tested on a generated 100k-host list within a time budget.

## 4. Unconventional features

### U1. Naming-convention candidates

- **Behavior:** from discovered hosts, split labels on `-`, `_`, `.`, and digits; learn token frequency and
  position patterns (for example `<role>-<env>-<region>`); generate candidates by recombining observed tokens
  and filling known environment and region vocabularies. Cap the list (default 5,000), dedupe against known
  hosts, rank by pattern frequency.
- **Execution:** candidates feed the existing ffuf stage as a per-scan wordlist, or the DNS resolver (F5)
  directly, which is passive and quieter. The scan log shows which patterns produced hits.
- **As built:** the `candidates` stage runs after DNS, in the Complete and Custom presets, and only uses the resolver.
  Each candidate differs from a known host in one token: another environment, another region, a nearby number, or
  another name seen in the domain. It ranks by how many known hosts are one token away. Names the profile excludes are
  not queried. A candidate is added only if it resolves and no zone above it has, or may have, a wildcard.
- **Sites without DNS:** the `virtualhosts` stage, only in the Custom preset and only after the DNS stage. ffuf asks the
  IPv4 addresses of the in-scope hosts, over HTTP and HTTPS, for names that do not resolve, through the `Host` header:
  first the known names without an address (ghost hosts), then the candidates DNS said do not exist. The ffuf stage
  cannot do this, since it only reaches names that resolve. It is active.
  - **Limits:** 1,000 names on 10 addresses, the ones with most hosts first, at the rate of the profile or 50 requests
    per second. Addresses in local networks are skipped unless the scope includes them.
  - **Scope:** like the ffuf stage, it does not run if the scope does not cover every subdomain, because it asks for
    random names to learn how each server answers to an unknown site.
  - **What counts as a site:** a 200-299, 401 or 403 answer that differs from the one to random names. A server with more
    than 50 of them is ignored: it answers differently to every request.
  - **Result:** the host is kept with `dns.resolves = false`, without the `ghost` tag. The log says which address
    answered. Later stages do not visit it, since they reach hosts by name.
- **Acceptance:** from a fixed set of hosts the generator produces a known, deterministic candidate list.

### U2. Ghost hosts

- **Behavior:** a host is a ghost if some source reported it (crt.sh, Wayback, an earlier scan) and DNS now
  returns NXDOMAIN or no address. Ghosts with a CNAME to a known provider are handed to F3.
- **Output:** tag `ghost`, with the source and the last time it resolved.
- **Needs:** F5 and F2 (Wayback). Uses `lastSeen` from earlier scans.
- **As built:** no stage of its own; it runs whenever the DNS stage does. That stage also resolves the names that only
  earlier scans of the same domain knew, and brings back the ones with a reliable answer, with `history` as their only
  source. A name that answers like a wildcard is not brought back. Names that still resolve go on to the liveness check,
  within the scope.
- **Tag rule:** `dns.resolves = false` and a source other than ffuf. What only ffuf found, or what the
  `virtualhosts` stage found, has just answered over HTTP.
- **Dates:** `lastResolved` is the last earlier scan in which the name resolved or was active, so it is empty for a
  name no stored scan saw resolving. Deleting a scan from the history also forgets what only it knew.
- **UI:** the tag filter, and the date in the host detail. The CSV export has `last_resolved` as its last column.
- **Acceptance:** fixtures with a historical host and a failing resolution produce the tag.

### U3. Environment fingerprint

- **Behavior:** group hosts whose labels share a base name and differ in an environment token (`dev`, `stg`,
  `staging`, `qa`, `uat`, `prod`, `test`). For each group compare status, `server`, `poweredBy`, tech, cookie
  names, response-header set and error-page title; output a diff table and flag risky differences (a non-prod
  host exposing a debug header, a stack trace title, or no authentication redirect where prod has one).
- **Rules:** uses data already collected by F4, no new traffic.
- **Grouping:** environment words are the ones of U1, alone between separators and with an optional number (`dev2`).
  A name without one (`api` next to `api-dev`) counts as production; `pre-prod` and `non-prod` do not. Only hosts
  that answered the native prober are compared, by their `https` response when there is one.
- **Collected for this:** the names (never the values) of the response headers, and the target of a redirect that was
  not followed, without credentials, query or fragment. Older scans have neither, so they show fewer differences.
- **Flags:** a debug header no production host of the group sends, an error message in the title, or a 2xx page where
  production answers 401, shows a login page or redirects to one. They are leads, shown only in the Environments tab
  of the scan detail, and are computed when the scan is opened.
- **Acceptance:** fixtures for a dev/prod pair produce the expected differences and flags.

### U4. Related assets by certificate, favicon and analytics ID

- **Behavior:** collect three keys per live host: certificate fingerprint and SAN names (F4), favicon hash
  (fetch `/favicon.ico` or the declared icon, compute MurmurHash3 in the same convention used by other tools),
  and Google Analytics, Tag Manager or similar IDs found in the page body. Hosts on other registrable domains
  that share a key are "related assets".
- **Rules:** the favicon and page fetch are active and in scope only. Related assets found on other domains are
  shown as suggestions, never scanned automatically; the user decides, with a prompt to check the program's
  scope first (this is also the "scope hygiene" case).
- **Favicon stage:** active, part of the Complete preset and selectable in Custom; needs the liveness check. It tries the
  icon the page declares, then `/favicon.ico`, with the profile headers and rate limit, and leaves the host only for
  another one in the scope. The hash is the one Shodan calls `http.favicon.hash`.
- **Analytics:** read from the page the native prober already downloads (its first 64 KB): Google Analytics, Tag Manager,
  Ads and AdSense, and the Meta pixel. `UA-123456-7` is compared by account, and placeholder IDs are ignored.
- **Certificate:** only one that is valid for the host counts, and CDN certificates that mix customers are ignored. Its
  SAN names are enough to suggest another domain; no other scan is needed.
- **Comparison:** done when the scan is opened, against the last scan of each other domain in the history, without
  network traffic. Registrable domains are approximated with the common second levels (`com.br`, `co.uk`); there is no
  public suffix list in the app.
- **UI:** a Related tab in the scan detail. "Scan" shows the scope reminder and only fills in the domain on the home
  screen. The favicon hash and the analytics IDs are in the host detail and in the JSON export.
- **Acceptance:** fixtures with two domains sharing a certificate or analytics ID are linked; unrelated ones are not.

### U5. Maintenance windows (implemented)

- **Behavior:** a window is a weekly schedule with a time zone (for example, Tue to Sat, 01:00 to 05:00,
  `America/Sao_Paulo`), per profile or per monitor. A scan started outside the window asks to wait (queued until
  the window opens) or override with a confirmation that is logged in the audit record. Windows also pause a
  running scan at the end of the window and mark it `interrupted` so it can resume (F7).
- **Scope:** the window applies to every scan of the profile, passive ones included. With a window in the profile and
  another in the monitor, a scan runs only while both are open.
- **Time zone:** the times are read in the zone of the window, with the rules of the device. A window that ends at or
  before its start closes on the next day. When daylight saving skips the opening or closing time, the edge is the
  moment of the jump; a window that fits inside the skipped hour does not open that day. When an hour repeats, the
  window uses its first occurrence and does not open twice.
- **Queue:** a waiting scan does not hold the ones behind it. It starts at the opening while the app is open. After the
  app is closed and reopened it is held like any pending scan, and an override given before is forgotten. If the
  window closes three times in a row during the same stage, the scan fails and stays resumable.
- **Profile changes:** the current window of the profile is used, also for scans that are waiting or running.
- **Override:** covers one scan until it ends. For a monitor it covers one run. The audit keeps the text and the time.
- **Command line:** `--scan` refuses to run outside the window unless `--outside-window` is given (see `MONITORS.md`).
- **Needs:** F7 (queue, resume), F1 (monitors).
- **Acceptance:** with a fake clock and time zone, the queue starts, pauses and resumes exactly at the edges,
  including a daylight-saving change.

### U6. Replay and audit

- **Behavior:** each scan writes `audit.json`: app version, tool names, versions and sha256, the exact
  commands with secrets masked, preset, profile snapshot (names of headers only, scope rules, rate limit),
  window and override info, authorization acknowledgement (text version and time), stage timings, and the
  sha256 of every output file. A hash chain links each scan's audit record to the previous one for the same
  domain so edits are detectable.
- **Hash chain:** the sha256 of `audit.json` is kept in the scan history and in the next audit record of the same
  domain. This shows edits; it is not a signature. Someone who rewrites the folder, the later records and the history
  is not detected. A deleted earlier folder makes the verification incomplete, not failed. Files added to the folder
  after the scan are listed but do not fail it. Scans older than this feature have no record.
- **Masking:** besides known secrets, the values of headers and cookies, URL credentials and secret-looking query
  parameters are masked in every recorded command, including the ones the user typed in Settings.
- **Tool versions:** the installer stores the version and sha256 of each binary it installs in `versions.json`. A
  binary with another hash, one installed before this file existed, or one bundled in the APK has its hash recorded
  without a version.
- **Window and override info:** the window of the profile is in the profile snapshot; the window of the monitor and the
  override are in `window`, for the scan and for each time it was resumed.
- **Replay:** "Repeat this scan" recreates the configuration from the record (not the results) and warns where
  tools, the app version, the profile or the commands in Settings differ. It uses the current profile, not the
  recorded one: the program scope may have shrunk since. It refuses when the profile was deleted or the record was
  altered, and active stages ask for authorization again.
- **Rules:** no secret values and no raw response bodies.
- **Acceptance:** tampering with an output file or a previous record fails verification; replay builds the
  same configuration object.

## 5. Cross-cutting requirements

- **Strings:** every new user-visible text goes to `Strings`, `StringsPt` and `StringsEn`.
- **Authorization dialog:** lists new active stages by name; `ScanNoise` is recomputed from stages.
- **Presets:** new stages are opt-in in the custom preset; built-in presets change only when stated here.
- **Compatibility:** old scan folders and history files keep opening; absent `hosts.json` is rebuilt from the
  text files on read.
- **Performance:** DNS and HTTP stages use bounded concurrency; memory stays flat on 100k hosts.
- **Privacy:** no telemetry. Third-party sources only receive the base domain being scanned, and the UI lists
  which source gets it. The exception is the DNS server chosen in Settings, which receives every host
  name and, for the network lookup, the addresses found; the latter also reach Team Cymru.

## 6. Decisions and open questions

Decided on 2026-11-23:

- **Q1 keys:** app-managed encrypted file, no OS keychain (see 2.5).
- **Q2 DNS resolver:** Cloudflare DoH by default, Google or custom selectable; Quad9 dropped (see 2.3).
- **Q3 takeover fingerprints:** bundled with the app, versioned, optional user override (see F3).
- **Q4 ASN lookup:** Team Cymru DNS through the DoH resolver, can be turned off (see F4).
- **Q6 nuclei on Android:** yes, behind a size and run gate decided by a spike (see F6).

Open, with the default that will be used unless changed:

- **Q5 persistence:** stay with JSON files. Revisit SQLite if filtering 100,000 hosts misses its time budget or
  monitoring history grows past a few thousand scans.
- **Q7 desktop scheduling:** in-app scheduler while the app is open, plus the CLI mode for systemd, cron and
  launchd. No installable system service.
