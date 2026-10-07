import 'package:flutter_test/flutter_test.dart';
import 'package:inviscan/models/program_profile.dart';
import 'package:inviscan/utils/header_validation.dart';

void main() {
  group('validateHeader', () {
    test('aceita cabeçalhos comuns de identificação', () {
      expect(validateHeader('X-Bug-Bounty', 'meuhandle'), isNull);
      expect(validateHeader('X-HackerOne-Research', 'meuhandle'), isNull);
      expect(
        validateHeader('User-Agent', 'Mozilla/5.0 (x) Pesquisador'),
        isNull,
      );
    });

    test('rejeita nome vazio', () {
      expect(validateHeader('', 'v'), HeaderError.emptyName);
      expect(validateHeader('   ', 'v'), HeaderError.emptyName);
    });

    test('rejeita nomes que não são token RFC 7230', () {
      for (final n in [
        'Nome Inválido',
        'a:b',
        'a\nb',
        'á',
        'a(b)',
        'a,b',
        'a;b',
      ]) {
        expect(validateHeader(n, 'v'), HeaderError.invalidName, reason: n);
      }
    });

    test(
      'rejeita cabeçalhos que controlam o protocolo, sem diferenciar caixa',
      () {
        for (final n in [
          'Host',
          'host',
          'CONTENT-LENGTH',
          'Transfer-Encoding',
          'Connection',
          'Upgrade',
        ]) {
          expect(validateHeader(n, 'v'), HeaderError.forbiddenName, reason: n);
        }
      },
    );

    test('rejeita CR, LF e NUL no valor (injeção de cabeçalho)', () {
      expect(validateHeader('X-A', 'b\r\nX-B: c'), HeaderError.invalidValue);
      expect(validateHeader('X-A', 'b\nc'), HeaderError.invalidValue);
      expect(validateHeader('X-A', 'b\rc'), HeaderError.invalidValue);
      expect(validateHeader('X-A', 'b\u0000c'), HeaderError.invalidValue);
    });

    test('limita o tamanho do valor', () {
      expect(validateHeader('X-A', 'a' * kMaxHeaderValueLength), isNull);
      expect(
        validateHeader('X-A', 'a' * (kMaxHeaderValueLength + 1)),
        HeaderError.valueTooLong,
      );
    });

    test('aceita valor vazio (validação de preenchimento é da interface)', () {
      expect(validateHeader('X-A', ''), isNull);
    });
  });

  group('validateHeaders', () {
    test('lista válida não tem erros', () {
      final errors = validateHeaders(const [
        HttpHeader(name: 'X-A', value: '1'),
        HttpHeader(name: 'X-B', value: '2'),
      ]);
      expect(errors, isEmpty);
    });

    test('detecta duplicado sem diferenciar caixa e marca só o repetido', () {
      final errors = validateHeaders(const [
        HttpHeader(name: 'X-A', value: '1'),
        HttpHeader(name: 'x-a', value: '2'),
        HttpHeader(name: 'X-B', value: '3'),
      ]);
      expect(errors, {1: HeaderError.duplicate});
    });

    test('devolve o erro de cada índice', () {
      final errors = validateHeaders(const [
        HttpHeader(name: 'Host', value: 'x'),
        HttpHeader(name: 'X-Ok', value: '1'),
        HttpHeader(name: 'X-Bad', value: 'a\nb'),
      ]);
      expect(errors, {
        0: HeaderError.forbiddenName,
        2: HeaderError.invalidValue,
      });
    });

    test('lista vazia é válida', () {
      expect(validateHeaders(const []), isEmpty);
    });
  });

  group('limite', () {
    test('mais de $kMaxHeaders cabeçalhos excede', () {
      final dentro = [
        for (var i = 0; i < kMaxHeaders; i++)
          HttpHeader(name: 'X-$i', value: 'v'),
      ];
      expect(exceedsHeaderLimit(dentro), isFalse);
      expect(
        exceedsHeaderLimit([
          ...dentro,
          const HttpHeader(name: 'X-Z', value: 'v'),
        ]),
        isTrue,
      );
    });
  });

  group('isSensitiveHeaderName', () {
    test('reconhece cabeçalhos de credencial', () {
      for (final n in [
        'Authorization',
        'authorization',
        'Proxy-Authorization',
        'Cookie',
        'X-API-Key',
        'X-Auth-Token',
        'X-Csrf-Token',
        'X-Client-Secret',
        'X-Password',
        'X-ApiKey',
      ]) {
        expect(isSensitiveHeaderName(n), isTrue, reason: n);
      }
    });

    test('não marca cabeçalhos de identificação como sensíveis', () {
      for (final n in ['X-Bug-Bounty', 'X-HackerOne-Research', 'User-Agent']) {
        expect(isSensitiveHeaderName(n), isFalse, reason: n);
      }
    });
  });
}
