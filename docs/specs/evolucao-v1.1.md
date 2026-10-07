# Spec: evolução do InviScan (v1.1 em diante)

Status: rascunho para revisão
Escopo: conjunto de melhorias do InviScan para iniciantes em segurança. Este documento tem duas partes:

- **Parte A: aba Nmap** (seções 1 a 11), a feature principal da v1.1.
- **Parte B: demais melhorias** (seções F1 a F12), incluindo **perfis de programa com cabeçalhos HTTP personalizados para bug bounty**.

| Seção | Feature |
|---|---|
| A | Aba Nmap |
| F1 | Aviso de escopo e autorização (diálogo compartilhado) |
| F2 | Presets do scan de subdomínios |
| F3 | Perfis de programa: cabeçalhos HTTP, escopo e rate limit |
| F4 | Prober HTTP nativo |
| F5 | Explicação dos resultados |
| F6 | Relatório exportável |
| F7 | Comparar scans |
| F8 | Detecção de tecnologias |
| F9 | Detecção de subdomain takeover |
| F10 | Filtros, busca e favoritos |
| F11 | Cancelar e retomar scans |
| F12 | CI, tema escuro e acessibilidade |

Fora do documento, por decisão: assinatura e notarização dos builds e scan agendado com notificação (adiado).

# Parte A: aba Nmap

## 1. Objetivo

Permitir que uma pessoa sem experiência em red teaming descubra **quais portas e serviços estão abertos** em hosts que ela tem autorização para testar, sem escrever comandos e sem entender as flags do `nmap`.

Complementa o fluxo atual: o scan de subdomínios responde "quais endereços existem", a aba Nmap responde "o que cada um expõe".

## 2. Decisões já tomadas

| Tema | Decisão |
|---|---|
| Obtenção do nmap | Baixar automaticamente onde possível (versão fixa e sha256), com fallback para o `nmap` do `PATH` |
| Origem dos alvos | Subdomínios ativos de um scan anterior, digitação manual de host, IP ou CIDR, e importação de arquivo `.txt` |
| Nível de controle | Presets mais campos de opções que montam o comando. Sem editor de comando livre na v1 |
| Plataformas | Desktop (Linux, macOS, Windows) e Android |

## 3. Fora de escopo (v1)

- Editor de comando livre.
- NSE (`--script`): exige empacotar scripts e abre superfície de uso ofensivo (categorias `intrusive`, `exploit`, `brute`). Fica para uma versão futura, com allowlist de categorias seguras.
- Varredura UDP (`-sU`).
- Detecção de SO (`-O`) em Android.
- iOS e Web.
- Agendamento de scans (adiado, fora deste documento).
- Comparação entre scans do nmap na própria aba (coberta pela seção F7).

## 4. Usuários e histórias

Usuário principal: iniciante em segurança, bug bounty ou pentest.

1. Como iniciante, escolho um scan anterior, marco os subdomínios que quero investigar, escolho "Rápido" e vejo as portas abertas de cada um com uma explicação simples do que cada serviço é.
2. Como iniciante, digito um IP ou domínio e rodo um preset, sem saber o que é `-sT` ou `-Pn`.
3. Como iniciante, vejo **o comando que será executado**, para aprender o que o app faz por mim.
4. Como usuário mais experiente, ajusto portas, tempo e detecção de versão sem editar comando.
5. Como usuário, cancelo um scan em andamento.
6. Como usuário, consulto o histórico de scans de portas e exporto o resultado em JSON.

## 5. Requisitos funcionais

### 5.1 Navegação

- RF-1: a `HomeScreen` passa a ter navegação entre **Subdomínios** (comportamento atual) e **Portas (Nmap)**. Barra inferior em telas estreitas e rail lateral em telas largas.
- RF-2: a tela de detalhes de um scan (`ScanDetailsScreen`) ganha o botão **Escanear portas** que abre a aba Nmap com os subdomínios ativos daquele scan já carregados.

### 5.2 Alvos

- RF-3: três origens, combináveis:
  1. Scan anterior: lista de `subdominios_unicos_ativos.txt`, com checkbox por host e "selecionar todos". O arquivo contém URLs do `httprobe`; a aba extrai o host, remove esquema, porta e duplicatas.
  2. Digitação manual: um ou mais alvos separados por vírgula, espaço ou quebra de linha.
  3. Arquivo `.txt`: um alvo por linha. Linhas vazias e iniciadas por `#` são ignoradas.
- RF-4: alvos aceitos: domínio (mesma regra de `validateAndNormalizeDomain`), IPv4, IPv6 e CIDR IPv4.
- RF-5: alvos inválidos são listados com o motivo e impedem o início, sem descartar silenciosamente.
- RF-6: limites de proteção contra varredura em massa:
  - CIDR mínimo `/24` (até 256 endereços). Máscaras maiores são rejeitadas com explicação.
  - Máximo de 256 hosts por scan, somando todas as origens.
  - Alvos que começam com `-` são rejeitados (injeção de opção).
