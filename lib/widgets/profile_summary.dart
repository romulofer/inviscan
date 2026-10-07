import 'package:flutter/material.dart';

import '../l10n/app_localizations.dart';
import '../models/program_profile.dart';

/// Resumo do que o perfil aplica a um scan: cabeçalhos (só os nomes), escopo e
/// limites, e quais ferramentas enviam ou não cabeçalhos.
class ProfileSummary extends StatelessWidget {
  const ProfileSummary({super.key, required this.profile});

  final ProgramProfile profile;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final style = Theme.of(context).textTheme.bodySmall;

    final names = [
      for (final h in profile.headers)
        if (h.name.trim().isNotEmpty) h.name.trim(),
      if (profile.userAgent?.isNotEmpty ?? false) 'User-Agent',
    ];
    final missing = [
      for (final h in profile.headers)
        if (h.sensitive && h.value.trim().isEmpty && h.name.trim().isNotEmpty)
          h.name.trim(),
    ];
    final rps = profile.rateLimit.requestsPerSecond;
    final conc = profile.rateLimit.concurrency;

    final lines = <String>[
      names.isEmpty
          ? l10n.summaryNoHeaders
          : l10n.summaryHeadersLine(names.join(', ')),
      if (names.isNotEmpty) l10n.summaryAffected,
      l10n.summaryNotAffected,
      profile.scope.isEmpty
          ? l10n.summaryNoScope
          : l10n.summaryScope(
            profile.scope.include.length,
            profile.scope.exclude.length,
          ),
      if (!profile.rateLimit.isEmpty)
        l10n.summaryRate(
          rps?.toString() ?? l10n.summaryRateDefault,
          conc?.toString() ?? l10n.summaryRateDefault,
        ),
      if (missing.isNotEmpty) l10n.sensitiveMissingNote(missing.join(', ')),
    ];

    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(l10n.summaryTitle, style: Theme.of(context).textTheme.titleSmall),
        const SizedBox(height: 4),
        for (final line in lines)
          Padding(
            padding: const EdgeInsets.symmetric(vertical: 1),
            child: Row(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text('• ', style: style),
                Expanded(child: Text(line, style: style)),
              ],
            ),
          ),
      ],
    );
  }
}
