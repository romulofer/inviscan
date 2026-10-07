import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:inviscan/l10n/app_localizations.dart';
import 'package:inviscan/models/scan_preset.dart';
import 'package:inviscan/models/scan_stage.dart';
import 'package:inviscan/widgets/scan_preset_selector.dart';

void main() {
  Widget host({
    required ScanPreset selected,
    Set<ScanStage> custom = const {ScanStage.httprobe},
    ValueChanged<ScanPreset>? onPreset,
    ValueChanged<Set<ScanStage>>? onCustom,
  }) => MaterialApp(
    localizationsDelegates: AppLocalizations.localizationsDelegates,
    supportedLocales: AppLocalizations.supportedLocales,
    locale: const Locale('pt'),
    home: Scaffold(
      body: SingleChildScrollView(
        child: ScanPresetSelector(
          selected: selected,
          customStages: custom,
          onPresetChanged: onPreset ?? (_) {},
          onCustomStagesChanged: onCustom ?? (_) {},
        ),
      ),
    ),
  );

  testWidgets('mostra os 4 presets e o personalizado', (tester) async {
    await tester.pumpWidget(host(selected: ScanPreset.quick));
    for (final nome in [
      'Passivo',
      'Rápido',
      'Completo',
      'Discreto',
      'Personalizado',
    ]) {
      expect(find.widgetWithText(ChoiceChip, nome), findsOneWidget);
    }
  });

  testWidgets('exibe descrição e ruído do preset selecionado', (tester) async {
    await tester.pumpWidget(host(selected: ScanPreset.passive));
    expect(
      find.text('Só consulta fontes públicas. Não envia tráfego ao alvo.'),
      findsOneWidget,
    );
    expect(find.text('Ruído no alvo: nenhum'), findsOneWidget);
  });

  testWidgets('tocar em um preset notifica a escolha', (tester) async {
    ScanPreset? escolhido;
    await tester.pumpWidget(
      host(selected: ScanPreset.quick, onPreset: (p) => escolhido = p),
    );
    await tester.tap(find.widgetWithText(ChoiceChip, 'Completo'));
    expect(escolhido, ScanPreset.complete);
  });

  testWidgets('tocar em Personalizado envia preset com as etapas atuais', (
    tester,
  ) async {
    ScanPreset? escolhido;
    await tester.pumpWidget(
      host(
        selected: ScanPreset.quick,
        custom: {ScanStage.crtsh},
        onPreset: (p) => escolhido = p,
      ),
    );
    await tester.tap(find.widgetWithText(ChoiceChip, 'Personalizado'));
    expect(escolhido?.id, ScanPreset.customId);
    expect(escolhido?.stages, {ScanStage.crtsh});
  });

  testWidgets('modo personalizado lista uma caixa por etapa', (tester) async {
    await tester.pumpWidget(
      host(selected: ScanPreset.custom({ScanStage.httprobe})),
    );
    expect(
      find.byType(CheckboxListTile),
      findsNWidgets(ScanStage.values.length),
    );
  });

  testWidgets('gowitness fica desabilitado sem httprobe', (tester) async {
    await tester.pumpWidget(
      host(
        selected: ScanPreset.custom({ScanStage.crtsh}),
        custom: {ScanStage.crtsh},
      ),
    );
    final tile = tester.widget<CheckboxListTile>(
      find.widgetWithText(CheckboxListTile, 'gowitness: screenshots'),
    );
    expect(tile.onChanged, isNull);
    expect(
      find.text('Screenshots exigem a verificação de ativos (httprobe).'),
      findsOneWidget,
    );
  });

  testWidgets('desmarcar httprobe remove gowitness junto', (tester) async {
    Set<ScanStage>? resultado;
    await tester.pumpWidget(
      host(
        selected: ScanPreset.custom({ScanStage.httprobe, ScanStage.gowitness}),
        custom: {ScanStage.httprobe, ScanStage.gowitness},
        onCustom: (s) => resultado = s,
      ),
    );
    await tester.tap(
      find.widgetWithText(
        CheckboxListTile,
        'httprobe: verifica quais respondem',
      ),
    );
    expect(resultado, isEmpty);
  });

  testWidgets('sem etapas marcadas mostra o aviso', (tester) async {
    await tester.pumpWidget(
      host(selected: ScanPreset.custom({}), custom: <ScanStage>{}),
    );
    expect(find.text('Escolha ao menos uma etapa.'), findsOneWidget);
  });
}
