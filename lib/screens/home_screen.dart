import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import 'programs_screen.dart';
import 'scan_screen.dart';
import 'settings_screen.dart';

import '../l10n/app_localizations.dart';
import '../models/scan_preset.dart';
import '../models/scan_stage.dart';
import '../providers/profile_provider.dart';
import '../repositories/scan_preset_repository.dart';
import '../utils/input_validation.dart';
import '../utils/scope_matcher.dart';
import '../widgets/authorization_dialog.dart';
import '../widgets/previous_scans_list.dart';
import '../widgets/scan_preset_selector.dart';

class HomeScreen extends StatefulWidget {
  const HomeScreen({super.key});

  @override
  State<HomeScreen> createState() => _HomeScreenState();
}

class _HomeScreenState extends State<HomeScreen> {
  final TextEditingController _urlTextController = TextEditingController();
  final ScanPresetRepository _presetRepository = ScanPresetRepository();

  ScanPreset _preset = ScanPreset.defaultPreset;

  /// Etapas marcadas no modo personalizado. Começa igual ao preset Rápido.
  Set<ScanStage> _customStages = {...ScanPreset.quick.stages};

  @override
  void initState() {
    super.initState();
    _loadPreset();
  }

  Future<void> _loadPreset() async {
    final saved = await _presetRepository.load();
    if (!mounted) return;
    setState(() {
      _preset = saved;
      if (saved.id == ScanPreset.customId) _customStages = {...saved.stages};
    });
  }

  void _selectPreset(ScanPreset preset) {
    setState(() => _preset = preset);
    _presetRepository.save(preset);
  }

  void _changeCustomStages(Set<ScanStage> stages) {
    final preset = ScanPreset.custom(stages);
    setState(() {
      _customStages = {...stages};
      _preset = preset;
    });
    _presetRepository.save(preset);
  }

  Future<void> _iniciarScan() async {
    final raw = _urlTextController.text.trim();
    if (raw.isEmpty) return;

    // Valida/normaliza antes de navegar para dar feedback imediato, em vez de
    // falhar no meio do scan. O ScanService revalida por garantia.
    final String domain;
    try {
      domain = validateAndNormalizeDomain(raw);
    } on ArgumentError catch (e) {
      ScaffoldMessenger.of(
        context,
      ).showSnackBar(SnackBar(content: Text('${e.message}')));
      return;
    }

    if (_preset.stages.isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(AppLocalizations.of(context).customNoStages)),
      );
      return;
    }

    // Perfil do programa ativo (com os valores sensíveis da sessão).
    final profile = context.read<ProfileProvider>().activeForScan;

    // Domínio fora do escopo do programa: avisa antes de abrir o scan.
    if (profile != null && !profile.scope.isEmpty) {
      final scope = ScopeMatcher(
        include: profile.scope.include,
        exclude: profile.scope.exclude,
      );
      if (!scope.allowsScanOf(domain)) {
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(
            content: Text(
              AppLocalizations.of(
                context,
              ).scopeBlockedSnack(domain, profile.name),
            ),
          ),
        );
        return;
      }
    }

    // Etapas ativas contatam o alvo: exigem confirmação de autorização.
    // Scan somente passivo não envia tráfego ao alvo e inicia direto.
    if (!_preset.isPassiveOnly) {
      final ok = await showAuthorizationDialog(
        context,
        domain: domain,
        activeStages: _preset.activeStages,
        profile: profile,
      );
      if (!ok || !mounted) return;
    }

    Navigator.of(context).push(
      MaterialPageRoute(
        builder:
            (_) =>
                ScanScreen(domain: domain, preset: _preset, profile: profile),
      ),
    );
  }

  @override
  void dispose() {
    _urlTextController.dispose();
    super.dispose();
  }

  /// Escolha do programa ativo (ou nenhum). Só aparece se houver perfis.
  Widget _buildProfileSelector(AppLocalizations l10n) {
    final provider = context.watch<ProfileProvider>();
    if (provider.profiles.isEmpty) return const SizedBox.shrink();
    return DropdownButtonFormField<String?>(
      initialValue: provider.activeId,
      decoration: InputDecoration(
        labelText: l10n.programProfileLabel,
        border: const OutlineInputBorder(),
      ),
      items: [
        DropdownMenuItem<String?>(
          value: null,
          child: Text(l10n.programNoProfile),
        ),
        for (final p in provider.profiles)
          DropdownMenuItem<String?>(value: p.id, child: Text(p.name)),
      ],
      onChanged: (id) => provider.setActive(id),
    );
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    return Scaffold(
      appBar: AppBar(
        title: Text(l10n.homeTitle, overflow: TextOverflow.ellipsis),
        actions: [
          IconButton(
            icon: const Icon(Icons.shield_outlined),
            tooltip: l10n.homeProgramsTooltip,
            onPressed: () {
              Navigator.of(
                context,
              ).push(MaterialPageRoute(builder: (_) => const ProgramsScreen()));
            },
          ),
          IconButton(
            icon: const Icon(Icons.settings),
            tooltip: l10n.settingsTitle,
            onPressed: () {
              Navigator.of(
                context,
              ).push(MaterialPageRoute(builder: (_) => const SettingsScreen()));
            },
          ),
        ],
      ),
      body: Padding(
        padding: const EdgeInsets.all(8.0),
        child: LayoutBuilder(
          builder: (context, constraints) {
            return Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                // Campo e seletor rolam se não couberem (modo personalizado),
                // sem espremer o histórico abaixo.
                ConstrainedBox(
                  constraints: BoxConstraints(
                    maxHeight: constraints.maxHeight * 0.5,
                  ),
                  child: SingleChildScrollView(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.stretch,
                      children: [
                        TextField(
                          controller: _urlTextController,
                          decoration: InputDecoration(
                            labelText: l10n.scanUrlLabel,
                            helperText: 'https://',
                            border: const OutlineInputBorder(),
                            suffixIcon: IconButton(
                              tooltip: l10n.clearField,
                              onPressed: () => _urlTextController.clear(),
                              icon: const Icon(Icons.clear),
                            ),
                          ),
                          textInputAction: TextInputAction.go,
                          onSubmitted: (_) => _iniciarScan(),
                        ),
                        const SizedBox(height: 16),
                        _buildProfileSelector(l10n),
                        const SizedBox(height: 16),
                        ScanPresetSelector(
                          selected: _preset,
                          customStages: _customStages,
                          onPresetChanged: _selectPreset,
                          onCustomStagesChanged: _changeCustomStages,
                        ),
                      ],
                    ),
                  ),
                ),
                const SizedBox(height: 12),
                // Fora da área rolável: o botão fica sempre visível.
                ElevatedButton(
                  onPressed: _iniciarScan,
                  child: Text(l10n.scanButton),
                ),
                const SizedBox(height: 12),
                const Expanded(child: PreviousScansList()),
              ],
            );
          },
        ),
      ),
    );
  }
}