- RF-7: `localhost`, `127.0.0.0/8` e redes privadas (RFC 1918) são aceitos, com um aviso informativo ("rede interna"). Não são bloqueados, pois são úteis em laboratório.

### 5.3 Presets e opções

- RF-8: presets, todos com descrição em português e inglês, tempo estimado e nível de ruído:

| Preset | Descrição | Argumentos base |
|---|---|---|
| Rápido | 100 portas mais comuns | `--top-ports 100` |
| Padrão | 1000 portas mais comuns | `--top-ports 1000` |
| Serviços e versões | Padrão mais identificação de serviço | `--top-ports 1000 -sV --version-light` |
| Completo | Todas as 65535 portas (lento) | `-p-` |
| Cauteloso | 100 portas, devagar, menos tráfego por segundo | `--top-ports 100 -T2` |

- RF-9: campos de opções, que o usuário altera sobre um preset:
  - Portas: preset, ou lista/intervalo personalizado (validado, ver RF-12).
  - Detecção de versão (`-sV`): liga/desliga.
  - Velocidade: `T1` a `T4` (padrão `T3`). `T0` e `T5` não são oferecidos.
  - Pular descoberta de host (`-Pn`): padrão **ligado** para alvos vindos de scan anterior (já se sabe que respondem), desligado para digitação manual.
  - Tipo de varredura: **TCP connect** (`-sT`, padrão, sem privilégio) ou **SYN** (`-sS`, exige root ou admin). A opção SYN fica desabilitada com explicação quando o app não tem privilégio.
  - Detecção de SO (`-O`): desabilitada com explicação quando não há privilégio e no Android.
  - Mostrar somente abertas (`--open`): padrão ligado.
- RF-10: o app **mostra o comando final** antes da execução, com tooltip por flag explicando o efeito. Somente leitura.
- RF-11: cada opção tem texto de ajuda em linguagem simples.
- RF-12: validação de portas: aceita `^[0-9]{1,5}(-[0-9]{1,5})?(,[0-9]{1,5}(-[0-9]{1,5})?)*$`, cada valor entre 1 e 65535 e início de intervalo menor ou igual ao fim.

### 5.4 Autorização

- RF-13: antes de **cada** scan, usa o diálogo compartilhado de autorização (seção F1), que: lista os alvos e exige marcar "Tenho autorização para testar estes alvos". Sem a marcação, o botão de iniciar fica desabilitado. O aceite não é persistido entre scans.
- RF-14: aviso curto sobre o impacto: "Este scan envia tráfego direto aos alvos."

### 5.5 Execução

- RF-15: o nmap roda por `Process.start` com **lista de argumentos**, `runInShell: false`, stdout e stderr drenados em paralelo com `Future.wait` (convenção do projeto). Sem tokenizar string.
- RF-16: o nmap grava XML em arquivo (`-oX <arquivo>`) e imprime a saída normal no stdout (`-oN -`) para o log. `--stats-every 2s` alimenta a barra de progresso (linhas `About N% done`). `-v` para reportar portas à medida que são descobertas.
- RF-17: o scan é cancelável. Cancelar encerra o processo, mantém o que já foi gravado e marca o registro como `cancelado`.
- RF-18: timeout configurável por scan (padrão 30 minutos). Ao estourar, encerra e marca `tempo esgotado`.
- RF-19: um scan de portas por vez. Tentar iniciar outro enquanto um roda é bloqueado com mensagem.

### 5.6 Resultados

- RF-20: o XML é interpretado em um modelo tipado (ver seção 7). Resultado agrupado por host, cada host expansível, com tabela de portas: porta, protocolo, estado, serviço, produto e versão.
- RF-21: resumo no topo: hosts escaneados, hosts com portas abertas, total de portas abertas, duração.
- RF-22: **explicação por serviço**: para portas conhecidas (cerca de 30, como 21, 22, 23, 25, 53, 80, 110, 139, 143, 443, 445, 1433, 3306, 3389, 5432, 5900, 6379, 8080, 9200, 27017) exibe uma linha do que é e um ponto de atenção ("Telnet trafega senha sem criptografia"). Marcadores de risco informativos, sem prometer vulnerabilidade.
- RF-23: filtros por estado e busca por host, porta ou serviço.
- RF-24: ações: exportar JSON, copiar lista `host:porta`, abrir pasta do scan, abrir o XML bruto.

### 5.7 Persistência

