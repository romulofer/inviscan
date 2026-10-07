# Plano: evolução do InviScan (v1.1 em diante)

Spec: [docs/specs/evolucao-v1.1.md](../specs/evolucao-v1.1.md)

Este plano cobre a **Parte A (aba Nmap)** e a **Parte B (demais melhorias, F1 a F12)** da spec. O roteiro de entrega por marcos está no fim do documento. Assinatura e notarização dos builds e o scan agendado ficam de fora (adiados).

Regras do projeto que valem para todas as fases: camadas `screens -> viewmodels -> services -> repositories -> models`, texto de UI em pt-BR e en via `.arb`, `Process.start` com `runInShell: false` e streams drenadas em paralelo, sem `notifyListeners()` em serviços. Sem commits ou pushes sem pedido explícito.

# Parte A: aba Nmap

## Fase 0: spikes de viabilidade (antes de escrever feature)

Objetivo: decidir como distribuir o nmap com evidência. Nada de UI.

| # | Tarefa | Saída |
|---|---|---|
| 0.1 | Revisar a licença NPSL para redistribuir binários compilados nos releases do InviScan | Decisão escrita: pode redistribuir, ou só fallback para `PATH` |
| 0.2 | Compilar nmap estático para Linux amd64 e arm64 (musl ou glibc estático), com `--without-zenmap --without-ndiff --without-nping --without-ncat` | Binário funcionando e tamanho |
| 0.3 | Obter nmap portátil para Windows x64 e testar `-sT -Pn` sem Npcap | Sim ou não, e mensagem de erro real |
| 0.4 | Compilar nmap para macOS (amd64 e arm64) e verificar assinatura e quarentena | Binário funcionando |
| 0.5 | Cross-compile para Android arm64 com NDK, API 21, libstdc++ estática; testar `-sT` em dispositivo ou emulador | `libnmap.so` funcionando e tamanho do APK |
| 0.6 | Listar os arquivos de dados mínimos e testar `--datadir` em cada plataforma | Lista e tamanho |

Saída da fase: documento `docs/specs/nmap-distribution.md` com a decisão por plataforma. Se alguma plataforma for inviável, ela cai para "somente nmap do sistema" e a spec é atualizada.

Critério de saída: decisão registrada para as 4 plataformas.

## Fase 1: núcleo sem UI (modelos, validação, argumentos)

| # | Tarefa | Arquivos |
|---|---|---|
| 1.1 | Modelos de dados | `models/nmap_*.dart` |
| 1.2 | Validação de alvos (domínio, IPv4, IPv6, CIDR com mínimo `/24`, limite de 256 hosts, rejeita `-` inicial) | `utils/nmap_target_validation.dart` |
| 1.3 | Extração de hosts a partir de URLs do `httprobe` | mesmo arquivo |
| 1.4 | Validação de portas | `utils/nmap_port_validation.dart` |
| 1.5 | Presets e construtor de argumentos (lista, nunca string) | `utils/nmap_presets.dart`, `utils/nmap_args_builder.dart` |
| 1.6 | Notas por serviço (cerca de 30 portas, pt e en) | `utils/nmap_service_notes.dart` |

Testes (escritos junto): tabela de entradas válidas e inválidas para alvos e portas, incluindo `-oN/etc/passwd`, `a;b`, `1.2.3.0/16`, `0`, `65536`, `10-5`. Testes do construtor: cada preset e cada combinação de opções gera a lista esperada, e `-sS`/`-O` nunca aparecem sem privilégio.

Critério de saída: `flutter test` verde e nenhuma entrada maliciosa chega ao construtor.

## Fase 2: execução e parser

| # | Tarefa | Arquivos |
|---|---|---|
| 2.1 | Adicionar dependência `xml` | `pubspec.yaml` |
| 2.2 | Parser de XML do nmap para `NmapResult` | `services/nmap_xml_parser.dart` |
| 2.3 | Wrapper do processo: `-oX arquivo -oN -`, `--stats-every 2s -v`, progresso por `About N% done`, cancelamento, timeout, `--datadir` | `services/scan/nmap_scan.dart` |
| 2.4 | Resolução do binário e leitura de `nmap --version` | `utils/binaries.dart` |
| 2.5 | Detecção de privilégio (root ou admin) | `utils/privilege.dart` |
| 2.6 | Persistência de artefatos e histórico | `utils/save_nmap_results.dart`, `repositories/nmap_history_repository.dart` |

