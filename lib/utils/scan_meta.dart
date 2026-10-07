import '../models/program_profile.dart';
import '../models/scan_stage.dart';

/// Metadados gravados em `meta.json` na pasta do scan.
///
/// Registra o perfil usado só pelos **nomes** dos cabeçalhos: nenhum valor
/// (sensível ou não) é gravado.
Map<String, dynamic> buildScanMeta({
  required String domain,
  required String presetId,
  required DateTime startedAt,
  required DateTime finishedAt,
  required Set<ScanStage> stages,
  ProgramProfile? profile,
  bool usedProber = false,
  List<String> skippedStages = const [],
}) => {
  'domain': domain,
  'preset': presetId,
  'startedAt': startedAt.toIso8601String(),
  'finishedAt': finishedAt.toIso8601String(),
  'stages': [
    for (final s in ScanStage.values)
      if (stages.contains(s)) s.name,
  ],
  'skippedStages': skippedStages,
  'usedNativeProber': usedProber,
  'profile':
      profile == null
          ? null
          : {
            'id': profile.id,
            'name': profile.name,
            'platform': profile.platform.name,
            'headerNames': [
              for (final h in profile.headers)
                if (h.name.trim().isNotEmpty) h.name.trim(),
            ],
            'userAgentSet': profile.userAgent?.isNotEmpty ?? false,
            'applyHeadersToScreenshots': profile.applyHeadersToScreenshots,
            'rateLimit': profile.rateLimit.toJson(),
            'scope': profile.scope.toJson(),
          },
};
