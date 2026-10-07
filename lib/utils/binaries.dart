import 'dart:io';

import 'package:path/path.dart' as p;

String _platformDir() {
  if (Platform.isWindows) return 'windows';
  if (Platform.isMacOS) return 'macos';
  return 'linux';
}

String _ext() => Platform.isWindows ? '.exe' : '';

/// Diretório dos binários baixados em runtime. Resolvido de forma assíncrona no
/// startup (ver `main`) e injetado aqui porque [binPath] é síncrono.
String? _downloadedBinDir;

/// Define o diretório dos binários baixados. `null` limpa (usado em testes).
void setDownloadedBinDir(String? path) => _downloadedBinDir = path;

/// `nativeLibraryDir` do app Android, onde as ferramentas são empacotadas como
/// `lib<tool>.so` (jniLibs). É o único local executável no Android 10+ — storage
/// gravável do app tem `noexec`. Injetado no startup via MethodChannel.
String? _androidNativeLibDir;

/// Define o `nativeLibraryDir` do Android. `null` limpa (usado em testes).
void setAndroidNativeLibDir(String? path) => _androidNativeLibDir = path;

/// Caminho da ferramenta empacotada como `lib<baseName>.so` no
/// `nativeLibraryDir`, ou `null` se não existir / fora do Android.
String? androidBundledPath(String baseName) {
  final dir = _androidNativeLibDir;
  if (dir == null) return null;
  final f = File(p.join(dir, 'lib$baseName.so'));
  return f.existsSync() ? f.path : null;
}

/// Caminho do executável de [baseName]. Ordem: nativeLibraryDir (Android),
/// binário baixado em runtime, binário empacotado e, por fim, o nome simples
/// para o sistema resolver pelo PATH.
String binPath(String baseName) {
  // Scripts keep their own extension; executables get the platform suffix.
  final hasOwnExt =
      baseName.endsWith('.sh') ||
      baseName.endsWith('.bat') ||
      baseName.endsWith('.py');
  final fileName = hasOwnExt ? baseName : '$baseName${_ext()}';

  // Android: só executa a partir do nativeLibraryDir (lib<tool>.so).
  if (Platform.isAndroid) {
    final bundled = androidBundledPath(baseName);
    if (bundled != null) return bundled;
  }

  // Prioridade máxima: binário baixado em runtime para a plataforma+arch atual.
  final downloadedDir = _downloadedBinDir;
  if (downloadedDir != null) {
    final downloaded = File(p.join(downloadedDir, fileName));
    if (downloaded.existsSync()) return downloaded.path;
  }

  // Depois, o binário empacotado ao lado do executável (distribuição portátil).
  final executableDir = File(Platform.resolvedExecutable).parent.path;
  final bundledInExecDir = File(
    p.join(executableDir, 'binaries', _platformDir(), fileName),
  );
  if (bundledInExecDir.existsSync()) return bundledInExecDir.path;

  // Depois, relativo ao diretório de trabalho (execução em desenvolvimento).
  final bundledInCwd = File(
    p.join(Directory.current.path, 'binaries', _platformDir(), fileName),
  );
  if (bundledInCwd.existsSync()) return bundledInCwd.path;

  // Por último, o nome simples: o sistema resolve pelo PATH.
  return hasOwnExt ? baseName : '$baseName${_ext()}';
}
