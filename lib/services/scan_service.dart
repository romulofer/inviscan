import 'dart:io';
import 'package:path/path.dart' as p;
import 'package:uuid/uuid.dart';
import '../l10n/app_localizations.dart';
import '../repositories/scan_history_repository.dart';
import '../models/scan_preset.dart';
import '../models/scan_record.dart';
import '../models/scan_stage.dart';
import '../utils/input_validation.dart';
import '../utils/juicy_targets.dart';
import '../utils/save_results.dart';
import 'scan/assetfinder_scan.dart';
import 'scan/crtsh_scan.dart';
import 'scan/ffuf_scan.dart';
import 'scan/gowitness_scan.dart';
import 'scan/httprobe_scan.dart';
import 'scan/subfinder_scan.dart';
import 'tool_installer.dart';

/// Funções que executam cada etapa. Injetáveis para testar o encadeamento sem
/// rodar as ferramentas reais.
class StageRunners {
  const StageRunners({
    this.subfinder = runSubfinder,
    this.assetfinder = runAssetfinder,
    this.crtsh = runCrtsh,
    this.ffuf = runFfufSubdomainScan,
    this.httprobe = runHttprobe,
    this.gowitness = runGowitness,
  });

  final Future<int> Function({
    required String domain,
    required Set<String> accumulator,
    required AppLocalizations l10n,
    void Function(String log)? onLog,
  })
  subfinder;

  final Future<int> Function({
    required String domain,
    required Set<String> accumulator,
    required AppLocalizations l10n,
    void Function(String log)? onLog,
  })
  assetfinder;

  final Future<int> Function({
    required String domain,
    required Set<String> accumulator,
    required AppLocalizations l10n,
    void Function(String log)? onLog,
  })
  crtsh;

  final Future<Set<String>> Function(
    String domain, {
    required AppLocalizations l10n,
    void Function(String log)? onLog,
  })
  ffuf;

  final Future<Set<String>> Function({
    required Set<String> subdomains,
    required AppLocalizations l10n,
    int? concurrency,
    void Function(String log)? onLog,
    void Function()? onStart,
    void Function(int current, int total)? onProgress,
    void Function()? onEnd,
  })
  httprobe;

  final Future<void> Function({
    required List<String> activeSubdomains,
    required Directory scanDirectory,
    required AppLocalizations l10n,
    void Function(String log)? onLog,
  })
  gowitness;
}

class ScanService {
  ScanService({
    StageRunners runners = const StageRunners(),
    ToolInstaller? installer,
  }) : _runners = runners,
       _installer = installer ?? ToolInstaller();

  final StageRunners _runners;
  final ToolInstaller _installer;

