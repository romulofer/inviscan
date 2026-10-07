import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../l10n/app_localizations.dart';
import '../models/program_profile.dart';
import '../providers/profile_provider.dart';
import 'program_editor_screen.dart';

/// Lista os perfis de programa, permite ativar, editar, criar e excluir.
class ProgramsScreen extends StatelessWidget {
  const ProgramsScreen({super.key});

  Future<void> _delete(
    BuildContext context,
    ProfileProvider provider,
    ProgramProfile p,
  ) async {
    final l10n = AppLocalizations.of(context);
    final ok = await showDialog<bool>(
      context: context,
      builder:
          (_) => AlertDialog(
            title: Text(l10n.programDeleteQuestion),
            content: Text('${p.name}\n\n${l10n.programDeleteConfirm}'),
            actions: [
              TextButton(
                onPressed: () => Navigator.pop(context, false),
                child: Text(l10n.cancel),
              ),
              FilledButton(
                onPressed: () => Navigator.pop(context, true),
                child: Text(l10n.remove),
              ),
            ],
          ),
    );
    if (ok == true) await provider.delete(p.id);
  }

  void _open(BuildContext context, {ProgramProfile? profile}) {
    Navigator.of(context).push(
      MaterialPageRoute(builder: (_) => ProgramEditorScreen(profile: profile)),
    );
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final provider = context.watch<ProfileProvider>();
    final profiles = provider.profiles;
    return Scaffold(
      appBar: AppBar(title: Text(l10n.programsTitle)),
      floatingActionButton: FloatingActionButton.extended(
        onPressed: () => _open(context),
        icon: const Icon(Icons.add),
        label: Text(l10n.programsAdd),
      ),
      body:
          profiles.isEmpty
              ? Center(
                child: Padding(
                  padding: const EdgeInsets.all(24),
                  child: Text(l10n.programsEmpty, textAlign: TextAlign.center),
                ),
              )
              : ListView.separated(
                padding: const EdgeInsets.only(bottom: 88),
                itemCount: profiles.length,
                separatorBuilder: (_, _) => const Divider(height: 1),
                itemBuilder: (context, i) {
                  final p = profiles[i];
                  final active = provider.activeId == p.id;
                  return ListTile(
                    leading: Icon(
                      active ? Icons.check_circle : Icons.circle_outlined,
                      color:
                          active ? Theme.of(context).colorScheme.primary : null,
                      semanticLabel: active ? l10n.programActive : null,
                    ),
                    title: Text(p.name),
                    subtitle: Text(
                      l10n.programSummaryLine(
                        p.headers.length,
                        p.scope.include.length + p.scope.exclude.length,
                      ),
                    ),
                    onTap: () => provider.setActive(active ? null : p.id),
                    trailing: Row(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        IconButton(
                          tooltip: l10n.programEditTitle,
                          icon: const Icon(Icons.edit),
                          onPressed: () => _open(context, profile: p),
                        ),
                        IconButton(
                          tooltip: l10n.remove,
                          icon: const Icon(Icons.delete),
                          onPressed: () => _delete(context, provider, p),
                        ),
                      ],
                    ),
                  );
                },
              ),
    );
  }
}