- RF-25: artefatos em `Documentos/inviscan/nmap/<data-e-hora>/`: `nmap.xml`, `nmap.txt` (saída normal), `portas_abertas.txt` (`host:porta/proto serviço`), `meta.json` (alvos, opções, comando, versão do nmap, duração, status).
- RF-26: histórico em `SharedPreferences`, separado do histórico de subdomínios, no mesmo padrão de `ScanHistoryRepository`. Registro: id, alvos (resumo), preset, início, fim, status, contagem de hosts e portas abertas, `outputDir`.

### 5.8 Obtenção do nmap

- RF-27: ordem de resolução: (1) binário baixado pelo InviScan (desktop) ou empacotado em `jniLibs` (Android); (2) `nmap` no `PATH`; (3) nada encontrado.
- RF-28: se nada encontrado, a aba mostra um estado vazio com ação **Instalar nmap** (baixa, se houver asset para a plataforma) ou instruções por sistema (`apt install nmap`, `brew install nmap`, instalador do nmap.org).
- RF-29: o download segue o padrão do `ToolInstaller`: versão fixa, sha256 verificado, limite de tamanho, timeout.
- RF-30: o nmap precisa de arquivos de dados (`nmap-services`, `nmap-service-probes`, `nmap-protocols`, `nmap-rpc`, `nmap-mac-prefixes`, `nmap-os-db`). Eles acompanham o binário e o app passa `--datadir`.
- RF-31: o app lê `nmap --version` e registra a versão em `meta.json`.
- RF-32: privilégio: detectar se o processo roda como root (Linux e macOS) ou admin (Windows) e habilitar `-sS` e `-O` somente nesse caso. Na v1 o app **não** pede elevação nem usa `setcap` ou `sudo`.

## 6. Requisitos não funcionais

- RNF-1 Segurança: sem comando livre, sem tokenização de string, alvos e portas validados antes de qualquer `Process.start`, argumentos sempre em lista.
- RNF-2 Responsividade: UI não bloqueia durante o scan. Progresso atualizado no máximo a cada 500 ms.
- RNF-3 Memória: saída do processo é transmitida em linhas. O log em memória é limitado (últimas 5000 linhas) e o completo vai ao arquivo.
- RNF-4 i18n: todo texto novo em `app_pt.arb` e `app_en.arb`, sem string fixa na UI.
- RNF-5 Acessibilidade: contraste, rótulos semânticos nos chips de estado, navegação por teclado no desktop.
- RNF-6 Privacidade: tudo local, sem telemetria, como o resto do app.
- RNF-7 Camadas: respeitar `screens -> viewmodels -> services -> repositories -> models`. Serviços reportam por callbacks, sem `notifyListeners()`.

## 7. Modelo de dados

```text
NmapOptions       preset, ports, versionDetection, timing, skipDiscovery,
                  scanType (connect|syn), osDetection, openOnly, timeout
NmapTarget        raw, host, kind (domain|ipv4|ipv6|cidr), isPrivate
NmapPort          number, protocol, state, service, product, version, extraInfo
NmapHost          address, hostnames, status, ports, osGuess
NmapResult        hosts, startedAt, finishedAt, nmapVersion, command
NmapScanRecord    id, targetsSummary, preset, startedAt, finishedAt, status,
                  hostsUp, openPorts, outputDir
```

Estados do scan: `rodando`, `sucesso`, `cancelado`, `tempo_esgotado`, `erro`.

## 8. Arquitetura

Arquivos novos, seguindo as camadas atuais:

```text
lib/models/            nmap_options.dart, nmap_target.dart, nmap_result.dart, nmap_scan_record.dart
lib/utils/             nmap_target_validation.dart, nmap_port_validation.dart,
                       nmap_presets.dart, nmap_args_builder.dart, nmap_service_notes.dart
lib/services/scan/     nmap_scan.dart               # wrapper do processo
lib/services/          nmap_xml_parser.dart
lib/repositories/      nmap_history_repository.dart
lib/viewmodels/        nmap_viewmodel.dart
lib/screens/           nmap_screen.dart, nmap_results_screen.dart, nmap_details_screen.dart
lib/widgets/nmap/      target_picker.dart, options_panel.dart, command_preview.dart,
                       host_card.dart, port_table.dart, auth_dialog.dart
```

Alterações em arquivos existentes: `home_screen.dart` (navegação), `scan_details_screen.dart` (botão), `tool_manifest.dart` (entrada `nmap`), `tool_installer.dart` (arquivos de dados, ver 9), `binaries.dart` (resolução), `main.dart` (provider), `.arb` pt e en.

Dependência nova: `xml` (parser de XML). Alternativa: parser manual, descartada pela fragilidade.

## 9. Obtenção do nmap: riscos conhecidos

Este é o ponto mais incerto da feature. O nmap não publica binários portáteis estáticos para todas as plataformas:

