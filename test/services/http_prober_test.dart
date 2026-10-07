import 'dart:async';
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';

import 'package:inviscan/models/program_profile.dart';
import 'package:inviscan/services/probe/http_prober.dart';
import 'package:inviscan/utils/scope_matcher.dart';

/// Servidor local que registra os cabeçalhos recebidos.
class _Server {
  _Server._(this.server, this.requests);
  final HttpServer server;
  final List<HttpHeaders> requests;

  String get host => '127.0.0.1:${server.port}';
  String get altHost => 'localhost:${server.port}';

  static Future<_Server> start(
    FutureOr<void> Function(HttpRequest) handler, {
    bool tls = false,
  }) async {
    final requests = <HttpHeaders>[];
    final HttpServer s;
    if (tls) {
      final ctx =
          SecurityContext()
            ..useCertificateChain('test/fixtures/cert.pem')
            ..usePrivateKey('test/fixtures/key.pem');
      s = await HttpServer.bindSecure(InternetAddress.loopbackIPv4, 0, ctx);
    } else {
      s = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    }
    s.listen((req) async {
      requests.add(req.headers);
      await handler(req);
    });
    return _Server._(s, requests);
  }

  Future<void> close() => server.close(force: true);
}

Future<void> _html(HttpRequest r, String body, {int status = 200}) async {
  r.response
    ..statusCode = status
    ..headers.contentType = ContentType.html
    ..headers.set('Server', 'TestServer/1.0')
    ..headers.set('X-Powered-By', 'PHP/8.2')
    ..write(body);
  await r.response.close();
}

