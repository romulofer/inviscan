import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:inviscan/l10n/app_localizations.dart';
import 'package:inviscan/models/program_profile.dart';
import 'package:inviscan/widgets/profile_summary.dart';

void main() {
  Future<void> montar(
    WidgetTester tester,
    ProgramProfile p, {
    String locale = 'pt',
  }) => tester.pumpWidget(
    MaterialApp(
      localizationsDelegates: AppLocalizations.localizationsDelegates,
      supportedLocales: AppLocalizations.supportedLocales,
      locale: Locale(locale),
      home: Scaffold(
        body: SingleChildScrollView(child: ProfileSummary(profile: p)),
      ),
    ),
  );

  testWidgets('mostra só os NOMES dos cabeçalhos, nunca os valores', (
    tester,
  ) async {
    await montar(
      tester,
      const ProgramProfile(
        id: 'p',
        name: 'P',
        headers: [
          HttpHeader(name: 'X-Bug-Bounty', value: 'meuhandle'),
          HttpHeader(name: 'Authorization', value: 'SEGREDO', sensitive: true),
        ],
        userAgent: 'UA-secreto',
      ),
    );
    expect(
      find.text('Cabeçalhos: X-Bug-Bounty, Authorization, User-Agent'),
      findsOneWidget,
    );
    expect(find.textContaining('meuhandle'), findsNothing);
    expect(find.textContaining('SEGREDO'), findsNothing);
    expect(find.textContaining('UA-secreto'), findsNothing);
  });

  testWidgets('diz quais ferramentas enviam e quais não enviam cabeçalhos', (
    tester,
  ) async {
    await montar(
      tester,
      const ProgramProfile(
        id: 'p',
        name: 'P',
        headers: [HttpHeader(name: 'X-A', value: '1')],
      ),
    );
    expect(
      find.textContaining('Enviam cabeçalhos: ffuf, prober nativo e gowitness'),
      findsOneWidget,
    );
    expect(
      find.textContaining(
        'Não enviam cabeçalhos: subfinder, assetfinder, crt.sh',
      ),
      findsOneWidget,
    );
    expect(find.textContaining('httprobe e nmap'), findsOneWidget);
  });

  testWidgets('sem cabeçalhos: avisa que nada será enviado', (tester) async {
    await montar(tester, const ProgramProfile(id: 'p', name: 'P'));
    expect(find.text('Nenhum cabeçalho será enviado.'), findsOneWidget);
    expect(find.textContaining('Enviam cabeçalhos'), findsNothing);
  });

  testWidgets('escopo: contagens na ordem certa (dentro e fora)', (
    tester,
  ) async {
    await montar(
      tester,
      const ProgramProfile(
        id: 'p',
        name: 'P',
        scope: ScopeRules(
          include: ['a.com', 'b.com', 'c.com'],
          exclude: ['x.com'],
        ),
      ),
    );
    expect(find.text('Escopo: 3 regra(s) dentro, 1 fora.'), findsOneWidget);
  });

  testWidgets('sem escopo: avisa que nada será bloqueado', (tester) async {
    await montar(tester, const ProgramProfile(id: 'p', name: 'P'));
    expect(
      find.text('Escopo não informado: nada será bloqueado.'),
      findsOneWidget,
    );
  });

  testWidgets('limites: taxa e conexões na ordem certa; vazio vira padrão', (
    tester,
  ) async {
    await montar(
      tester,
      const ProgramProfile(
        id: 'p',
        name: 'P',
        rateLimit: RateLimit(requestsPerSecond: 5, concurrency: 3),
      ),
    );
    expect(find.text('Limites: 5 req/s, 3 conexões.'), findsOneWidget);

    await montar(
      tester,
      const ProgramProfile(
        id: 'p',
        name: 'P',
        rateLimit: RateLimit(requestsPerSecond: 7),
      ),
    );
    expect(find.text('Limites: 7 req/s, padrão conexões.'), findsOneWidget);
  });

  testWidgets('avisa sobre cabeçalho sensível sem valor na sessão', (
    tester,
  ) async {
    await montar(
      tester,
      const ProgramProfile(
        id: 'p',
        name: 'P',
        headers: [
          HttpHeader(name: 'Authorization', value: '', sensitive: true),
        ],
      ),
    );
    expect(
      find.textContaining('sem valor nesta sessão: Authorization'),
      findsOneWidget,
    );
  });

  testWidgets('funciona em inglês', (tester) async {
    await montar(
      tester,
      const ProgramProfile(
        id: 'p',
        name: 'P',
        headers: [HttpHeader(name: 'X-A', value: '1')],
        scope: ScopeRules(include: ['a.com'], exclude: ['b.com', 'c.com']),
      ),
      locale: 'en',
    );
    expect(find.text('What will be applied'), findsOneWidget);
    expect(find.text('Headers: X-A'), findsOneWidget);
    expect(find.text('Scope: 1 rule(s) in, 2 out.'), findsOneWidget);
  });
}
