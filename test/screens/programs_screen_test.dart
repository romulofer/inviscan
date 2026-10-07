import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:provider/provider.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'package:inviscan/l10n/app_localizations.dart';
import 'package:inviscan/models/program_profile.dart';
import 'package:inviscan/providers/profile_provider.dart';
import 'package:inviscan/repositories/profile_repository.dart';
import 'package:inviscan/repositories/secret_store.dart';
import 'package:inviscan/screens/program_editor_screen.dart';
import 'package:inviscan/screens/programs_screen.dart';
import 'package:inviscan/utils/header_validation.dart';

void main() {
  late ProfileProvider provider;
  late InMemorySecretStore secrets;

  Future<void> abrir(WidgetTester tester, Widget home) async {
    tester.view.physicalSize = const Size(900, 3000);
    tester.view.devicePixelRatio = 1.0;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(
      ChangeNotifierProvider<ProfileProvider>.value(
        value: provider,
        child: MaterialApp(
          localizationsDelegates: AppLocalizations.localizationsDelegates,
          supportedLocales: AppLocalizations.supportedLocales,
          locale: const Locale('pt'),
          home: home,
        ),
      ),
    );
    // Deixa a animação de entrada do FAB terminar (senão o toque não acerta).
    await tester.pump(const Duration(milliseconds: 500));
  }

  setUp(() {
    SharedPreferences.setMockInitialValues({});
    secrets = InMemorySecretStore();
    provider = ProfileProvider(repository: ProfileRepository(secrets: secrets));
  });

  group('ProgramsScreen', () {
    testWidgets('estado vazio explica para que serve', (tester) async {
      await abrir(tester, const ProgramsScreen());
      expect(find.textContaining('Nenhum programa cadastrado'), findsOneWidget);
    });

    testWidgets('lista programas com contagem de cabeçalhos e escopo', (
      tester,
    ) async {
      await provider.save(
        const ProgramProfile(
          id: 'a',
          name: 'Alpha',
          headers: [HttpHeader(name: 'X-A', value: '1')],
          scope: ScopeRules(include: ['*.a.com'], exclude: ['x.a.com']),
        ),
      );
      await abrir(tester, const ProgramsScreen());
      expect(find.text('Alpha'), findsOneWidget);
      expect(find.text('1 cabeçalho(s), 2 regra(s) de escopo'), findsOneWidget);
    });

    testWidgets('tocar ativa e desativa o programa', (tester) async {
      await provider.save(const ProgramProfile(id: 'a', name: 'Alpha'));
      await abrir(tester, const ProgramsScreen());

      await tester.tap(find.text('Alpha'));
      await tester.pump();
      expect(provider.activeId, 'a');
      expect(find.byIcon(Icons.check_circle), findsOneWidget);

      await tester.tap(find.text('Alpha'));
      await tester.pump();
      expect(provider.activeId, isNull);
    });

    testWidgets('excluir pede confirmação e remove', (tester) async {
      await provider.save(const ProgramProfile(id: 'a', name: 'Alpha'));
      await abrir(tester, const ProgramsScreen());

      await tester.tap(find.byTooltip('Remover'));
      await tester.pump(const Duration(milliseconds: 300));
      expect(find.text('Excluir este programa?'), findsOneWidget);
      await tester.tap(find.widgetWithText(TextButton, 'Cancelar'));
      await tester.pump(const Duration(milliseconds: 300));
      expect(provider.profiles, hasLength(1));

      await tester.tap(find.byTooltip('Remover'));
      await tester.pump(const Duration(milliseconds: 300));
      await tester.tap(find.widgetWithText(FilledButton, 'Remover'));
      await tester.pump(const Duration(milliseconds: 300));
      expect(provider.profiles, isEmpty);
    });

    testWidgets('botão novo abre o editor', (tester) async {
      await abrir(tester, const ProgramsScreen());
      await tester.tap(find.text('Novo programa'));
      // A rota só fica visível depois do primeiro quadro da transição.
      await tester.pump();
      await tester.pump(const Duration(milliseconds: 400));
      expect(find.byType(ProgramEditorScreen), findsOneWidget);
    });
  });

  group('ProgramEditorScreen', () {
    Future<void> preencherNome(WidgetTester tester, String nome) async {
      await tester.enterText(
        find.widgetWithText(TextFormField, 'Nome do programa'),
        nome,
      );
    }

    Future<void> salvar(WidgetTester tester) async {
      final botao = find.widgetWithText(FilledButton, 'Salvar');
      await tester.ensureVisible(botao);
      await tester.pump();
      await tester.tap(botao);
      await tester.pump(const Duration(milliseconds: 400));
    }

    testWidgets('nome é obrigatório', (tester) async {
      await abrir(tester, const ProgramEditorScreen());
      await salvar(tester);
      expect(find.text('Informe um nome.'), findsOneWidget);
      expect(provider.profiles, isEmpty);
    });

    testWidgets('salva um programa simples', (tester) async {
      await abrir(tester, const ProgramEditorScreen());
      await preencherNome(tester, 'Meu Programa');
      await salvar(tester);

      expect(provider.profiles, hasLength(1));
      expect(provider.profiles.single.name, 'Meu Programa');
      expect(provider.profiles.single.platform, ProgramPlatform.other);
    });

    testWidgets(
      'modelo HackerOne preenche X-HackerOne-Research com o usuário',
      (tester) async {
        await abrir(tester, const ProgramEditorScreen());
        await preencherNome(tester, 'H1');
        await tester.enterText(
          find.widgetWithText(TextFormField, 'Seu usuário na plataforma'),
          'meuhandle',
        );
        await tester.tap(find.byType(DropdownButtonFormField<ProgramPlatform>));
        await tester.pump(const Duration(milliseconds: 300));
        await tester.tap(find.text('HackerOne').last);
        await tester.pump(const Duration(milliseconds: 300));
        await tester.tap(find.text('Aplicar modelo de cabeçalho'));
        await tester.pump(const Duration(milliseconds: 300));
        await salvar(tester);

        final h = provider.profiles.single.headers.single;
        expect(h.name, 'X-HackerOne-Research');
        expect(h.value, 'meuhandle');
      },
    );

    testWidgets('modelo sem usuário avisa e não adiciona', (tester) async {
      await abrir(tester, const ProgramEditorScreen());
      await tester.tap(find.byType(DropdownButtonFormField<ProgramPlatform>));
      await tester.pump(const Duration(milliseconds: 300));
      await tester.tap(find.text('Bugcrowd').last);
      await tester.pump(const Duration(milliseconds: 300));
      await tester.tap(find.text('Aplicar modelo de cabeçalho'));
      await tester.pump(const Duration(milliseconds: 300));
      expect(
        find.text('Informe seu usuário para aplicar o modelo.'),
        findsOneWidget,
      );
      expect(find.byType(TextField), findsWidgets);
      expect(find.text('X-Bug-Bounty'), findsNothing);
    });

    testWidgets('plataforma sem modelo fixo manda ler o brief', (tester) async {
      await abrir(tester, const ProgramEditorScreen());
      await tester.tap(find.text('Aplicar modelo de cabeçalho'));
      await tester.pump(const Duration(milliseconds: 300));
      expect(find.textContaining('Leia o brief do programa'), findsOneWidget);
    });

    testWidgets('cabeçalho proibido (Host) impede salvar e mostra o motivo', (
      tester,
    ) async {
      await abrir(tester, const ProgramEditorScreen());
      await preencherNome(tester, 'P');
      await tester.tap(find.text('Adicionar cabeçalho'));
      await tester.pump();
      await tester.enterText(find.widgetWithText(TextField, 'Nome'), 'Host');
      await tester.enterText(find.widgetWithText(TextField, 'Valor'), 'x');
      await salvar(tester);

      expect(find.textContaining('controla o protocolo'), findsOneWidget);
      expect(provider.profiles, isEmpty);
    });

    testWidgets('cabeçalho duplicado impede salvar', (tester) async {
      await abrir(tester, const ProgramEditorScreen());
      await preencherNome(tester, 'P');
      for (var i = 0; i < 2; i++) {
        await tester.tap(find.text('Adicionar cabeçalho'));
        await tester.pump();
      }
      final nomes = find.widgetWithText(TextField, 'Nome');
      final valores = find.widgetWithText(TextField, 'Valor');
      await tester.enterText(nomes.at(0), 'X-A');
      await tester.enterText(valores.at(0), '1');
      await tester.enterText(nomes.at(1), 'x-a');
      await tester.enterText(valores.at(1), '2');
      await salvar(tester);

      expect(find.text('Cabeçalho repetido.'), findsOneWidget);
      expect(provider.profiles, isEmpty);
    });

    testWidgets('linha de cabeçalho em branco é ignorada ao salvar', (
      tester,
    ) async {
      await abrir(tester, const ProgramEditorScreen());
      await preencherNome(tester, 'P');
      await tester.tap(find.text('Adicionar cabeçalho'));
      await tester.pump();
      await salvar(tester);
      expect(provider.profiles.single.headers, isEmpty);
    });

    testWidgets('limite de cabeçalhos desabilita o botão de adicionar', (
      tester,
    ) async {
      await abrir(tester, const ProgramEditorScreen());
      for (var i = 0; i < kMaxHeaders; i++) {
        await tester.tap(find.text('Adicionar cabeçalho'));
        await tester.pump();
      }
      final botao = tester.widget<TextButton>(
        find.ancestor(
          of: find.text('Adicionar cabeçalho'),
          matching: find.byType(TextButton),
        ),
      );
      expect(botao.onPressed, isNull);
      expect(find.text('Limite de $kMaxHeaders cabeçalhos.'), findsOneWidget);
    });

    testWidgets(
      'valor sensível: fica mascarado, vai ao SecretStore e não ao disco',
      (tester) async {
        await abrir(tester, const ProgramEditorScreen());
        await preencherNome(tester, 'P');
        await tester.tap(find.text('Adicionar cabeçalho'));
        await tester.pump();
        await tester.enterText(
          find.widgetWithText(TextField, 'Nome'),
          'Authorization',
        );
        await tester.enterText(
          find.widgetWithText(TextField, 'Valor'),
          'Bearer SEGREDO',
        );
        await tester.tap(find.byType(CheckboxListTile));
        await tester.pump();

        final campo = tester.widget<TextField>(
          find.widgetWithText(TextField, 'Valor'),
        );
        expect(campo.obscureText, isTrue);

        await salvar(tester);

        final prefs = await SharedPreferences.getInstance();
        expect(prefs.getString('program_profiles'), isNot(contains('SEGREDO')));
        final id = provider.profiles.single.id;
        expect(secrets.read('$id::authorization'), 'Bearer SEGREDO');
      },
    );

    testWidgets('editar um perfil recarrega o segredo da sessão', (
      tester,
    ) async {
      await provider.save(
        const ProgramProfile(
          id: 'a',
          name: 'Alpha',
          headers: [
            HttpHeader(name: 'Authorization', value: 'SEG', sensitive: true),
          ],
        ),
      );
      await abrir(
        tester,
        ProgramEditorScreen(profile: provider.profiles.single),
      );
      final campo = tester.widget<TextField>(
        find.widgetWithText(TextField, 'Valor'),
      );
      expect(campo.controller!.text, 'SEG');
    });

    testWidgets('escopo inválido impede salvar e lista as entradas', (
      tester,
    ) async {
      await abrir(tester, const ProgramEditorScreen());
      await preencherNome(tester, 'P');
      await tester.enterText(
        find.widgetWithText(TextFormField, 'Dentro do escopo (um por linha)'),
        '*.example.com\n*.com\nexa mple',
      );
      await salvar(tester);

      expect(find.textContaining('Entradas inválidas'), findsOneWidget);
      expect(find.textContaining('*.com'), findsWidgets);
      expect(provider.profiles, isEmpty);
    });

    testWidgets('salva escopo e limites', (tester) async {
      await abrir(tester, const ProgramEditorScreen());
      await preencherNome(tester, 'P');
      await tester.enterText(
        find.widgetWithText(TextFormField, 'Dentro do escopo (um por linha)'),
        '*.example.com\nexample.com',
      );
      await tester.enterText(
        find.widgetWithText(TextFormField, 'Fora do escopo (um por linha)'),
        'admin.example.com',
      );
      await tester.enterText(
        find.widgetWithText(TextFormField, 'Requisições por segundo'),
        '5',
      );
      await tester.enterText(
        find.widgetWithText(TextFormField, 'Conexões simultâneas'),
        '3',
      );
      await salvar(tester);

      final p = provider.profiles.single;
      expect(p.scope.include, ['*.example.com', 'example.com']);
      expect(p.scope.exclude, ['admin.example.com']);
      expect(p.rateLimit.requestsPerSecond, 5);
      expect(p.rateLimit.concurrency, 3);
    });

    testWidgets('limites inválidos (0, texto, negativo) impedem salvar', (
      tester,
    ) async {
      await abrir(tester, const ProgramEditorScreen());
      await preencherNome(tester, 'P');
      await tester.enterText(
        find.widgetWithText(TextFormField, 'Requisições por segundo'),
        '0',
      );
      await salvar(tester);
      expect(find.text('Informe um número inteiro positivo.'), findsOneWidget);
      expect(provider.profiles, isEmpty);

      await tester.enterText(
        find.widgetWithText(TextFormField, 'Requisições por segundo'),
        'abc',
      );
      await salvar(tester);
      expect(provider.profiles, isEmpty);
    });

    testWidgets('importar lista: prévia e adição ao escopo sem repetir', (
      tester,
    ) async {
      await abrir(tester, const ProgramEditorScreen());
      await preencherNome(tester, 'P');
      await tester.enterText(
        find.widgetWithText(TextFormField, 'Dentro do escopo (um por linha)'),
        'a.example.com',
      );
      await tester.tap(find.text('Importar lista'));
      await tester.pump(const Duration(milliseconds: 300));
      await tester.enterText(
        find.descendant(
          of: find.byType(AlertDialog),
          matching: find.byType(TextField),
        ),
        'a.example.com\nb.example.com\n*.com',
      );
      await tester.pump();
      expect(find.text('2 válida(s), 1 ignorada(s)'), findsOneWidget);

      await tester.tap(
        find.widgetWithText(FilledButton, 'Adicionar ao escopo'),
      );
      await tester.pump(const Duration(milliseconds: 300));
      await salvar(tester);

      expect(provider.profiles.single.scope.include, [
        'a.example.com',
        'b.example.com',
      ]);
    });

    testWidgets('o resumo mostra nomes de cabeçalhos e nunca valores', (
      tester,
    ) async {
      await abrir(tester, const ProgramEditorScreen());
      await tester.tap(find.text('Adicionar cabeçalho'));
      await tester.pump();
      await tester.enterText(
        find.widgetWithText(TextField, 'Nome'),
        'X-Bug-Bounty',
      );
      await tester.enterText(
        find.widgetWithText(TextField, 'Valor'),
        'meuhandle',
      );
      await tester.pump();

      expect(find.text('O que será aplicado'), findsOneWidget);
      expect(find.textContaining('Cabeçalhos: X-Bug-Bounty'), findsOneWidget);
      expect(
        find.textContaining('Cabeçalhos: X-Bug-Bounty, meuhandle'),
        findsNothing,
      );
    });

    testWidgets('editar mantém o id e atualiza em vez de duplicar', (
      tester,
    ) async {
      await provider.save(const ProgramProfile(id: 'a', name: 'Alpha'));
      await abrir(
        tester,
        ProgramEditorScreen(profile: provider.profiles.single),
      );
      await preencherNome(tester, 'Beta');
      await salvar(tester);

      expect(provider.profiles, hasLength(1));
      expect(provider.profiles.single.id, 'a');
      expect(provider.profiles.single.name, 'Beta');
    });
  });
}