- **Windows:** o pacote oficial é um instalador que inclui Npcap, que tem licença própria e exige instalação com admin. Scan `-sT` sem Npcap precisa ser validado na prática.
- **macOS:** o distribuído é um instalador. Para um binário portátil seria preciso compilar.
- **Linux:** não há binário estático oficial. Distribuições empacotam versões mais antigas.
- **Android:** não há build. Precisa de cross-compile com o NDK (como já feito com as ferramentas Go), em C/C++, com dependências (PCRE, Lua, libpcap embutidos; OpenSSL opcional). Sem root não há socket raw, então só `-sT`.
- **Licença:** o nmap usa a NPSL, que permite redistribuição sob condições. Redistribuir binários próprios nos releases do InviScan exige revisão da licença antes.

Por isso o plano começa com **spikes** (fase 0) e a decisão de distribuição é tomada com evidência. Estratégia de menor risco: compilar nós mesmos no CI, hospedar no release do InviScan (como o Android atual) e manter o `PATH` como fallback.

## 10. Critérios de aceite

1. Com `nmap` disponível, escolher um scan anterior, marcar hosts, rodar "Rápido" e ver a tabela de portas por host.
2. O diálogo de autorização bloqueia o início até o aceite.
3. Alvos inválidos, CIDR maior que `/24`, alvos iniciados por `-` e portas inválidas são rejeitados com mensagem clara e nenhum processo é iniciado.
4. O comando exibido é exatamente o executado.
5. Cancelar encerra o processo em até 3 segundos e mantém o parcial.
6. Sem nmap, a aba oferece instalar ou instruções, e não quebra.
7. `-sS` e `-O` ficam desabilitados sem privilégio, com explicação.
8. Histórico persiste e reabre os resultados.
9. Funciona em Linux, macOS, Windows e Android, no escopo de cada um (Android: somente `-sT`, sem `-O`).
10. `flutter analyze` sem avisos e `flutter test` verde, com testes novos cobrindo validação, argumentos, parser XML e viewmodel.
11. README (pt e en) documenta a aba, o aviso legal e as limitações por plataforma.

## 11. Questões em aberto

1. Viabilidade e licença de redistribuir o nmap compilado (fase 0).
2. Comportamento do `-sT` no Windows sem Npcap.
3. Tamanho do APK com o nmap e seus dados (estimativa: alguns MB).
4. Incluir `-sV` no Android depende de compilar com OpenSSL.
5. Habilitar um subconjunto seguro de NSE numa v2.

---

# Parte B: demais melhorias

Convenções: cada seção usa o prefixo `Fn-RFx` para requisitos. Valem os requisitos não funcionais da seção 6 (segurança, i18n, camadas, privacidade).

## F1. Aviso de escopo e autorização (diálogo compartilhado)

**Objetivo:** garantir que etapas que tocam o alvo só rodem com confirmação consciente, em todo o app.

- F1-RF1: classificar cada etapa como **passiva** (não envia tráfego ao alvo) ou **ativa**:

| Etapa | Tipo |
|---|---|
| subfinder, assetfinder, crt.sh | Passiva |
| httprobe e prober nativo (F4) | Ativa |
| ffuf | Ativa |
| gowitness | Ativa |
| nmap | Ativa |
| Checagem de takeover por DNS (F9) | Passiva para o alvo, usa serviço de terceiros se DoH |

- F1-RF2: componente único `AuthorizationDialog`, usado pelo scan de subdomínios e pela aba Nmap. Mostra o domínio ou os alvos, as etapas ativas que vão rodar, e exige marcar "Tenho autorização para testar este alvo". O aceite vale somente para aquele scan e não é persistido.
- F1-RF3: um scan **somente passivo** (preset Passivo, F2) não mostra o diálogo.
- F1-RF4: se houver perfil de programa ativo (F3), o diálogo mostra o nome do programa e o escopo, e avisa se algum alvo estiver fora do escopo.
- F1-RF5: texto curto, em linguagem simples, com link para a seção de aviso legal do README.

**Critérios:** scan com etapa ativa não inicia sem aceite; scan passivo inicia direto; o mesmo componente é reutilizado (sem duplicação).

## F2. Presets do scan de subdomínios

**Objetivo:** tirar do iniciante a decisão de quais ferramentas usar.

- F2-RF1: presets na tela inicial, com descrição, tempo estimado e nível de ruído:

| Preset | Etapas | Ruído |
|---|---|---|
| Passivo | subfinder, assetfinder, crt.sh | Nenhum no alvo |
| Rápido | Passivo, mais verificação de ativos | Baixo |
| Completo | Rápido, mais ffuf e gowitness | Alto |
| Discreto | Rápido com concorrência baixa (`httprobe -c 5`). O rate limit completo chega com o F3 | Baixo |

