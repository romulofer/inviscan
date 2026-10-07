import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:inviscan/l10n/app_localizations.dart';
import 'package:inviscan/models/scan_stage.dart';
import 'package:inviscan/widgets/authorization_dialog.dart';

void main() {
  Widget host(void Function(bool?) onResult, Set<ScanStage> stages) =>
      MaterialApp(
        localizationsDelegates: AppLocalizations.localizationsDelegates,
        supportedLocales: AppLocalizations.supportedLocales,
        locale: const Locale('pt'),
        home: Builder(
          builder:
              (context) => Scaffold(
                body: Center(
                  child: ElevatedButton(
                    onPressed: () async {
                      final r = await showAuthorizationDialog(
                        context,
                        domain: 'example.com',
                        activeStages: stages,
                      );
                      onResult(r);
                    },
                    child: const Text('abrir'),
                  ),
                ),
              ),
        ),
      );

  Finder startButton() => find.widgetWithText(FilledButton, 'Iniciar scan');

  testWidgets('lista o domínio e as etapas ativas', (tester) async {
    await tester.pumpWidget(host((_) {}, {ScanStage.httprobe, ScanStage.ffuf}));
    await tester.tap(find.text('abrir'));
    await tester.pumpAndSettle();

    expect(find.textContaining('example.com'), findsOneWidget);
    expect(find.text('httprobe: verifica quais respondem'), findsOneWidget);
    expect(find.text('ffuf: tentativa de nomes'), findsOneWidget);
    expect(find.text('subfinder: fontes públicas'), findsNothing);
  });

  testWidgets('botão Iniciar fica desabilitado até marcar a caixa', (
    tester,
  ) async {
    await tester.pumpWidget(host((_) {}, {ScanStage.httprobe}));
    await tester.tap(find.text('abrir'));
    await tester.pumpAndSettle();

    expect(tester.widget<FilledButton>(startButton()).onPressed, isNull);

    await tester.tap(find.byType(CheckboxListTile));
    await tester.pump();

    expect(tester.widget<FilledButton>(startButton()).onPressed, isNotNull);
  });

  testWidgets('marcar e confirmar devolve true', (tester) async {
    bool? result;
    await tester.pumpWidget(host((r) => result = r, {ScanStage.httprobe}));
    await tester.tap(find.text('abrir'));
    await tester.pumpAndSettle();

    await tester.tap(find.byType(CheckboxListTile));
    await tester.pump();
    await tester.tap(startButton());
    await tester.pumpAndSettle();

    expect(result, isTrue);
  });

  testWidgets('cancelar devolve false', (tester) async {
    bool? result;
    await tester.pumpWidget(host((r) => result = r, {ScanStage.httprobe}));
    await tester.tap(find.text('abrir'));
    await tester.pumpAndSettle();

    await tester.tap(find.text('Cancelar'));
    await tester.pumpAndSettle();

    expect(result, isFalse);
  });

  testWidgets('fechar tocando fora devolve false', (tester) async {
    bool? result;
    await tester.pumpWidget(host((r) => result = r, {ScanStage.httprobe}));
    await tester.tap(find.text('abrir'));
    await tester.pumpAndSettle();

    await tester.tapAt(const Offset(2, 2));
    await tester.pumpAndSettle();

    expect(result, isFalse);
  });

  testWidgets('o aceite não persiste: reabrir começa desmarcado', (
    tester,
  ) async {
    await tester.pumpWidget(host((_) {}, {ScanStage.httprobe}));
    await tester.tap(find.text('abrir'));
    await tester.pumpAndSettle();
    await tester.tap(find.byType(CheckboxListTile));
    await tester.pump();
    await tester.tap(startButton());
    await tester.pumpAndSettle();

    await tester.tap(find.text('abrir'));
    await tester.pumpAndSettle();

    expect(tester.widget<FilledButton>(startButton()).onPressed, isNull);
  });
}
