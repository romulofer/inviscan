import 'dart:ffi';

/// Formato do asset publicado na release.
enum ArchiveType { tarGz, zip, raw }

/// Um asset específico para uma combinação plataforma+arquitetura.
class ToolAsset {
  const ToolAsset({
    required this.fileName,
    required this.type,
    required this.sha256,
    this.pathInArchive,
    this.repo,
    this.tag,
  });

  /// Nome do arquivo na release (usado para montar a URL de download).
  final String fileName;

  /// Como descompactar. [ArchiveType.raw] = o próprio asset já é o binário.
  final ArchiveType type;

  /// sha256 esperado do asset baixado (hex minúsculo, 64 chars).
  final String sha256;

  /// Caminho do binário dentro do arquivo. Nulo quando [type] é raw.
  final String? pathInArchive;

  /// Sobrescreve o `owner/name` do [ToolSpec]. Usado quando o asset é hospedado
  /// num repositório diferente do upstream (ex.: binários android compilados por
  /// nós e publicados no release do InviScan).
  final String? repo;

  /// Sobrescreve a tag do [ToolSpec]. Ver [repo].
  final String? tag;
}

/// Especificação de download de uma ferramenta, com versão fixada.
class ToolSpec {
  const ToolSpec({required this.repo, required this.tag, required this.assets});

  /// `owner/name` no GitHub.
  final String repo;

  /// Tag da release fixada (ex.: `v2.16.0`).
  final String tag;

  /// Asset por Abi. Abis ausentes = ferramenta indisponível naquela plataforma.
  final Map<Abi, ToolAsset> assets;

  ToolAsset? assetForAbi(Abi abi) => assets[abi];

  String downloadUrl(ToolAsset asset) {
    final r = asset.repo ?? repo;
    final t = asset.tag ?? tag;
    return 'https://github.com/$r/releases/download/$t/${asset.fileName}';
  }
}

/// Ferramentas sem suporte no Android. No Android as ferramentas são
/// empacotadas no APK (jniLibs), não baixadas; gowitness fica de fora por
/// depender de Chrome headless.
const Set<String> kAndroidUnsupportedTools = {'gowitness'};

/// Repositório que hospeda os binários android compilados por nós.
const String _androidHostRepo = 'romulofer/inviscan';

/// Tag do release do InviScan que hospeda os binários android.
const String _androidHostTag = 'v1.0.0';