- F2-RF2: o preset **Rápido** é o padrão.
- F2-RF3: um seletor "Personalizado" permite ligar e desligar etapas individualmente. Os comandos editáveis continuam em Configurações.
- F2-RF4: o último preset usado é lembrado.
- F2-RF5: cada preset declara suas etapas em uma estrutura de dados (`ScanPreset`), e o `ScanService` executa apenas as etapas habilitadas.
- F2-RF6: o `ScanRecord` passa a guardar o preset usado (campo opcional, compatível com registros antigos).

**Critérios:** cada preset executa exatamente suas etapas; registros antigos continuam abrindo.

## F3. Perfis de programa: cabeçalhos HTTP, escopo e rate limit

**Objetivo:** permitir que o usuário siga as regras de um programa de bug bounty: identificar seu tráfego com o cabeçalho exigido, respeitar o escopo e limitar a taxa de requisições.

**Contexto verificado:** o cabeçalho exigido **varia por programa, não por plataforma**. Exemplos encontrados: um programa na Bugcrowd pede `X-Bug-Bounty: <usuário>` (e outro pede um cabeçalho próprio da empresa); a Intigriti informa que alguns programas exigem cabeçalho ou User-Agent personalizado em toda requisição; cabeçalhos do tipo `X-HackerOne-Research` aparecem em tráfego real, mas não achei documento que torne isso obrigatório na plataforma. Por isso o app **não assume** um cabeçalho por plataforma: oferece modelos editáveis e manda o usuário ler o brief do programa.

### Modelo

```text
ProgramProfile
  id, nome, plataforma (hackerone | bugcrowd | intigriti | yeswehack | outra),
  usuario,                       # handle do pesquisador, usado nos modelos
  cabecalhos: [HttpHeader],      # nome, valor, sensivel
  userAgent?,                    # opcional
  escopo: { dentro: [padroes], fora: [padroes] },
  rateLimit: { reqPorSegundo, concorrencia },
  notas, criadoEm, atualizadoEm
```

### Requisitos

- F3-RF1: tela **Programas** (em Configurações ou como seção própria) para criar, editar, duplicar e excluir perfis. Um perfil pode ser **ativado** para um scan (na tela inicial e na aba Nmap). Sem perfil, o comportamento atual é mantido.
- F3-RF2: **modelos de cabeçalho** por plataforma, preenchendo `{usuario}`. São sugestões editáveis, com o aviso "Exemplo. Confirme o cabeçalho exigido no brief do programa":
  - HackerOne: `X-HackerOne-Research: {usuario}`
  - Bugcrowd: `X-Bug-Bounty: {usuario}`
  - Intigriti: nenhum modelo fixo, com dica para ler o brief (cabeçalho ou User-Agent)
  - YesWeHack: nenhum modelo fixo, com dica para ler o brief
  - Outra: vazio
