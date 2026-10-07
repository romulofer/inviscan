import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:path_provider_platform_interface/path_provider_platform_interface.dart';
import 'package:plugin_platform_interface/plugin_platform_interface.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'package:inviscan/l10n/app_localizations_pt.dart';
import 'package:inviscan/models/program_profile.dart';
import 'package:inviscan/models/scan_preset.dart';
import 'package:inviscan/models/scan_stage.dart';
import 'package:inviscan/repositories/scan_history_repository.dart';
import 'package:inviscan/services/probe/http_prober.dart';
import 'package:inviscan/services/scan_service.dart';
import 'package:inviscan/services/tool_installer.dart';
import 'package:inviscan/utils/profile_args.dart';
import 'package:inviscan/utils/scope_matcher.dart';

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

/// Runners falsos que registram quais etapas rodaram e com quais argumentos.
class _Recorder {
  final List<ScanStage> ran = [];
  int? httprobeConcurrency;
  bool httprobeCalled = false;
  bool proberCalled = false;
  List<String> subfinderArgs = [];
  List<String> ffufArgs = [];
  List<String> gowitnessArgs = [];
  List<String> gowitnessTargets = [];
  List<String> proberHosts = [];
  List<HttpHeader> proberHeaders = [];
  String? proberUserAgent;
  int? proberRps;
  int? proberConcurrency;
  ScopeMatcher? proberScope;

  /// Subdomínios que o subfinder "descobre".
  Set<String> discovered = {};

