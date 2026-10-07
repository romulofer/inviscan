import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:provider/provider.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'package:inviscan/main.dart';
import 'package:inviscan/providers/locale_provider.dart';
import 'package:inviscan/providers/profile_provider.dart';
import 'package:inviscan/providers/theme_provider.dart';
import 'package:inviscan/screens/home_screen.dart';
import 'package:inviscan/screens/settings_screen.dart';
import 'package:inviscan/utils/log_utils.dart';
import 'package:inviscan/viewmodels/scan_viewmodel.dart';
import 'package:inviscan/l10n/app_localizations.dart';

void main() {
  setUp(() => SharedPreferences.setMockInitialValues({}));

  Widget montarApp(ThemeProvider theme) => MultiProvider(
    providers: [
      ChangeNotifierProvider(create: (_) => ScanViewModel()),
      ChangeNotifierProvider(create: (_) => LocaleProvider()),
      ChangeNotifierProvider.value(value: theme),
      ChangeNotifierProvider(create: (_) => ProfileProvider()),
    ],
    child: const MyApp(),
  );

  group('tema', () {
    testWidgets('modo escuro aplica brilho escuro', (tester) async {
      final theme = ThemeProvider();
      await theme.setMode(ThemeMode.dark);
      await tester.pumpWidget(montarApp(theme));
      await tester.pump();

      final app = tester.widget<MaterialApp>(find.byType(MaterialApp));
      expect(app.themeMode, ThemeMode.dark);
      final context = tester.element(find.byType(Scaffold));
      expect(Theme.of(context).brightness, Brightness.dark);
    });

    testWidgets('alternar o tema não exige reiniciar o app', (tester) async {
      final theme = ThemeProvider();
      await theme.setMode(ThemeMode.light);
      await tester.pumpWidget(montarApp(theme));
      await tester.pump();
      var context = tester.element(find.byType(Scaffold));
      expect(Theme.of(context).brightness, Brightness.light);

      await theme.setMode(ThemeMode.dark);
      // O MaterialApp anima a troca de tema; espera a transição terminar.
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 400));
      context = tester.element(find.byType(Scaffold));
      expect(Theme.of(context).brightness, Brightness.dark);
    });

    test('cores de log têm contraste nos dois temas', () {
      for (final b in Brightness.values) {
        for (final linha in [
          '[+] ok',
          '[*] info',
          '[!] aviso',
          '[-] erro',
          'x',
        ]) {
          final cor = LogUtils.getLogColor(linha, brightness: b);
          final fundo = b == Brightness.dark ? Colors.black : Colors.white;
          final l1 = cor.computeLuminance();
          final l2 = fundo.computeLuminance();
          final claro = l1 > l2 ? l1 : l2;
          final escuro = l1 > l2 ? l2 : l1;
          final razao = (claro + 0.05) / (escuro + 0.05);
          expect(razao, greaterThanOrEqualTo(4.5), reason: '$linha em $b');
        }
      }
    });

    testWidgets('configurações exibem o seletor de tema', (tester) async {
      final theme = ThemeProvider();
      await tester.pumpWidget(
        MultiProvider(
          providers: [
            ChangeNotifierProvider(create: (_) => LocaleProvider()),
            ChangeNotifierProvider.value(value: theme),
          ],
          child: MaterialApp(
            localizationsDelegates: AppLocalizations.localizationsDelegates,
            supportedLocales: AppLocalizations.supportedLocales,
            locale: const Locale('pt'),
            home: const SettingsScreen(),
          ),
        ),
      );
      await tester.pump(const Duration(milliseconds: 200));

      expect(find.text('Tema'), findsOneWidget);
      expect(find.byType(DropdownButton<ThemeMode>), findsOneWidget);
    });
  });

  group('acessibilidade', () {
    testWidgets('botões de ícone da tela inicial têm tooltip', (tester) async {
      await tester.pumpWidget(montarApp(ThemeProvider()));
      await tester.pump();

      final botoes = tester.widgetList<IconButton>(find.byType(IconButton));
      expect(botoes, isNotEmpty);
      for (final b in botoes) {
        expect(
          b.tooltip,
          isNotNull,
          reason: 'IconButton sem tooltip/Semantics',
        );
      }
    });

    testWidgets('tela inicial sem overflow com texto a 200% em tela estreita', (
      tester,
    ) async {
      tester.view.physicalSize = const Size(360, 740);
      tester.view.devicePixelRatio = 1.0;
      addTearDown(tester.view.reset);

      await tester.pumpWidget(
        MediaQuery(
          data: const MediaQueryData(
            size: Size(360, 740),
            textScaler: TextScaler.linear(2.0),
          ),
          child: montarApp(ThemeProvider()),
        ),
      );
      await tester.pump();

      expect(find.byType(HomeScreen), findsOneWidget);
      expect(tester.takeException(), isNull);
    });
  });
}
