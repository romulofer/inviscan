# Decisões dos spikes da Parte B (M1)

Registro das decisões que mudam ou refinam a spec [evolucao-v1.1.md](evolucao-v1.1.md).

## S1: cabeçalhos no gowitness

Verificado no binário **3.1.1** fixado no manifesto (sha256 conferido contra o `tool_manifest.dart`):

- `--chrome-header` (repetível, uma vez por cabeçalho)
- `--chrome-user-agent`
- `--threads`

**Limitação descoberta:** o cabeçalho extra é aplicado pelo Chrome a **todas** as requisições da página, inclusive recursos de terceiros (CDNs, analytics). O gowitness não permite restringir ao host do alvo. Isso conflita com F3-RF7 (nunca enviar cabeçalhos a terceiros).

**Decisão:**

1. Cabeçalhos **sensíveis** (`Authorization`, `Cookie`, etc.) **nunca** são passados ao gowitness.
2. Cabeçalhos de identificação (por exemplo `X-Bug-Bounty: handle`) são passados, e a interface avisa: "o navegador do gowitness envia este cabeçalho a todos os recursos da página, inclusive de terceiros".
3. O perfil tem a opção "Aplicar cabeçalhos nos screenshots" (padrão ligada). Desligada, o gowitness roda sem cabeçalhos.

## S3: armazenamento seguro

`flutter_secure_storage` exigiria `libsecret` e um serviço de chaveiro no Linux, o que afeta o build do release, os pacotes `.deb` e o AppImage, e falha em sessões sem chaveiro.

**Decisão para a v1:** valores sensíveis **não são persistidos**. Ficam só em memória durante a sessão e o app pede de novo ao reabrir. Cabeçalhos de identificação (não sensíveis) são salvos normalmente. A persistência fica atrás da interface `SecretStore`, para trocar por armazenamento seguro depois sem mudar o resto.

## S4: HttpClient do Dart

- Redirecionamentos são tratados manualmente (`followRedirects = false`), com limite de 5, para controlar o que acompanha cada salto.
- Certificado inválido é aceito apenas no prober, e o resultado marca `tlsInvalido`.
- O corpo é lido até 64 KB e a conexão é encerrada em seguida.

## S6: importação de escopo

Formatos de exportação variam por plataforma e mudam. O importador é tolerante: uma entrada por linha, ou CSV (coluna `identifier`, `asset` ou a primeira), ignora linhas vazias e comentários (`#`), e mostra uma prévia antes de salvar. Não há formato específico de plataforma.

## Pendentes

- S2 (CNAME em Dart) e S5 (base de assinaturas de takeover) pertencem ao M4.