Testes: parser contra fixtures XML reais (host único, vários hosts, host fora do ar, porta filtrada, serviço sem versão, XML truncado por cancelamento). Wrapper com um script falso no lugar do nmap, cobrindo sucesso, saída de erro, cancelamento (encerra em até 3 s) e timeout.

Critério de saída: rodar o wrapper de ponta a ponta no terminal de testes com o nmap real em `scanme.nmap.org` ou em `127.0.0.1`.

## Fase 3: obtenção do nmap (conforme decisão da fase 0)

| # | Tarefa | Arquivos |
|---|---|---|
| 3.1 | Entrada `nmap` em `kToolManifest` com assets e sha256 por Abi, incluindo pacote de dados | `utils/tool_manifest.dart` |
| 3.2 | Estender `ToolInstaller` para instalar o diretório de dados junto do binário | `services/tool_installer.dart` |
| 3.3 | CI: job que compila nmap por plataforma e publica no release do InviScan, com `SHA256SUMS.txt` | `.github/workflows/release.yml` |
| 3.4 | Android: script de build do nmap e empacotamento como `libnmap.so` em `jniLibs`, dados como assets extraídos no primeiro uso | `tool/build_android_nmap.sh`, `android/` |
| 3.5 | Fallback `PATH` e estado "nmap não encontrado" com instruções por sistema | `utils/binaries.dart`, widgets |

Testes: `ToolInstaller` com bytes em memória (sha256 correto, errado, plataforma sem asset), resolução na ordem baixado, `PATH`, ausente.

Critério de saída: em máquina limpa de cada plataforma, a aba encontra ou instala o nmap sem passos manuais, ou mostra instruções claras onde a fase 0 disse que não dá.

## Fase 4: ViewModel

| # | Tarefa |
|---|---|
| 4.1 | `NmapViewModel`: estado (ocioso, preparando, rodando, concluído, erro), alvos selecionados, opções, comando calculado, progresso, log limitado a 5000 linhas, cancelar, um scan por vez |
| 4.2 | Registro no `MultiProvider` de `main.dart` |

Testes: viewmodel com serviço falso (transições de estado, bloqueio de segundo scan, cancelamento, persistência no histórico).

## Fase 5: interface

| # | Tarefa |
|---|---|
| 5.1 | Navegação na `HomeScreen`: `NavigationBar` em telas estreitas, `NavigationRail` em largas |
| 5.2 | `NmapScreen`: seletor de alvos (3 origens), painel de preset e opções, prévia do comando, botão iniciar |
| 5.3 | Diálogo de autorização por scan |
| 5.4 | Tela de execução: progresso, log, cancelar |
| 5.5 | Resultados: resumo, cards por host, tabela de portas, explicações por serviço, filtros, busca |
| 5.6 | Exportar JSON, copiar `host:porta`, abrir pasta, abrir XML |
| 5.7 | Histórico de scans de portas na aba |
| 5.8 | Botão **Escanear portas** em `ScanDetailsScreen` |
| 5.9 | Strings em `app_pt.arb` e `app_en.arb` |
| 5.10 | Opções desabilitadas com explicação quando faltar privilégio ou no Android |

Testes: widget tests do seletor de alvos, do diálogo (botão desabilitado sem aceite), das opções desabilitadas e do estado "nmap não encontrado". Teste de integração (`integration_test`) do fluxo com nmap falso.

Critério de saída: critérios de aceite 1 a 8 da spec passam em desktop.

## Fase 6: Android

| # | Tarefa |
|---|---|
| 6.1 | Validar o fluxo completo em dispositivo: `-sT`, sem `-O`, `-sV` conforme build |
| 6.2 | Layout para tela pequena (alvos, tabela de portas rolável) |
| 6.3 | Conferir tamanho do APK e permissão de rede |

Critério de saída: critério de aceite 9 no Android.

## Fase 7: documentação e fechamento

| # | Tarefa |
|---|---|
| 7.1 | README pt e en: seção da aba Nmap, limitações por plataforma, aviso legal reforçado |
| 7.2 | Atualizar `AGENTS.md` (fluxo, arquivos, convenções novas) |
| 7.3 | Notas do release |
| 7.4 | `flutter analyze` e `flutter test` limpos |

## Ordem e dependências

```text
Fase 0 -> Fase 1 -> Fase 2 -> Fase 4 -> Fase 5 -> Fase 6 -> Fase 7
                       \-> Fase 3 (em paralelo a partir da 2, depende da 0)
```

A fase 1 não depende da decisão de distribuição e pode começar junto com a 0.