void main() {
  final servers = <_Server>[];
  Future<_Server> serve(
    FutureOr<void> Function(HttpRequest) h, {
    bool tls = false,
  }) async {
    final s = await _Server.start(h, tls: tls);
    servers.add(s);
    return s;
  }

  tearDown(() async {
    for (final s in servers) {
      await s.close();
    }
    servers.clear();
  });

  group('metadados', () {
    test('coleta status, título, servidor, tecnologia e tipo', () async {
      final s = await serve(
        (r) => _html(
          r,
          '<html><head><title>  Painel \n Admin </title></head></html>',
        ),
      );
      final results = await HttpProber().probe([s.host]);

      expect(results, hasLength(1)); // só http responde nessa porta
      final r = results.single;
      expect(r.url, 'http://${s.host}');
      expect(r.statusCode, 200);
      expect(r.title, 'Painel Admin');
      expect(r.server, 'TestServer/1.0');
      expect(r.poweredBy, 'PHP/8.2');
      expect(r.contentType, 'text/html');
      expect(r.tlsInvalid, isFalse);
      expect(r.durationMs, greaterThanOrEqualTo(0));
    });

    test('guarda só os nomes dos cookies, nunca os valores', () async {
      final s = await serve((r) async {
        r.response.headers.add('Set-Cookie', 'PHPSESSID=segredo123; Path=/');
        r.response.headers.add('Set-Cookie', 'lang=pt');
        await r.response.close();
      });
      final r = (await HttpProber().probe([s.host])).single;
      expect(r.cookieNames, ['PHPSESSID', 'lang']);
      expect(r.toJson().toString(), isNot(contains('segredo123')));
    });

    test('título só é lido de respostas HTML', () async {
      final s = await serve((r) async {
        r.response.headers.contentType = ContentType.json;
        r.response.write('<title>não é título</title>');
        await r.response.close();
      });
      expect((await HttpProber().probe([s.host])).single.title, isNull);
    });

    test('resposta sem título devolve null', () async {
      final s = await serve((r) => _html(r, '<html>sem título</html>'));
      expect((await HttpProber().probe([s.host])).single.title, isNull);
    });

    test('limita o título a 256 caracteres', () async {
      final s = await serve((r) => _html(r, '<title>${'a' * 500}</title>'));
      expect((await HttpProber().probe([s.host])).single.title, hasLength(256));
    });

    test('status de erro (404, 500) também conta como ativo', () async {
      final s = await serve((r) => _html(r, 'x', status: 404));
      expect((await HttpProber().probe([s.host])).single.statusCode, 404);
    });
  });

  group('atividade', () {
    test('host sem servidor não gera resultado', () async {
      final s = await serve((r) => _html(r, 'x'));
      final porta = s.server.port;
      await s.close();
      expect(await HttpProber().probe(['127.0.0.1:$porta']), isEmpty);
    });

    test('vários hosts: devolve só os ativos, na ordem', () async {
      final a = await serve((r) => _html(r, 'a'));
      final b = await serve((r) => _html(r, 'b'));
      final results = await HttpProber().probe([
        b.host,
        '127.0.0.1:1', // fechado
        a.host,
      ]);
      expect(results.map((r) => r.host), [b.host, a.host]);
    });

    test(
      'HTTPS com certificado autoassinado responde e marca tlsInvalid',
      () async {
        final s = await serve(
          (r) => _html(r, '<title>seguro</title>'),
          tls: true,
        );
        final results = await HttpProber().probe([s.host]);
        expect(results, hasLength(1));
        expect(results.single.url, 'https://${s.host}');
        expect(results.single.tlsInvalid, isTrue);
        expect(results.single.title, 'seguro');
      },
    );

    test('lista vazia devolve vazio', () async {
      expect(await HttpProber().probe([]), isEmpty);
    });

    test('timeout: servidor que não responde é tratado como inativo', () async {
      final s = await serve((r) async {
        await Future<void>.delayed(const Duration(seconds: 5));
      });
      final sw = Stopwatch()..start();
      final results = await HttpProber(
        timeout: const Duration(milliseconds: 300),
      ).probe([s.host]);
      expect(results, isEmpty);
      expect(sw.elapsed, lessThan(const Duration(seconds: 3)));
    });

    test('lê no máximo maxBodyBytes e não trava com corpo enorme', () async {
      final s = await serve((r) async {
        r.response.headers.contentType = ContentType.html;
        r.response.write('<title>topo</title>');
        for (var i = 0; i < 2000; i++) {
          r.response.write('x' * 1024);
        }
        await r.response.close();
      });
      final r = (await HttpProber(maxBodyBytes: 4096).probe([s.host])).single;
      expect(r.title, 'topo');
    });
  });

  group('cabeçalhos do perfil', () {
    test('envia cabeçalhos e User-Agent em toda requisição', () async {
      final s = await serve((r) => _html(r, 'x'));
      await HttpProber(
        headers: const [
          HttpHeader(name: 'X-Bug-Bounty', value: 'meuhandle'),
          HttpHeader(name: 'X-Outro', value: 'v'),
        ],
        userAgent: 'Pesquisador/1.0',
      ).probe([s.host]);

      final h = s.requests.first;
      expect(h.value('x-bug-bounty'), 'meuhandle');
      expect(h.value('x-outro'), 'v');
      expect(h.value('user-agent'), 'Pesquisador/1.0');
    });

    test('preserva a caixa do nome do cabeçalho na requisição', () async {
      // O servidor Dart normaliza para minúsculas ao ler; aqui só garantimos
      // que o envio não falha com nomes em caixa mista.
      final s = await serve((r) => _html(r, 'x'));
      final r = await HttpProber(
        headers: const [HttpHeader(name: 'X-HackerOne-Research', value: 'eu')],
      ).probe([s.host]);
      expect(r, hasLength(1));
      expect(s.requests.first.value('x-hackerone-research'), 'eu');
    });

    test('ignora cabeçalho sem nome ou sem valor', () async {
      final s = await serve((r) => _html(r, 'x'));
      await HttpProber(
        headers: const [
          HttpHeader(name: '', value: 'v'),
          HttpHeader(name: 'X-Vazio', value: ''),
        ],
      ).probe([s.host]);
      expect(s.requests.first.value('x-vazio'), isNull);
    });

    test('sem perfil, não envia cabeçalho personalizado', () async {
      final s = await serve((r) => _html(r, 'x'));
      await HttpProber().probe([s.host]);
      expect(s.requests.first.value('x-bug-bounty'), isNull);
    });
  });

  group('redirecionamentos', () {
    test(
      'segue redirecionamento para o mesmo host e mantém cabeçalhos',
      () async {
        late _Server s;
        s = await serve((r) async {
          if (r.uri.path == '/') {
            r.response
              ..statusCode = 302
              ..headers.set('Location', '/login');
            await r.response.close();
          } else {
            await _html(r, '<title>Login</title>');
          }
        });
        final r =
            (await HttpProber(
              headers: const [HttpHeader(name: 'X-Bug-Bounty', value: 'eu')],
            ).probe([s.host])).single;

        expect(r.statusCode, 200);
        expect(r.title, 'Login');
        expect(r.finalUrl, endsWith('/login'));
        expect(r.redirectBlocked, isFalse);
        expect(s.requests, hasLength(2));
        expect(
          s.requests.every((h) => h.value('x-bug-bounty') == 'eu'),
          isTrue,
        );
      },
    );

    test(
      'NÃO segue redirecionamento para host fora do escopo e não envia cabeçalhos',
      () async {
        final outro = await serve((r) => _html(r, 'terceiro'));
        final origem = await serve((r) async {
          r.response
            ..statusCode = 302
            ..headers.set('Location', 'http://${outro.altHost}/x');
          await r.response.close();
        });

        final r =
            (await HttpProber(
              headers: const [
                HttpHeader(
                  name: 'Authorization',
                  value: 'tok',
                  sensitive: true,
                ),
              ],
              scope: ScopeMatcher(include: ['127.0.0.1']),
            ).probe([origem.host])).single;

        expect(r.statusCode, 302);
        expect(r.redirectBlocked, isTrue);
        expect(
          outro.requests,
          isEmpty,
          reason: 'terceiro não pode receber nada',
        );
      },
    );

    test('sem escopo definido, host diferente também não é seguido', () async {
      final outro = await serve((r) => _html(r, 'terceiro'));
      final origem = await serve((r) async {
        r.response
          ..statusCode = 301
          ..headers.set('Location', 'http://${outro.altHost}/');
        await r.response.close();
      });
      final r = (await HttpProber().probe([origem.host])).single;
      expect(r.redirectBlocked, isTrue);
      expect(outro.requests, isEmpty);
    });

    test(
      'segue para outro host quando ele está explicitamente no escopo',
      () async {
        final destino = await serve((r) => _html(r, '<title>destino</title>'));
        final origem = await serve((r) async {
          r.response
            ..statusCode = 302
            ..headers.set('Location', 'http://${destino.altHost}/');
          await r.response.close();
        });
        final r =
            (await HttpProber(
              headers: const [HttpHeader(name: 'X-Bug-Bounty', value: 'eu')],
              scope: ScopeMatcher(include: ['127.0.0.1', 'localhost']),
            ).probe([origem.host])).single;

        expect(r.title, 'destino');
        expect(r.redirectBlocked, isFalse);
        expect(destino.requests.first.value('x-bug-bounty'), 'eu');
      },
    );

    test(
      'host dentro de exclusão não é seguido mesmo com inclusão ampla',
      () async {
        final destino = await serve((r) => _html(r, 'x'));
        final origem = await serve((r) async {
          r.response
            ..statusCode = 302
            ..headers.set('Location', 'http://${destino.altHost}/');
          await r.response.close();
        });
        final r =
            (await HttpProber(
              scope: ScopeMatcher(
                include: ['127.0.0.1', 'localhost'],
                exclude: ['localhost'],
              ),
            ).probe([origem.host])).single;
        expect(r.redirectBlocked, isTrue);
        expect(destino.requests, isEmpty);
      },
    );

    test('laço de redirecionamento termina no limite', () async {
      final s = await serve((r) async {
        r.response
          ..statusCode = 302
          ..headers.set('Location', '/');
        await r.response.close();
      });
      final r = (await HttpProber(maxRedirects: 3).probe([s.host])).single;
      expect(r.statusCode, 302);
      expect(s.requests.length, lessThanOrEqualTo(4));
    });

    test('redirecionamento para esquema não HTTP é ignorado', () async {
      final s = await serve((r) async {
        r.response
          ..statusCode = 302
          ..headers.set('Location', 'ftp://127.0.0.1/x');
        await r.response.close();
      });
      final r = (await HttpProber().probe([s.host])).single;
      expect(r.redirectBlocked, isTrue);
    });
  });

  group('controle de carga', () {
    test('respeita a concorrência máxima', () async {
      var emVoo = 0;
      var maximo = 0;
      final s = await serve((r) async {
        emVoo++;
        if (emVoo > maximo) maximo = emVoo;
        await Future<void>.delayed(const Duration(milliseconds: 80));
        emVoo--;
        await _html(r, 'x');
      });
      await HttpProber(
        concurrency: 3,
      ).probe([for (var i = 0; i < 12; i++) s.host]);
      expect(maximo, lessThanOrEqualTo(3));
      expect(maximo, greaterThan(0));
    });

    test('respeita o limite de requisições por segundo', () async {
      final s = await serve((r) => _html(r, 'x'));
      final sw = Stopwatch()..start();
      await HttpProber(
        requestsPerSecond: 10,
        concurrency: 8,
      ).probe([for (var i = 0; i < 6; i++) s.host]);
      // 6 hosts x 2 esquemas = 12 tentativas a 10/s => >= ~1,1 s.
      expect(sw.elapsedMilliseconds, greaterThanOrEqualTo(900));
    });

    test('reporta progresso até o total', () async {
      final s = await serve((r) => _html(r, 'x'));
      final progresso = <(int, int)>[];
      await HttpProber().probe([
        s.host,
        s.host,
      ], onProgress: (d, t) => progresso.add((d, t)));
      expect(progresso, isNotEmpty);
      expect(progresso.last.$1, progresso.last.$2);
      expect(progresso.last.$2, 4);
    });

    test('cancelar interrompe o trabalho pendente', () async {
      final s = await serve((r) async {
        await Future<void>.delayed(const Duration(milliseconds: 150));
        await _html(r, 'x');
      });
      final token = CancelToken();
      Timer(const Duration(milliseconds: 200), token.cancel);
      final sw = Stopwatch()..start();
      await HttpProber(
        concurrency: 1,
      ).probe([for (var i = 0; i < 50; i++) s.host], cancel: token);
      expect(sw.elapsed, lessThan(const Duration(seconds: 3)));
      expect(s.requests.length, lessThan(40));
    });

    test('5000 hosts inativos terminam sem estourar memória', () async {
      final r = await HttpProber(
        concurrency: 200,
        timeout: const Duration(milliseconds: 200),
      ).probe([for (var i = 0; i < 5000; i++) '127.0.0.1:1']);
      expect(r, isEmpty);
    }, timeout: const Timeout(Duration(seconds: 90)));
  });
}
