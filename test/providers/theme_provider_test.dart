import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'package:inviscan/providers/theme_provider.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  group('ThemeProvider', () {
    setUp(() => SharedPreferences.setMockInitialValues({}));

    test('começa seguindo o sistema', () {
      expect(ThemeProvider().mode, ThemeMode.system);
    });

    test('load sem preferência salva mantém o sistema', () async {
      final provider = ThemeProvider();
      await provider.load();
      expect(provider.mode, ThemeMode.system);
    });

    test('setMode muda o modo, notifica e persiste', () async {
      final provider = ThemeProvider();
      var notificacoes = 0;
      provider.addListener(() => notificacoes++);

      await provider.setMode(ThemeMode.dark);

      expect(provider.mode, ThemeMode.dark);
      expect(notificacoes, 1);
      final prefs = await SharedPreferences.getInstance();
      expect(prefs.getString('app_theme_mode'), 'dark');
    });

    test('setMode com o mesmo valor não notifica', () async {
      final provider = ThemeProvider();
      var notificacoes = 0;
      provider.addListener(() => notificacoes++);

      await provider.setMode(ThemeMode.system);

      expect(notificacoes, 0);
    });

    test('load restaura a preferência salva', () async {
      SharedPreferences.setMockInitialValues({'app_theme_mode': 'light'});
      final provider = ThemeProvider();
      await provider.load();
      expect(provider.mode, ThemeMode.light);
    });

    test('load ignora valor salvo inválido', () async {
      SharedPreferences.setMockInitialValues({'app_theme_mode': 'roxo'});
      final provider = ThemeProvider();
      await provider.load();
      expect(provider.mode, ThemeMode.system);
    });
  });
}
