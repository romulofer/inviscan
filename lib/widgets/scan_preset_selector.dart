import 'package:flutter/material.dart';
import '../l10n/app_localizations.dart';
import '../models/scan_preset.dart';
import '../models/scan_stage.dart';
import '../utils/scan_labels.dart';

/// Escolha do tipo de scan: presets prontos ou etapas personalizadas.
class ScanPresetSelector extends StatelessWidget {
  const ScanPresetSelector({
    super.key,
    required this.selected,
    required this.customStages,
    required this.onPresetChanged,
    required this.onCustomStagesChanged,
  });

  /// Preset atual. Se for personalizado, `id == ScanPreset.customId`.
  final ScanPreset selected;

  /// Etapas marcadas no modo personalizado.
  final Set<ScanStage> customStages;

  final ValueChanged<ScanPreset> onPresetChanged;
  final ValueChanged<Set<ScanStage>> onCustomStagesChanged;

  bool get _isCustom => selected.id == ScanPreset.customId;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final theme = Theme.of(context);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(l10n.presetSectionTitle, style: theme.textTheme.titleSmall),
        const SizedBox(height: 8),
        Wrap(
          spacing: 8,
          runSpacing: 4,
          children: [
            for (final p in ScanPreset.builtIn)
              ChoiceChip(
                label: Text(presetName(l10n, p.id)),
                selected: selected.id == p.id,
                onSelected: (_) => onPresetChanged(p),
              ),
            ChoiceChip(
              label: Text(l10n.presetCustom),
              selected: _isCustom,
              onSelected:
                  (_) => onPresetChanged(ScanPreset.custom(customStages)),
            ),
          ],
        ),
        const SizedBox(height: 8),
        Text(
          presetDescription(l10n, selected.id),
          style: theme.textTheme.bodyMedium,
        ),
        if (!_isCustom) ...[
          const SizedBox(height: 2),
          Text(
            noiseLabel(l10n, selected.noise),
            style: theme.textTheme.bodySmall,
          ),
        ] else
          _buildCustomStages(context, l10n),
      ],
    );
  }

  Widget _buildCustomStages(BuildContext context, AppLocalizations l10n) {
    final theme = Theme.of(context);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        for (final stage in ScanStage.values)
          CheckboxListTile(
            dense: true,
            contentPadding: EdgeInsets.zero,
            controlAffinity: ListTileControlAffinity.leading,
            value: customStages.contains(stage),
            onChanged:
                _canToggle(stage) ? (v) => _toggle(stage, v ?? false) : null,
            title: Text(stageLabel(l10n, stage)),
            subtitle: Text(
              stage.isActive ? l10n.stageActiveTag : l10n.stagePassiveTag,
              style: theme.textTheme.bodySmall,
            ),
          ),
        if (!customStages.contains(ScanStage.httprobe))
          Text(l10n.customNeedsHttprobe, style: theme.textTheme.bodySmall),
        if (customStages.isEmpty)
          Text(
            l10n.customNoStages,
            style: theme.textTheme.bodySmall?.copyWith(
              color: theme.colorScheme.error,
            ),
          ),
      ],
    );
  }

  /// Uma etapa que depende de outra só pode ser marcada se a dependência está
  /// marcada.
  bool _canToggle(ScanStage stage) =>
      customStages.contains(stage) ||
      stage.requires.every(customStages.contains);

  void _toggle(ScanStage stage, bool on) {
    final next = {...customStages};
    on ? next.add(stage) : next.remove(stage);
    onCustomStagesChanged(ScanPreset.normalize(next));
  }
}
