import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:path_provider_platform_interface/path_provider_platform_interface.dart';
import 'package:plugin_platform_interface/plugin_platform_interface.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'package:inviscan/l10n/app_localizations_pt.dart';
import 'package:inviscan/models/scan_preset.dart';
import 'package:inviscan/models/scan_stage.dart';
import 'package:inviscan/repositories/scan_history_repository.dart';
import 'package:inviscan/services/scan_service.dart';
import 'package:inviscan/services/tool_installer.dart';

class _MockPathProvider extends Fake
    with MockPlatformInterfaceMixin
    implements PathProviderPlatform {
  _MockPathProvider(this._path);
  final String _path;

  @override
  Future<String?> getApplicationDocumentsPath() async => _path;
}

/// Instalador que não toca a rede e registra o que foi pedido.
class _FakeInstaller extends ToolInstaller {
  Set<String>? requested;

  @override
  Future<List<String>> missing() async => [
    'subfinder',
    'assetfinder',
    'ffuf',
    'httprobe',
    'gowitness',
  ];

  @override
  Future<Map<String, Object>> installMissing({
    Set<String>? only,
    void Function(String tool, int received, int total)? onProgress,
  }) async {
    requested = only;
    return {};
  }
}

/// Runners falsos que registram quais etapas rodaram.
class _Recorder {
  final List<ScanStage> ran = [];
  int? httprobeConcurrency;
  bool httprobeCalled = false;

  StageRunners get runners => StageRunners(
    subfinder: ({
      required domain,
      required accumulator,
      required l10n,
      onLog,
    }) async {
      ran.add(ScanStage.subfinder);
      accumulator.add('a.$domain');
      return 1;
    },
    assetfinder: ({
      required domain,
      required accumulator,
      required l10n,
      onLog,
    }) async {
      ran.add(ScanStage.assetfinder);
      accumulator.add('b.$domain');
      return 1;
    },
    crtsh: ({
      required domain,
      required accumulator,
      required l10n,
      onLog,
    }) async {
      ran.add(ScanStage.crtsh);
      accumulator.add('dev.$domain');
      return 1;
    },
    ffuf: (domain, {required l10n, onLog}) async {
      ran.add(ScanStage.ffuf);
      return {'ffuf.$domain'};
    },
    httprobe: ({
      required subdomains,
      required l10n,
      concurrency,
      onLog,
      onStart,
      onProgress,
      onEnd,
    }) async {
      ran.add(ScanStage.httprobe);
      httprobeCalled = true;
      httprobeConcurrency = concurrency;
      return {for (final s in subdomains) 'https://$s'};
    },
    gowitness: ({
      required activeSubdomains,
      required scanDirectory,
      required l10n,
      onLog,
    }) async {
      ran.add(ScanStage.gowitness);
    },
  );
}

void main() {
  late Directory tempDir;
  final l10n = AppLocalizationsPt();

  setUp(() async {
    SharedPreferences.setMockInitialValues({});
    tempDir = await Directory.systemTemp.createTemp('inviscan_service_test_');
    PathProviderPlatform.instance = _MockPathProvider(tempDir.path);
  });

  tearDown(() => tempDir.delete(recursive: true));

  Future<(Set<String>, List<String>)> run(
    _Recorder rec,
    ScanPreset preset, {
    _FakeInstaller? installer,
  }) {
    return ScanService(
      runners: rec.runners,
      installer: installer ?? _FakeInstaller(),
    ).scanDomainWithProgress('example.com', l10n, preset: preset);
  }

  group('ScanService executa exatamente as etapas do preset', () {
    for (final preset in ScanPreset.builtIn) {
      test(preset.id, () async {
        final rec = _Recorder();
        await run(rec, preset);
        expect(rec.ran.toSet(), preset.stages);
        expect(rec.ran.length, preset.stages.length, reason: 'sem repetição');
      });
    }

    test('personalizado respeita as etapas escolhidas', () async {
      final rec = _Recorder();
      await run(rec, ScanPreset.custom({ScanStage.crtsh, ScanStage.ffuf}));
      expect(rec.ran.toSet(), {ScanStage.crtsh, ScanStage.ffuf});
    });
  });

  group('preset Passivo', () {
    test('não chama httprobe e devolve lista de ativos vazia', () async {
      final rec = _Recorder();
      final (all, active) = await run(rec, ScanPreset.passive);
      expect(rec.httprobeCalled, isFalse);
      expect(active, isEmpty);
      expect(all, isNotEmpty);
    });

    test('ainda identifica juicy targets entre os subdomínios', () async {
      final rec = _Recorder();
      final (_, _) = await run(rec, ScanPreset.passive);
      final dirs =
          Directory(
            '${tempDir.path}/inviscan',
          ).listSync().whereType<Directory>().toList();
      expect(dirs, hasLength(1));
      final juicy = File('${dirs.single.path}/juicy_targets.txt');
      expect(juicy.existsSync(), isTrue);
      expect(juicy.readAsStringSync(), contains('dev.example.com'));
    });
  });

  group('preset Discreto', () {
    test('repassa a concorrência baixa ao httprobe', () async {
      final rec = _Recorder();
      await run(rec, ScanPreset.discreet);
      expect(rec.httprobeConcurrency, 5);
    });

    test('Rápido usa a concorrência padrão', () async {
      final rec = _Recorder();
      await run(rec, ScanPreset.quick);
      expect(rec.httprobeConcurrency, isNull);
    });
  });

  group('instalação de ferramentas', () {
    test('baixa só as ferramentas das etapas habilitadas', () async {
      final installer = _FakeInstaller();
      await run(_Recorder(), ScanPreset.quick, installer: installer);
      expect(installer.requested, {'subfinder', 'assetfinder', 'httprobe'});
    });

    test('Passivo não baixa ffuf, httprobe nem gowitness', () async {
      final installer = _FakeInstaller();
      await run(_Recorder(), ScanPreset.passive, installer: installer);
      expect(installer.requested, {'subfinder', 'assetfinder'});
    });
  });

  group('histórico', () {
    test('grava o id do preset no registro', () async {
      await run(_Recorder(), ScanPreset.discreet);
      final all = await ScanHistoryRepository().getAll();
      expect(all, hasLength(1));
      expect(all.single.preset, 'discreet');
    });
  });
}