  Future<(Set<String>, List<String>)> scanDomainWithProgress(
    String domain,
    AppLocalizations l10n, {
    ScanPreset preset = ScanPreset.complete,
    void Function(String log)? onLog,
    void Function()? onHttprobeStart,
    void Function(int current, int total)? onHttprobeProgress,
    void Function()? onHttprobeEnd,
  }) async {
    final Set<String> allSubdomains = {};
    final List<String> activeList = [];
    final startedAt = DateTime.now();

    // Valida e normaliza. Rejeita espaços, aspas e metacaracteres que
    // permitiriam injeção de argumento no comando do ffuf (DOMAIN é
    // interpolado numa string de comando e depois tokenizado por espaço).
    final baseDomain = validateAndNormalizeDomain(domain);

    // Garante que os binários existam antes de rodar. Baixa os faltantes das
    // releases fixadas, reportando progresso no log da UI.
    final stages = preset.stages;
    final neededTools = {
      for (final s in stages)
        if (s.tool != null) s.tool!,
    };
    final installer = _installer;
    final missing =
        (await installer.missing()).where(neededTools.contains).toList();
    if (missing.isNotEmpty) {
      onLog?.call(l10n.logDownloadingTools(missing.join(', ')));
      final errors = await installer.installMissing(
        only: missing.toSet(),
        onProgress: (tool, received, total) {
          if (total > 0 && received == total) {
            onLog?.call(l10n.logToolDownloaded(tool));
          }
        },
      );
      for (final entry in errors.entries) {
        onLog?.call(l10n.logToolDownloadFailed(entry.key, entry.value));
      }
    }

    // Subfinder
    if (stages.contains(ScanStage.subfinder)) {
      final subfinderCount = await _runners.subfinder(
        domain: baseDomain,
        accumulator: allSubdomains,
        l10n: l10n,
        onLog: onLog,
      );
      onLog?.call(l10n.logSubfinderFound(subfinderCount));
    }

    // Assetfinder
    if (stages.contains(ScanStage.assetfinder)) {
      final assetfinderCount = await _runners.assetfinder(
        domain: baseDomain,
        accumulator: allSubdomains,
        l10n: l10n,
        onLog: onLog,
      );
      onLog?.call(l10n.logAssetfinderFound(assetfinderCount));
    }

    // crt.sh
    if (stages.contains(ScanStage.crtsh)) {
      await _runners.crtsh(
        domain: baseDomain,
        accumulator: allSubdomains,
        l10n: l10n,
        onLog: onLog,
      );
    }

    // FFUF
    if (stages.contains(ScanStage.ffuf)) {
      final ffufSubdomains = await _runners.ffuf(
        baseDomain,
        l10n: l10n,
        onLog: onLog,
      );
      allSubdomains.addAll(ffufSubdomains);
      onLog?.call(l10n.logFfufAdded(ffufSubdomains.length));
    }

    // httprobe
    if (stages.contains(ScanStage.httprobe)) {
      final active = await _runners.httprobe(
        subdomains: allSubdomains,
        l10n: l10n,
        concurrency: preset.httprobeConcurrency,
        onLog: onLog,
        onStart: onHttprobeStart,
        onProgress: onHttprobeProgress,
        onEnd: onHttprobeEnd,
      );
      activeList.addAll(active);
    }

    onLog?.call(l10n.logTotalUnique(allSubdomains.length));

    // Save results to disk.
    final scanDir = await saveResults(
      allSubdomains,
      activeList.toSet(),
      l10n: l10n,
      onLog: onLog,
    );

    // Identify and persist juicy targets. Sem verificação de ativos (preset
    // Passivo), analisa todos os subdomínios descobertos.
    final juicyTargets = identifyJuicyTargets(
      stages.contains(ScanStage.httprobe)
          ? activeList
          : (allSubdomains.toList()..sort()),
    );
    if (juicyTargets.isNotEmpty) {
      try {
        final juicyFile = File(p.join(scanDir.path, 'juicy_targets.txt'));
        await juicyFile.writeAsString(juicyTargets.join('\n'));
        onLog?.call(l10n.logJuicySaved(juicyFile.path));
      } catch (e) {
        onLog?.call(l10n.logJuicySaveFailed(e));
      }
    }

    // gowitness
    final ranGowitness =
        stages.contains(ScanStage.gowitness) && activeList.isNotEmpty;
    if (ranGowitness) {
      await _runners.gowitness(
        activeSubdomains: activeList,
        scanDirectory: scanDir,
        l10n: l10n,
        onLog: onLog,
      );
    }

    const divider =
        '-----------------------------------------------------------';
    onLog?.call(divider);
    onLog?.call(l10n.logSummaryHeader);
    onLog?.call(divider);
    onLog?.call(l10n.logSummaryUnique(allSubdomains.length));
    onLog?.call(l10n.logSummaryActive(activeList.length));
    onLog?.call(l10n.logSummaryJuicy(juicyTargets.length));
    onLog?.call(l10n.logSummaryScreenshots(ranGowitness ? l10n.yes : l10n.no));
    onLog?.call(l10n.logSummaryDir(scanDir.path));
    onLog?.call(divider);

    try {
      final repo = ScanHistoryRepository();
      await repo.append(
        ScanRecord(
          id: const Uuid().v4(),
          domain: baseDomain,
          startedAt: startedAt,
          finishedAt: DateTime.now(),
          subdomainsFound: allSubdomains.length,
          status: 'success',
          outputDir: scanDir.path,
          preset: preset.id,
        ),
      );
      onLog?.call(l10n.logHistoryUpdated);
    } catch (e) {
      onLog?.call(l10n.logHistoryFailed(e));
    }

    return (allSubdomains, activeList);
  }
}