## Riscos e mitigação

| Risco | Impacto | Mitigação |
|---|---|---|
| Licença NPSL impede redistribuir | Sem download automático | Fallback para `PATH` com instruções. Spec já prevê |
| `-sT` no Windows exige Npcap | Experiência pior no Windows | Guiar instalação do Npcap, ou documentar a limitação |
| Build do nmap para Android é pesada | Atrasa a fase 6 | Entregar desktop primeiro, Android como release seguinte |
| Uso indevido contra alvos sem permissão | Risco legal e reputacional | Diálogo por scan, limites de CIDR e hosts, `T5` ausente, sem NSE, aviso no README |
| Ferramentas externas mudam a saída | Parser quebra | Usar XML (formato estável), fixture por versão, versão fixada |
| Elevação de privilégio | Complexidade e risco | Fora da v1: só detecta e desabilita opções |

## Definição de pronto

Todos os critérios de aceite da seção 10 da spec cumpridos, `flutter analyze` e `flutter test` verdes, README atualizado, e a decisão de distribuição da fase 0 registrada.

# Parte B: demais melhorias

Cada bloco segue: tarefas, testes, critério de saída. Siglas de arquivo seguem as camadas atuais.

## B0. Spikes da Parte B (podem rodar em paralelo à fase 0 do nmap)

| # | Tarefa | Saída |
|---|---|---|
| S1 | Confirmar `--chrome-header` e `--chrome-user-agent` no gowitness 3.1.1 fixado (já confirmados na versão instalada localmente) | Sim ou não, e sintaxe exata |
| S2 | Obter CNAME em Dart por plataforma. `InternetAddress.lookup` não devolve CNAME. Testar resolvedor via processo (`dig`, `nslookup`, `Resolve-DnsName`) e via DoH. No Android não há `dig` | Decisão de F9-RF1 por plataforma |
| S3 | `flutter_secure_storage` em Linux (depende de libsecret e de um serviço de chaveiro), macOS, Windows e Android | Funciona ou precisa de fallback (arquivo cifrado com chave do usuário, ou não persistir valores sensíveis) |
| S4 | Comportamento do `HttpClient` do Dart com cabeçalhos em redirecionamento, TLS inválido e limite de leitura de corpo | Regras do F3-RF7 e F4 viáveis |
| S5 | Licença e formato da base de assinaturas de takeover escolhida | Base fixada e licença registrada |
| S6 | Formato de exportação de escopo das plataformas de bug bounty (amostras públicas) | Regras do importador de escopo (F3-RF9) |

Critério de saída: decisões registradas em `docs/specs/decisoes-parte-b.md`.

## B1. F12: CI, tema e acessibilidade (primeiro: rede de segurança)

| # | Tarefa | Arquivos |
|---|---|---|
| 1.1 | Workflow de CI: pub get, format, analyze, test, cache | `.github/workflows/ci.yml` |
| 1.2 | Corrigir o que o analyze e o format apontarem | vários |
| 1.3 | Selo do CI no README | `README.md` |
| 1.4 | `ThemeProvider` (claro, escuro, sistema) com persistência e seletor em Configurações | `providers/theme_provider.dart`, `screens/settings_screen.dart` |
| 1.5 | Remover cores fixas, usar `ColorScheme` | telas e widgets |
| 1.6 | `Semantics` em botões de ícone, teste de escala de texto 200% | telas, `test/` |

Testes: provider de tema (persistência), widget de configurações, verificação de `Semantics`.
Saída: CI verde em PR, tema alterna sem reiniciar.

## B2. F1: diálogo compartilhado de autorização

| # | Tarefa | Arquivos |
|---|---|---|
| 2.1 | Enum de etapas com classificação passiva ou ativa | `models/scan_stage.dart` |
| 2.2 | `AuthorizationDialog` (alvos, etapas ativas, aceite, perfil opcional) | `widgets/authorization_dialog.dart` |
| 2.3 | Integrar no fluxo da `HomeScreen`; scan só passivo não abre o diálogo | `screens/home_screen.dart` |
| 2.4 | Strings pt e en | `.arb` |

Testes: widget (botão desabilitado sem aceite; ausente em scan passivo).
Saída: critérios de F1 atendidos.

## B3. F2: presets do scan de subdomínios

