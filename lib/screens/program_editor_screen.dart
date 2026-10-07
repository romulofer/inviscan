import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import 'package:uuid/uuid.dart';

import '../l10n/app_localizations.dart';
import '../models/program_profile.dart';
import '../providers/profile_provider.dart';
import '../utils/header_error_labels.dart';
import '../utils/header_templates.dart';
import '../utils/header_validation.dart';
import '../utils/scope_import.dart';
import '../utils/scope_matcher.dart';
import '../widgets/profile_summary.dart';

/// Linha editável de cabeçalho.
class _HeaderRow {
  _HeaderRow({String name = '', String value = '', this.sensitive = false})
    : name = TextEditingController(text: name),
      value = TextEditingController(text: value);

  final TextEditingController name;
  final TextEditingController value;
  bool sensitive;

  HttpHeader toHeader() => HttpHeader(
    name: name.text.trim(),
    value: value.text.trim(),
    sensitive: sensitive,
  );

  bool get isBlank => name.text.trim().isEmpty && value.text.trim().isEmpty;

  void dispose() {
    name.dispose();
    value.dispose();
  }
}

/// Cria ou edita um perfil de programa.
class ProgramEditorScreen extends StatefulWidget {
  const ProgramEditorScreen({super.key, this.profile});

  /// Perfil existente, ou `null` para criar um novo.
  final ProgramProfile? profile;

  @override
  State<ProgramEditorScreen> createState() => _ProgramEditorScreenState();
}

class _ProgramEditorScreenState extends State<ProgramEditorScreen> {
  final _formKey = GlobalKey<FormState>();
  late final TextEditingController _name;
  late final TextEditingController _username;
  late final TextEditingController _userAgent;
  late final TextEditingController _include;
  late final TextEditingController _exclude;
  late final TextEditingController _rps;
  late final TextEditingController _concurrency;
  late final TextEditingController _notes;
  final List<_HeaderRow> _rows = [];
  late ProgramPlatform _platform;
  late bool _applyToScreenshots;
  Map<int, HeaderError> _headerErrors = {};
  List<String> _invalidScope = [];

  @override
  void initState() {
    super.initState();
    // Preenche com os valores sensíveis da sessão, se houver.
    final p =
        widget.profile == null
            ? null
            : context.read<ProfileProvider>().withSecrets(widget.profile!);
    _name = TextEditingController(text: p?.name ?? '');
    _username = TextEditingController(text: p?.username ?? '');
    _userAgent = TextEditingController(text: p?.userAgent ?? '');
    _include = TextEditingController(text: p?.scope.include.join('\n') ?? '');
    _exclude = TextEditingController(text: p?.scope.exclude.join('\n') ?? '');
    _rps = TextEditingController(
      text: p?.rateLimit.requestsPerSecond?.toString() ?? '',
    );
    _concurrency = TextEditingController(
      text: p?.rateLimit.concurrency?.toString() ?? '',
    );
    _notes = TextEditingController(text: p?.notes ?? '');
    _platform = p?.platform ?? ProgramPlatform.other;
    _applyToScreenshots = p?.applyHeadersToScreenshots ?? true;
    for (final h in p?.headers ?? const <HttpHeader>[]) {
      _rows.add(
        _HeaderRow(name: h.name, value: h.value, sensitive: h.sensitive),
      );
    }
  }

  @override
  void dispose() {
    for (final c in [
      _name,
      _username,
      _userAgent,
      _include,
      _exclude,
      _rps,
      _concurrency,
      _notes,
    ]) {
      c.dispose();
    }
    for (final r in _rows) {
      r.dispose();
    }
    super.dispose();
  }

  static String _platformLabel(AppLocalizations l10n, ProgramPlatform p) =>
      switch (p) {
        ProgramPlatform.hackerone => 'HackerOne',
        ProgramPlatform.bugcrowd => 'Bugcrowd',
        ProgramPlatform.intigriti => 'Intigriti',
        ProgramPlatform.yeswehack => 'YesWeHack',
        ProgramPlatform.other => l10n.platformOther,
      };

  List<String> _lines(TextEditingController c) => [
    for (final l in c.text.split('\n'))
      if (l.trim().isNotEmpty) l.trim(),
  ];

  int? _parsePositive(String text) {
    final t = text.trim();
    if (t.isEmpty) return null;
    final n = int.tryParse(t);
    return (n != null && n > 0) ? n : -1;
  }

