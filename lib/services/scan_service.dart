import 'dart:convert';
import 'dart:io';
import 'package:path/path.dart' as p;
import 'package:uuid/uuid.dart';
import '../l10n/app_localizations.dart';
import '../repositories/scan_history_repository.dart';
import '../models/program_profile.dart';
import '../models/scan_preset.dart';
import '../models/scan_record.dart';
import '../models/scan_stage.dart';
import '../utils/input_validation.dart';
import '../utils/juicy_targets.dart';
import '../utils/profile_args.dart';
import '../utils/redaction.dart';
import '../utils/scan_meta.dart';
import '../utils/scope_matcher.dart';
import '../utils/save_results.dart';
import 'scan/assetfinder_scan.dart';
import 'scan/crtsh_scan.dart';
import 'scan/ffuf_scan.dart';
import 'scan/gowitness_scan.dart';
import 'scan/httprobe_scan.dart';
import 'probe/http_prober.dart';
import 'scan/subfinder_scan.dart';
import 'tool_installer.dart';

/// Executa o prober nativo. Injetável para teste.
typedef ProberRunner =
    Future<List<ProbeResult>> Function(
      Iterable<String> hosts, {
      required List<HttpHeader> headers,
      String? userAgent,
      ScopeMatcher? scope,
      required int concurrency,
      int? requestsPerSecond,
      void Function(int done, int total)? onProgress,
    });

Future<List<ProbeResult>> _defaultProber(
  Iterable<String> hosts, {
  required List<HttpHeader> headers,
  String? userAgent,
  ScopeMatcher? scope,
  required int concurrency,
  int? requestsPerSecond,
  void Function(int done, int total)? onProgress,
}) => HttpProber(
  headers: headers,
  userAgent: userAgent,
  scope: scope,
  concurrency: concurrency,
  requestsPerSecond: requestsPerSecond,
).probe(hosts, onProgress: onProgress);

/// Funções que executam cada etapa. Injetáveis para testar o encadeamento sem
/// rodar as ferramentas reais.
class StageRunners {
  const StageRunners({
    this.subfinder = runSubfinder,
    this.assetfinder = runAssetfinder,
    this.crtsh = runCrtsh,
    this.ffuf = runFfufSubdomainScan,
    this.httprobe = runHttprobe,
    this.prober = _defaultProber,
    this.gowitness = runGowitness,
  });

  final Future<int> Function({
    required String domain,
    required Set<String> accumulator,
    required AppLocalizations l10n,
    ToolExtras extras,
    void Function(String log)? onLog,
  })
  subfinder;

  /// assetfinder e crt.sh só consultam fontes públicas: não recebem cabeçalhos
  /// do perfil.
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
    ToolExtras extras,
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

  final ProberRunner prober;

