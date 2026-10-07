import 'package:flutter_test/flutter_test.dart';
import 'package:inviscan/models/scan_preset.dart';
import 'package:inviscan/models/scan_stage.dart';

void main() {
  group('ScanStage', () {
    test('subfinder, assetfinder e crt.sh são passivas', () {
      expect(ScanStage.subfinder.isActive, isFalse);
      expect(ScanStage.assetfinder.isActive, isFalse);
      expect(ScanStage.crtsh.isActive, isFalse);
    });

    test('ffuf, httprobe e gowitness são ativas', () {
      expect(ScanStage.ffuf.isActive, isTrue);
      expect(ScanStage.httprobe.isActive, isTrue);
      expect(ScanStage.gowitness.isActive, isTrue);
    });

    test('crt.sh não usa binário; as demais usam', () {
      expect(ScanStage.crtsh.tool, isNull);
      expect(ScanStage.ffuf.tool, 'ffuf');
      expect(ScanStage.gowitness.tool, 'gowitness');
    });

    test('gowitness depende de httprobe', () {
      expect(ScanStage.gowitness.requires, {ScanStage.httprobe});
      expect(ScanStage.ffuf.requires, isEmpty);
    });

    test('fromName resolve nomes válidos e rejeita inválidos', () {
      expect(ScanStage.fromName('ffuf'), ScanStage.ffuf);
      expect(ScanStage.fromName('nope'), isNull);
    });
  });

  group('ScanPreset', () {
    test('Passivo: só etapas passivas e sem ruído', () {
      expect(ScanPreset.passive.stages, {
        ScanStage.subfinder,
        ScanStage.assetfinder,
        ScanStage.crtsh,
      });
      expect(ScanPreset.passive.isPassiveOnly, isTrue);
      expect(ScanPreset.passive.noise, ScanNoise.none);
      expect(ScanPreset.passive.activeStages, isEmpty);
    });

    test('Rápido: passivo mais httprobe, sem ffuf nem gowitness', () {
      expect(ScanPreset.quick.stages, {
        ScanStage.subfinder,
        ScanStage.assetfinder,
        ScanStage.crtsh,
        ScanStage.httprobe,
      });
      expect(ScanPreset.quick.activeStages, {ScanStage.httprobe});
      expect(ScanPreset.quick.isPassiveOnly, isFalse);
    });

    test('Completo: todas as etapas e ruído alto', () {
      expect(ScanPreset.complete.stages, ScanStage.values.toSet());
      expect(ScanPreset.complete.noise, ScanNoise.high);
    });

    test('Discreto: etapas do Rápido com concorrência baixa no httprobe', () {
      expect(ScanPreset.discreet.stages, ScanPreset.quick.stages);
      expect(ScanPreset.discreet.httprobeConcurrency, 5);
      expect(ScanPreset.quick.httprobeConcurrency, isNull);
    });

    test('padrão é o Rápido', () {
      expect(ScanPreset.defaultPreset, ScanPreset.quick);
    });

    test('ids dos presets prontos são únicos', () {
      final ids = ScanPreset.builtIn.map((p) => p.id).toSet();
      expect(ids.length, ScanPreset.builtIn.length);
    });

    test('byId encontra presets e devolve null para desconhecido', () {
      expect(ScanPreset.byId('complete'), ScanPreset.complete);
      expect(ScanPreset.byId('custom'), isNull);
      expect(ScanPreset.byId(null), isNull);
    });

    test('todo preset pronto respeita as dependências entre etapas', () {
      for (final p in ScanPreset.builtIn) {
        expect(ScanPreset.normalize(p.stages), p.stages, reason: p.id);
      }
    });
  });

  group('ScanPreset.custom', () {
    test('remove gowitness quando httprobe não está presente', () {
      final p = ScanPreset.custom({ScanStage.subfinder, ScanStage.gowitness});
      expect(p.stages, {ScanStage.subfinder});
    });

    test('mantém gowitness quando httprobe está presente', () {
      final p = ScanPreset.custom({ScanStage.httprobe, ScanStage.gowitness});
      expect(p.stages, {ScanStage.httprobe, ScanStage.gowitness});
    });

    test('ruído: nenhum, baixo ou alto conforme as etapas', () {
      expect(ScanPreset.custom({ScanStage.crtsh}).noise, ScanNoise.none);
      expect(ScanPreset.custom({ScanStage.httprobe}).noise, ScanNoise.low);
      expect(ScanPreset.custom({ScanStage.ffuf}).noise, ScanNoise.high);
    });

    test('id é custom', () {
      expect(ScanPreset.custom({ScanStage.crtsh}).id, ScanPreset.customId);
    });

    test('conjunto vazio resulta em preset sem etapas', () {
      expect(ScanPreset.custom({}).stages, isEmpty);
    });
  });
}