| # | Tarefa | Arquivos |
|---|---|---|
| 3.1 | Modelo `ScanPreset` (etapas habilitadas, ruído, descrição) e os 4 presets | `models/scan_preset.dart`, `utils/scan_presets.dart` |
| 3.2 | `ScanService` executa só as etapas do preset | `services/scan_service.dart` |
| 3.3 | Seletor de preset na tela inicial, modo Personalizado, lembrar o último | `screens/home_screen.dart` |
| 3.4 | Guardar preset no `ScanRecord` (opcional, compatível) | `models/scan_record.dart` |

Testes: cada preset executa exatamente suas etapas (serviços simulados); registros antigos sem o campo continuam abrindo.
Saída: F2 atendido. **Fecha o marco v1.1.**

## B4. F4: prober HTTP nativo

| # | Tarefa | Arquivos |
|---|---|---|
| 4.1 | Serviço de probe: https e http por host, metadados (status, título, cabeçalhos relevantes, tempo), leitura limitada | `services/probe/http_prober.dart` |
| 4.2 | Pool de concorrência e intervalo mínimo (rate limit) | `utils/rate_limiter.dart` |
| 4.3 | Redirecionamento manual com limite de 5 e regra de escopo | mesmo serviço |
| 4.4 | Saída `probe.json` e compatibilidade com `subdominios_unicos_ativos.txt` | `utils/save_results.dart` |
| 4.5 | Regra de escolha: perfil com cabeçalhos usa prober nativo, senão httprobe | `services/scan_service.dart` |

Testes: servidor HTTP local em teste (porta efêmera) cobrindo http, https com certificado autoassinado, redirecionamento, título, corpo grande, timeout e cancelamento; teste com 5000 hosts simulados.
Saída: equivalência com o httprobe em conjunto de teste e metadados presentes.

## B5. F3: perfis de programa (cabeçalhos, escopo, rate limit)

| # | Tarefa | Arquivos |
|---|---|---|
| 5.1 | Modelos `ProgramProfile`, `HttpHeader`, `ScopeRule` | `models/` |
| 5.2 | Validação de cabeçalhos (nome, valor, proibidos, duplicados, limite de 10) | `utils/header_validation.dart` |
| 5.3 | Repositório de perfis; valores sensíveis no armazenamento seguro conforme S3 | `repositories/profile_repository.dart` |
| 5.4 | Máscara de valores sensíveis em log, prévia, `meta.json` e relatório | `utils/log_utils.dart`, `utils/redaction.dart` |
| 5.5 | Motor de escopo: curinga, host exato, IP, CIDR, fora de escopo vence | `utils/scope_matcher.dart` |
| 5.6 | Importador de escopo (lista, `.txt`, `.csv`) com prévia | `utils/scope_import.dart` |
| 5.7 | Modelos de cabeçalho por plataforma, com aviso de confirmar o brief | `utils/header_templates.dart` |
| 5.8 | Aplicação nas ferramentas: `-H` no ffuf (anexado após a tokenização), `--chrome-header` e `--chrome-user-agent` no gowitness, cabeçalhos no prober; httprobe e nmap documentados como não aplicáveis | `services/scan/*.dart` |
| 5.9 | Rate limit nas ferramentas: ffuf `-rate`/`-t`, prober, gowitness `--threads`, subfinder `-rl` (fontes), nmap `--max-rate` | `services/scan/*.dart`, `utils/nmap_args_builder.dart` |
| 5.10 | Garantia de não enviar cabeçalhos a terceiros: crt.sh, DoH, downloads | `services/scan/crtsh_scan.dart`, wrapper de HTTP |
| 5.11 | Telas: lista de programas, editor (cabeçalhos, escopo, rate limit), exportar e importar perfil sem sensíveis, resumo "o que será aplicado" | `screens/programs_screen.dart`, `screens/program_editor_screen.dart`, `widgets/profile/` |
| 5.12 | Seleção do perfil na tela inicial e na aba Nmap; integração com o diálogo (F1-RF4) | `screens/home_screen.dart` |
| 5.13 | Aplicar escopo: bloquear domínio fora do escopo, marcar e excluir subdomínios fora do escopo das etapas ativas | `services/scan_service.dart` |
| 5.14 | Registrar perfil (nome e nomes de cabeçalhos) em `meta.json` | `utils/save_results.dart` |

Testes:
- Tabelas de validação: `X-Bug-Bounty: ok`, `Nome Inválido`, `X-A: b\r\nX-B: c`, `Host: x`, duplicado `x-a` e `X-A`, 11 cabeçalhos.
- Escopo: `*.example.com` não casa `example.com`; fora de escopo vence; CIDR; IP.
- Integração: servidor local que registra os cabeçalhos recebidos, com ffuf (real ou falso), prober e gowitness conforme S1.
- Garantia de privacidade: teste que intercepta chamadas a crt.sh e DoH e falha se aparecer qualquer cabeçalho do perfil.
- Redirecionamento para fora do escopo não carrega cabeçalhos.
- Nenhum valor sensível em log, prévia, `meta.json` ou exportação (busca textual).

