import 'dart:convert';

import 'package:shared_preferences/shared_preferences.dart';

import '../models/program_profile.dart';
import 'secret_store.dart';

/// Persiste os perfis de programa e o perfil ativo.
///
/// O JSON em disco nunca contém valores sensíveis: eles ficam no
/// [SecretStore], apenas em memória.
class ProfileRepository {
  ProfileRepository({SecretStore? secrets})
    : _secrets = secrets ?? InMemorySecretStore.session;

  static const _profilesKey = 'program_profiles';
  static const _activeKey = 'active_program_id';

  final SecretStore _secrets;

  static String _secretKey(String profileId, String headerName) =>
      '$profileId::${headerName.trim().toLowerCase()}';

  Future<List<ProgramProfile>> getAll() async {
    final prefs = await SharedPreferences.getInstance();
    final raw = prefs.getString(_profilesKey);
    if (raw == null || raw.trim().isEmpty) return [];
    try {
      final data = json.decode(raw) as List;
      return [
        for (final e in data)
          if (e is Map<String, dynamic>) ProgramProfile.fromJson(e),
      ];
    } catch (_) {
      // Dado corrompido: não derruba o app, apenas começa sem perfis.
      return [];
    }
  }

  Future<void> _saveAll(List<ProgramProfile> profiles) async {
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString(
      _profilesKey,
      json.encode(profiles.map((p) => p.toJson()).toList()),
    );
  }

  /// Insere ou atualiza o perfil. Valores sensíveis vão para o [SecretStore].
  Future<void> save(ProgramProfile profile) async {
    _secrets.deleteWithPrefix('${profile.id}::');
    for (final h in profile.headers) {
      if (h.sensitive && h.value.isNotEmpty) {
        _secrets.write(_secretKey(profile.id, h.name), h.value);
      }
    }
    final all = await getAll();
    final i = all.indexWhere((p) => p.id == profile.id);
    if (i >= 0) {
      all[i] = profile;
    } else {
      all.add(profile);
    }
    await _saveAll(all);
  }

  Future<void> delete(String id) async {
    _secrets.deleteWithPrefix('$id::');
    final all =
        await getAll()
          ..removeWhere((p) => p.id == id);
    await _saveAll(all);
    if (await activeId() == id) await setActive(null);
  }

  Future<String?> activeId() async =>
      (await SharedPreferences.getInstance()).getString(_activeKey);

  Future<void> setActive(String? id) async {
    final prefs = await SharedPreferences.getInstance();
    if (id == null) {
      await prefs.remove(_activeKey);
    } else {
      await prefs.setString(_activeKey, id);
    }
  }

  /// Perfil ativo com os valores sensíveis da sessão preenchidos, ou `null`.
  Future<ProgramProfile?> getActive() async {
    final id = await activeId();
    if (id == null) return null;
    for (final p in await getAll()) {
      if (p.id == id) return withSecrets(p);
    }
    return null;
  }

  /// Preenche os valores sensíveis a partir da sessão. Cabeçalhos sensíveis
  /// sem valor guardado ficam com valor vazio (e não são enviados).
  ProgramProfile withSecrets(ProgramProfile profile) => profile.copyWith(
    headers: [
      for (final h in profile.headers)
        h.sensitive
            ? h.copyWith(
              value: _secrets.read(_secretKey(profile.id, h.name)) ?? '',
            )
            : h,
    ],
  );
}
