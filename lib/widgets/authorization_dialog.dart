import 'package:flutter/material.dart';
import '../l10n/app_localizations.dart';
import '../models/program_profile.dart';
import '../models/scan_stage.dart';
import '../utils/scan_labels.dart';
import 'profile_summary.dart';

/// Pede confirmação de autorização antes de etapas que contatam o alvo.
///
/// Devolve `true` somente se o usuário marcou a caixa e confirmou. O aceite
/// vale para um único scan e não é guardado.
Future<bool> showAuthorizationDialog(
  BuildContext context, {
  required String domain,
  required Set<ScanStage> activeStages,
  ProgramProfile? profile,
}) async {
  final accepted = await showDialog<bool>(
    context: context,
    builder:
        (_) => AuthorizationDialog(
          domain: domain,
          activeStages: activeStages,
          profile: profile,
        ),
  );
  return accepted ?? false;
}

class AuthorizationDialog extends StatefulWidget {
  const AuthorizationDialog({
    super.key,
    required this.domain,
    required this.activeStages,
    this.profile,
  });

  final String domain;
  final Set<ScanStage> activeStages;

  /// Programa ativo. Quando presente, o diálogo mostra o que será aplicado.
  final ProgramProfile? profile;

  @override
  State<AuthorizationDialog> createState() => _AuthorizationDialogState();
}

class _AuthorizationDialogState extends State<AuthorizationDialog> {
  bool _accepted = false;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final stages =
        widget.activeStages.toList()
          ..sort((a, b) => a.index.compareTo(b.index));
    return AlertDialog(
      title: Text(l10n.authDialogTitle),
      content: SingleChildScrollView(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(l10n.authDialogIntro(widget.domain)),
            const SizedBox(height: 8),
            for (final s in stages)
              Padding(
                padding: const EdgeInsets.symmetric(vertical: 2),
                child: Row(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    const Text('• '),
                    Expanded(child: Text(stageLabel(l10n, s))),
                  ],
                ),
              ),
            if (widget.profile != null) ...[
              const SizedBox(height: 12),
              Text(
                l10n.authDialogProfile(widget.profile!.name),
                style: Theme.of(context).textTheme.titleSmall,
              ),
              const SizedBox(height: 4),
              ProfileSummary(profile: widget.profile!),
            ],
            const SizedBox(height: 12),
            CheckboxListTile(
              contentPadding: EdgeInsets.zero,
              controlAffinity: ListTileControlAffinity.leading,
              value: _accepted,
              onChanged: (v) => setState(() => _accepted = v ?? false),
              title: Text(l10n.authDialogCheckbox),
            ),
            const SizedBox(height: 4),
            Text(
              l10n.authDialogLegal,
              style: Theme.of(context).textTheme.bodySmall,
            ),
          ],
        ),
      ),
      actions: [
        TextButton(
          onPressed: () => Navigator.of(context).pop(false),
          child: Text(l10n.cancel),
        ),
        FilledButton(
          onPressed: _accepted ? () => Navigator.of(context).pop(true) : null,
          child: Text(l10n.authDialogStart),
        ),
      ],
    );
  }
}
