import '../l10n/app_localizations.dart';
import '../models/scan_preset.dart';
import '../models/scan_stage.dart';

/// Textos localizados de etapas e presets.
String stageLabel(AppLocalizations l10n, ScanStage stage) => switch (stage) {
  ScanStage.subfinder => l10n.stageSubfinder,
  ScanStage.assetfinder => l10n.stageAssetfinder,
  ScanStage.crtsh => l10n.stageCrtsh,
  ScanStage.ffuf => l10n.stageFfuf,
  ScanStage.httprobe => l10n.stageHttprobe,
  ScanStage.gowitness => l10n.stageGowitness,
};

String presetName(AppLocalizations l10n, String id) => switch (id) {
  'passive' => l10n.presetPassive,
  'quick' => l10n.presetQuick,
  'complete' => l10n.presetComplete,
  'discreet' => l10n.presetDiscreet,
  _ => l10n.presetCustom,
};

String presetDescription(AppLocalizations l10n, String id) => switch (id) {
  'passive' => l10n.presetPassiveDesc,
  'quick' => l10n.presetQuickDesc,
  'complete' => l10n.presetCompleteDesc,
  'discreet' => l10n.presetDiscreetDesc,
  _ => l10n.presetCustomDesc,
};

String noiseLabel(AppLocalizations l10n, ScanNoise noise) => switch (noise) {
  ScanNoise.none => l10n.noiseNone,
  ScanNoise.low => l10n.noiseLow,
  ScanNoise.high => l10n.noiseHigh,
};
