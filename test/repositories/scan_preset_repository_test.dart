import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'package:inviscan/models/scan_preset.dart';
import 'package:inviscan/models/scan_stage.dart';
import 'package:inviscan/repositories/scan_preset_repository.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  group('ScanPresetRepository', () {
    setUp(() => SharedPreferences.setMockInitialValues({}));

    test('sem preferência salva devolve o preset padrão', () async {
      expect(await ScanPresetRepository().load(), ScanPreset.defaultPreset);
    });

    test('lembra o último preset pronto', () async {
      final repo = ScanPresetRepository();
      await repo.save(ScanPreset.complete);
      expect(await repo.load(), ScanPreset.complete);
    });

    test('lembra preset personalizado com suas etapas', () async {
      final repo = ScanPresetRepository();
      await repo.save(ScanPreset.custom({ScanStage.crtsh, ScanStage.httprobe}));
      final loaded = await repo.load();
      expect(loaded.id, ScanPreset.customId);
      expect(loaded.stages, {ScanStage.crtsh, ScanStage.httprobe});
    });

    test('id desconhecido cai no padrão', () async {
      SharedPreferences.setMockInitialValues({'last_scan_preset': 'xyz'});
      expect(await ScanPresetRepository().load(), ScanPreset.defaultPreset);
    });

    test('personalizado sem etapas salvas cai no padrão', () async {
      SharedPreferences.setMockInitialValues({'last_scan_preset': 'custom'});
      expect(await ScanPresetRepository().load(), ScanPreset.defaultPreset);
    });

    test('ignora nomes de etapa inválidos no personalizado', () async {
      SharedPreferences.setMockInitialValues({
        'last_scan_preset': 'custom',
        'last_custom_stages': ['crtsh', 'lixo'],
      });
      final loaded = await ScanPresetRepository().load();
      expect(loaded.stages, {ScanStage.crtsh});
    });
  });
}