  final Future<void> Function({
    required List<String> activeSubdomains,
    required Directory scanDirectory,
    required AppLocalizations l10n,
    ToolExtras extras,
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
    ProgramProfile? profile,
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

    // Escopo do programa: bloqueia o scan se o domínio está fora dele.
    final scope =
        (profile == null || profile.scope.isEmpty)
            ? null
            : ScopeMatcher(
              include: profile.scope.include,
              exclude: profile.scope.exclude,
            );
    if (scope != null && !scope.allowsScanOf(baseDomain)) {
      onLog?.call(l10n.logScopeBlocked(baseDomain, profile!.name));
      return (allSubdomains, activeList);
    }

    final stages = {...preset.stages};
    final skipped = <String>[];

    // ffuf testa nomes em massa e não dá para filtrar as requisições uma a
    // uma. Com escopo que não cobre todos os subdomínios, não roda.
    if (stages.contains(ScanStage.ffuf) &&
        scope != null &&
        !scope.coversAllSubdomainsOf(baseDomain)) {
      stages.remove(ScanStage.ffuf);
      skipped.add(ScanStage.ffuf.name);
      onLog?.call(l10n.logFfufSkippedScope(baseDomain));
    }

    // Prober nativo: único que envia cabeçalhos e limita a taxa (o httprobe
    // não suporta nenhum dos dois).
    final rps = profile?.rateLimit.requestsPerSecond;
    final useProber =
        stages.contains(ScanStage.httprobe) &&
        profile != null &&
        (profile.hasHeaders || (rps != null && rps > 0));

    if (profile != null) {
      final names = [
        for (final h in profile.headers)
          if (h.name.trim().isNotEmpty) h.name.trim(),
        if (profile.userAgent?.isNotEmpty ?? false) 'User-Agent',
      ];
      onLog?.call(
        l10n.logProfileApplied(
          profile.name,
          names.isEmpty ? l10n.logNone : names.join(', '),
        ),
      );
      for (final h in profile.headers) {
        if (h.sensitive && h.value.trim().isEmpty && h.name.trim().isNotEmpty) {
          onLog?.call(l10n.logMissingSecret(h.name.trim()));
        }
      }
      if (stages.contains(ScanStage.gowitness) &&
          (headersFor(profile, HeaderTarget.gowitness).isNotEmpty ||
              userAgentFor(profile, HeaderTarget.gowitness) != null)) {
        onLog?.call(l10n.logScreenshotHeadersNote);
      }
    }

    // Garante que os binários existam antes de rodar. Baixa os faltantes das
    // releases fixadas, reportando progresso no log da UI.
    final neededTools = {
      for (final s in stages)
        if (s.tool != null && !(s == ScanStage.httprobe && useProber)) s.tool!,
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

    // Argumentos extras do perfil, com os segredos para mascarar no log.
    ToolExtras extrasFor(List<String> args) => ToolExtras(
      args: args,
      secrets: profile == null ? const [] : secretValues(profile.headers),
    );

    // Subfinder
    if (stages.contains(ScanStage.subfinder)) {
      final subfinderCount = await _runners.subfinder(
        domain: baseDomain,
        accumulator: allSubdomains,
        l10n: l10n,
        extras:
            profile == null
                ? ToolExtras.none
                : extrasFor(subfinderProfileArgs(profile)),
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
        extras:
            profile == null
                ? ToolExtras.none
                : extrasFor(ffufProfileArgs(profile)),
        onLog: onLog,
      );
      allSubdomains.addAll(ffufSubdomains);
      onLog?.call(l10n.logFfufAdded(ffufSubdomains.length));
    }

    // Etapas ativas só tocam hosts dentro do escopo.
    final inScope =
        scope == null
            ? allSubdomains.toList()
            : scope.filterInScope(allSubdomains);
    final outOfScope =
        scope == null
            ? const <String>[]
            : [
              for (final h in allSubdomains)
                if (!scope.isInScope(h)) h,
            ];
    if (outOfScope.isNotEmpty) {
      onLog?.call(l10n.logOutOfScope(outOfScope.length));
    }

    // Verificação de ativos
    List<ProbeResult> probeResults = const [];
    if (stages.contains(ScanStage.httprobe)) {
      if (useProber) {
        final p = profile;
        onLog?.call(l10n.logProberStarting(inScope.length));
        onHttprobeStart?.call();
        probeResults = await _runners.prober(
          inScope,
          headers: headersFor(p, HeaderTarget.prober),
          userAgent: userAgentFor(p, HeaderTarget.prober),
          scope: scope,
          concurrency: p.rateLimit.concurrency ?? 20,
          requestsPerSecond: rps,
          onProgress: onHttprobeProgress,
        );
        onHttprobeEnd?.call();
        final urls = {for (final r in probeResults) r.url};
        activeList.addAll(urls);
        onLog?.call(l10n.logProberFound(urls.length));
      } else {
        final active = await _runners.httprobe(
          subdomains: inScope.toSet(),
          l10n: l10n,
          concurrency:
              profile?.rateLimit.concurrency ?? preset.httprobeConcurrency,
          onLog: onLog,
          onStart: onHttprobeStart,
          onProgress: onHttprobeProgress,
          onEnd: onHttprobeEnd,
        );
        activeList.addAll(active);
      }
    }

    onLog?.call(l10n.logTotalUnique(allSubdomains.length));

    // Save results to disk.
    final scanDir = await saveResults(
      allSubdomains,
      activeList.toSet(),
      l10n: l10n,
      onLog: onLog,
    );

    if (outOfScope.isNotEmpty) {
      await File(
        p.join(scanDir.path, 'fora_do_escopo.txt'),
      ).writeAsString(outOfScope.join('\n'));
    }
    if (probeResults.isNotEmpty) {
      await File(p.join(scanDir.path, 'probe.json')).writeAsString(
        const JsonEncoder.withIndent(
          '  ',
        ).convert([for (final r in probeResults) r.toJson()]),
      );
    }

    // Identify and persist juicy targets. Sem verificação de ativos (preset
    // Passivo), analisa os subdomínios descobertos dentro do escopo.
    final juicyTargets = identifyJuicyTargets(
      stages.contains(ScanStage.httprobe) ? activeList : (inScope..sort()),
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
        extras:
            profile == null
                ? ToolExtras.none
                : extrasFor(gowitnessProfileArgs(profile)),
        onLog: onLog,
      );
    }

    final finishedAt = DateTime.now();
    try {
      await File(p.join(scanDir.path, 'meta.json')).writeAsString(
        const JsonEncoder.withIndent('  ').convert(
          buildScanMeta(
            domain: baseDomain,
            presetId: preset.id,
            startedAt: startedAt,
            finishedAt: finishedAt,
            stages: stages,
            profile: profile,
            usedProber: useProber,
            skippedStages: skipped,
          ),
        ),
      );
    } catch (_) {
      // Metadados são informativos; falhar aqui não invalida o scan.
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
          finishedAt: finishedAt,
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
