import 'package:flutter_test/flutter_test.dart';
import 'package:inviscan/models/program_profile.dart';
import 'package:inviscan/utils/profile_args.dart';

void main() {
  const idHeader = HttpHeader(name: 'X-Bug-Bounty', value: 'meuhandle');
  const authHeader = HttpHeader(
    name: 'Authorization',
    value: 'Bearer tok',
    sensitive: true,
  );

  ProgramProfile perfil({
    List<HttpHeader> headers = const [idHeader, authHeader],
    String? ua,
    bool screenshots = true,
    RateLimit rate = const RateLimit(),
  }) => ProgramProfile(
    id: 'p',
    name: 'P',
    headers: headers,
    userAgent: ua,
    applyHeadersToScreenshots: screenshots,
    rateLimit: rate,
  );

  group('headersFor', () {
    test('ffuf e prober recebem todos os cabeçalhos com valor', () {
      expect(headersFor(perfil(), HeaderTarget.ffuf), [idHeader, authHeader]);
      expect(headersFor(perfil(), HeaderTarget.prober), [idHeader, authHeader]);
    });

    test('gowitness NUNCA recebe cabeçalho sensível', () {
      expect(headersFor(perfil(), HeaderTarget.gowitness), [idHeader]);
    });

    test('gowitness não recebe nada se o perfil desligou screenshots', () {
      expect(
        headersFor(perfil(screenshots: false), HeaderTarget.gowitness),
        isEmpty,
      );
    });

    test('descarta cabeçalho sem nome e sensível sem valor', () {
      final p = perfil(
        headers: const [
          HttpHeader(name: '', value: 'x'),
          HttpHeader(name: 'Authorization', value: '', sensitive: true),
          idHeader,
        ],
      );
      expect(headersFor(p, HeaderTarget.ffuf), [idHeader]);
    });

    test('apara espaços de nome e valor', () {
      final p = perfil(
        headers: const [HttpHeader(name: ' X-A ', value: ' v ')],
      );
      final h = headersFor(p, HeaderTarget.ffuf).single;
      expect(h.name, 'X-A');
      expect(h.value, 'v');
    });
  });

  group('ffufProfileArgs', () {
    test('um -H por cabeçalho, como itens separados da lista', () {
      expect(ffufProfileArgs(perfil()), [
        '-H',
        'X-Bug-Bounty: meuhandle',
        '-H',
        'Authorization: Bearer tok',
      ]);
    });

    test('valor com espaços e aspas continua um único argumento', () {
      final p = perfil(
        headers: const [HttpHeader(name: 'X-A', value: 'a "b" c; -mc 500')],
      );
      expect(ffufProfileArgs(p), ['-H', 'X-A: a "b" c; -mc 500']);
    });

    test('inclui User-Agent como cabeçalho', () {
      expect(ffufProfileArgs(perfil(headers: const [], ua: 'Pesq/1.0')), [
        '-H',
        'User-Agent: Pesq/1.0',
      ]);
    });

    test('inclui taxa e threads', () {
      final a = ffufProfileArgs(
        perfil(
          headers: const [],
          rate: const RateLimit(requestsPerSecond: 5, concurrency: 2),
        ),
      );
      expect(a, ['-rate', '5', '-t', '2']);
    });

    test('perfil vazio não gera argumentos', () {
      expect(ffufProfileArgs(perfil(headers: const [])), isEmpty);
    });

    test('taxa zero ou negativa é ignorada', () {
      expect(
        ffufProfileArgs(
          perfil(
            headers: const [],
            rate: const RateLimit(requestsPerSecond: 0, concurrency: -1),
          ),
        ),
        isEmpty,
      );
    });
  });

  group('gowitnessProfileArgs', () {
    test('usa --chrome-header e não inclui sensíveis', () {
      final a = gowitnessProfileArgs(perfil(ua: 'UA'));
      expect(a, [
        '--chrome-header',
        'X-Bug-Bounty: meuhandle',
        '--chrome-user-agent',
        'UA',
      ]);
      expect(a.join(' '), isNot(contains('Bearer tok')));
    });

    test('threads vêm da concorrência', () {
      expect(
        gowitnessProfileArgs(
          perfil(headers: const [], rate: const RateLimit(concurrency: 3)),
        ),
        ['--threads', '3'],
      );
    });

    test(
      'screenshots desligado: sem cabeçalho nem User-Agent, mas com threads',
      () {
        expect(
          gowitnessProfileArgs(
            perfil(
              ua: 'UA',
              screenshots: false,
              rate: const RateLimit(concurrency: 3),
            ),
          ),
          ['--threads', '3'],
        );
      },
    );
  });

  group('outras ferramentas', () {
    const rate = RateLimit(requestsPerSecond: 7, concurrency: 4);
    test('subfinder: -rl', () {
      expect(subfinderProfileArgs(perfil(rate: rate)), ['-rl', '7']);
      expect(subfinderProfileArgs(perfil()), isEmpty);
    });

    test('httprobe: só concorrência, nunca cabeçalho', () {
      expect(httprobeProfileArgs(perfil(rate: rate)), ['-c', '4']);
      expect(httprobeProfileArgs(perfil()), isEmpty);
    });

    test('nmap: só --max-rate, nunca cabeçalho', () {
      final a = nmapProfileArgs(perfil(rate: rate));
      expect(a, ['--max-rate', '7']);
      expect(a.join(' '), isNot(contains('meuhandle')));
    });
  });
}
