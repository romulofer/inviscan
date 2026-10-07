import 'dart:io';

import 'package:intl/intl.dart';
import 'package:path/path.dart' as p;
import 'package:path_provider/path_provider.dart';

import '../l10n/app_localizations.dart';

Future<Directory> saveResults(
  Set<String> unique,
  Set<String> active, {
  required AppLocalizations l10n,
  void Function(String log)? onLog,
}) async {
  // Pasta Documentos do usuário, resolvida pelo path_provider em todas as
  // plataformas.
  final docsDir = await getApplicationDocumentsDirectory();
  final baseDir = Directory(p.join(docsDir.path, 'inviscan'));

  if (!await baseDir.exists()) {
    await baseDir.create(recursive: true);
    onLog?.call(l10n.logBaseDirCreated(baseDir.path));
  }

  final timestamp = DateFormat('ddMMyyyy_HHmmss').format(DateTime.now());
  final scanDir = Directory(p.join(baseDir.path, timestamp));
  await scanDir.create(recursive: true);
  onLog?.call(l10n.logScanDirCreated(scanDir.path));

  final uniquePath = p.join(scanDir.path, 'subdominios_unicos.txt');
  await File(uniquePath).writeAsString(unique.join('\n'));
  onLog?.call(l10n.logUniqueSaved(uniquePath));

  final activePath = p.join(scanDir.path, 'subdominios_unicos_ativos.txt');
  await File(activePath).writeAsString(active.join('\n'));
  onLog?.call(l10n.logActiveSaved(activePath));

  return scanDir;
}