Saída: critérios de aceite de F3 atendidos. **Fecha o marco v1.2.**

## B6. F11 (parte 1): cancelar

Entra junto com o nmap, pois ele precisa de cancelamento (RF-17).

| # | Tarefa |
|---|---|
| 6.1 | Contrato de cancelamento comum aos serviços (token de cancelamento) |
| 6.2 | Encerrar processos filhos (árvore) e conexões do prober em até 3 s |
| 6.3 | Status `cancelado` no `ScanRecord`, salvar parcial |
| 6.4 | Botão Cancelar na `ScanScreen` |

Testes: processo falso que ignora sinal amigável (precisa de kill), prober cancelado no meio, status correto.

## B7. F5: explicação dos resultados

| # | Tarefa | Arquivos |
|---|---|---|
| 7.1 | Migrar `juicyTerms` para mapa termo para categoria, mantendo a regex | `utils/juicy_targets.dart` |
| 7.2 | Textos por categoria (por que, o que verificar, cuidado) em pt e en | `.arb` |
| 7.3 | Seção agrupada por categoria com ajuda | `widgets/scan_details/juicy_targets_section.dart` |
| 7.4 | Componente de nota reutilizável (juicy, serviços do nmap, takeover) | `widgets/finding_note.dart` |

Testes: todo termo tem categoria e toda categoria tem texto nos dois idiomas (falha se faltar chave); regex continua casando o mesmo conjunto.

## B8. F10: filtros, busca e favoritos

| # | Tarefa |
|---|---|
| 8.1 | Modelo de linha de resultado unificada (host, ativo, juicy, tecnologia, status, escopo) |
| 8.2 | Barra de busca e filtros combináveis, ordenação |
| 8.3 | Favoritos e notas por domínio, persistidos |
| 8.4 | Ações em lote (copiar, exportar, enviar para Nmap) |
| 8.5 | Listas preguiçosas |

Testes: filtros combinados, persistência de favoritos, rolagem com 10 mil itens.
**Fecha o marco v1.4 com F5 e F6.**

## B9. F6: relatório

| # | Tarefa | Arquivos |
|---|---|---|
| 9.1 | Modelo de dados do relatório (seções opcionais) | `models/report_data.dart` |
| 9.2 | Gerador HTML autocontido (CSS inline, imagens base64 com limite) | `services/report/html_report.dart` |
| 9.3 | Gerador PDF com o pacote `pdf` | `services/report/pdf_report.dart` |
| 9.4 | Modo redigido (padrão) | `utils/redaction.dart` |
| 9.5 | Botões de exportação e abertura da pasta | telas de resultados e detalhes |

Testes: relatório sem dados omite seções; modo redigido não contém valores sensíveis nem caminhos locais; nenhum acesso à rede durante a geração; HTML abre offline (verificação por parsing, sem recursos externos).
O relatório nasce com as seções que já existem (subdomínios, juicy, nmap, perfil) e ganha as demais (tecnologias, takeover, mudanças) quando F8, F9 e F7 chegarem.

## B10. F7: comparar scans

| # | Tarefa | Arquivos |
|---|---|---|
| 10.1 | Função pura de diff de conjuntos (novos, removidos, ativos, juicy) | `utils/scan_diff.dart` |
| 10.2 | Leitura dos artefatos dos dois scans, tolerante a ausência | `repositories/scan_artifacts_reader.dart` |
| 10.3 | Diff de portas do nmap quando existir | `utils/nmap_diff.dart` |
| 10.4 | Tela de comparação com abas, busca e exportação | `screens/compare_screen.dart` |
| 10.5 | Seção opcional no relatório | `services/report/` |

Testes: conjuntos vazios, iguais, disjuntos e parcialmente sobrepostos; artefato ausente.

## B11. F8: tecnologias

| # | Tarefa | Arquivos |
|---|---|---|
| 11.1 | Regras em `assets/tech_rules.json` (cerca de 60) e esquema validado | `assets/`, `utils/tech_rules.dart` |
| 11.2 | Detector sobre metadados do prober | `services/probe/tech_detector.dart` |
| 11.3 | Exibição por host e filtro por tecnologia | telas |
| 11.4 | Seção no relatório | `services/report/` |

