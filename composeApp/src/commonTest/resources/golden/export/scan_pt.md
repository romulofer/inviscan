# Relatório do scan: example.com

## Resumo

- **Início:** 2026-01-02 03:04
- **Fim:** 2026-01-02 03:09
- **Preset:** Completo
- **Subdomínios:** 4
- **Hosts ativos:** 2
- **Achados:** 2

## Tempo por etapa

| Etapa | Duração | Subdomínios novos |
| --- | --- | --- |
| subfinder | 5 min 05 s | 3 |
| httprobe | \<1 s |  |

## Escopo aplicado

- **Programa:** Prog\_A
- **Dentro do escopo:** \*.example.com
- **Fora do escopo:** old.example.com
- **Subdomínios fora do escopo:** 1
- **Etapas puladas por causa do perfil:** ffuf

## Hosts ativos

| Host | URLs | Status | Título | Tecnologias | IPs | Rótulos |
| --- | --- | --- | --- | --- | --- | --- |
| admin.example.com | https://admin.example.com; http://admin.example.com | 200; 301 | =cmd\|'x'\!A1, \!\[i\](http://evil.test/p.png) \<b\>"oi"\</b\> | nginx/1.25; WordPress/6.4; jQuery; PHP/8 | 203.0.113.5; 2001:db8::5 | juicy |
| www.example.com | https://www.example.com |  |  |  |  |  |

## Achados

| Severidade | Host | Tipo | Evidência | Fonte |
| --- | --- | --- | --- | --- |
| high | admin.example.com | takeover | CNAME sem dono | takeover |
| low | admin.example.com | exposure | /.git/HEAD | exposure |

## Favoritos e notas

- ★ **admin.example.com**: Painel, ver \| depois ção
