import 'package:shared_preferences/shared_preferences.dart';
import '../models/scan_preset.dart';
import '../models/scan_stage.dart';

/// Lembra o último preset usado (e, no modo personalizado, as etapas).
class ScanPresetRepository {
  static const _presetKey = 'last_scan_preset';
  static const _stagesKey = 'last_custom_stages';

  Future<ScanPreset> load() async {
    final prefs = await SharedPreferences.getInstance();
    final id = prefs.getString(_presetKey);
    if (id == ScanPreset.customId) {
      final names = prefs.getStringList(_stagesKey) ?? const [];
      final stages = <ScanStage>{
        for (final n in names)
          if (ScanStage.fromName(n) case final s?) s,
      };
      if (stages.isNotEmpty) return ScanPreset.custom(stages);
    }
    return ScanPreset.byId(id) ?? ScanPreset.defaultPreset;
  }

  Future<void> save(ScanPreset preset) async {
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString(_presetKey, preset.id);
    if (preset.id == ScanPreset.customId) {
      await prefs.setStringList(_stagesKey, [
        for (final s in preset.stages) s.name,
      ]);
    }
  }
}
