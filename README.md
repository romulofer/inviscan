# InviScan 🔍

[![CI](https://github.com/romulofer/inviscan/actions/workflows/ci.yml/badge.svg)](https://github.com/romulofer/inviscan/actions/workflows/ci.yml)
[![Buy Me A Coffee](https://img.shields.io/badge/Buy%20Me%20A%20Coffee-legendaryredfox-FFDD00?logo=buymeacoffee&logoColor=black)](https://buymeacoffee.com/legendaryredfox)

🇧🇷 Português · [🇺🇸 English](#inviscan--english)

**InviScan descobre quais endereços (subdomínios) uma empresa tem na internet, sem você precisar saber usar o terminal.**

Você digita um domínio, clica em **Escanear** e recebe uma lista organizada do que foi encontrado: quais endereços estão no ar, como eles são por fora (screenshots) e quais parecem mais interessantes para investigar.

Foi feito para quem está começando em segurança, bug bounty ou pentest e não quer montar um monte de ferramentas de linha de comando antes de ver o primeiro resultado.

## O que é um subdomínio, e por que isso importa?

Uma empresa raramente tem só `empresa.com`. Ela costuma ter também `login.empresa.com`, `api.empresa.com`, `teste.empresa.com` e muitos outros. Cada um é um ponto de entrada possível, e os esquecidos (um servidor de testes, um painel antigo) costumam ser os mais frágeis. Mapear esses endereços é o primeiro passo de qualquer análise de segurança. Esse passo se chama **reconhecimento** (recon).

## ✅ O que o InviScan faz por você

- **Descobre subdomínios** combinando várias fontes de uma vez: `subfinder`, `assetfinder`, certificados públicos (`crt.sh`) e tentativa por lista de nomes (`ffuf`, com uma lista de mais de 114 mil nomes já inclusa).
- **Descobre o que está no ar**, filtrando os endereços que realmente respondem (`httprobe`).
- **Tira screenshots** dos sites encontrados (`gowitness`).
- **Destaca os "juicy targets"**: endereços com nomes que costumam merecer atenção, como `dev`, `staging`, `admin`, `login`, `jenkins` ou `backup`.
- **Mostra o progresso em tempo real**, com um log que você pode copiar ou salvar.
- **Guarda o histórico** dos seus scans e salva tudo em arquivos.
- **Instala as ferramentas sozinho** na primeira execução, com versões fixas e verificação de integridade (sha256). Você não precisa instalar Go nem mexer no PATH.
- Disponível em **português e inglês**.

## 📥 Instalação

Baixe o arquivo do seu sistema na [página de releases](https://github.com/romulofer/inviscan/releases/latest):

| Sistema | Arquivo |
|---|---|
| Windows | `InviScan-…-windows-x64.zip` (extraia e abra o executável) |
| macOS | `InviScan-…-macos.zip` (extraia e abra o app) |
| Linux (Debian, Ubuntu e derivados) | `inviscan_…_amd64.deb` ou `…_arm64.deb` |
| Linux (qualquer distro) | `InviScan-…-x86_64.AppImage` ou `…-aarch64.AppImage` |
| Android | `InviScan-…-android.apk` |

No Linux com AppImage, dê permissão de execução antes de abrir:

```bash
chmod +x InviScan-*.AppImage
./InviScan-*.AppImage
```

> Os arquivos de cada release têm checksums em `SHA256SUMS.txt`, caso você queira conferir a integridade do download.

## 🚀 Como usar

1. **Abra o InviScan** e digite o domínio no campo (por exemplo `example.com`). Pode colar com `https://`, que o app limpa para você.
2. **Escolha o tipo de scan** (veja a tabela abaixo). Se estiver na dúvida, deixe o **Rápido**.
3. **Clique em Escanear.** Se o tipo escolhido contata o alvo, o app pede que você confirme que tem autorização. Na primeira vez, o app também baixa as ferramentas necessárias. Isso leva alguns instantes e aparece no log.
4. **Acompanhe o log** enquanto cada etapa roda. Ao final, a tela de resultados abre sozinha.
5. **Leia os resultados**:
   - **Subdomínios encontrados**: tudo o que foi descoberto.
   - **Subdomínios ativos**: os que realmente respondem.
   - **Juicy Targets**: os que merecem olhar primeiro.
   - **Screenshots**: como cada site aparece por fora.
6. **Exporte** em JSON ou abra a pasta do scan para ver os arquivos.

Scans anteriores ficam na tela inicial, em *Scans anteriores*.

### Tipos de scan

| Tipo | O que faz | Contata o alvo? |
|---|---|---|
| **Passivo** | Só consulta fontes públicas (`subfinder`, `assetfinder`, `crt.sh`) | Não |
| **Rápido** (padrão) | Passivo, mais a verificação de quais endereços respondem | Sim, pouco |
| **Completo** | Rápido, mais tentativa de nomes (`ffuf`) e screenshots | Sim, bastante |
| **Discreto** | Como o Rápido, com poucas conexões simultâneas | Sim, pouco |
| **Personalizado** | Você escolhe as etapas | Depende |

O InviScan lembra o último tipo que você usou. O tema (claro, escuro ou do sistema) e o idioma ficam em ⚙️ Configurações.

## 🛡️ Programas de bug bounty (perfis)

Muitos programas pedem que você identifique seu tráfego com um **cabeçalho HTTP** (por exemplo `X-Bug-Bounty: seu-usuario`), respeite o **escopo** e limite a **taxa de requisições**. No ícone 🛡️ da tela inicial você cria um **perfil por programa**:

- **Cabeçalhos HTTP** e **User-Agent**, enviados nas requisições ao alvo. Há modelos para HackerOne e Bugcrowd, mas **o cabeçalho exigido varia por programa**: confirme sempre no brief.
- **Escopo**: `example.com`, `*.example.com`, IP ou CIDR, com lista de exclusão (fora do escopo sempre vence). Dá para colar uma lista ou um CSV. Domínio fora do escopo é barrado antes do scan, e subdomínios fora do escopo ficam listados mas não são testados.
- **Limites**: requisições por segundo e conexões simultâneas.
- Antes de iniciar, o app mostra **o que será aplicado** (só os nomes dos cabeçalhos, nunca os valores).

O que cada ferramenta faz com o perfil:

| Ferramenta | Cabeçalhos | Taxa |
|---|---|---|
| ffuf | Sim (`-H`) | Sim (`-rate`, `-t`) |
| Verificação de ativos | Sim, pelo prober nativo do InviScan (o httprobe não envia cabeçalhos) | Sim |
| gowitness | Sim, **sem os sensíveis**. O navegador envia a todos os recursos da página, inclusive de terceiros | Threads |
| subfinder, assetfinder, crt.sh | Não (consultas públicas, nunca recebem cabeçalhos) | subfinder `-rl` |
| nmap | Não se aplica | `--max-rate` |

**Valores sensíveis** (`Authorization`, `Cookie`, tokens): marque como "Sensível". Eles ficam só na memória da sessão, não vão para o disco, e precisam ser informados de novo ao reabrir o app. Redirecionamentos para outro host só são seguidos se o destino estiver no escopo, e nunca levam os cabeçalhos a terceiros. O `ffuf` é ignorado se o escopo não cobrir todos os subdomínios, porque ele testa nomes em massa.

## 📁 Onde ficam os resultados

Cada scan cria uma pasta com data e hora dentro de `inviscan`, na sua pasta de **Documentos**:

```
Documentos/inviscan/
└── [data-e-hora]/
    ├── subdominios_unicos.txt          # todos os subdomínios, sem repetição
    ├── subdominios_unicos_ativos.txt   # os que responderam
    ├── juicy_targets.txt               # os que merecem atenção
    └── gowitness/                      # screenshots
```

## ⚙️ Para quem quer ir além

Nada aqui é necessário para o primeiro scan. Quando estiver confortável, o ícone ⚙️ abre as configurações, onde você pode:

- Editar o comando de cada ferramenta (`ffuf`, `subfinder`, `assetfinder`, `gowitness`) e a URL do `crt.sh`.
- Usar os marcadores `DOMAIN` (o alvo) e `FUZZ` (onde entram os nomes da lista, só no `ffuf`).
- Restaurar o padrão a qualquer momento.
- Trocar a lista de nomes por outra sua.

Comando padrão do `ffuf`, como exemplo:

```bash
ffuf -w lib/wordlists/ffuf/wordlist.txt -u http://FUZZ.DOMAIN -mc 200 -of json -o /tmp/ffuf_output.json
```

## 🧠 Glossário rápido

| Termo | Significa |
|---|---|
| Recon | Reconhecimento: mapear o que existe antes de testar qualquer coisa |
| Subdomínio | Um endereço dentro de um domínio, como `api.empresa.com` |
| Bug bounty | Programas em que empresas pagam por falhas encontradas e reportadas |
| Passivo | Coleta em fontes públicas, sem enviar tráfego ao alvo |
| Fuzzing | Testar muitos nomes até achar os que existem |
| Wordlist | A lista de nomes usada no fuzzing |
| Juicy target | Alvo com nome que costuma indicar algo sensível ou esquecido |

## ⚠️ Aviso legal: leia antes de usar

Use o InviScan **somente em domínios seus ou em alvos que você tem autorização por escrito para testar** (por exemplo, programas de bug bounty cujas regras permitam o escopo). Parte das etapas, como o `ffuf` e o `httprobe`, **envia tráfego direto ao alvo**. Fazer isso sem permissão pode violar leis locais e internacionais.

A ferramenta é para fins educacionais e testes de segurança autorizados. Quem usa é responsável pelo que faz com ela.

## ℹ️ Limitações

- O InviScan **faz reconhecimento**. Ele não procura nem explora vulnerabilidades: ele mostra onde olhar.
- No Android, as ferramentas `subfinder`, `assetfinder`, `ffuf` e `httprobe` estão disponíveis. O `gowitness` (screenshots) não, porque depende de um Chrome headless.
- A qualidade do resultado depende das fontes públicas e da lista de nomes.

## 🛠️ Para desenvolvedores

Requisitos: Flutter SDK 3.7.2 ou superior.

```bash
git clone https://github.com/romulofer/inviscan.git
cd inviscan
flutter pub get
flutter run -d linux     # ou macos, windows, android
flutter test
```

Builds de release:

```bash
flutter build linux --release     # ou macos, windows
flutter build apk --release
```

As ferramentas externas são baixadas em runtime das releases com versão fixada e sha256 declarados em `lib/utils/tool_manifest.dart`. Se já estiverem no `PATH`, ou em uma pasta empacotada com o app, o InviScan usa essas.

Estrutura em camadas: `screens/ → viewmodels/ → services/ → repositories/ → models/`. Há um wrapper por ferramenta em `lib/services/scan/`.

## 🤝 Contribuindo

1. Faça um fork do projeto
2. Crie uma branch (`git checkout -b feature/minha-ideia`)
3. Faça commit das mudanças
4. Envie a branch e abra um Pull Request

Bugs e sugestões: [GitHub Issues](https://github.com/romulofer/inviscan/issues).

## 📄 Licença

MIT. Veja o arquivo [LICENSE](LICENSE).

---

# InviScan 🔍 (English)

**InviScan finds which addresses (subdomains) a company has on the internet, with no command line knowledge required.**

You type a domain, click **Scan** (*Escanear* in the pt-BR interface) and get an organized list of what was found: which addresses are live, what they look like from the outside (screenshots), and which ones look most worth investigating.

It is built for people starting out in security, bug bounty or pentesting who do not want to set up a pile of command line tools before seeing their first result.

## What is a subdomain, and why does it matter?

A company rarely has just `company.com`. It usually also has `login.company.com`, `api.company.com`, `test.company.com` and many more. Each one is a possible entry point, and the forgotten ones (a test server, an old dashboard) tend to be the weakest. Mapping these addresses is the first step of any security assessment. That step is called **reconnaissance** (recon).

## ✅ What InviScan does for you

- **Finds subdomains** by combining several sources at once: `subfinder`, `assetfinder`, public certificates (`crt.sh`) and name guessing (`ffuf`, with a bundled list of over 114,000 names).
- **Finds what is live**, filtering for addresses that actually respond (`httprobe`).
- **Takes screenshots** of the sites it finds (`gowitness`).
- **Highlights "juicy targets"**: addresses with names that usually deserve attention, such as `dev`, `staging`, `admin`, `login`, `jenkins` or `backup`.
- **Shows real-time progress**, with a log you can copy or save.
- **Keeps a history** of your scans and saves everything to files.
- **Installs the tools by itself** on first run, with pinned versions and integrity checks (sha256). You do not need to install Go or touch your PATH.
- Available in **Portuguese and English**.

## 📥 Installation

Download the file for your system from the [releases page](https://github.com/romulofer/inviscan/releases/latest):

| System | File |
|---|---|
| Windows | `InviScan-…-windows-x64.zip` (extract and run the executable) |
| macOS | `InviScan-…-macos.zip` (extract and open the app) |
| Linux (Debian, Ubuntu and derivatives) | `inviscan_…_amd64.deb` or `…_arm64.deb` |
| Linux (any distro) | `InviScan-…-x86_64.AppImage` or `…-aarch64.AppImage` |
| Android | `InviScan-…-android.apk` |

On Linux with an AppImage, make it executable first:

```bash
chmod +x InviScan-*.AppImage
./InviScan-*.AppImage
```

> Each release ships checksums in `SHA256SUMS.txt` so you can verify your download.

## 🚀 How to use

1. **Open InviScan** and type the domain in the field (for example `example.com`). You can paste it with `https://`, and the app cleans it up.
2. **Pick the scan type** (see the table below). If unsure, keep **Quick**.
3. **Click Scan.** If the chosen type contacts the target, the app asks you to confirm you have authorization. On the first run the app also downloads the tools it needs. This takes a few moments and shows in the log.
4. **Follow the log** while each step runs. When it finishes, the results screen opens by itself.
5. **Read the results**:
   - **Subdomains found**: everything that was discovered.
   - **Active subdomains**: the ones that actually respond.
   - **Juicy Targets**: the ones worth looking at first.
   - **Screenshots**: how each site looks from the outside.
6. **Export** to JSON or open the scan folder to see the files.

Previous scans stay on the home screen under *Previous scans*.

### Scan types

| Type | What it does | Contacts the target? |
|---|---|---|
| **Passive** | Only queries public sources (`subfinder`, `assetfinder`, `crt.sh`) | No |
| **Quick** (default) | Passive, plus a check of which addresses respond | Yes, lightly |
| **Complete** | Quick, plus name guessing (`ffuf`) and screenshots | Yes, heavily |
| **Discreet** | Like Quick, with few simultaneous connections | Yes, lightly |
| **Custom** | You choose the steps | Depends |

InviScan remembers the last type you used. Theme (light, dark or system) and language are in ⚙️ Settings.

## 🛡️ Bug bounty programs (profiles)

Many programs ask you to identify your traffic with an **HTTP header** (for example `X-Bug-Bounty: your-username`), respect the **scope** and limit the **request rate**. With the 🛡️ icon on the home screen you create a **profile per program**:

- **HTTP headers** and **User-Agent**, sent in requests to the target. There are templates for HackerOne and Bugcrowd, but **the required header varies by program**: always confirm it in the brief.
- **Scope**: `example.com`, `*.example.com`, IP or CIDR, with an exclusion list (out of scope always wins). You can paste a list or a CSV. A domain outside the scope is blocked before the scan, and out-of-scope subdomains stay listed but are not tested.
- **Limits**: requests per second and simultaneous connections.
- Before starting, the app shows **what will be applied** (header names only, never values).

What each tool does with the profile:

| Tool | Headers | Rate |
|---|---|---|
| ffuf | Yes (`-H`) | Yes (`-rate`, `-t`) |
| Liveness check | Yes, via InviScan's native prober (httprobe does not send headers) | Yes |
| gowitness | Yes, **without sensitive ones**. The browser sends them to every resource on the page, including third parties | Threads |
| subfinder, assetfinder, crt.sh | No (public queries never receive headers) | subfinder `-rl` |
| nmap | Not applicable | `--max-rate` |

**Sensitive values** (`Authorization`, `Cookie`, tokens): mark them as "Sensitive". They stay in session memory only, are not written to disk, and must be entered again when reopening the app. Redirects to another host are followed only if the destination is in scope, and never carry headers to third parties. `ffuf` is skipped if the scope does not cover every subdomain, because it tests names in bulk.

## 📁 Where results are saved

Each scan creates a timestamped folder inside `inviscan`, in your **Documents** folder:

```
Documents/inviscan/
└── [timestamp]/
    ├── subdominios_unicos.txt          # all subdomains, deduplicated
    ├── subdominios_unicos_ativos.txt   # the ones that responded
    ├── juicy_targets.txt               # the ones worth attention
    └── gowitness/                      # screenshots
```

## ⚙️ Going further

None of this is needed for your first scan. When you are comfortable, the ⚙️ icon opens settings, where you can:

- Edit each tool's command (`ffuf`, `subfinder`, `assetfinder`, `gowitness`) and the `crt.sh` URL.
- Use the `DOMAIN` (the target) and `FUZZ` (where wordlist names go, `ffuf` only) placeholders.
- Restore the defaults at any time.
- Swap the name list for your own.

Default `ffuf` command, as an example:

```bash
ffuf -w lib/wordlists/ffuf/wordlist.txt -u http://FUZZ.DOMAIN -mc 200 -of json -o /tmp/ffuf_output.json
```

## 🧠 Quick glossary

| Term | Meaning |
|---|---|
| Recon | Reconnaissance: mapping what exists before testing anything |
| Subdomain | An address inside a domain, like `api.company.com` |
| Bug bounty | Programs where companies pay for reported security flaws |
| Passive | Collecting from public sources without sending traffic to the target |
| Fuzzing | Trying many names until finding the ones that exist |
| Wordlist | The list of names used for fuzzing |
| Juicy target | A target whose name usually hints at something sensitive or forgotten |

## ⚠️ Legal notice: read before use

Use InviScan **only on domains you own or targets you have written authorization to test** (for example, bug bounty programs whose rules cover the scope). Some steps, such as `ffuf` and `httprobe`, **send traffic directly to the target**. Doing that without permission may break local and international law.

This tool is for educational purposes and authorized security testing. Users are responsible for what they do with it.

## ℹ️ Limitations

- InviScan **does reconnaissance**. It does not look for or exploit vulnerabilities: it shows you where to look.
- On Android, `subfinder`, `assetfinder`, `ffuf` and `httprobe` are available. `gowitness` (screenshots) is not, because it depends on headless Chrome.
- Result quality depends on public sources and on the name list.

## 🛠️ For developers

Requirements: Flutter SDK 3.7.2 or higher.

```bash
git clone https://github.com/romulofer/inviscan.git
cd inviscan
flutter pub get
flutter run -d linux     # or macos, windows, android
flutter test
```

Release builds:

```bash
flutter build linux --release     # or macos, windows
flutter build apk --release
```

External tools are downloaded at runtime from pinned releases, with sha256 declared in `lib/utils/tool_manifest.dart`. If they are already on your `PATH`, or in a folder bundled with the app, InviScan uses those.

Layered structure: `screens/ → viewmodels/ → services/ → repositories/ → models/`. There is one wrapper per tool in `lib/services/scan/`.

## 🤝 Contributing

1. Fork the project
2. Create a branch (`git checkout -b feature/my-idea`)
3. Commit your changes
4. Push the branch and open a Pull Request

Bugs and suggestions: [GitHub Issues](https://github.com/romulofer/inviscan/issues).

## 📄 License

MIT. See [LICENSE](LICENSE).