  StageRunners get runners => StageRunners(
    subfinder: ({
      required domain,
      required accumulator,
      required l10n,
      extras = ToolExtras.none,
      onLog,
    }) async {
      ran.add(ScanStage.subfinder);
      subfinderArgs = extras.args;
      accumulator.add('a.$domain');
      accumulator.addAll(discovered);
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
    ffuf: (domain, {required l10n, extras = ToolExtras.none, onLog}) async {
      ran.add(ScanStage.ffuf);
      ffufArgs = extras.args;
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
    prober: (
      hosts, {
      required headers,
      userAgent,
      scope,
      required concurrency,
      requestsPerSecond,
      onProgress,
    }) async {
      ran.add(ScanStage.httprobe);
      proberCalled = true;
      proberHosts = hosts.toList();
      proberHeaders = headers;
      proberUserAgent = userAgent;
      proberScope = scope;
      proberConcurrency = concurrency;
      proberRps = requestsPerSecond;
      return [
        for (final h in hosts)
          ProbeResult(
            host: h,
            url: 'https://$h',
            statusCode: 200,
            finalUrl: 'https://$h/',
            title: 'T $h',
          ),
      ];
    },
    gowitness: ({
      required activeSubdomains,
      required scanDirectory,
      required l10n,
      extras = ToolExtras.none,
      onLog,
    }) async {
      ran.add(ScanStage.gowitness);
      gowitnessArgs = extras.args;
      gowitnessTargets = activeSubdomains;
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

  final logs = <String>[];

  Future<(Set<String>, List<String>)> run(
    _Recorder rec,
    ScanPreset preset, {
    _FakeInstaller? installer,
    ProgramProfile? profile,
    String domain = 'example.com',
  }) {
    logs.clear();
    return ScanService(
      runners: rec.runners,
      installer: installer ?? _FakeInstaller(),
    ).scanDomainWithProgress(
      domain,
      l10n,
      preset: preset,
      profile: profile,
      onLog: logs.add,
    );
  }

  Directory scanDir() =>
      Directory(
        '${tempDir.path}/inviscan',
      ).listSync().whereType<Directory>().single;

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

  group('perfil de programa: cabeçalhos', () {
    const idHeader = HttpHeader(name: 'X-Bug-Bounty', value: 'meuhandle');
    const authHeader = HttpHeader(
      name: 'Authorization',
      value: 'Bearer SEGREDO-XYZ',
      sensitive: true,
    );
    ProgramProfile perfil({
      List<HttpHeader> headers = const [idHeader, authHeader],
      RateLimit rate = const RateLimit(),
      ScopeRules scope = const ScopeRules(),
      String? ua,
      bool screenshots = true,
    }) => ProgramProfile(
      id: 'p1',
      name: 'Programa X',
      headers: headers,
      userAgent: ua,
      scope: scope,
      rateLimit: rate,
      applyHeadersToScreenshots: screenshots,
    );

    test('com cabeçalhos, usa o prober nativo e NÃO o httprobe', () async {
      final rec = _Recorder();
      await run(rec, ScanPreset.quick, profile: perfil());
      expect(rec.proberCalled, isTrue);
      expect(rec.httprobeCalled, isFalse);
      expect(rec.proberHeaders, [idHeader, authHeader]);
    });

    test('sem perfil, continua usando o httprobe', () async {
      final rec = _Recorder();
      await run(rec, ScanPreset.quick);
      expect(rec.httprobeCalled, isTrue);
      expect(rec.proberCalled, isFalse);
    });

    test('perfil sem cabeçalho nem taxa mantém o httprobe', () async {
      final rec = _Recorder();
      await run(rec, ScanPreset.quick, profile: perfil(headers: const []));
      expect(rec.httprobeCalled, isTrue);
      expect(rec.proberCalled, isFalse);
    });

    test(
      'taxa por segundo força o prober, pois o httprobe não limita taxa',
      () async {
        final rec = _Recorder();
        await run(
          rec,
          ScanPreset.quick,
          profile: perfil(
            headers: const [],
            rate: const RateLimit(requestsPerSecond: 5),
          ),
        );
        expect(rec.proberCalled, isTrue);
        expect(rec.proberRps, 5);
      },
    );

    test(
      'só concorrência: httprobe com -c do perfil, sobrepondo o preset',
      () async {
        final rec = _Recorder();
        await run(
          rec,
          ScanPreset.discreet,
          profile: perfil(
            headers: const [],
            rate: const RateLimit(concurrency: 9),
          ),
        );
        expect(rec.httprobeCalled, isTrue);
        expect(rec.httprobeConcurrency, 9);
      },
    );

    test('User-Agent do perfil vai ao prober', () async {
      final rec = _Recorder();
      await run(
        rec,
        ScanPreset.quick,
        profile: perfil(headers: const [], ua: 'Pesq/1.0'),
      );
      expect(rec.proberUserAgent, 'Pesq/1.0');
    });

    test('concorrência do prober vem do perfil; padrão 20', () async {
      final a = _Recorder();
      await run(a, ScanPreset.quick, profile: perfil());
      expect(a.proberConcurrency, 20);
      final b = _Recorder();
      await run(
        b,
        ScanPreset.quick,
        profile: perfil(rate: const RateLimit(concurrency: 4)),
      );
      expect(b.proberConcurrency, 4);
    });

    test(
      'ffuf recebe -H de todos os cabeçalhos; subfinder só a taxa',
      () async {
        final rec = _Recorder();
        await run(
          rec,
          ScanPreset.complete,
          profile: perfil(rate: const RateLimit(requestsPerSecond: 3)),
        );
        expect(
          rec.ffufArgs,
          containsAllInOrder(['-H', 'X-Bug-Bounty: meuhandle']),
        );
        expect(
          rec.ffufArgs,
          containsAllInOrder(['-H', 'Authorization: Bearer SEGREDO-XYZ']),
        );
        expect(rec.ffufArgs, containsAllInOrder(['-rate', '3']));
        expect(rec.subfinderArgs, ['-rl', '3']);
        expect(rec.subfinderArgs.join(' '), isNot(contains('meuhandle')));
      },
    );

    test('gowitness recebe só cabeçalho NÃO sensível', () async {
      final rec = _Recorder();
      await run(rec, ScanPreset.complete, profile: perfil());
      expect(rec.gowitnessArgs, ['--chrome-header', 'X-Bug-Bounty: meuhandle']);
      expect(rec.gowitnessArgs.join(' '), isNot(contains('SEGREDO')));
    });

    test(
      'gowitness sem cabeçalhos quando o perfil desliga screenshots',
      () async {
        final rec = _Recorder();
        await run(
          rec,
          ScanPreset.complete,
          profile: perfil(screenshots: false),
        );
        expect(rec.gowitnessArgs, isEmpty);
      },
    );

    test(
      'log do perfil mostra o nome do programa e os cabeçalhos na ordem certa',
      () async {
        await run(_Recorder(), ScanPreset.quick, profile: perfil());
        expect(
          logs,
          contains(
            '[*] Perfil do programa: Programa X. Cabeçalhos enviados ao alvo: X-Bug-Bounty, Authorization',
          ),
        );
      },
    );

    test('log de escopo mostra domínio e programa na ordem certa', () async {
      await run(
        _Recorder(),
        ScanPreset.quick,
        profile: ProgramProfile(
          id: 'p',
          name: 'Programa X',
          scope: const ScopeRules(include: ['*.outra.com']),
        ),
      );
      expect(
        logs,
        contains(
          '[!] example.com está fora do escopo do programa Programa X. Scan cancelado.',
        ),
      );
    });

    test('o valor sensível NUNCA aparece no log', () async {
      final rec = _Recorder();
      await run(rec, ScanPreset.complete, profile: perfil());
      expect(logs.join('\n'), isNot(contains('SEGREDO-XYZ')));
      expect(logs.join('\n'), contains('Programa X'));
      expect(logs.join('\n'), contains('Authorization'));
    });

    test(
      'cabeçalho sensível sem valor na sessão gera aviso e não é enviado',
      () async {
        final rec = _Recorder();
        await run(
          rec,
          ScanPreset.complete,
          profile: perfil(
            headers: const [
              idHeader,
              HttpHeader(name: 'Authorization', value: '', sensitive: true),
            ],
          ),
        );
        expect(logs.join('\n'), contains('Authorization'));
        expect(rec.ffufArgs.join(' '), isNot(contains('Authorization')));
        expect(rec.proberHeaders.map((h) => h.name), ['X-Bug-Bounty']);
      },
    );

    test('avisa que o navegador do gowitness envia a terceiros', () async {
      await run(_Recorder(), ScanPreset.complete, profile: perfil());
      expect(logs.join('\n'), contains('terceiros'));
    });

    test('meta.json registra só os NOMES dos cabeçalhos', () async {
      await run(_Recorder(), ScanPreset.complete, profile: perfil());
      final meta = File('${scanDir().path}/meta.json').readAsStringSync();
      expect(meta, contains('X-Bug-Bounty'));
      expect(meta, contains('Authorization'));
      expect(meta, contains('Programa X'));
      expect(meta, isNot(contains('meuhandle')));
      expect(meta, isNot(contains('SEGREDO')));
    });

    test('nenhum arquivo do scan contém o valor sensível', () async {
      await run(_Recorder(), ScanPreset.complete, profile: perfil());
      for (final f in scanDir().listSync(recursive: true).whereType<File>()) {
        expect(
          f.readAsStringSync(),
          isNot(contains('SEGREDO-XYZ')),
          reason: f.path,
        );
      }
    });

    test('probe.json é gravado quando o prober roda', () async {
      await run(_Recorder(), ScanPreset.quick, profile: perfil());
      expect(File('${scanDir().path}/probe.json').existsSync(), isTrue);
    });

    test('lista de ativos vem do prober', () async {
      final (_, active) = await run(
        _Recorder(),
        ScanPreset.quick,
        profile: perfil(),
      );
      expect(active, isNotEmpty);
      expect(active.every((u) => u.startsWith('https://')), isTrue);
    });
  });

  group('perfil de programa: escopo', () {
    ProgramProfile comEscopo({
      List<String> include = const [],
      List<String> exclude = const [],
      List<HttpHeader> headers = const [HttpHeader(name: 'X-A', value: '1')],
    }) => ProgramProfile(
      id: 'p',
      name: 'P',
      headers: headers,
      scope: ScopeRules(include: include, exclude: exclude),
    );

    test(
      'domínio fora do escopo: nenhuma etapa roda e nada é gravado',
      () async {
        final rec = _Recorder();
        final (all, active) = await run(
          rec,
          ScanPreset.complete,
          profile: comEscopo(include: ['*.outra.com']),
        );
        expect(rec.ran, isEmpty);
        expect(all, isEmpty);
        expect(active, isEmpty);
        expect(logs.join('\n'), contains('fora do escopo'));
        expect(await ScanHistoryRepository().getAll(), isEmpty);
      },
    );

    test('domínio explicitamente excluído também é bloqueado', () async {
      final rec = _Recorder();
      await run(
        rec,
        ScanPreset.quick,
        profile: comEscopo(
          include: ['*.example.com'],
          exclude: ['example.com'],
        ),
      );
      expect(rec.ran, isEmpty);
    });

    test(
      'subdomínios fora do escopo não são testados, mas continuam listados',
      () async {
        final rec =
            _Recorder()..discovered = {'admin.example.com', 'ok.example.com'};
        final (all, _) = await run(
          rec,
          ScanPreset.quick,
          profile: comEscopo(
            include: ['*.example.com'],
            exclude: ['admin.example.com'],
          ),
        );
        expect(rec.proberHosts, isNot(contains('admin.example.com')));
        expect(rec.proberHosts, contains('ok.example.com'));
        expect(all, contains('admin.example.com'));
        final f = File('${scanDir().path}/fora_do_escopo.txt');
        expect(f.readAsStringSync().split('\n'), contains('admin.example.com'));
      },
    );

    test(
      'httprobe (sem cabeçalhos) também recebe só hosts do escopo',
      () async {
        final rec = _Recorder()..discovered = {'admin.example.com'};
        final (_, active) = await run(
          rec,
          ScanPreset.quick,
          profile: comEscopo(
            include: ['*.example.com'],
            exclude: ['admin.example.com'],
            headers: const [],
          ),
        );
        expect(active.any((u) => u.contains('admin.')), isFalse);
      },
    );

    test('gowitness só recebe URLs de hosts do escopo', () async {
      final rec = _Recorder()..discovered = {'admin.example.com'};
      await run(
        rec,
        ScanPreset.complete,
        profile: comEscopo(
          include: ['*.example.com'],
          exclude: ['admin.example.com'],
        ),
      );
      expect(rec.gowitnessTargets.any((u) => u.contains('admin.')), isFalse);
    });

    test(
      'ffuf é ignorado quando o escopo não cobre todos os subdomínios',
      () async {
        final rec = _Recorder();
        await run(
          rec,
          ScanPreset.complete,
          profile: comEscopo(include: ['app.example.com']),
        );
        expect(rec.ran, isNot(contains(ScanStage.ffuf)));
        expect(logs.join('\n'), contains('ffuf ignorado'));
        final meta = File('${scanDir().path}/meta.json').readAsStringSync();
        expect(meta, contains('skippedStages'));
        expect(meta, contains('ffuf'));
      },
    );

    test('ffuf é ignorado quando há exclusão sob o domínio', () async {
      final rec = _Recorder();
      await run(
        rec,
        ScanPreset.complete,
        profile: comEscopo(
          include: ['*.example.com'],
          exclude: ['admin.example.com'],
        ),
      );
      expect(rec.ran, isNot(contains(ScanStage.ffuf)));
    });

    test('ffuf roda quando o curinga cobre o domínio inteiro', () async {
      final rec = _Recorder();
      await run(
        rec,
        ScanPreset.complete,
        profile: comEscopo(include: ['*.example.com']),
      );
      expect(rec.ran, contains(ScanStage.ffuf));
    });

    test('perfil sem escopo não bloqueia nem filtra nada', () async {
      final rec = _Recorder()..discovered = {'qualquer.example.com'};
      await run(rec, ScanPreset.quick, profile: comEscopo());
      expect(rec.proberHosts, contains('qualquer.example.com'));
      expect(rec.ran, isNotEmpty);
    });

    test('o prober recebe o escopo para decidir redirecionamentos', () async {
      final rec = _Recorder();
      await run(
        rec,
        ScanPreset.quick,
        profile: comEscopo(include: ['*.example.com']),
      );
      expect(rec.proberScope, isNotNull);
      expect(rec.proberScope!.isInScope('x.example.com'), isTrue);
      expect(rec.proberScope!.isInScope('x.outra.com'), isFalse);
    });
  });
}
