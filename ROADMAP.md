# Roadmap

Planned features, agreed but not started. Order is not a priority ranking.
Full specification: `docs/SPEC.md`. Implementation plan and phases: `docs/PLAN.md`.

## Scanning

- **Scheduled scans and monitoring:** run scans periodically and notify when a new subdomain shows up. On Android, through WorkManager.
- **More passive sources:** Certificate Transparency beyond crt.sh, Wayback Machine, CommonCrawl, and keyed APIs (SecurityTrails, Shodan, VirusTotal) with keys kept in `SecretStore`.
- **Subdomain takeover detection:** CNAMEs pointing at unclaimed services (S3, GitHub Pages, Heroku and similar).
- **Live-host enrichment:** page title, status code, detected technologies, TLS certificate fingerprint, IP and ASN (to group hosts).
- **DNS resolution and wildcard handling:** drop brute-force false positives when `*.domain` answers everything.
- **More pipeline tools:** nuclei (safe templates), httpx, naabu. The tool manifest already allows adding tools.
- **Operations:** resume an interrupted scan, queue several domains, per-stage timing in the report.

## Results and data

- **Import and export formats:** CSV, plain TXT for other tools, Markdown for bug bounty reports, scope import from HackerOne and Bugcrowd.
- **Search and filter results:** by status, technology or keyword, plus favorites and per-host notes.

## Unconventional ideas

- **Naming-convention candidates:** learn the target's naming pattern (`app-prod-eu`, `svc-pay-stg`) from found subdomains and generate per-target candidates, instead of relying only on the generic wordlist.
- **Ghost hosts:** subdomains seen in crt.sh or the Wayback Machine that no longer resolve; candidates for takeover and forgotten assets.
- **Environment fingerprint:** compare `dev`, `staging` and `prod` hosts of the same target (headers, versions, error pages) and highlight what differs.
- **Related assets by certificate and favicon:** find sibling assets on other domains sharing the same certificate, favicon hash or analytics ID.
- **Maintenance window:** scan only inside per-target time windows (for example, the target's night hours), always honoring the profile rate limit.
- **Replay and audit:** record each scan reproducibly (commands, tool versions, time, applied scope) as proof the work stayed within the rules.

## Not planned

- Scan-to-scan diff (new and removed subdomains) was proposed but not selected.