- F3-RF3: lista de cabeçalhos livres (nome e valor), com até 10 por perfil.
- F3-RF4: **validação de cabeçalhos**:
  - Nome: token RFC 7230 (`^[!#$%&'*+.^_`|~0-9A-Za-z-]+$`).
  - Valor: sem `\r`, `\n` ou NUL, até 1024 caracteres, sem espaço nas pontas.
  - Nomes proibidos (controlam o protocolo): `Host`, `Content-Length`, `Transfer-Encoding`, `Connection`, `Upgrade`. Mensagem explica o motivo.
  - Duplicados rejeitados (comparação sem diferenciar caixa).
- F3-RF5: **cabeçalhos sensíveis** (`Authorization`, `Cookie`, `Proxy-Authorization`, `X-API-Key`, e qualquer um que o usuário marque): valor guardado em armazenamento seguro do sistema (`flutter_secure_storage`), nunca em `SharedPreferences`. Mascarado (`****`) na interface, no log, na prévia de comando, no `meta.json` e no relatório.
- F3-RF6: **onde o cabeçalho é aplicado** (somente em contato direto com hosts do escopo):

| Etapa | Aplicação |
|---|---|
| ffuf | `-H "Nome: valor"` por cabeçalho, anexado à lista de argumentos depois da tokenização (valores com espaço não quebram) |
| Prober nativo (F4) | Cabeçalhos da requisição |
| httprobe | Não suporta cabeçalhos (confirmado: só tem `-c`, `-p`, `-s`, `-t`, `-v`). Com perfil que tenha cabeçalhos, o prober nativo (F4) substitui o httprobe |
| gowitness | `--chrome-header "Nome: valor"` por cabeçalho e `--chrome-user-agent` (flags confirmadas na versão instalada localmente; reconferir na 3.1.1 fixada) |
| nmap | Não se aplica (não é HTTP). A interface informa isso |
| subfinder, assetfinder, crt.sh, DoH | Nunca. São passivos ou de terceiros |

- F3-RF7: **nunca enviar cabeçalhos do perfil a terceiros** (crt.sh, DoH, GitHub, qualquer serviço que não seja o alvo). Em redirecionamentos, reenviar só se o destino também estiver no escopo; caso contrário, parar e registrar no log.
- F3-RF8: **User-Agent**: se o perfil definir, vale para ffuf (`-H "User-Agent: ..."`), prober e gowitness. Se não definir, as ferramentas usam o padrão delas.
- F3-RF9: **escopo**: padrões aceitos são host exato (`app.example.com`), curinga (`*.example.com`, que não casa o domínio raiz), IPv4 e CIDR. **Fora de escopo vence dentro de escopo.** Importação por colar lista, arquivo `.txt` (um por linha) ou `.csv` (coluna `identifier`, `asset` ou a primeira coluna). O formato de exportação de cada plataforma muda, então a importação é tolerante e mostra uma prévia antes de salvar.
- F3-RF10: **aplicação do escopo**: o domínio do scan precisa estar dentro do escopo, ou o scan é bloqueado com explicação. Subdomínios descobertos fora do escopo são mostrados com a marca **fora do escopo** e **excluídos das etapas ativas** (prober, gowitness, nmap). Continuam visíveis nos resultados passivos. Sem escopo definido no perfil, nada é bloqueado e o diálogo avisa que o escopo não foi informado.
- F3-RF11: **rate limit**: requisições por segundo e concorrência, mapeados para cada ferramenta:
  - ffuf: `-rate` e `-t`
  - subfinder: `-rl` limita as consultas às fontes passivas, não o tráfego ao alvo. Mostrado como "fontes" na interface
  - prober nativo: pool de concorrência e intervalo mínimo entre requisições
  - nmap: `--max-rate`
  - gowitness: `--threads` (concorrência; a flag `--delay` é espera antes da captura, não é rate limit)
  - Onde a ferramenta não tem controle, a interface mostra "não controlado" em vez de prometer.
- F3-RF12: **prévia e transparência**: antes de iniciar, o app mostra um resumo do perfil aplicado: programa, nomes dos cabeçalhos (valores sensíveis mascarados), etapas afetadas e etapas não afetadas.
- F3-RF13: `meta.json` e o relatório registram o perfil usado (nome e nomes dos cabeçalhos), sem valores sensíveis.
- F3-RF14: exportar e importar perfis em JSON, **sem valores sensíveis**, para compartilhar modelos.

**Critérios de aceite:**
1. Cabeçalhos inválidos (CRLF, nome inválido, nome proibido, duplicado) são rejeitados com mensagem clara.
2. Com um perfil ativo, uma requisição de teste a um servidor local de captura (teste de integração) chega com os cabeçalhos do perfil em ffuf, no prober e no gowitness (quando validado).
3. Nenhuma requisição a crt.sh ou DoH carrega cabeçalhos do perfil (teste automatizado que captura o tráfego).
4. Redirecionamento para host fora do escopo não carrega cabeçalhos.
5. Valores sensíveis não aparecem em log, prévia, `meta.json`, relatório nem exportação de perfil.
6. Alvo fora do escopo é bloqueado ou marcado conforme F3-RF10.

## F4. Prober HTTP nativo

**Objetivo:** substituir a dependência do httprobe nos casos em que ele não atende (cabeçalhos, rate limit, coleta de metadados) e servir de base para F3, F8 e F9.

- F4-RF1: serviço em Dart (`HttpClient`) que, para cada host, testa `https` e `http`, e devolve: URL final, status, cabeçalhos de resposta relevantes (`Server`, `X-Powered-By`, `Set-Cookie` apenas nomes, `Content-Type`), título da página (até 256 bytes lidos de `<title>`), tamanho e tempo de resposta.
- F4-RF2: leitura do corpo limitada (primeiros 64 KB) e tempo limite por host (padrão 8 s).
- F4-RF3: concorrência e intervalo configuráveis (padrão 20 e sem intervalo), sobrescritos pelo rate limit do perfil.
- F4-RF4: aplica cabeçalhos e User-Agent do perfil (F3), com regra de redirecionamento do F3-RF7. Máximo de 5 redirecionamentos, tratados manualmente.
- F4-RF5: certificados inválidos são aceitos para o teste de atividade, e o resultado marca `tlsInvalido: true`. Nenhum dado sensível é enviado.
- F4-RF6: saída compatível com a atual (`subdominios_unicos_ativos.txt`) e um novo `probe.json` com os metadados.
- F4-RF7: regra de uso: **com perfil que tenha cabeçalhos, usa o prober nativo; sem perfil, mantém o httprobe** até o prober ser validado em campo. Depois de uma versão estável, o prober nativo pode virar o padrão (decisão registrada, não automática).
- F4-RF8: funciona em todas as plataformas, inclusive Android, sem binário externo.

**Critérios:** resultados de ativos equivalentes ao httprobe em um conjunto de teste; metadados presentes; cancelamento imediato; sem vazamento de memória em listas grandes (teste com 5000 hosts simulados).

## F5. Explicação dos resultados

**Objetivo:** o InviScan ensina, não só lista.

- F5-RF1: os `juicyTerms` passam a ter **categoria**: desenvolvimento e testes, autenticação, CI/CD e infraestrutura, bancos de dados, monitoramento, backup e temporários, painéis administrativos. Migração do `List<String>` para um mapa termo para categoria, mantendo a regex atual.
- F5-RF2: para cada categoria, um texto em pt e en com três partes: **por que chama atenção**, **o que verificar** e **cuidado** (limites éticos e legais, por exemplo "não tente senhas em login sem permissão expressa do programa").
- F5-RF3: a seção Juicy Targets agrupa por categoria, cada grupo com ícone de ajuda que abre a explicação.
- F5-RF4: explicações de serviço do nmap (RF-22) usam o mesmo componente de nota.
- F5-RF5: textos revisados para linguagem simples e sem prometer vulnerabilidade ("pode indicar", nunca "é vulnerável").

**Critérios:** todo termo pertence a uma categoria; toda categoria tem explicação nos dois idiomas (teste que falha se faltar chave).

## F6. Relatório exportável

- F6-RF1: relatório **HTML autocontido** (um arquivo, CSS embutido, screenshots embutidos em base64 com limite de tamanho) e **PDF** gerado a partir dos mesmos dados.
- F6-RF2: conteúdo: resumo (domínio, data, duração, preset, perfil usado), contagens, subdomínios ativos (com status e título do F4), juicy targets por categoria com explicação, tecnologias (F8), possíveis takeovers (F9), resultados do nmap, screenshots e aviso legal.
- F6-RF3: seções sem dados são omitidas.
- F6-RF4: modo **redigido** (padrão ligado): omite valores de cabeçalhos, caminhos locais e nome de usuário do sistema.
- F6-RF5: botão Exportar em `ResultsScreen` e `ScanDetailsScreen`, com escolha de HTML ou PDF e abertura da pasta.
- F6-RF6: gerar o relatório não faz nenhuma requisição de rede.
- F6-RF7: dependência para PDF: `pdf` (Dart puro), sem WebView.

**Critérios:** relatório abre offline em navegador; PDF abre; modo redigido não contém valores sensíveis (teste que procura os valores no arquivo gerado).

## F7. Comparar scans

- F7-RF1: no histórico, para um domínio com 2 ou mais scans, botão **Comparar**: escolhe dois scans (padrão: o mais recente contra o anterior).
- F7-RF2: diferença calculada a partir dos artefatos: subdomínios **novos**, **removidos**, **que ficaram ativos**, **que deixaram de estar ativos**, **novos juicy targets**, e, se houver scans de nmap dos mesmos hosts, **portas abertas novas e fechadas**.
- F7-RF3: apresentação em abas (Novos, Removidos, Mudanças), com contagens, busca e exportação em texto.
- F7-RF4: scans com artefatos ausentes (pasta apagada) aparecem como indisponíveis, sem erro.
- F7-RF5: a lógica de diff é uma função pura sobre conjuntos, com testes.
- F7-RF6: no relatório (F6), seção opcional "Mudanças desde o último scan".

**Critérios:** diff correto em conjuntos de teste (novos, removidos, iguais, vazios); sem quebrar com artefatos ausentes.

## F8. Detecção de tecnologias

- F8-RF1: a partir dos metadados do prober (F4): cabeçalhos `Server`, `X-Powered-By`, `X-Generator`, nomes de cookies (por exemplo `PHPSESSID`, `JSESSIONID`, `laravel_session`), e `<meta name="generator">` no trecho lido.
- F8-RF2: regras em um arquivo de dados versionado (`assets/tech_rules.json`), com nome da tecnologia, categoria e padrão. Um conjunto inicial pequeno e curado (cerca de 60 regras), extensível.
- F8-RF3: a tela de resultados exibe tecnologias por host e um filtro por tecnologia.
- F8-RF4: a detecção é **indicativa**: rotulada "detectado por cabeçalho", sem afirmar versão como certa.
- F8-RF5: não executa requisições além das do prober.

**Critérios:** regras testadas com respostas simuladas; host sem pistas mostra "não identificado".

## F9. Detecção de subdomain takeover

- F9-RF1: para cada subdomínio descoberto, obter o CNAME. Duas estratégias, escolhida em Configurações:
  1. **Resolvedor local** (padrão): consulta pelo sistema, sem terceiros. Se a plataforma não expuser CNAME, cai na estratégia 2 apenas com consentimento.
  2. **DoH** (DNS sobre HTTPS) para um provedor configurável. **Opt-in**, com aviso de que os nomes dos subdomínios são enviados a esse provedor. Nunca com cabeçalhos do perfil (F3-RF7).
- F9-RF2: comparar o destino do CNAME com uma base de assinaturas de serviços vulneráveis (snapshot fixado de um projeto público de referência, com licença verificada, e data da última atualização exibida).
- F9-RF3: um achado só é gerado quando o CNAME aponta para um serviço da base **e** a verificação confirma o sintoma da assinatura (por exemplo, CNAME sem registro, ou página de "não configurado" via prober, F4).
- F9-RF4: rótulo sempre **"possível takeover"**, nunca "confirmado". A explicação (F5) diz como o usuário pode validar e lembra de não registrar o recurso sem autorização do programa.
- F9-RF5: apareça em seção própria nos resultados e no relatório.
- F9-RF6: respeita o escopo do perfil (F3-RF10): subdomínio fora de escopo não é verificado.

**Critérios:** falsos positivos controlados com fixtures (CNAME para serviço da base com e sem o sintoma); sem consulta a terceiros sem opt-in.

## F10. Filtros, busca e favoritos

- F10-RF1: busca de texto e filtros nos resultados: ativo ou inativo, juicy (por categoria), tecnologia, status HTTP, fora do escopo.
- F10-RF2: ordenação por nome, status, categoria.
- F10-RF3: **favoritos** (estrela) e **notas** curtas por subdomínio, guardados por domínio e persistidos localmente.
- F10-RF4: ações em lote: copiar seleção, exportar seleção, enviar seleção para a aba Nmap.
- F10-RF5: listas grandes com construção preguiçosa (`ListView.builder`), sem travar com 10 mil itens.

**Critérios:** filtros combináveis; favoritos e notas sobrevivem a reiniciar o app; rolagem fluida com lista grande.

## F11. Cancelar e retomar scans

- F11-RF1: botão **Cancelar** na tela de scan, para o scan de subdomínios e para o nmap. Encerra processos filhos e conexões do prober em até 3 segundos.
- F11-RF2: ao cancelar, o que foi coletado é salvo e o registro fica com status `cancelado`.
- F11-RF3: **retomar por etapa**: cada etapa concluída grava um ponto de controle (`checkpoint.json` na pasta do scan). Retomar executa só as etapas pendentes, reaproveitando os arquivos já gerados. Não há pausa no meio de um processo, pois suspender processos não é portável (Windows e Android).
- F11-RF4: se o app fechar durante um scan, ao reabrir o registro aparece como `interrompido` com a opção Retomar.
- F11-RF5: retomar exige novo aceite de autorização (F1).

**Critérios:** cancelar não deixa processo órfão (teste); retomar pula etapas feitas; status correto após fechamento forçado.

## F12. CI, tema escuro e acessibilidade

- F12-RF1: workflow `ci.yml` em GitHub Actions, em `push` e `pull_request`: `flutter pub get`, `dart format --set-exit-if-changed`, `flutter analyze`, `flutter test`. Cache do pub. O workflow de release continua separado.
- F12-RF2: selo de status do CI no README.
- F12-RF3: tema **claro, escuro e do sistema** nas Configurações, persistido. Cores via `ColorScheme`, sem cores fixas nas telas.
- F12-RF4: acessibilidade: rótulos `Semantics` nos controles sem texto, contraste mínimo AA, suporte a escala de texto até 200% sem corte, foco visível e navegação por teclado no desktop.
- F12-RF5: teste de widget que verifica `Semantics` nos botões de ícone principais.

**Critérios:** CI verde em PR; tema alterna sem reiniciar; telas principais sem overflow em escala 200%.

## Dependências entre features

```text
F1 ──┬── F2
     ├── F3 ── F4 ──┬── F8
     │              └── F9
     ├── Nmap (Parte A)
F5 ── usada por F6, Nmap (RF-22), F9
F11 ── usa checkpoints, vale para scan de subdomínios e nmap
F6 ── consome F3, F5, F7, F8, F9 e Nmap (seções opcionais)
```

## Critérios gerais da Parte B

1. Cada feature tem testes unitários e, quando houver UI, testes de widget; fluxos principais têm teste de integração com ferramentas simuladas.
2. `flutter analyze` e `flutter test` verdes.
3. Texto novo em pt e en, sem string fixa na UI.
4. README (pt e en) atualizado ao fim de cada marco.
5. Nada novo envia dados a terceiros sem opt-in explícito.
