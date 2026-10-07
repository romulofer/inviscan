import 'package:flutter/foundation.dart';

import '../models/program_profile.dart';
import '../repositories/profile_repository.dart';

/// Perfis de programa e qual está ativo.
class ProfileProvider extends ChangeNotifier {
  ProfileProvider({ProfileRepository? repository})
    : _repo = repository ?? ProfileRepository();

  final ProfileRepository _repo;

  List<ProgramProfile> _profiles = [];
  String? _activeId;
  bool _loaded = false;

  List<ProgramProfile> get profiles => List.unmodifiable(_profiles);
  String? get activeId => _activeId;
  bool get loaded => _loaded;

  /// Perfil ativo (sem os valores sensíveis da sessão), ou `null`.
  ProgramProfile? get active {
    for (final p in _profiles) {
      if (p.id == _activeId) return p;
    }
    return null;
  }

  Future<void> load() async {
    _profiles = await _repo.getAll();
    final id = await _repo.activeId();
    _activeId = _profiles.any((p) => p.id == id) ? id : null;
    _loaded = true;
    notifyListeners();
  }

  Future<void> save(ProgramProfile profile) async {
    await _repo.save(profile);
    final i = _profiles.indexWhere((p) => p.id == profile.id);
    if (i >= 0) {
      _profiles[i] = profile;
    } else {
      _profiles.add(profile);
    }
    notifyListeners();
  }

  Future<void> delete(String id) async {
    await _repo.delete(id);
    _profiles.removeWhere((p) => p.id == id);
    if (_activeId == id) _activeId = null;
    notifyListeners();
  }

  Future<void> setActive(String? id) async {
    if (_activeId == id) return;
    _activeId = id;
    await _repo.setActive(id);
    notifyListeners();
  }

  /// Perfil com os valores sensíveis da sessão preenchidos.
  ProgramProfile withSecrets(ProgramProfile p) => _repo.withSecrets(p);

  /// Perfil ativo pronto para uso em um scan (com segredos da sessão).
  ProgramProfile? get activeForScan {
    final a = active;
    return a == null ? null : _repo.withSecrets(a);
  }
}