Testes: respostas simuladas por regra; host sem pistas; rótulo "detectado por cabeçalho".

## B12. F9: takeover

| # | Tarefa | Arquivos |
|---|---|---|
| 12.1 | Resolução de CNAME conforme S2, com DoH opt-in e aviso | `services/dns/cname_resolver.dart` |
| 12.2 | Base de assinaturas fixada (S5) e carregador | `assets/takeover_signatures.json`, `utils/takeover_signatures.dart` |
| 12.3 | Verificação: CNAME na base e sintoma confirmado (registro ausente ou página padrão via prober) | `services/takeover/takeover_check.dart` |
| 12.4 | Seção "Possíveis takeovers" com explicação (F5) e rótulo cuidadoso | telas e relatório |
| 12.5 | Respeitar escopo do perfil | integração com F3 |

Testes: fixtures com e sem sintoma; DoH desligado por padrão; nenhum cabeçalho de perfil enviado ao provedor DoH.
**Fecha o marco v1.5 com F7 e F8.**

## B13. F11 (parte 2): checkpoints e retomar

| # | Tarefa |
|---|---|
| 13.1 | `checkpoint.json` por etapa concluída |
| 13.2 | Retomar executa só etapas pendentes e reaproveita arquivos |
| 13.3 | Status `interrompido` ao reabrir após fechamento forçado |
| 13.4 | Novo aceite de autorização ao retomar |

Testes: retomada após cada etapa; checkpoint corrompido é descartado com segurança.

# Roteiro de entrega

| Marco | Release | Conteúdo | Pré-requisitos |
|---|---|---|---|
| M0 | v1.1 | B1 (CI, tema, a11y), B2 (F1), B3 (F2) | nenhum |
| M1 | v1.2 | B4 (F4), B5 (F3: cabeçalhos, escopo, rate limit) | B0 (S1 a S4, S6), M0 |
| M2 | v1.3 | Parte A fases 1 a 5 e 7 no desktop, B6 (cancelar) | Parte A fase 0, M0, M1 (escopo e rate limit) |
| M3 | v1.4 | B7 (F5), B8 (F10), B9 (F6) | M2 |
| M4 | v1.5 | B10 (F7), B11 (F8), B12 (F9) | M1 (prober), M3, B0 (S2, S5) |
| M5 | v1.6 | B13 (checkpoints), Parte A fase 6 (Android) | M4 |

Ordem de dependência:

```text
Parte A fase 0 e B0 (spikes) ────────────────┐
M0 (CI, F1, F2) -> M1 (F4, F3) -> M2 (nmap) -> M3 (F5, F10, F6) -> M4 (F7, F8, F9) -> M5 (F11b, Android)
```

Os spikes de distribuição do nmap (Parte A fase 0) são o item de maior prazo incerto. Começam no primeiro dia, em paralelo ao M0, para a decisão chegar antes do M2.

## Riscos adicionais da Parte B

| Risco | Impacto | Mitigação |
|---|---|---|
| Cabeçalho exigido varia por programa | Usuário usa modelo errado | Modelos são só sugestão, com aviso para ler o brief, e o resumo antes de iniciar mostra o que será enviado |
| Cabeçalhos vazarem para terceiros ou redirecionamentos | Exposição de identidade ou token | F3-RF7, teste automatizado de tráfego, redirecionamento manual com regra de escopo |
| Valores sensíveis em logs ou relatórios | Vazamento de credencial | Máscara central, armazenamento seguro, teste de busca textual |
| Armazenamento seguro indisponível em alguma plataforma (S3) | Perfis com token sem persistência | Fallback documentado: não persistir valores sensíveis, pedir a cada uso |
| CNAME difícil de obter em Dart (S2) | F9 incompleto em algumas plataformas | DoH opt-in; recurso desabilitado onde não houver método |
| Falso positivo de takeover | Reputação do app | Rótulo "possível", exigência de sintoma, base com data |
| Prober nativo diverge do httprobe | Regressão de resultados | Coexistência no M1, comparação em conjunto de teste, troca de padrão só em release posterior |
| Escopo do projeto muito grande | Prazo | Marcos independentes, cada um com release utilizável |

## Definição de pronto (geral)

Critérios de aceite da Parte A (seção 10) e da Parte B (critérios gerais) cumpridos, `flutter analyze` e `flutter test` verdes no CI, README pt e en atualizado a cada marco, decisões de spikes registradas.