/// Versões fixadas verificadas contra o GitHub em 2026-10-07 (desktop).
///
/// Atualizadas nesta data: ffuf v2.3.0 (sha256 conferido contra o
/// `checksums.txt` oficial) e gowitness 3.2.0. subfinder, assetfinder e
/// httprobe já estavam na última versão publicada.
///
/// O binário android do ffuf continua na v2.2.1: ele é compilado por nós
/// (`tool/build_android_tools.sh`) e publicado no release do InviScan, então só
/// muda quando for recompilado e republicado.
///
/// Notas de arquitetura:
/// - assetfinder v0.1.1 e httprobe v0.2 não publicam builds arm64; macOS arm64
///   usa o binário darwin amd64 (requer Rosetta em Apple Silicon) e linux arm64
///   fica sem asset.
/// - Nenhuma das ferramentas publica build android upstream. Os assets
///   `Abi.androidArm64` são compilados por nós (NDK, bionic PIE) e hospedados no
///   release do InviScan ([_androidHostRepo]@[_androidHostTag]). gowitness fica
///   de fora do android (depende de Chrome headless).
const Map<String, ToolSpec> kToolManifest = {
  'subfinder': ToolSpec(
    repo: 'projectdiscovery/subfinder',
    tag: 'v2.16.0',
    assets: {
      Abi.linuxX64: ToolAsset(
        fileName: 'subfinder_2.16.0_linux_amd64.zip',
        type: ArchiveType.zip,
        pathInArchive: 'subfinder',
        sha256:
            '1b7f9c608e9a5bd59e609a5e09710d63c5485e92d3d49dc2c16eb4fdbe10cb60',
      ),
      Abi.linuxArm64: ToolAsset(
        fileName: 'subfinder_2.16.0_linux_arm64.zip',
        type: ArchiveType.zip,
        pathInArchive: 'subfinder',
        sha256:
            'c81d49559c0f630177be9e347e502e7a3d474aacc6ff78291ffcb4964367d63d',
      ),
      Abi.macosX64: ToolAsset(
        fileName: 'subfinder_2.16.0_macOS_amd64.zip',
        type: ArchiveType.zip,
        pathInArchive: 'subfinder',
        sha256:
            '8300c4d98f75596b7e8460ba6f3322dfeda4674bc2bcbde14d61d098db260b50',
      ),
      Abi.macosArm64: ToolAsset(
        fileName: 'subfinder_2.16.0_macOS_arm64.zip',
        type: ArchiveType.zip,
        pathInArchive: 'subfinder',
        sha256:
            'af55827c9e6cdc530cca377ad459214ead16daf1b79d90e3dcefa387f644e057',
      ),
      Abi.windowsX64: ToolAsset(
        fileName: 'subfinder_2.16.0_windows_amd64.zip',
        type: ArchiveType.zip,
        pathInArchive: 'subfinder.exe',
        sha256:
            'ef760f0a064c22811100c75a61da35ba73d71398cb99ae85d32d0eed44496ab8',
      ),
      Abi.windowsArm64: ToolAsset(
        fileName: 'subfinder_2.16.0_windows_arm64.zip',
        type: ArchiveType.zip,
        pathInArchive: 'subfinder.exe',
        sha256:
            '442ab5a802953035767cddafc05a988df9625249e5695af9ee3a4d731c7ff60b',
      ),
      Abi.androidArm64: ToolAsset(
        fileName: 'subfinder-android-arm64',
        type: ArchiveType.raw,
        sha256:
            '5913e1dc07655bd03b8b169bea9a4da96086c8261d6b2c3e3b8a2edf33904145',
        repo: _androidHostRepo,
        tag: _androidHostTag,
      ),
    },
  ),
  'assetfinder': ToolSpec(
    repo: 'tomnomnom/assetfinder',
    tag: 'v0.1.1',
    assets: {
      Abi.linuxX64: ToolAsset(
        fileName: 'assetfinder-linux-amd64-0.1.1.tgz',
        type: ArchiveType.tarGz,
        pathInArchive: 'assetfinder',
        sha256:
            'a7c61fe7b8ac16b35b94c1967dfabe0a536efd04283a3764226b30ff75472b20',
      ),
      Abi.macosX64: ToolAsset(
        fileName: 'assetfinder-darwin-amd64-0.1.1.tgz',
        type: ArchiveType.tarGz,
        pathInArchive: 'assetfinder',
        sha256:
            '881279aa0edbd2983c2b8dc55e761afd871f19137e552c371adbc4624cf0effc',
      ),
      Abi.macosArm64: ToolAsset(
        fileName: 'assetfinder-darwin-amd64-0.1.1.tgz',
        type: ArchiveType.tarGz,
        pathInArchive: 'assetfinder',
        sha256:
            '881279aa0edbd2983c2b8dc55e761afd871f19137e552c371adbc4624cf0effc',
      ),
      Abi.windowsX64: ToolAsset(
        fileName: 'assetfinder-windows-amd64-0.1.1.zip',
        type: ArchiveType.zip,
        pathInArchive: 'assetfinder.exe',
        sha256:
            '39ce07c5e86995af83ddc36ed6bd4f7d2bf40497a85cc08ed8b94a6cad566cd3',
      ),
      Abi.androidArm64: ToolAsset(
        fileName: 'assetfinder-android-arm64',
        type: ArchiveType.raw,
        sha256:
            '75089f645ba46997c26e8ec7c95077565af8c1d42a7678255218d0f0472afa73',
        repo: _androidHostRepo,
        tag: _androidHostTag,
      ),
    },
  ),
  'ffuf': ToolSpec(
    repo: 'ffuf/ffuf',
    tag: 'v2.3.0',
    assets: {
      Abi.linuxX64: ToolAsset(
        fileName: 'ffuf_2.3.0_linux_amd64.tar.gz',
        type: ArchiveType.tarGz,
        pathInArchive: 'ffuf',
        sha256:
            'b2a3c725fcb9da175159682f54d6e9149f2905b00d84d155e7efc5d599975ceb',
      ),
      Abi.linuxArm64: ToolAsset(
        fileName: 'ffuf_2.3.0_linux_arm64.tar.gz',
        type: ArchiveType.tarGz,
        pathInArchive: 'ffuf',
        sha256:
            'e2d712615d53da797ee929006e41f2df5a7960a5353133db9c150ddaa22ae4e8',
      ),
      Abi.macosX64: ToolAsset(
        fileName: 'ffuf_2.3.0_macOS_amd64.tar.gz',
        type: ArchiveType.tarGz,
        pathInArchive: 'ffuf',
        sha256:
            'c1d1a0320b299d2c7f3a62163b336fe861954ea865bab13b9e80f128eb985997',
      ),
      Abi.macosArm64: ToolAsset(
        fileName: 'ffuf_2.3.0_macOS_arm64.tar.gz',
        type: ArchiveType.tarGz,
        pathInArchive: 'ffuf',
        sha256:
            '891e6358f7c72c951ce6fcef82a3736e91b34034e95edbd305505c9d31cfff13',
      ),
      Abi.windowsX64: ToolAsset(
        fileName: 'ffuf_2.3.0_windows_amd64.zip',
        type: ArchiveType.zip,
        pathInArchive: 'ffuf.exe',
        sha256:
            '091c8a22d0c7fbe07d343b3ae2c213dbd37b38a8a2ed40631fcd3128ea1764fb',
      ),
      Abi.windowsArm64: ToolAsset(
        fileName: 'ffuf_2.3.0_windows_arm64.zip',
        type: ArchiveType.zip,
        pathInArchive: 'ffuf.exe',
        sha256:
            '8b119b5ba25c8ac0a8c029fbf62f9e92ed3ec80d4ecb8275703892c8574ce15c',
      ),
      Abi.androidArm64: ToolAsset(
        fileName: 'ffuf-android-arm64',
        type: ArchiveType.raw,
        sha256:
            '870d5d247fe3a8d4422eaf7c9eada5399eb0a367a543f07464b7e24c5aeae3a8',
        repo: _androidHostRepo,
        tag: _androidHostTag,
      ),
    },
  ),
  'httprobe': ToolSpec(
    repo: 'tomnomnom/httprobe',
    tag: 'v0.2',
    assets: {
      Abi.linuxX64: ToolAsset(
        fileName: 'httprobe-linux-amd64-0.2.tgz',
        type: ArchiveType.tarGz,
        pathInArchive: 'httprobe',
        sha256:
            '4a43ae3cb355c698b811f4ddf1da117ad215984a1187997deb41f89a5c5fff40',
      ),
      Abi.macosX64: ToolAsset(
        fileName: 'httprobe-darwin-amd64-0.2.tgz',
        type: ArchiveType.tarGz,
        pathInArchive: 'httprobe',
        sha256:
            '316369f0d109aa086eb1a9c9ac4bf17e1a7e53118a5774eb88a2872b8946276a',
      ),
      Abi.macosArm64: ToolAsset(
        fileName: 'httprobe-darwin-amd64-0.2.tgz',
        type: ArchiveType.tarGz,
        pathInArchive: 'httprobe',
        sha256:
            '316369f0d109aa086eb1a9c9ac4bf17e1a7e53118a5774eb88a2872b8946276a',
      ),
      Abi.windowsX64: ToolAsset(
        fileName: 'httprobe-windows-amd64-0.2.zip',
        type: ArchiveType.zip,
        pathInArchive: 'httprobe.exe',
        sha256:
            'f16baf121e6ac00584eb740da2e8179590ca9beb8970c4e3374224405c6b5989',
      ),
      Abi.androidArm64: ToolAsset(
        fileName: 'httprobe-android-arm64',
        type: ArchiveType.raw,
        sha256:
            '5c7714b3b9c8e94a9bef8f979377191128257f822fc1c3ed0b7eddcd9d8bf24b',
        repo: _androidHostRepo,
        tag: _androidHostTag,
      ),
    },
  ),
  'gowitness': ToolSpec(
    repo: 'sensepost/gowitness',
    tag: '3.2.0',
    assets: {
      Abi.linuxX64: ToolAsset(
        fileName: 'gowitness-3.2.0-linux-amd64',
        type: ArchiveType.raw,
        sha256:
            'd315bf505691ea64a87f6231a757acfee0a94c024ab3531f35b3c52dad15895e',
      ),
      Abi.linuxArm64: ToolAsset(
        fileName: 'gowitness-3.2.0-linux-arm64',
        type: ArchiveType.raw,
        sha256:
            'bea4bc2b7935909267540ab75b23fe840aa0ac971dd743a7300ed967449addf3',
      ),
      Abi.macosX64: ToolAsset(
        fileName: 'gowitness-3.2.0-darwin-amd64',
        type: ArchiveType.raw,
        sha256:
            'd4112b293d708ad92a1a22eec8c8164d2f267cc59a77ce90a982715c46a2f8bc',
      ),
      Abi.macosArm64: ToolAsset(
        fileName: 'gowitness-3.2.0-darwin-arm64',
        type: ArchiveType.raw,
        sha256:
            '30122eaca82ef08ad325cc2230d4e41ba0304f391cda0f86f40748cba987de6f',
      ),
      Abi.windowsX64: ToolAsset(
        fileName: 'gowitness-3.2.0-windows-amd64.exe',
        type: ArchiveType.raw,
        sha256:
            '6aaa0cfedd255685824402bad07a295013919d4417af06431978214cd4402f4c',
      ),
      Abi.windowsArm64: ToolAsset(
        fileName: 'gowitness-3.2.0-windows-arm64.exe',
        type: ArchiveType.raw,
        sha256:
            'c0cc196fa7650c06250009160586b407e70ce3ff00d37edbba71cfa26758630a',
      ),
    },
  ),
};
