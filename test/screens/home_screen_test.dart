import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:provider/provider.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'package:inviscan/l10n/app_localizations.dart';
import 'package:inviscan/models/program_profile.dart';
import 'package:inviscan/models/scan_preset.dart';
import 'package:inviscan/providers/profile_provider.dart';
import 'package:inviscan/repositories/profile_repository.dart';
import 'package:inviscan/repositories/secret_store.dart';
import 'package:inviscan/screens/home_screen.dart';
import 'package:inviscan/screens/scan_screen.dart';
import 'package:inviscan/viewmodels/scan_viewmodel.dart';

class _FakeViewModel extends ScanViewModel {
  final List<(String, ScanPreset)> calls = [];
  final List<ProgramProfile?> profiles = [];

  @override
  Future<void> scan(
    String domain,
    AppLocalizations l10n, {
    ScanPreset preset = ScanPreset.defaultPreset,
    ProgramProfile? profile,
  }) async {
    calls.add((domain, preset));
    profiles.add(profile);
  }
}

void main() {
  late _FakeViewModel vm;
  late ProfileProvider profiles;

  Future<void> abrir(WidgetTester tester) async {
    tester.view.physicalSize = const Size(800, 1400);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(
      MultiProvider(
        providers: [
          ChangeNotifierProvider<ScanViewModel>.value(value: vm),
          ChangeNotifierProvider<ProfileProvider>.value(value: profiles),
        ],
        child: MaterialApp(
          localizationsDelegates: AppLocalizations.localizationsDelegates,
          supportedLocales: AppLocalizations.supportedLocales,
          locale: const Locale('pt'),
          home: const HomeScreen(),
        ),
      ),
    );
    // Carrega o preset salvo (assíncrono).
    await tester.pump(const Duration(milliseconds: 50));
  }

  Future<void> escanear(WidgetTester tester, String dominio) async {
    await tester.enterText(find.byType(TextField), dominio);
    await tester.tap(find.widgetWithText(ElevatedButton, 'Escanear'));
    await tester.pump(const Duration(milliseconds: 400));
  }

  setUp(() {
    SharedPreferences.setMockInitialValues({});
    vm = _FakeViewModel();
    profiles = ProfileProvider(
      repository: ProfileRepository(secrets: InMemorySecretStore()),
    );
  });

  testWidgets('preset padrão é o Rápido', (tester) async {
    await abrir(tester);
    final chip = tester.widget<ChoiceChip>(
      find.widgetWithText(ChoiceChip, 'Rápido'),
    );
    expect(chip.selected, isTrue);
  });

  testWidgets('scan com etapa ativa abre o diálogo e não inicia sem aceite', (
    tester,
  ) async {
    await abrir(tester);
    await escanear(tester, 'example.com');

    expect(find.text('Confirmar autorização'), findsOneWidget);
    expect(find.byType(ScanScreen), findsNothing);
    expect(vm.calls, isEmpty);
  });

  testWidgets('cancelar o diálogo não inicia o scan', (tester) async {
    await abrir(tester);
    await escanear(tester, 'example.com');
    await tester.tap(find.text('Cancelar'));
    await tester.pump(const Duration(milliseconds: 400));

    expect(find.byType(ScanScreen), findsNothing);
    expect(vm.calls, isEmpty);
  });

  testWidgets('aceitar o diálogo inicia o scan com o preset escolhido', (
    tester,
  ) async {
    await abrir(tester);
    await escanear(tester, 'example.com');
    await tester.tap(find.byType(CheckboxListTile));
    await tester.pump();
    await tester.tap(find.widgetWithText(FilledButton, 'Iniciar scan'));
    await tester.pump(const Duration(milliseconds: 400));
    await tester.pump(const Duration(milliseconds: 400));

    expect(find.byType(ScanScreen), findsOneWidget);
    expect(vm.calls, hasLength(1));
    expect(vm.calls.single.$1, 'example.com');
    expect(vm.calls.single.$2, ScanPreset.quick);
  });

  testWidgets('scan Passivo inicia direto, sem diálogo', (tester) async {
    await abrir(tester);
    await tester.tap(find.widgetWithText(ChoiceChip, 'Passivo'));
    await tester.pump();
    await escanear(tester, 'example.com');
    await tester.pump(const Duration(milliseconds: 400));

    expect(find.text('Confirmar autorização'), findsNothing);
    expect(find.byType(ScanScreen), findsOneWidget);
    expect(vm.calls.single.$2, ScanPreset.passive);
  });

  testWidgets('domínio inválido não abre diálogo nem inicia scan', (
    tester,
  ) async {
    await abrir(tester);
    await escanear(tester, 'exa mple;rm');

    expect(find.text('Confirmar autorização'), findsNothing);
    expect(vm.calls, isEmpty);
  });

  testWidgets('lembra o preset escolhido na próxima abertura', (tester) async {
    await abrir(tester);
    await tester.tap(find.widgetWithText(ChoiceChip, 'Completo'));
    await tester.pump();

    await tester.pumpWidget(const SizedBox());
    await abrir(tester);

    final chip = tester.widget<ChoiceChip>(
      find.widgetWithText(ChoiceChip, 'Completo'),
    );
    expect(chip.selected, isTrue);
  });

  testWidgets('personalizado sem etapas avisa e não inicia', (tester) async {
    await abrir(tester);
    await tester.tap(find.widgetWithText(ChoiceChip, 'Personalizado'));
    await tester.pump();
    // Desmarca a única etapa ativa do conjunto inicial (httprobe) e as demais.
    for (final nome in [
      'subfinder: fontes públicas',
      'assetfinder: fontes públicas',
      'crt.sh: certificados SSL',
      'httprobe: verifica quais respondem',
    ]) {
      await tester.tap(find.widgetWithText(CheckboxListTile, nome));
      await tester.pump();
    }
    await escanear(tester, 'example.com');

    // Um é o aviso do seletor, o outro o SnackBar disparado ao tentar iniciar.
    expect(find.text('Escolha ao menos uma etapa.'), findsNWidgets(2));
    expect(find.text('Confirmar autorização'), findsNothing);
    expect(vm.calls, isEmpty);
  });

  group('perfil de programa', () {
    const programa = ProgramProfile(
      id: 'p1',
      name: 'Programa X',
      headers: [
        HttpHeader(name: 'X-Bug-Bounty', value: 'meuhandle'),
        HttpHeader(
          name: 'Authorization',
          value: 'Bearer SEGREDO',
          sensitive: true,
        ),
      ],
      scope: ScopeRules(include: ['*.example.com']),
    );

    Future<void> comPerfil(WidgetTester tester) async {
      await profiles.save(programa);
      await profiles.setActive('p1');
      await abrir(tester);
    }

    testWidgets('sem perfis, o seletor de programa não aparece', (
      tester,
    ) async {
      await abrir(tester);
      expect(find.text('Programa'), findsNothing);
    });

    testWidgets('com perfis, o seletor aparece e mostra o ativo', (
      tester,
    ) async {
      await comPerfil(tester);
      expect(find.text('Programa X'), findsWidgets);
    });

    testWidgets('o diálogo mostra o programa e os NOMES dos cabeçalhos', (
      tester,
    ) async {
      await comPerfil(tester);
      await escanear(tester, 'example.com');

      expect(find.text('Programa: Programa X'), findsOneWidget);
      expect(find.textContaining('X-Bug-Bounty'), findsWidgets);
      expect(find.textContaining('meuhandle'), findsNothing);
      expect(find.textContaining('SEGREDO'), findsNothing);
    });

    testWidgets('aceitar inicia o scan levando o perfil', (tester) async {
      await comPerfil(tester);
      await escanear(tester, 'example.com');
      await tester.tap(find.byType(CheckboxListTile));
      await tester.pump();
      await tester.tap(find.widgetWithText(FilledButton, 'Iniciar scan'));
      await tester.pump(const Duration(milliseconds: 400));
      await tester.pump(const Duration(milliseconds: 400));

      expect(vm.profiles.single?.id, 'p1');
      expect(vm.profiles.single?.name, 'Programa X');
    });

    testWidgets('domínio fora do escopo é barrado antes de abrir o scan', (
      tester,
    ) async {
      await comPerfil(tester);
      await escanear(tester, 'outro.com');

      expect(
        find.text('outro.com está fora do escopo de Programa X.'),
        findsOneWidget,
      );
      expect(find.text('Confirmar autorização'), findsNothing);
      expect(find.byType(ScanScreen), findsNothing);
      expect(vm.calls, isEmpty);
    });

    testWidgets('escolher "Sem perfil" desativa o programa', (tester) async {
      await comPerfil(tester);
      await tester.tap(find.byType(DropdownButtonFormField<String?>));
      await tester.pump(const Duration(milliseconds: 300));
      await tester.tap(find.text('Sem perfil').last);
      await tester.pump(const Duration(milliseconds: 300));

      expect(profiles.activeId, isNull);
    });

    testWidgets(
      'scan passivo com perfil ativo inicia direto, levando o perfil',
      (tester) async {
        await comPerfil(tester);
        await tester.tap(find.widgetWithText(ChoiceChip, 'Passivo'));
        await tester.pump();
        await escanear(tester, 'example.com');
        await tester.pump(const Duration(milliseconds: 400));

        expect(find.text('Confirmar autorização'), findsNothing);
        expect(vm.profiles.single?.id, 'p1');
      },
    );
  });
}
