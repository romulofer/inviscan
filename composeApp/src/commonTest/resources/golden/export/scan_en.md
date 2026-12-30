# Scan report: example.com

## Summary

- **Started:** 2026-01-02 03:04
- **Finished:** 2026-01-02 03:09
- **Preset:** Complete
- **Subdomains:** 4
- **Live hosts:** 2
- **Findings:** 2

## Time per stage

| Stage | Duration | New subdomains |
| --- | --- | --- |
| subfinder | 5 min 05 s | 3 |
| httprobe | \<1 s |  |

## Scope applied

- **Program:** Prog\_A
- **In scope:** \*.example.com
- **Out of scope:** old.example.com
- **Out-of-scope subdomains:** 1
- **Stages skipped because of the profile:** ffuf

## Live hosts

| Host | URLs | Status | Title | Tech | IPs | Tags |
| --- | --- | --- | --- | --- | --- | --- |
| admin.example.com | https://admin.example.com; http://admin.example.com | 200; 301 | =cmd\|'x'\!A1, \!\[i\](http://evil.test/p.png) \<b\>"oi"\</b\> | nginx/1.25; WordPress/6.4; jQuery; PHP/8 | 203.0.113.5; 2001:db8::5 | juicy |
| www.example.com | https://www.example.com |  |  |  |  |  |

## Findings

| Severity | Host | Kind | Evidence | Source |
| --- | --- | --- | --- | --- |
| high | admin.example.com | takeover | CNAME sem dono | takeover |
| low | admin.example.com | exposure | /.git/HEAD | exposure |

## Favorites and notes

- ★ **admin.example.com**: Painel, ver \| depois ção