  void _applyTemplate() {
    final l10n = AppLocalizations.of(context);
    final messenger = ScaffoldMessenger.of(context);
    final templates = headerTemplatesFor(_platform, _username.text);
    if (_platform == ProgramPlatform.intigriti ||
        _platform == ProgramPlatform.yeswehack ||
        _platform == ProgramPlatform.other) {
      messenger.showSnackBar(SnackBar(content: Text(l10n.programTemplateNone)));
      return;
    }
    if (_username.text.trim().isEmpty) {
      messenger.showSnackBar(
        SnackBar(content: Text(l10n.programTemplateNeedsUser)),
      );
      return;
    }
    setState(() {
      for (final t in templates) {
        final i = _rows.indexWhere(
          (r) => r.name.text.trim().toLowerCase() == t.name.toLowerCase(),
        );
        if (i >= 0) {
          _rows[i].value.text = t.value;
        } else if (_rows.length < kMaxHeaders) {
          _rows.add(_HeaderRow(name: t.name, value: t.value));
        }
      }
    });
    messenger.showSnackBar(SnackBar(content: Text(l10n.programTemplateNote)));
  }

  Future<void> _importScope() async {
    final l10n = AppLocalizations.of(context);
    final controller = TextEditingController();
    final result = await showDialog<(bool, ScopeImportResult)>(
      context: context,
      builder:
          (ctx) => StatefulBuilder(
            builder: (ctx, setLocal) {
              final parsed = parseScopeText(controller.text);
              return AlertDialog(
                title: Text(l10n.scopeImport),
                content: SingleChildScrollView(
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(l10n.scopeImportHint),
                      const SizedBox(height: 8),
                      TextField(
                        controller: controller,
                        minLines: 5,
                        maxLines: 10,
                        onChanged: (_) => setLocal(() {}),
                        decoration: const InputDecoration(
                          border: OutlineInputBorder(),
                        ),
                      ),
                      const SizedBox(height: 8),
                      Text(
                        l10n.scopeImportPreview(
                          parsed.valid.length,
                          parsed.invalid.length,
                        ),
                      ),
                    ],
                  ),
                ),
                actions: [
                  TextButton(
                    onPressed: () => Navigator.pop(ctx),
                    child: Text(l10n.cancel),
                  ),
                  TextButton(
                    onPressed:
                        parsed.valid.isEmpty
                            ? null
                            : () => Navigator.pop(ctx, (false, parsed)),
                    child: Text(l10n.scopeImportToExclude),
                  ),
                  FilledButton(
                    onPressed:
                        parsed.valid.isEmpty
                            ? null
                            : () => Navigator.pop(ctx, (true, parsed)),
                    child: Text(l10n.scopeImportToInclude),
                  ),
                ],
              );
            },
          ),
    );
    controller.dispose();
    if (result == null) return;
    final (toInclude, parsed) = result;
    final target = toInclude ? _include : _exclude;
    final merged = <String>{..._lines(target), ...parsed.valid}.toList();
    setState(() => target.text = merged.join('\n'));
  }

  Future<void> _save() async {
    final l10n = AppLocalizations.of(context);
    final provider = context.read<ProfileProvider>();
    final messenger = ScaffoldMessenger.of(context);
    final nav = Navigator.of(context);

    final formOk = _formKey.currentState!.validate();

    final rows = [
      for (final r in _rows)
        if (!r.isBlank) r,
    ];
    final headers = [for (final r in rows) r.toHeader()];
    final errors = validateHeaders(headers);

    final include = _lines(_include);
    final exclude = _lines(_exclude);
    final invalid = [
      for (final e in [...include, ...exclude])
        if (!isValidScopePattern(e)) e,
    ];

    setState(() {
      _headerErrors = {
        for (final e in errors.entries) _rows.indexOf(rows[e.key]): e.value,
      };
      _invalidScope = invalid;
    });
    if (!formOk || errors.isNotEmpty || invalid.isNotEmpty) return;

    final ua = _userAgent.text.trim();
    final profile = ProgramProfile(
      id: widget.profile?.id ?? const Uuid().v4(),
      name: _name.text.trim(),
      platform: _platform,
      username: _username.text.trim(),
      headers: headers,
      userAgent: ua.isEmpty ? null : ua,
      applyHeadersToScreenshots: _applyToScreenshots,
      scope: ScopeRules(include: include, exclude: exclude),
      rateLimit: RateLimit(
        requestsPerSecond: _parsePositive(_rps.text),
        concurrency: _parsePositive(_concurrency.text),
      ),
      notes: _notes.text.trim(),
    );
    await provider.save(profile);
    messenger.showSnackBar(SnackBar(content: Text(l10n.profileSaved)));
    nav.pop();
  }

  String? _positiveValidator(String? v, AppLocalizations l10n) {
    final n = _parsePositive(v ?? '');
    return n == -1 ? l10n.rateInvalid : null;
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context);
    final theme = Theme.of(context);

    // Perfil provisório só para o resumo "o que será aplicado".
    final preview = ProgramProfile(
      id: 'preview',
      name: _name.text,
      headers: [
        for (final r in _rows)
          if (!r.isBlank) r.toHeader(),
      ],
      userAgent: _userAgent.text.trim().isEmpty ? null : _userAgent.text.trim(),
      applyHeadersToScreenshots: _applyToScreenshots,
      scope: ScopeRules(include: _lines(_include), exclude: _lines(_exclude)),
      rateLimit: RateLimit(
        requestsPerSecond: _parsePositive(_rps.text),
        concurrency: _parsePositive(_concurrency.text),
      ),
    );

    return Scaffold(
      appBar: AppBar(
        title: Text(
          widget.profile == null ? l10n.programNewTitle : l10n.programEditTitle,
        ),
        actions: [TextButton(onPressed: _save, child: Text(l10n.profileSave))],
      ),
      body: Form(
        key: _formKey,
        child: ListView(
          padding: const EdgeInsets.all(16),
          children: [
            TextFormField(
              controller: _name,
              decoration: InputDecoration(
                labelText: l10n.programNameLabel,
                border: const OutlineInputBorder(),
              ),
              validator:
                  (v) =>
                      (v == null || v.trim().isEmpty)
                          ? l10n.programNameRequired
                          : null,
              onChanged: (_) => setState(() {}),
            ),
            const SizedBox(height: 16),
            DropdownButtonFormField<ProgramPlatform>(
              initialValue: _platform,
              decoration: InputDecoration(
                labelText: l10n.programPlatformLabel,
                border: const OutlineInputBorder(),
              ),
              items: [
                for (final p in ProgramPlatform.values)
                  DropdownMenuItem(
                    value: p,
                    child: Text(_platformLabel(l10n, p)),
                  ),
              ],
              onChanged:
                  (p) => setState(() => _platform = p ?? ProgramPlatform.other),
            ),
            const SizedBox(height: 16),
            TextFormField(
              controller: _username,
              decoration: InputDecoration(
                labelText: l10n.programUsernameLabel,
                helperText: l10n.programUsernameHelper,
                border: const OutlineInputBorder(),
              ),
            ),
            const Divider(height: 40),
            Text(l10n.headersSection, style: theme.textTheme.titleMedium),
            const SizedBox(height: 4),
            Text(l10n.headersHelp, style: theme.textTheme.bodySmall),
            const SizedBox(height: 8),
            Align(
              alignment: Alignment.centerLeft,
              child: OutlinedButton.icon(
                onPressed: _applyTemplate,
                icon: const Icon(Icons.auto_fix_high),
                label: Text(l10n.programTemplateButton),
              ),
            ),
            const SizedBox(height: 8),
            for (var i = 0; i < _rows.length; i++) _buildHeaderRow(l10n, i),
            Align(
              alignment: Alignment.centerLeft,
              child: TextButton.icon(
                onPressed:
                    _rows.length >= kMaxHeaders
                        ? null
                        : () => setState(() => _rows.add(_HeaderRow())),
                icon: const Icon(Icons.add),
                label: Text(l10n.headerAdd),
              ),
            ),
            if (_rows.length >= kMaxHeaders)
              Text(
                l10n.headerLimit(kMaxHeaders),
                style: theme.textTheme.bodySmall,
              ),
            const SizedBox(height: 8),
            TextFormField(
              controller: _userAgent,
              decoration: InputDecoration(
                labelText: l10n.userAgentLabel,
                border: const OutlineInputBorder(),
              ),
              onChanged: (_) => setState(() {}),
            ),
            SwitchListTile(
              contentPadding: EdgeInsets.zero,
              value: _applyToScreenshots,
              onChanged: (v) => setState(() => _applyToScreenshots = v),
              title: Text(l10n.screenshotsHeadersLabel),
              subtitle: Text(l10n.screenshotsHeadersHelp),
            ),
            const Divider(height: 40),
            Text(l10n.scopeSection, style: theme.textTheme.titleMedium),
            const SizedBox(height: 4),
            Text(l10n.scopeHelp, style: theme.textTheme.bodySmall),
            const SizedBox(height: 8),
            TextFormField(
              controller: _include,
              minLines: 3,
              maxLines: 8,
              decoration: InputDecoration(
                labelText: l10n.scopeIncludeLabel,
                border: const OutlineInputBorder(),
              ),
              onChanged: (_) => setState(() {}),
            ),
            const SizedBox(height: 12),
            TextFormField(
              controller: _exclude,
              minLines: 2,
              maxLines: 8,
              decoration: InputDecoration(
                labelText: l10n.scopeExcludeLabel,
                border: const OutlineInputBorder(),
              ),
              onChanged: (_) => setState(() {}),
            ),
            if (_invalidScope.isNotEmpty)
              Padding(
                padding: const EdgeInsets.only(top: 8),
                child: Text(
                  l10n.scopeInvalidEntries(_invalidScope.join(', ')),
                  style: theme.textTheme.bodySmall?.copyWith(
                    color: theme.colorScheme.error,
                  ),
                ),
              ),
            Align(
              alignment: Alignment.centerLeft,
              child: TextButton.icon(
                onPressed: _importScope,
                icon: const Icon(Icons.upload_file),
                label: Text(l10n.scopeImport),
              ),
            ),
            const Divider(height: 40),
            Text(l10n.rateSection, style: theme.textTheme.titleMedium),
            const SizedBox(height: 4),
            Text(l10n.rateHelp, style: theme.textTheme.bodySmall),
            const SizedBox(height: 8),
            Row(
              children: [
                Expanded(
                  child: TextFormField(
                    controller: _rps,
                    keyboardType: TextInputType.number,
                    decoration: InputDecoration(
                      labelText: l10n.rateRpsLabel,
                      border: const OutlineInputBorder(),
                    ),
                    validator: (v) => _positiveValidator(v, l10n),
                    onChanged: (_) => setState(() {}),
                  ),
                ),
                const SizedBox(width: 12),
                Expanded(
                  child: TextFormField(
                    controller: _concurrency,
                    keyboardType: TextInputType.number,
                    decoration: InputDecoration(
                      labelText: l10n.rateConcurrencyLabel,
                      border: const OutlineInputBorder(),
                    ),
                    validator: (v) => _positiveValidator(v, l10n),
                    onChanged: (_) => setState(() {}),
                  ),
                ),
              ],
            ),
            const Divider(height: 40),
            TextFormField(
              controller: _notes,
              minLines: 2,
              maxLines: 6,
              decoration: InputDecoration(
                labelText: l10n.notesLabel,
                border: const OutlineInputBorder(),
              ),
            ),
            const SizedBox(height: 24),
            Card(
              child: Padding(
                padding: const EdgeInsets.all(12),
                child: ProfileSummary(profile: preview),
              ),
            ),
            const SizedBox(height: 24),
            FilledButton(onPressed: _save, child: Text(l10n.profileSave)),
          ],
        ),
      ),
    );
  }

  Widget _buildHeaderRow(AppLocalizations l10n, int i) {
    final row = _rows[i];
    final error = _headerErrors[i];
    return Padding(
      padding: const EdgeInsets.only(bottom: 12),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Expanded(
                flex: 2,
                child: TextField(
                  controller: row.name,
                  decoration: InputDecoration(
                    labelText: l10n.headerNameLabel,
                    border: const OutlineInputBorder(),
                    errorText:
                        error == null ? null : headerErrorLabel(l10n, error),
                  ),
                  onChanged: (_) => setState(() => _headerErrors = {}),
                ),
              ),
              const SizedBox(width: 8),
              Expanded(
                flex: 3,
                child: TextField(
                  controller: row.value,
                  obscureText: row.sensitive,
                  decoration: InputDecoration(
                    labelText: l10n.headerValueLabel,
                    border: const OutlineInputBorder(),
                  ),
                  onChanged: (_) => setState(() => _headerErrors = {}),
                ),
              ),
              IconButton(
                tooltip: l10n.headerRemove,
                icon: const Icon(Icons.delete_outline),
                onPressed:
                    () => setState(() {
                      _rows.removeAt(i).dispose();
                      _headerErrors = {};
                    }),
              ),
            ],
          ),
          CheckboxListTile(
            dense: true,
            contentPadding: EdgeInsets.zero,
            controlAffinity: ListTileControlAffinity.leading,
            value: row.sensitive,
            onChanged: (v) => setState(() => row.sensitive = v ?? false),
            title: Text(l10n.headerSensitiveLabel),
            subtitle: Text(l10n.headerSensitiveHelp),
          ),
        ],
      ),
    );
  }
}
