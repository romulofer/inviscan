package io.github.romulofer.inviscan.i18n

object StringsPt : Strings {
    override val appTitle: String =
        "Inviscan"
    override val homeTitle: String =
        "Escanear"
    override val scanUrlLabel: String =
        "Digite a url para iniciar o scan"
    override val clearField: String =
        "Limpar"
    override val scanButton: String =
        "Escanear"
    override val settingsTitle: String =
        "Configurações"
    override val previousScans: String =
        "Scans anteriores"
    override val refresh: String =
        "Atualizar"
    override val clearHistory: String =
        "Limpar histórico"
    override val clearHistoryQuestion: String =
        "Limpar histórico?"
    override val clearHistoryConfirm: String =
        "Isso removerá todos os registros locais."
    override val cancel: String =
        "Cancelar"
    override val clearAction: String =
        "Limpar"
    override val historyCleared: String =
        "Histórico limpo."
    override fun loadHistoryError(error: Any): String =
        "Erro ao carregar histórico: ${error}"
    override val noScansYet: String =
        "Nenhum scan registrado ainda."
    override val removeItemQuestion: String =
        "Remover este item?"
    override fun domainLabel(domain: String): String =
        "Domínio: ${domain}"
    override val remove: String =
        "Remover"
    override fun scanListSubtitle(started: String, finished: String, count: Int): String =
        "Início: ${started}  •  Fim: ${finished}\nSubdomínios: ${count}"
    override val scanSubdomainsTitle: String =
        "Scan de subdomínios"
    override val scanning: String =
        "Escaneando..."
    override val verifyingHttprobe: String =
        "Verificando quais respondem..."
    override val executionLog: String =
        "Log de execução:"
    override val copyLogs: String =
        "Copiar logs"
    override val saveLogsToFile: String =
        "Salvar logs em arquivo"
    override val logsCopied: String =
        "Logs copiados para a área de transferência"
    override val noLogsToSave: String =
        "Sem logs para salvar"
    override fun logsSavedAt(path: String): String =
        "Logs salvos em: ${path}"
    override fun saveLogsFailed(error: Any): String =
        "Falha ao salvar logs: ${error}"
    override val resultsTitle: String =
        "Resultados do Scan"
    override val exportMenu: String =
        "Exportar"
    override val exportTxtHosts: String =
        "TXT: hosts dentro do escopo"
    override val exportTxtUrls: String =
        "TXT: URLs ativas"
    override fun reportTitle(domain: String): String =
        "Relatório do scan: ${domain}"
    override val reportSummarySection: String =
        "Resumo"
    override val reportStarted: String =
        "Início"
    override val reportFinished: String =
        "Fim"
    override val reportPreset: String =
        "Preset"
    override val reportHosts: String =
        "Subdomínios"
    override val reportActiveHosts: String =
        "Hosts ativos"
    override val reportScopeSection: String =
        "Escopo aplicado"
    override val reportNoProfile: String =
        "Scan sem perfil de programa: nenhum filtro de escopo."
    override val reportProgram: String =
        "Programa"
    override val reportIncluded: String =
        "Dentro do escopo"
    override val reportExcluded: String =
        "Fora do escopo"
    override val reportOutOfScopeHosts: String =
        "Subdomínios fora do escopo"
    override val reportSkippedStages: String =
        "Etapas puladas por causa do perfil"
    override val reportFindingsSection: String =
        "Achados"
    override val reportNotesSection: String =
        "Favoritos e notas"
    override val reportTimingColumns: List<String> =
        listOf("Etapa", "Duração", "Subdomínios novos")
    override val reportHostColumns: List<String> =
        listOf("Host", "URLs", "Status", "Título", "Tecnologias", "IPs", "Rótulos")
    override val reportFindingColumns: List<String> =
        listOf("Severidade", "Host", "Tipo", "Evidência", "Fonte")
    override fun resultsExportedTo(path: String): String =
        "Resultados exportados para: ${path}"
    override fun exportResultsError(error: Any): String =
        "Erro ao exportar resultados: ${error}"
    override fun sectionWithCount(title: String, count: Int): String =
        "${title} (${count})"
    override val subdomainsFoundSection: String =
        "Subdomínios encontrados"
    override val activeSubdomainsSection: String =
        "Subdomínios ativos"
    override val juicyTargetsSection: String =
        "Juicy Targets"
    override val scanDetailsTitle: String =
        "Detalhes do scan"
    override val openFolder: String =
        "Abrir pasta"
    override val noOutputDir: String =
        "Sem diretório de saída para este scan."
    override fun statusChip(status: String): String =
        "Status: ${status}"
    override fun startedChip(value: String): String =
        "Início: ${value}"
    override fun finishedChip(value: String): String =
        "Fim: ${value}"
    override fun subdomainsChip(count: Int): String =
        "Subdomínios: ${count}"
    override fun directoryLabel(value: String): String =
        "Diretório: ${value}"
    override val juicyTargetsTitle: String =
        "Juicy Targets"
    override fun foundCount(count: Int): String =
        "${count} encontrados"
    override val noJuicyTargets: String =
        "Nenhum alvo suculento identificado."
    override val openScanFolder: String =
        "Abrir pasta do scan"
    override val juicyTargetDialogTitle: String =
        "Juicy Target"
    override val close: String =
        "Fechar"
    override val screenshotsTitle: String =
        "Screenshots (Gowitness)"
    override val noScreenshots: String =
        "Nenhuma captura encontrada em /gowitness."
    override val openScreenshotsFolder: String =
        "Abrir pasta de screenshots"
    override val textJsonFiles: String =
        "Arquivos de texto/JSON"
    override val otherArtifacts: String =
        "Outros artefatos"
    override fun largeFile(bytes: Int): String =
        "Arquivo grande (${bytes} bytes). Abra externamente."
    override val openManually: String =
        "Abra manualmente pelo gerenciador de arquivos."
    override fun couldNotOpen(error: Any): String =
        "Não foi possível abrir: ${error}"
    override val commandsSaved: String =
        "Comandos salvos."
    override val restoreDefault: String =
        "Restaurar padrão"
    override val ffufCommandLabel: String =
        "Comando do FFUF"
    override val subfinderCommandLabel: String =
        "Comando do Subfinder"
    override val assetfinderCommandLabel: String =
        "Comando do Assetfinder"
    override val gowitnessCommandLabel: String =
        "Comando do Gowitness"
    override val crtshCommandLabel: String =
        "URL do CRT.sh"
    override val ffufCommandHelper: String =
        "Placeholders: FUZZ (posição do subdomínio) e DOMAIN (alvo)."
    override val domainPlaceholderHelper: String =
        "Placeholder: DOMAIN (alvo)."
    override val assetfinderCommandHelper: String =
        "Placeholder: DOMAIN (alvo). Não possui -o nativo; use redireção (> arquivo) se quiser salvar."
    override val crtshCommandHelper: String =
        "Placeholder: DOMAIN (alvo). Use %25 para o caractere %."
    override val dnsSectionTitle: String =
        "Servidor DNS"
    override val dnsSectionHelper: String =
        "As consultas DNS vão para este servidor, não para o alvo. Se ele falhar, o app usa o DNS do sistema."
    override val dnsCustom: String =
        "Personalizado"
    override val dnsCustomUrlLabel: String =
        "URL do servidor DNS sobre HTTPS"
    override val dnsCustomUrlHelper: String =
        "Ex.: https://dns.exemplo.com/dns-query. Até a URL ser válida, vale a escolha anterior."
    override val dnsCustomUrlInvalid: String =
        "URL inválida: use um endereço https. A escolha anterior continua valendo."
    override val sourceKeysSectionTitle: String =
        "Fontes extras"
    override val sourceKeysSectionHelper: String =
        "Serviços externos que recebem o domínio do scan e devolvem subdomínios conhecidos; nenhum contata o alvo. As ligadas entram em todos os tipos de scan; no Personalizado, você escolhe quais. As chaves salvas ficam cifradas neste dispositivo: isso evita exposição acidental, como em backups, mas não protege contra programas rodando com o seu usuário."
    override val sourceCertSpotterHelper: String =
        "Certificados emitidos para o domínio. Poucas consultas por hora sem conta."
    override val sourceWaybackHelper: String =
        "Páginas arquivadas. Leva até dois minutos e meio e fica fora do ar às vezes."
    override val sourceCommonCrawlHelper: String =
        "Páginas do rastreamento mais recente. Leva cerca de meio minuto e falha às vezes."
    override val sourceSecurityTrailsHelper: String =
        "Uma consulta da sua cota por scan."
    override val sourceShodanHelper: String =
        "De 1 a 5 créditos de consulta por scan."
    override val sourceVirusTotalHelper: String =
        "Até 10 requisições da sua cota por scan, no ritmo da API gratuita: até 2 minutos e meio."
    override val sourceNeedsKey: String =
        "Cadastre a chave para ligar esta fonte."
    override val takeoverRulesTitle: String =
        "Regras de subdomínios abandonados"
    override val takeoverRulesHelper: String =
        "Reconhecem hosts que apontam para um recurso apagado de um serviço externo, que outra pessoa poderia registrar."
    override fun takeoverRulesBundled(version: String, providers: Int): String =
        "Versão $version do app, com $providers serviços."
    override fun takeoverRulesImported(version: String, providers: Int): String =
        "Versão $version importada, com $providers serviços."
    override val takeoverRulesImport: String =
        "Importar regras"
    override val takeoverRulesReset: String =
        "Voltar às do app"
    override val takeoverRulesImportHint: String =
        "Cole um JSON no formato de takeover_fingerprints.json. Ele substitui as regras do app."
    override fun takeoverRulesInvalid(problem: String): String =
        "Regras inválidas: $problem"
    override val sourceKeysUnreadable: String =
        "Não foi possível decifrar as chaves salvas. Digite-as de novo; salvar substitui o arquivo antigo."
    override val sourceKeyMissing: String =
        "Sem chave"
    override val sourceKeySaved: String =
        "Salva, cifrada"
    override val sourceKeySession: String =
        "Só nesta sessão"
    override val sourceKeyInvalid: String =
        "Chave inválida: use pelo menos 8 letras, números, pontos, hifens, sublinhados ou tis."
    override val sourceKeySessionOnlyLabel: String =
        "Não salvar: usar só nesta sessão"
    override val sourceKeySaveAction: String =
        "Guardar chave"
    override val sourceKeyRemoveAction: String =
        "Remover chave"
    override fun sourceKeyInputLabel(source: String): String =
        "Chave do $source"
    override fun sourceKeyError(error: Any): String =
        "Falha ao acessar as chaves: $error"
    override val saveAllButton: String =
        "Salvar tudo"
    override val languageLabel: String =
        "Idioma"
    override val languagePortuguese: String =
        "Português"
    override val languageEnglish: String =
        "English"
    override val themeLabel: String =
        "Tema"
    override val themeSystem: String =
        "Sistema"
    override val themeLight: String =
        "Claro"
    override val themeDark: String =
        "Escuro"
    override val presetSectionTitle: String =
        "Tipo de scan"
    override val presetPassive: String =
        "Passivo"
    override val presetPassiveDesc: String =
        "Só consulta fontes públicas e o servidor DNS. Não envia tráfego direto ao alvo."
    override val presetQuick: String =
        "Rápido"
    override val presetQuickDesc: String =
        "Fontes públicas mais a verificação de quais endereços respondem."
    override val presetComplete: String =
        "Completo"
    override val presetCompleteDesc: String =
        "Tudo: tentativa de nomes (ffuf e DNS), verificação, subdomínios abandonados, favicons e screenshots. Mais lento e mais ruidoso."
    override val presetDiscreet: String =
        "Discreto"
    override val presetDiscreetDesc: String =
        "Como o Rápido, com poucas conexões simultâneas para chamar menos atenção."
    override val presetCustom: String =
        "Personalizado"
    override val presetCustomDesc: String =
        "Você escolhe as etapas."
    override fun presetExtraSources(names: String): String =
        "Fontes extras ligadas: $names."
    override val noiseNone: String =
        "Ruído no alvo: nenhum"
    override val noiseLow: String =
        "Ruído no alvo: baixo"
    override val noiseHigh: String =
        "Ruído no alvo: alto"
    override val stageSubfinder: String =
        "subfinder: fontes públicas"
    override val stageAssetfinder: String =
        "assetfinder: fontes públicas"
    override val stageCrtsh: String =
        "crt.sh: certificados SSL"
    override val stageFfuf: String =
        "ffuf: tentativa de nomes"
    override val stageDns: String =
        "DNS: resolve os nomes e detecta curingas"
    override fun stageSource(name: String): String =
        "$name: fonte pública"
    override val stageCandidates: String =
        "Candidatos: testa por DNS nomes parecidos com os encontrados"
    override val stageVirtualHosts: String =
        "Sites sem DNS: pede aos servidores nomes que não resolvem"
    override fun stageVirtualHostsDetail(names: Int, addresses: Int): String =
        "Até $names nomes em cada um de até $addresses endereços IP do alvo, por HTTP e HTTPS, com o ffuf."
    override val stageHttprobe: String =
        "Verificação de ativos: testa quais respondem"
    override val stageTakeover: String =
        "Subdomínios abandonados: abre as páginas que apontam para serviços externos"
    override val stageGowitness: String =
        "gowitness: screenshots"
    override val stagePassiveTag: String =
        "passiva"
    override val stageActiveTag: String =
        "ativa"
    override val customNeedsHttprobe: String =
        "Exige a verificação de ativos."
    override val customNeedsDns: String =
        "Exige a etapa DNS."
    override val customNoStages: String =
        "Escolha ao menos uma etapa."
    override val authDialogTitle: String =
        "Confirmar autorização"
    override fun authDialogIntro(domain: String): String =
        "Este scan vai enviar tráfego direto para ${domain} nas etapas abaixo:"
    override val authDialogCheckbox: String =
        "Tenho autorização para testar este alvo"
    override val authDialogLegal: String =
        "Testar sistemas sem permissão pode violar a lei. Veja o aviso legal no README."
    override val authDialogStart: String =
        "Iniciar scan"
    override val homeProgramsTooltip: String =
        "Programas"
    override val programProfileLabel: String =
        "Programa"
    override val programNoProfile: String =
        "Sem perfil"
    override val programsTitle: String =
        "Programas"
    override val programsEmpty: String =
        "Nenhum programa cadastrado. Crie um perfil para enviar cabeçalhos de identificação, respeitar o escopo e limitar a taxa de requisições."
    override val programsAdd: String =
        "Novo programa"
    override val programActive: String =
        "Ativo"
    override fun programSummaryLine(headers: Int, scope: Int): String =
        "${headers} cabeçalho(s), ${scope} regra(s) de escopo"
    override val programDeleteQuestion: String =
        "Excluir este programa?"
    override val programDeleteConfirm: String =
        "O perfil e os valores sensíveis da sessão serão removidos."
    override val programNewTitle: String =
        "Novo programa"
    override val programEditTitle: String =
        "Editar programa"
    override val programNameLabel: String =
        "Nome do programa"
    override val programNameRequired: String =
        "Informe um nome."
    override val programPlatformLabel: String =
        "Plataforma"
    override val platformOther: String =
        "Outra"
    override val programUsernameLabel: String =
        "Seu usuário na plataforma"
    override val programUsernameHelper: String =
        "Usado nos modelos de cabeçalho."
    override val programTemplateButton: String =
        "Aplicar modelo de cabeçalho"
    override val programTemplateNote: String =
        "Exemplo. O cabeçalho exigido varia por programa: confirme no brief."
    override val programTemplateNone: String =
        "Esta plataforma não tem modelo fixo. Leia o brief do programa e adicione o cabeçalho pedido."
    override val programTemplateNeedsUser: String =
        "Informe seu usuário para aplicar o modelo."
    override val headersSection: String =
        "Cabeçalhos HTTP"
    override val headersHelp: String =
        "Enviados em requisições ao alvo (ffuf, prober nativo, httpx, nuclei e, com restrições, gowitness)."
    override val headerNameLabel: String =
        "Nome"
    override val headerValueLabel: String =
        "Valor"
    override val headerSensitiveLabel: String =
        "Sensível"
    override val headerSensitiveHelp: String =
        "Não é salvo em disco: precisa ser informado de novo ao reabrir o app."
    override val headerAdd: String =
        "Adicionar cabeçalho"
    override val headerRemove: String =
        "Remover cabeçalho"
    override fun headerLimit(max: Int): String =
        "Limite de ${max} cabeçalhos."
    override val headerErrorEmptyName: String =
        "Informe o nome."
    override val headerErrorInvalidName: String =
        "Nome inválido."
    override val headerErrorForbidden: String =
        "Este cabeçalho controla o protocolo e não pode ser definido."
    override val headerErrorInvalidValue: String =
        "O valor não pode ter quebra de linha."
    override fun headerErrorTooLong(max: Int): String =
        "Valor muito longo (máx. ${max})."
    override val headerErrorDuplicate: String =
        "Cabeçalho repetido."
    override val userAgentLabel: String =
        "User-Agent (opcional)"
    override val screenshotsHeadersLabel: String =
        "Enviar cabeçalhos também nos screenshots"
    override val screenshotsHeadersHelp: String =
        "O navegador do gowitness envia os cabeçalhos a todos os recursos da página, inclusive de terceiros. Cabeçalhos sensíveis nunca são enviados."
    override val scopeSection: String =
        "Escopo"
    override val scopeIncludeLabel: String =
        "Dentro do escopo (um por linha)"
    override val scopeExcludeLabel: String =
        "Fora do escopo (um por linha)"
    override val scopeHelp: String =
        "Exemplos: example.com, *.example.com, 10.0.0.0/24. Fora do escopo vence."
    override val scopeImport: String =
        "Importar escopo"
    override val scopeImportHint: String =
        "Cole uma lista (uma entrada por linha), o CSV de escopo do HackerOne ou o JSON de escopo do Bugcrowd."
    override val scopeImportInclude: String =
        "Dentro"
    override val scopeImportExclude: String =
        "Fora"
    override val scopeImportNothing: String =
        "Nenhuma entrada reconhecida."
    override val scopeImportApply: String =
        "Adicionar marcadas"
    override val scopeImportPartOfHost: String =
        "O programa cita só uma parte deste host, mas a regra vale para o host inteiro."
    override val scopeImportUnsupported: String =
        "Não vira regra: não é host, curinga, IPv4 ou CIDR."
    override fun scopeImportPreview(valid: Int, invalid: Int): String =
        "${valid} válida(s), ${invalid} ignorada(s)"
    override fun scopeInvalidEntries(entries: String): String =
        "Entradas inválidas: ${entries}"
    override val rateSection: String =
        "Limites de requisição"
    override val rateRpsLabel: String =
        "Requisições por segundo"
    override val rateConcurrencyLabel: String =
        "Conexões simultâneas"
    override val rateHelp: String =
        "Vazio usa o padrão de cada ferramenta. Onde a ferramenta não controla a taxa, ela não é aplicada."
    override val rateInvalid: String =
        "Informe um número inteiro positivo."
    override val notesLabel: String =
        "Notas"
    override val profileSave: String =
        "Salvar"
    override val profileSaved: String =
        "Programa salvo."
    override val summaryTitle: String =
        "O que será aplicado"
    override fun summaryHeadersLine(names: String): String =
        "Cabeçalhos: ${names}"
    override val summaryNoHeaders: String =
        "Nenhum cabeçalho será enviado."
    override val summaryAffected: String =
        "Enviam cabeçalhos: ffuf, prober nativo, busca de subdomínios abandonados, httpx, nuclei e gowitness (sem os sensíveis)."
    override val summaryNotAffected: String =
        "Não enviam cabeçalhos: subfinder, assetfinder, crt.sh e fontes extras (consultas públicas), httprobe e nmap."
    override fun summaryScope(include: Int, exclude: Int): String =
        "Escopo: ${include} regra(s) dentro, ${exclude} fora."
    override val summaryNoScope: String =
        "Escopo não informado: nada será bloqueado."
    override fun summaryRate(rps: String, conc: String): String =
        "Limites: ${rps} req/s, ${conc} conexões."
    override val summaryRateDefault: String =
        "padrão"
    override fun scopeBlockedSnack(domain: String, name: String): String =
        "${domain} está fora do escopo de ${name}."
    override fun authDialogProfile(name: String): String =
        "Programa: ${name}"
    override fun sensitiveMissingNote(names: String): String =
        "Cabeçalhos sensíveis sem valor nesta sessão: ${names}. Edite o programa para informá-los."
    override fun errorGeneric(error: Any): String =
        "[-] Erro: ${error}"
    override fun scanProfileNotFound(id: String): String =
        "[-] Perfil não encontrado: $id. O scan não foi iniciado."
    override fun logSubfinderRunning(command: String): String =
        "[*] Executando subfinder: ${command}"
    override fun logSubfinderError(code: Int): String =
        "[-] subfinder terminou com erro (código ${code})."
    override fun logSubfinderFailed(error: Any): String =
        "[-] Falha ao executar subfinder: ${error}"
    override fun logSubfinderFound(count: Int): String =
        "[+] subfinder encontrou ${count} subdomínios."
    override fun logAssetfinderRunning(command: String): String =
        "[*] Executando assetfinder: ${command}"
    override fun logAssetfinderError(code: Int): String =
        "[-] assetfinder terminou com erro (código ${code})."
    override fun logAssetfinderFailed(error: Any): String =
        "[-] Falha ao executar assetfinder: ${error}"
    override fun logAssetfinderFound(count: Int): String =
        "[+] assetfinder encontrou ${count} subdomínios."
    override fun logCrtshQuerying(url: String): String =
        "[*] Consultando crt.sh: ${url}"
    override fun logCrtshStatus(status: Int): String =
        "[-] crt.sh respondeu com status ${status}."
    override val logCrtshBadJson: String =
        "[-] crt.sh: resposta JSON inesperada."
    override val logCrtshTimeout: String =
        "[-] crt.sh: timeout ao conectar ou receber dados."
    override fun logCrtshError(error: Any): String =
        "[-] Erro ao consultar/parsing crt.sh: ${error}"
    override fun logCrtshAdded(count: Int): String =
        "[+] crt.sh adicionou ${count} subdomínios."
    override fun logSourceQuerying(name: String): String =
        "[*] Consultando $name…"
    override fun logSourceNoKey(name: String): String =
        "[-] $name: sem chave de API, fonte ignorada. Cadastre a chave nas Configurações."
    override fun logSourceStatus(name: String, status: Int): String =
        "[-] $name respondeu com status $status."
    override fun logSourceRateLimited(name: String): String =
        "[-] $name: limite de consultas atingido (429). O scan segue sem o restante desta fonte."
    override fun logSourceKeyRejected(name: String, status: Int): String =
        "[-] $name recusou a chave de API ou ela não tem acesso a esta consulta ($status)."
    override fun logSourceBadResponse(name: String): String =
        "[-] $name: resposta em formato inesperado."
    override fun logSourceFailed(name: String, error: Any): String =
        "[-] Falha ao consultar $name: $error"
    override fun logSourcePartial(name: String): String =
        "[*] $name tinha mais resultados do que o app lê por scan: a lista está incompleta."
    override fun logSourceAdded(name: String, count: Int): String =
        "[+] $name adicionou $count subdomínios."
    override fun logSourcesOff(names: String): String =
        "[*] Fontes desligadas nas Configurações, ignoradas: $names."
    override val logFfufEmpty: String =
        "[-] Comando do FFUF vazio."
    override fun logFfufRunning(command: String): String =
        "[*] Executando FFUF com o comando: ${command}"
    override fun logFfufStartFailed(error: Any): String =
        "[-] Falha ao iniciar FFUF: ${error}"
    override fun logFfufError(code: Int): String =
        "[-] FFUF terminou com erro (code ${code})."
    override fun logFfufOutputNotFound(path: String): String =
        "[-] Arquivo de saída do FFUF não encontrado em: ${path}"
    override fun logFfufFound(count: Int): String =
        "[+] FFUF encontrou ${count} subdomínios."
    override fun logFfufJsonError(error: Any): String =
        "[-] Erro ao processar JSON do FFUF: ${error}"
    override fun logFfufAdded(count: Int): String =
        "[+] ffuf adicionou ${count} subdomínios."
    override fun logDnsStarting(count: Int): String =
        "[*] Resolvendo ${count} nomes por DNS…"
    override fun logDnsProgress(done: Int, total: Int): String =
        "[*] DNS: ${done} de ${total} nomes."
    override fun logDnsDone(resolved: Int, unresolved: Int, unanswered: Int): String =
        "[+] DNS: ${resolved} resolvem, ${unresolved} não resolvem, ${unanswered} sem resposta confiável."
    override fun logDnsForgotten(resolved: Int, unresolved: Int): String =
        "[+] Nomes que só scans anteriores conheciam: $resolved ainda resolvem, $unresolved não resolvem mais."
    override fun logDnsWildcard(zone: String, answers: String): String =
        "[!] Curinga em *.${zone}: qualquer nome responde ${answers}."
    override fun logDnsWildcardUnknown(domain: String): String =
        "[!] Não foi possível verificar se ${domain} tem curinga no DNS."
    override fun logDnsWildcardHosts(count: Int): String =
        "[!] ${count} host(s) respondem como o curinga e receberam o rótulo wildcard."
    override fun logDnsFfufDropped(count: Int): String =
        "[!] ${count} resultado(s) do ffuf descartados: respondem como o curinga."
    override fun logDnsNetworks(identified: Int, total: Int, networks: Int): String =
        "[+] Rede (ASN) identificada para ${identified} de ${total} IPs, em ${networks} rede(s)."
    override fun logDnsNotProbed(count: Int): String =
        "[*] ${count} host(s) não resolvem no DNS e não serão verificados."
    override val logCandidatesNone: String =
        "[*] Candidatos: nada a testar a partir dos nomes conhecidos."
    override fun logCandidatesStarting(count: Int): String =
        "[*] Testando $count nomes parecidos com os encontrados, por DNS…"
    override fun logCandidatesDone(found: Int, wildcard: Int, unanswered: Int): String =
        "[+] Candidatos: $found hosts novos, $wildcard descartados por possível curinga, $unanswered sem resposta confiável."
    override fun logCandidatesPatterns(patterns: String): String =
        "[+] Padrões com acerto: $patterns."
    override val logVirtualHostsNone: String =
        "[*] Sites sem DNS: nenhum nome ou endereço para testar."
    override fun logVirtualHostsStarting(names: Int, addresses: Int): String =
        "[*] Procurando sites sem DNS: $names nomes em $addresses endereço(s)…"
    override fun logVirtualHostsNoisy(url: String, count: Int): String =
        "[!] $url: $count resultados descartados, o servidor responde diferente a cada pedido."
    override fun logVirtualHostFound(host: String, urls: String): String =
        "[+] $host responde em $urls, sem DNS."
    override fun logVirtualHostsDone(count: Int): String =
        "[+] Sites sem DNS: $count."
    override fun logDanglingCnames(count: Int): String =
        "[!] $count host(s) apontam para um destino que não existe mais. Veja os achados."
    override val logTakeoverNone: String =
        "[*] Subdomínios abandonados: nenhum host para verificar."
    override fun logTakeoverStarting(count: Int): String =
        "[*] Procurando subdomínios abandonados em $count host(s) que apontam para serviços externos…"
    override fun logTakeoverDone(found: Int, pages: Int): String =
        "[+] Subdomínios abandonados: $found achado(s) em $pages página(s)."
    override val logHttprobeNone: String =
        "[*] Nenhum subdomínio para verificar com httprobe."
    override fun logHttprobeStarting(count: Int): String =
        "[*] Iniciando verificação com httprobe… (${count} hosts)"
    override fun logHttprobeStartFailed(error: Any): String =
        "[-] Falha ao iniciar httprobe: ${error}"
    override fun logHttprobeDone(active: Int, total: Int): String =
        "[+] httprobe finalizado. Ativos: ${active}/${total}."
    override fun logHttprobeError(code: Int): String =
        "[-] httprobe terminou com erro (code ${code})."
    override val logGowitnessNone: String =
        "[*] Nenhum subdomínio ativo para capturar com gowitness."
    override fun logGowitnessTargetsSaved(path: String): String =
        "[+] URLs ativas salvas em ${path}"
    override fun logGowitnessRunning(command: String): String =
        "[*] Executando gowitness: ${command}"
    override val logGowitnessSuccess: String =
        "[+] gowitness capturou screenshots com sucesso."
    override fun logGowitnessError(code: Int): String =
        "[-] gowitness terminou com erro (code ${code})."
    override fun logGowitnessFailed(error: Any): String =
        "[-] Falha ao executar gowitness: ${error}"
    override fun logBaseDirCreated(path: String): String =
        "[+] Criado diretório base: ${path}"
    override fun logScanDirCreated(path: String): String =
        "[+] Criado diretório do scan: ${path}"
    override fun logUniqueSaved(path: String): String =
        "[+] Subdomínios únicos salvos em: ${path}"
    override fun logActiveSaved(path: String): String =
        "[+] Subdomínios ativos salvos em: ${path}"
    override fun logTotalUnique(count: Int): String =
        "[+] Total de subdomínios únicos encontrados: ${count}"
    override fun logJuicySaved(path: String): String =
        "[+] Juicy targets salvos em: ${path}"
    override fun logJuicySaveFailed(error: Any): String =
        "[-] Falha ao salvar juicy targets: ${error}"
    override val logSummaryHeader: String =
        "[Resumo das descobertas]"
    override fun logSummaryUnique(count: Int): String =
        "→ Subdomínios únicos encontrados: ${count}"
    override fun logSummaryActive(count: Int): String =
        "→ Subdomínios ativos identificados: ${count}"
    override fun logSummaryJuicy(count: Int): String =
        "→ Juicy Targets encontrados: ${count}"
    override fun logSummaryScreenshots(value: String): String =
        "→ Screenshots salvos: ${value}"
    override fun logSummaryDir(path: String): String =
        "→ Diretório do scan: ${path}"
    override val logNone: String =
        "nenhum"
    override fun logProfileApplied(name: String, headers: String): String =
        "[*] Perfil do programa: ${name}. Cabeçalhos enviados ao alvo: ${headers}"
    override fun logMissingSecret(name: String): String =
        "[!] O cabeçalho sensível ${name} está sem valor nesta sessão e não será enviado."
    override val logScreenshotHeadersNote: String =
        "[!] O navegador do gowitness envia os cabeçalhos do perfil a todos os recursos das páginas, inclusive de terceiros. Cabeçalhos sensíveis não são enviados."
    override fun logScopeBlocked(domain: String, name: String): String =
        "[!] ${domain} está fora do escopo do programa ${name}. Scan cancelado."
    override fun logOutOfScope(count: Int): String =
        "[!] ${count} subdomínio(s) fora do escopo foram mantidos na lista, mas ignorados nas etapas ativas."
    override fun logFfufSkippedScope(domain: String): String =
        "[!] ffuf ignorado: o escopo do programa não cobre todos os subdomínios de ${domain}, e o ffuf testa nomes em massa."
    override fun logProberStarting(count: Int): String =
        "[*] Verificando com o prober nativo… (${count} hosts)"
    override fun logProberFound(count: Int): String =
        "[+] ${count} endereços responderam."
    override val yes: String =
        "Sim"
    override val no: String =
        "Não"
    override val logHistoryUpdated: String =
        "[✓] Histórico atualizado."
    override fun logHistoryFailed(error: Any): String =
        "[-] Falha ao atualizar histórico: ${error}"
    override fun logDownloadingTools(tools: String): String =
        "[*] Baixando ferramentas: ${tools}"
    override fun logToolDownloaded(tool: String): String =
        "[+] ${tool} baixado."
    override fun logToolDownloadFailed(tool: String, error: Any): String =
        "[-] Falha ao baixar ${tool}: ${error}"
    override val toolsSectionTitle: String =
        "Ferramentas"
    override val downloadToolsSubtitle: String =
        "Baixar/atualizar binários das releases"
    override val downloadToolsStarting: String =
        "Iniciando..."
    override fun downloadToolProgress(tool: String, percent: String): String =
        "${tool}: ${percent}%"
    override val downloadToolsDone: String =
        "Todas as ferramentas instaladas."
    override fun downloadToolsFailures(tools: String): String =
        "Falhas: ${tools}"
    override val scanDetailTitle: String =
        "Detalhes do scan"
    override val screenshotsSection: String =
        "Capturas de tela"
    override val scanArtifactsMissing: String =
        "Nenhum resultado salvo encontrado para este scan."
    override fun logAuditFailed(error: Any): String =
        "[-] Falha ao gravar a auditoria: ${error}"
    override val auditVerify: String =
        "Verificar auditoria"
    override val auditVerifiedTitle: String =
        "Scan íntegro"
    override val auditIncompleteTitle: String =
        "Verificação incompleta"
    override val auditAlteredTitle: String =
        "Scan alterado"
    override fun auditFilesIntact(count: Int): String =
        "${count} arquivos iguais aos do fim do scan."
    override fun auditFilesAltered(files: String): String =
        "Modificados: ${files}"
    override fun auditFilesMissing(files: String): String =
        "Ausentes: ${files}"
    override fun auditFilesAdded(files: String): String =
        "Criados depois do scan, sem afetar o resultado: ${files}"
    override val auditChainFirst: String =
        "Primeiro scan auditado deste domínio."
    override fun auditChainIntact(count: Int): String =
        "Registros de scans anteriores do domínio íntegros: ${count}."
    override fun auditChainAltered(folder: String): String =
        "O registro do scan anterior em ${folder} foi modificado."
    override fun auditChainUnverifiable(folder: String): String =
        "O registro do scan anterior em ${folder} não foi encontrado ou é de outra versão do app. Dele para trás, nada foi conferido."
    override val auditRecordMissing: String =
        "O audit.json deste scan não foi encontrado."
    override val auditRecordAltered: String =
        "O audit.json deste scan foi modificado depois de gravado, por isso os hashes dele não servem para conferir os arquivos."
    override val auditRecordUnsupported: String =
        "O audit.json está íntegro, mas foi gravado por uma versão mais nova do app."
    override fun auditReadError(error: Any): String =
        "Falha ao ler a auditoria: ${error}"
    override val repeatScan: String =
        "Repetir scan"
    override fun repeatPassiveIntro(domain: String): String =
        "Repetir o scan de ${domain}? Nenhuma etapa envia tráfego ao alvo."
    override val repeatDifferences: String =
        "Mudou desde o scan original:"
    override fun repeatAppChanged(before: String, now: String): String =
        "App: ${before}, agora ${now}"
    override fun repeatToolChanged(tool: String, before: String, now: String): String =
        "${tool}: ${before}, agora ${now}"
    override fun repeatToolRebuilt(tool: String, version: String): String =
        "${tool}: executável diferente (${version})"
    override val repeatToolUnknownVersion: String =
        "versão desconhecida"
    override fun repeatProfileChanged(name: String): String =
        "Perfil ${name}: valem o escopo, os limites e os cabeçalhos atuais"
    override fun repeatCommandChanged(stage: String): String =
        "Comando de ${stage}, trocado nas Configurações"
    override fun repeatProfileMissing(name: String): String =
        "O perfil ${name} deste scan foi apagado. Sem o escopo e os limites dele, o scan não pode ser repetido."
    override val repeatUnreadable: String =
        "O registro de auditoria sumiu, foi modificado ou é de outra versão do app. Não há como repetir o scan."
    override val stageTimingsSection: String =
        "Tempo por etapa"
    override fun stageHostsAdded(count: Int): String =
        "Subdomínios novos: ${count}"
    override val exportFilteredMenu: String =
        "Exportar filtrados"
    override fun reportFilteredNote(shown: Int, total: Int): String =
        "Relatório filtrado: ${shown} de ${total} hosts do scan."
    override val hostsSection: String =
        "Hosts"
    override fun hostsShown(shown: Int, total: Int): String =
        "Hosts (${shown} de ${total})"
    override val hostsNoMatch: String =
        "Nenhum host atende aos filtros."
    override val hostSearchLabel: String =
        "Buscar por host ou título"
    override val copyHosts: String =
        "Copiar hosts"
    override val copyUrls: String =
        "Copiar URLs"
    override fun hostsCopied(count: Int): String =
        "Itens copiados: ${count}"
    override val filterFavorites: String =
        "Favoritos"
    override val filterActive: String =
        "Ativos"
    override val filterScope: String =
        "Escopo"
    override val hostInScope: String =
        "Dentro do escopo"
    override val hostOutOfScope: String =
        "Fora do escopo"
    override val filterStatus: String =
        "Status"
    override val filterTags: String =
        "Rótulos"
    override val filterSources: String =
        "Fontes"
    override val filterTech: String =
        "Tecnologias"
    override val filterSeverity: String =
        "Severidade"
    override val filterClear: String =
        "Limpar filtros"
    override fun sortBy(order: String): String =
        "Ordem: ${order}"
    override val sortHost: String =
        "host"
    override val sortStatus: String =
        "status"
    override val sortFirstSeen: String =
        "descobertos por último"
    override val favoriteAdd: String =
        "Marcar como favorito"
    override val favoriteRemove: String =
        "Remover dos favoritos"
    override val hostNoteLabel: String =
        "Nota"
    override val hostNoteHelp: String =
        "Vale para todos os scans deste domínio. Salva ao fechar."
    override fun annotationSaveError(error: Any): String =
        "Não foi possível salvar a marcação: ${error}"
    override val hostTitleLabel: String =
        "Título"
    override val hostFinalUrlLabel: String =
        "URL final"
    override val hostFindingsLabel: String =
        "Achados"
    override val findingsHelp: String =
        "Indícios a confirmar à mão. O app não tenta registrar nenhum recurso."
    override val stageFavicon: String =
        "Favicons: baixa o ícone dos hosts ativos"
    override val logFaviconNone: String =
        "[*] Favicons: nenhum host ativo."
    override fun logFaviconStarting(count: Int): String =
        "[*] Baixando o favicon de $count host(s)…"
    override fun logFaviconDone(count: Int): String =
        "[+] Favicons: $count host(s) com ícone."
    override val hostFaviconLabel: String =
        "Favicon (hash)"
    override val hostAnalyticsLabel: String =
        "Contas de medição"
    override val relatedSection: String =
        "Relacionados"
    override val relatedHelp: String =
        "Domínios que parecem ter o mesmo dono, a partir deste scan e do último de cada outro domínio do histórico. São só sugestões, e o app não os escaneia sozinho. Um favicon igual, sem mais nada, pode ser só o ícone padrão de um produto comum."
    override val relatedCertificate: String =
        "Mesmo certificado"
    override val relatedAnalytics: String =
        "Mesma conta de medição"
    override val relatedFavicon: String =
        "Mesmo favicon"
    override val relatedThere: String =
        "Lá"
    override val relatedHere: String =
        "Aqui"
    override val relatedScanAction: String =
        "Escanear…"
    override fun relatedScopeTitle(domain: String): String =
        "$domain está no escopo?"
    override val relatedScopeBody: String =
        "Ter o mesmo dono não coloca um domínio no escopo do programa. Confira antes as regras do programa. O domínio vai para a tela inicial, e o scan só começa quando você pedir."
    override val relatedScopeConfirm: String =
        "Conferi, continuar"
    override val queueTitle: String =
        "Fila de scans"
    override val queueEmpty: String =
        "Nenhum scan na fila."
    override val queueHeldHint: String =
        "Estes scans estavam pendentes quando o app fechou. Eles só rodam se você continuar a fila."
    override val queueContinue: String =
        "Continuar a fila"
    override val queueClearFinished: String =
        "Limpar terminados"
    override val queueOpenLog: String =
        "Ver log"
    override val jobHeld: String =
        "Parado"
    override val jobQueued: String =
        "Na fila"
    override val jobRunning: String =
        "Em andamento"
    override val jobDone: String =
        "Terminado"
    override val jobFailed: String =
        "Falhou"
    override val jobCancelled: String =
        "Cancelado"
    override val jobResumes: String =
        "continua um scan interrompido"
    override val jobScopeBlocked: String =
        "O escopo do programa não permite este domínio."
    override val scanCancel: String =
        "Cancelar scan"
    override val scanResume: String =
        "Retomar scan"
    override val scanCannotResume: String =
        "O progresso deste scan não foi gravado, se perdeu ou é de outra versão do app. Não há como retomá-lo."
    override val scanStatusInterrupted: String =
        "Interrompido"
    override val scanStatusRunning: String =
        "Em andamento"
    override val resumeHelp: String =
        "Este scan foi interrompido. Retomar continua da primeira etapa que não terminou e mantém o que já foi achado."
    override fun resumeProfileMissing(name: String): String =
        "O perfil ${name} deste scan foi apagado. Sem o escopo e os limites dele, o scan não pode ser retomado."
    override fun logScanResumed(done: Int): String =
        "[*] Retomando o scan: $done etapa(s) já terminada(s)."
    override val logScanInterrupted: String =
        "[!] Scan interrompido. Você pode retomá-lo pelo histórico."
    override val monitorsTitle: String =
        "Monitores"
    override val monitorsEmpty: String =
        "Nenhum monitor. Um monitor repete o scan de um domínio e avisa do que mudou."
    override val monitorsDesktopHint: String =
        "Os monitores rodam enquanto o app está aberto. Para rodar com ele fechado, agende o comando `inviscan --monitors` no sistema."
    override val monitorsAndroidHint: String =
        "O Android decide a hora exata e pode atrasar ou cortar um scan para poupar bateria. Um scan cortado continua na próxima vez."
    override val monitorCreate: String =
        "Novo monitor"
    override val monitorSave: String =
        "Criar monitor"
    override val monitorIntervalLabel: String =
        "Repetir"
    override val monitorNotifyLabel: String =
        "Avisar quando houver"
    override val notifyNewHost: String =
        "Host novo"
    override val notifyNewLiveHost: String =
        "Host ativo novo"
    override val notifyNewFinding: String =
        "Achado novo"
    override val notifyAnyChange: String =
        "Qualquer mudança"
    override val monitorAuthNote: String =
        "A autorização vale para todas as execuções deste monitor, até você o pausar ou apagar."
    override val monitorPaused: String =
        "Pausado"
    override val monitorPause: String =
        "Pausar"
    override val monitorEnable: String =
        "Reativar"
    override val monitorRunNow: String =
        "Rodar agora"
    override val monitorOpenScan: String =
        "Ver scan"
    override val monitorScanDeleted: String =
        "Este scan não está mais no histórico."
    override val monitorDeleteQuestion: String =
        "Apagar o monitor?"
    override val monitorDeleteBody: String =
        "Ele para de rodar e esquece o que já viu. Os scans já feitos ficam no histórico."
    override val monitorNeverRan: String =
        "Ainda não rodou"
    override val monitorFirstRun: String =
        "Primeira execução: serve de base para as próximas."
    override val monitorNoChanges: String =
        "Nada mudou"
    override val monitorTag: String =
        "Monitor"
    override val monitorUnknownPreset: String =
        "As etapas deste monitor são de outra versão do app. Crie-o de novo."
    override val monitorNoAuthorization: String =
        "Falta a autorização para as etapas ativas. Crie o monitor de novo."
    override val monitorNothingFound: String =
        "O scan não achou nenhum host. A rede ou as fontes podem ter falhado, e por isso nada foi comparado."
    override val monitorResultMissing: String =
        "O resultado do scan não está no histórico."
    override val monitorStalled: String =
        "O scan foi cortado várias vezes na mesma etapa. Ele pode ser retomado pelo histórico."
    override val notificationChannelName: String =
        "Mudanças nos monitores"
    override val alreadyRunning: String =
        "O InviScan já está aberto ou rodando um scan agendado. Esta janela continua assim que ele terminar."
    override val cliAlreadyRunning: String =
        "[!] O InviScan já está aberto. Os monitores rodam nele."
    override val cliNeedsAuthorization: String =
        "Este preset contata o alvo. Repita com --authorized se você tem autorização para testar este domínio."
    override val cliNoMonitorsDue: String =
        "[*] Nenhum monitor na hora de rodar."
    override fun monitorEvery(hours: Int): String =
        if (hours % 24 == 0) (hours / 24).let { if (it == 1) "a cada dia" else "a cada $it dias" } else if (hours == 1) "a cada hora" else "a cada $hours h"
    override fun monitorNext(time: String): String =
        "Próxima: $time"
    override fun monitorLast(time: String, status: String): String =
        "Última: $time · $status"
    override fun monitorHosts(count: Int): String =
        "Hosts: $count"
    override fun changeNewHosts(count: Int): String =
        "Hosts novos: $count"
    override fun changeNewLive(count: Int): String =
        "Ativos novos: $count"
    override fun changeNewFindings(count: Int): String =
        "Hosts com achado novo: $count"
    override fun changeGoneHosts(count: Int): String =
        "Hosts que sumiram: $count"
    override fun changeGoneLive(count: Int): String =
        "Deixaram de responder: $count"
    override fun changeGoneFindings(count: Int): String =
        "Hosts com achado resolvido: $count"
    override fun monitorNoticeTitle(domain: String): String =
        "InviScan: $domain"
    override fun monitorMissingHeaders(names: String): String =
        "Os valores sigilosos destes cabeçalhos do perfil não são gravados e precisam ser preenchidos com o app aberto: $names. Sem eles, as etapas ativas não rodam."
    override fun cliUnknownOption(option: String): String =
        "Opção desconhecida ou incompleta: $option"
    override fun cliUnknownPreset(name: String, known: String): String =
        "Preset desconhecido: $name. Use: $known."
    override fun cliUnknownProfile(name: String): String =
        "Nenhum perfil, ou mais de um, com o id ou nome $name. Veja --list-profiles."
    override fun cliMonitorResult(domain: String, status: String, details: String): String =
        "[*] $domain: $status. $details"
    override val cliUsage: String =
        """
        Uso:
          inviscan                          abre o app
          inviscan --monitors               roda os monitores que estão na hora e termina
          inviscan --scan <domínio>         escaneia um domínio e termina
              --profile <id ou nome>        perfil do programa: escopo, limites e cabeçalhos
              --preset <preset>             passive (padrão), quick, complete ou discreet
              --authorized                  confirma que você tem autorização; exigido fora do preset passive
              --outside-window              escaneia mesmo fora da janela de testes do perfil
          inviscan --list-profiles          lista os perfis
          inviscan --help                   mostra esta ajuda
        """.trimIndent()
    override val weekDays: List<String> =
        listOf("Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom")
    override val windowSection: String =
        "Janela de testes"
    override val windowProfileEnable: String =
        "Só escanear num horário"
    override val windowProfileHelp: String =
        "Fora da janela os scans esperam, e o que estiver rodando pausa quando ela fecha e continua na próxima."
    override val windowMonitorEnable: String =
        "Só rodar num horário"
    override val windowMonitorHelp: String =
        "Soma-se à janela do perfil: o monitor só roda quando as duas estão abertas."
    override val windowStartLabel: String =
        "Abre às"
    override val windowEndLabel: String =
        "Fecha às"
    override val windowZoneLabel: String =
        "Fuso horário"
    override val windowNextDay: String =
        "Fecha no dia seguinte."
    override val windowNoDays: String =
        "Escolha ao menos um dia."
    override val windowBadTime: String =
        "Use HH:MM"
    override val windowBadZone: String =
        "Fuso desconhecido. Use um id como America/Sao_Paulo."
    override val windowNeverOverlaps: String =
        "Esta janela nunca coincide com a do perfil."
    override val windowEveryDay: String =
        "Todos os dias"
    override val windowNever: String =
        "A janela nunca abre. Confira os horários e o fuso."
    override val windowClosedTitle: String =
        "Fora da janela de testes"
    override val windowWaitHint: String =
        "Se esperar, o scan fica na fila e começa quando a janela abrir, desde que o app esteja aberto."
    override val windowMonitorHint: String =
        "Sem isso, o monitor roda sozinho com a janela aberta, quando estiver na hora."
    override val windowOverrideCheckbox: String =
        "Posso escanear este alvo fora da janela. Esta confirmação fica na auditoria do scan."
    override val windowWait: String =
        "Esperar"
    override val windowOverrideAction: String =
        "Escanear agora"
    override val jobWaiting: String =
        "Esperando a janela"
    override val jobWindowTooShort: String =
        "A janela fechou várias vezes na mesma etapa, que precisa de mais tempo do que ela dura. O scan pode ser retomado pelo histórico."
    override fun windowLabel(days: String, start: String, end: String, zone: String): String =
        "$days, $start–$end ($zone)"
    override fun summaryWindow(window: String): String =
        "Janela: $window."
    override fun windowOpens(time: String): String =
        "Abre: $time"
    override fun logWindowClosed(opening: String): String =
        "[!] A janela de testes fechou. O scan continua sozinho na próxima, se o app estiver aberto. $opening"
    override fun cliWindowClosed(window: String, opening: String): String =
        "Fora da janela de testes: $window. $opening. Use --outside-window se você pode escanear agora."
    override val environmentsSection: String =
        "Ambientes"
    override val environmentsHelp: String =
        "Hosts cujos nomes só diferem no ambiente, comparados pelas respostas que este scan coletou. Um nome sem ambiente conta como produção."
    override val environmentsNoDifference: String =
        "Nenhuma diferença nas respostas coletadas."
    override val environmentHeadersLabel: String =
        "Cabeçalhos"
    override val environmentRiskDebugHeader: String =
        "Cabeçalho de depuração que a produção não envia"
    override val environmentRiskErrorTitle: String =
        "Mensagem de erro no título"
    override val environmentRiskNoLogin: String =
        "Abre sem o login que a produção pede"
    override val hostFirstSeenLabel: String =
        "Visto pela primeira vez"
    override val livenessSectionTitle: String =
        "Verificação de ativos"
    override val livenessSectionHelper: String =
        "O verificador nativo também coleta título, tecnologias e certificado; o httprobe só diz quais endereços respondem. Com cabeçalhos ou limite de taxa no perfil, o app sempre usa o nativo."
    override val livenessNative: String =
        "Nativo"
    override val asnLookupLabel: String =
        "Identificar a rede (ASN) dos IPs"
    override val asnLookupHelper: String =
        "Consulta a base pública da Team Cymru pelo servidor DNS acima, que recebe os IPs encontrados."
    override val hostNetworkLabel: String =
        "Rede"
    override val hostCertificateLabel: String =
        "Certificado"
    override val certificateSubjectLabel: String =
        "Titular"
    override val certificateIssuerLabel: String =
        "Emissor"
    override val certificateValidityLabel: String =
        "Validade (UTC)"
    override val certificateNamesLabel: String =
        "Nomes"
    override val repeatNowHttprobe: String =
        "Verificação de ativos: era nativa, agora é pelo httprobe"
    override fun repeatRulesChanged(before: String, now: String): String =
        "Regras de subdomínios abandonados: antes $before; agora $now"
    override fun repeatSourcesChanged(before: String, now: String): String =
        "Fontes extras: antes $before; agora $now"
    override val repeatNowNativeProber: String =
        "Verificação de ativos: era pelo httprobe, agora é nativa"
    override val hostDnsUnresolved: String =
        "O nome não resolve no DNS"
    override val hostLastResolvedLabel: String =
        "Resolvia até o scan de"
    override val hostTlsInvalid: String =
        "Certificado inválido"
    override val hostRedirectBlocked: String =
        "Redirecionamento para outro host não foi seguido"
    override val copyList: String =
        "Copiar"
    override val toolStatusInstalled: String =
        "Instalada"
    override val toolStatusMissing: String =
        "Ausente"
    override val toolStatusBundled: String =
        "Empacotada no app"
    override val toolStatusUnsupported: String =
        "Não suportada no Android"
    override val toolInstallAction: String =
        "Instalar"
    override val toolInstallMissingAction: String =
        "Instalar ausentes"
    override val toolsAndroidBundledNote: String =
        "No Android as ferramentas vêm dentro do app; nada é baixado."
    override fun toolErrorChecksum(tool: String): String =
        "${tool}: o arquivo baixado falhou na verificação de integridade (checksum divergente). Instalação cancelada."
    override fun toolErrorUnsupported(tool: String, platform: String): String =
        "${tool}: indisponível para esta plataforma (${platform})."
    override fun toolErrorGeneric(tool: String, error: Any): String =
        "${tool}: falha na instalação (${error})."
    override val stageNaabu: String =
        "naabu: portas abertas"
    override val stageHttpx: String =
        "httpx: tecnologias e sites em outras portas"
    override val stageNuclei: String =
        "nuclei: exposições e erros de configuração"
    override fun stageNaabuDetail(ports: String): String =
        "Conexões TCP nas portas ${ports}. Não envia cabeçalhos: com um perfil que tem cabeçalhos ou User-Agent, não roda."
    override fun stageNucleiDetail(tags: String): String =
        "Milhares de requisições de leitura (GET, HEAD, OPTIONS) por URL ativa. Templates oficiais com as etiquetas ${tags}, de todas as severidades (info a critical). Sem exploração, força bruta nem negação de serviço."
    override val naabuPortsLabel: String =
        "Portas do naabu"
    override val naabuPortsHelper: String =
        "Portas e faixas separadas por vírgula, até 1000 no total. Ex.: 80,443,8000-8010"
    override val hostPortsLabel: String =
        "Portas abertas"
    override fun logToolOwnDns(tool: String): String =
        "[!] ${tool}: o servidor DNS escolhido nas Configurações não respondeu; o $tool vai usar os do sistema e os públicos dele"
    override fun logToolNotInstalled(tool: String): String =
        "[!] ${tool}: a ferramenta não está instalada. Etapa pulada."
    override fun logToolRunning(tool: String, command: String): String =
        "[*] Executando ${tool}: ${command}"
    override fun logToolError(tool: String, code: Int): String =
        "[-] ${tool} terminou com erro (code ${code})."
    override fun logToolFailed(tool: String, error: Any): String =
        "[-] Falha ao executar ${tool}: ${error}"
    override val logNaabuSkippedProfile: String =
        "[!] naabu pulado: ele não consegue enviar os cabeçalhos nem o User-Agent do perfil."
    override val logNaabuNone: String =
        "[*] naabu: nenhum endereço para varrer."
    override fun logNaabuAddressesSkipped(count: Int): String =
        "[*] naabu: $count endereço(s) de redes locais ou fora do escopo não serão varridos."
    override fun logNaabuStarting(count: Int): String =
        "[*] naabu: procurando portas abertas em $count endereço(s)…"
    override fun logNaabuDone(ports: Int, hosts: Int): String =
        "[+] naabu: $ports porta(s) aberta(s), em $hosts host(s)."
    override val logHttpxNone: String =
        "[*] httpx: nenhuma URL ativa."
    override fun logHttpxStarting(count: Int): String =
        "[*] httpx: visitando $count endereço(s)…"
    override fun logHttpxDone(count: Int, new: Int): String =
        "[+] httpx: $count responderam, $new em outras portas."
    override val logNucleiNone: String =
        "[*] nuclei: nenhuma URL ativa."
    override fun logNucleiTemplates(version: String): String =
        "[*] nuclei: baixando os templates $version…"
    override fun logNucleiTemplatesFailed(error: Any): String =
        "[-] nuclei: não foi possível preparar os templates: ${error}. Etapa pulada."
    override fun logNucleiStarting(count: Int): String =
        "[*] nuclei: testando $count URL(s). Pode demorar…"
    override fun logNucleiDone(count: Int): String =
        "[+] nuclei: $count achado(s)."
}
