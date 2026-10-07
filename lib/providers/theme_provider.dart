import 'package:flutter/material.dart';
import 'package:shared_preferences/shared_preferences.dart';

/// Guarda o modo de tema (claro, escuro ou do sistema) e persiste a escolha.
///
/// Diferente do idioma, aqui o padrão é seguir o sistema: tema escuro em
/// dispositivo escuro é o comportamento esperado.
class ThemeProvider extends ChangeNotifier {
  static const _prefsKey = 'app_theme_mode';
  static const defaultMode = ThemeMode.system;

  ThemeMode _mode = defaultMode;
  ThemeMode get mode => _mode;

  /// Carrega a preferência salva. Chamar antes de `runApp`.
  Future<void> load() async {
    final prefs = await SharedPreferences.getInstance();
    final name = prefs.getString(_prefsKey);
    for (final m in ThemeMode.values) {
      if (m.name == name) {
        _mode = m;
        break;
      }
    }
    notifyListeners();
  }

  Future<void> setMode(ThemeMode mode) async {
    if (_mode == mode) return;
    _mode = mode;
    notifyListeners();
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString(_prefsKey, mode.name);
  }
}
