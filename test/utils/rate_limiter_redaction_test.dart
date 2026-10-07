import 'package:flutter_test/flutter_test.dart';
import 'package:inviscan/models/program_profile.dart';
import 'package:inviscan/utils/rate_limiter.dart';
import 'package:inviscan/utils/redaction.dart';

void main() {
  group('RateLimiter', () {
    test('espaça as chamadas pelo intervalo (10/s = 100 ms)', () async {
      var agora = DateTime(2025);
      final esperas = <Duration>[];
      final limiter = RateLimiter(
        perSecond: 10,
        now: () => agora,
        delay: (d) async => esperas.add(d),
      );

      await limiter.acquire(); // primeira: imediata
      await limiter.acquire(); // 100 ms
      await limiter.acquire(); // 200 ms

      expect(esperas, [
        const Duration(milliseconds: 100),
        const Duration(milliseconds: 200),
      ]);
    });

    test('depois de ociosidade a próxima chamada é imediata', () async {
      var agora = DateTime(2025);
      final esperas = <Duration>[];
      final limiter = RateLimiter(
        perSecond: 2,
        now: () => agora,
        delay: (d) async => esperas.add(d),
      );
      await limiter.acquire();
      agora = agora.add(const Duration(seconds: 5));
      await limiter.acquire();
      expect(esperas, isEmpty);
    });

    test('taxa real: 5 chamadas a 20/s levam pelo menos ~200 ms', () async {
      final limiter = RateLimiter(perSecond: 20);
      final sw = Stopwatch()..start();
      for (var i = 0; i < 5; i++) {
        await limiter.acquire();
      }
      expect(sw.elapsedMilliseconds, greaterThanOrEqualTo(180));
    });
  });

  group('redaction', () {
    test('mascara só o valor de cabeçalho sensível', () {
      expect(
        maskedHeaderLine(
          const HttpHeader(
            name: 'Authorization',
            value: 'Bearer abc',
            sensitive: true,
          ),
        ),
        'Authorization: ****',
      );
      expect(
        maskedHeaderLine(const HttpHeader(name: 'X-Bug-Bounty', value: 'eu')),
        'X-Bug-Bounty: eu',
      );
    });

    test('HttpHeader.toString nunca expõe valor sensível', () {
      const h = HttpHeader(name: 'Cookie', value: 'sid=123', sensitive: true);
      expect(h.toString(), isNot(contains('sid=123')));
    });

    test('redactSecrets troca todas as ocorrências', () {
      expect(
        redactSecrets('curl -H "Authorization: tok123" tok123', ['tok123']),
        'curl -H "Authorization: ****" ****',
      );
    });

    test('segredo que contém outro: o mais longo é trocado primeiro', () {
      expect(redactSecrets('abcd', ['ab', 'abcd']), '****');
    });

    test('ignora segredos vazios', () {
      expect(redactSecrets('texto', ['']), 'texto');
    });

    test('secretValues devolve só valores sensíveis não vazios', () {
      expect(
        secretValues(const [
          HttpHeader(name: 'A', value: 'x'),
          HttpHeader(name: 'B', value: 'seg', sensitive: true),
          HttpHeader(name: 'C', value: '', sensitive: true),
        ]),
        ['seg'],
      );
    });
  });

  group('serialização de perfil', () {
    test('valor sensível não vai para o JSON', () {
      const h = HttpHeader(
        name: 'Authorization',
        value: 'segredo',
        sensitive: true,
      );
      expect(h.toJson()['value'], '');
      expect(h.toJson().toString(), isNot(contains('segredo')));
    });

    test('perfil faz ida e volta sem perder dados não sensíveis', () {
      const p = ProgramProfile(
        id: 'p1',
        name: 'Programa X',
        platform: ProgramPlatform.bugcrowd,
        username: 'eu',
        headers: [
          HttpHeader(name: 'X-Bug-Bounty', value: 'eu'),
          HttpHeader(name: 'Authorization', value: 'seg', sensitive: true),
        ],
        userAgent: 'UA',
        applyHeadersToScreenshots: false,
        scope: ScopeRules(include: ['*.x.com'], exclude: ['a.x.com']),
        rateLimit: RateLimit(requestsPerSecond: 5, concurrency: 2),
        notes: 'n',
      );
      final back = ProgramProfile.fromJson(p.toJson());
      expect(back.id, 'p1');
      expect(back.platform, ProgramPlatform.bugcrowd);
      expect(
        back.headers.first,
        const HttpHeader(name: 'X-Bug-Bounty', value: 'eu'),
      );
      expect(back.headers.last.value, '');
      expect(back.headers.last.sensitive, isTrue);
      expect(back.userAgent, 'UA');
      expect(back.applyHeadersToScreenshots, isFalse);
      expect(back.scope.include, ['*.x.com']);
      expect(back.scope.exclude, ['a.x.com']);
      expect(back.rateLimit.requestsPerSecond, 5);
      expect(back.rateLimit.concurrency, 2);
    });

    test('JSON antigo ou incompleto usa padrões', () {
      final p = ProgramProfile.fromJson({'id': 'x'});
      expect(p.name, '');
      expect(p.platform, ProgramPlatform.other);
      expect(p.headers, isEmpty);
      expect(p.applyHeadersToScreenshots, isTrue);
      expect(p.scope.isEmpty, isTrue);
      expect(p.rateLimit.isEmpty, isTrue);
    });

    test('plataforma desconhecida vira other', () {
      expect(ProgramPlatform.fromName('zzz'), ProgramPlatform.other);
      expect(ProgramPlatform.fromName(null), ProgramPlatform.other);
    });
  });
}
