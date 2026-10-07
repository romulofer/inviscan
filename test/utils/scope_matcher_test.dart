import 'package:flutter_test/flutter_test.dart';
import 'package:inviscan/utils/scope_matcher.dart';

void main() {
  group('parseScopePattern', () {
    test('aceita host, curinga, IPv4 e CIDR', () {
      for (final p in [
        'example.com',
        'app.example.com',
        '*.example.com',
        '10.0.0.1',
        '10.0.0.0/24',
        'EXAMPLE.com',
        'https://example.com/path',
        'example.com:8443',
      ]) {
        expect(parseScopePattern(p), isNotNull, reason: p);
      }
    });

    test('rejeita padrões inválidos', () {
      for (final p in [
        '',
        '   ',
        '*',
        '*.com',
        'a.*.example.com',
        '*.*.example.com',
        'exa mple.com',
        'example..com',
        '-example.com',
        '10.0.0.0/33',
        '999.1.1.1/8',
        'exa;mple.com',
      ]) {
        expect(parseScopePattern(p), isNull, reason: p);
      }
    });
  });

  group('ScopeMatcher', () {
    test('host exato casa só ele mesmo', () {
      final m = ScopeMatcher(include: ['app.example.com']);
      expect(m.isInScope('app.example.com'), isTrue);
      expect(m.isInScope('APP.example.com'), isTrue);
      expect(m.isInScope('example.com'), isFalse);
      expect(m.isInScope('x.app.example.com'), isFalse);
    });

    test('curinga casa subdomínios, mas não o domínio raiz', () {
      final m = ScopeMatcher(include: ['*.example.com']);
      expect(m.isInScope('a.example.com'), isTrue);
      expect(m.isInScope('a.b.example.com'), isTrue);
      expect(m.isInScope('example.com'), isFalse);
    });

    test('curinga não casa domínio que apenas termina igual', () {
      final m = ScopeMatcher(include: ['*.example.com']);
      expect(m.isInScope('evilexample.com'), isFalse);
      expect(m.isInScope('a.notexample.com'), isFalse);
    });

    test('fora de escopo vence dentro de escopo', () {
      final m = ScopeMatcher(
        include: ['*.example.com'],
        exclude: ['admin.example.com', '*.internal.example.com'],
      );
      expect(m.isInScope('www.example.com'), isTrue);
      expect(m.isInScope('admin.example.com'), isFalse);
      expect(m.isInScope('db.internal.example.com'), isFalse);
    });

    test('IP e CIDR', () {
      final m = ScopeMatcher(include: ['10.0.0.5', '192.168.1.0/24']);
      expect(m.isInScope('10.0.0.5'), isTrue);
      expect(m.isInScope('10.0.0.6'), isFalse);
      expect(m.isInScope('192.168.1.200'), isTrue);
      expect(m.isInScope('192.168.2.1'), isFalse);
      expect(m.isInScope('example.com'), isFalse);
    });

    test('CIDR /0 casa qualquer IPv4 e /32 só o próprio', () {
      expect(ScopeMatcher(include: ['0.0.0.0/0']).isInScope('8.8.8.8'), isTrue);
      final m = ScopeMatcher(include: ['8.8.8.8/32']);
      expect(m.isInScope('8.8.8.8'), isTrue);
      expect(m.isInScope('8.8.8.9'), isFalse);
    });

    test('sem regras de inclusão nada é bloqueado', () {
      final m = ScopeMatcher();
      expect(m.isInScope('qualquer.coisa.com'), isTrue);
      expect(m.isEmpty, isTrue);
      expect(m.hasIncludeRules, isFalse);
    });

    test('só exclusão: bloqueia o excluído e libera o resto', () {
      final m = ScopeMatcher(exclude: ['admin.example.com']);
      expect(m.isInScope('admin.example.com'), isFalse);
      expect(m.isInScope('www.example.com'), isTrue);
    });

    test('aceita URL e host:porta como entrada', () {
      final m = ScopeMatcher(include: ['*.example.com']);
      expect(m.isInScope('https://a.example.com/login'), isTrue);
      expect(m.isInScope('a.example.com:8443'), isTrue);
      expect(m.isInScope('https://outro.com/a.example.com'), isFalse);
    });

    test('padrões inválidos são ignorados, não viram "tudo"', () {
      final m = ScopeMatcher(include: ['*', 'a.example.com']);
      expect(m.isInScope('a.example.com'), isTrue);
      expect(m.isInScope('b.example.com'), isFalse);
    });

    test('filterInScope preserva a ordem', () {
      final m = ScopeMatcher(include: ['*.example.com']);
      expect(m.filterInScope(['b.example.com', 'x.com', 'a.example.com']), [
        'b.example.com',
        'a.example.com',
      ]);
    });
  });

  group('allowsScanOf', () {
    test('sem regras permite qualquer domínio', () {
      expect(ScopeMatcher().allowsScanOf('example.com'), isTrue);
    });

    test('curinga *.example.com permite varrer example.com', () {
      expect(
        ScopeMatcher(include: ['*.example.com']).allowsScanOf('example.com'),
        isTrue,
      );
    });

    test('domínio raiz exato permite varrer o domínio', () {
      expect(
        ScopeMatcher(include: ['example.com']).allowsScanOf('example.com'),
        isTrue,
      );
    });

    test('host exato abaixo do domínio permite varrer o domínio', () {
      expect(
        ScopeMatcher(include: ['app.example.com']).allowsScanOf('example.com'),
        isTrue,
      );
    });

    test('domínio que é subdomínio de um curinga está permitido', () {
      expect(
        ScopeMatcher(
          include: ['*.example.com'],
        ).allowsScanOf('api.example.com'),
        isTrue,
      );
    });

    test('domínio sem relação com o escopo é bloqueado', () {
      final m = ScopeMatcher(include: ['*.example.com']);
      expect(m.allowsScanOf('outro.com'), isFalse);
      expect(m.allowsScanOf('notexample.com'), isFalse);
    });

    test('domínio explicitamente excluído é bloqueado', () {
      final m = ScopeMatcher(
        include: ['*.example.com'],
        exclude: ['example.com'],
      );
      expect(m.allowsScanOf('example.com'), isFalse);
    });

    test('exclusão só de subdomínios não bloqueia o domínio', () {
      final m = ScopeMatcher(
        include: ['*.example.com'],
        exclude: ['admin.example.com'],
      );
      expect(m.allowsScanOf('example.com'), isTrue);
    });

    test('aceita URL como entrada', () {
      expect(
        ScopeMatcher(
          include: ['*.example.com'],
        ).allowsScanOf('https://example.com/'),
        isTrue,
      );
    });
  });

  group('coversAllSubdomainsOf', () {
    test('sem nenhuma regra cobre tudo', () {
      expect(ScopeMatcher().coversAllSubdomainsOf('example.com'), isTrue);
    });

    test('curinga do próprio domínio cobre', () {
      expect(
        ScopeMatcher(
          include: ['*.example.com'],
        ).coversAllSubdomainsOf('example.com'),
        isTrue,
      );
    });

    test('curinga de um domínio pai cobre', () {
      expect(
        ScopeMatcher(
          include: ['*.example.com'],
        ).coversAllSubdomainsOf('api.example.com'),
        isTrue,
      );
    });

    test('hosts exatos não cobrem todos os subdomínios', () {
      expect(
        ScopeMatcher(
          include: ['a.example.com', 'b.example.com'],
        ).coversAllSubdomainsOf('example.com'),
        isFalse,
      );
    });

    test('qualquer exclusão sob o domínio impede a cobertura total', () {
      expect(
        ScopeMatcher(
          include: ['*.example.com'],
          exclude: ['admin.example.com'],
        ).coversAllSubdomainsOf('example.com'),
        isFalse,
      );
      expect(
        ScopeMatcher(
          exclude: ['*.internal.example.com'],
        ).coversAllSubdomainsOf('example.com'),
        isFalse,
      );
    });

    test('exclusão de outro domínio não atrapalha', () {
      expect(
        ScopeMatcher(
          include: ['*.example.com'],
          exclude: ['x.outro.com'],
        ).coversAllSubdomainsOf('example.com'),
        isTrue,
      );
    });

    test('IP e CIDR não cobrem subdomínios', () {
      expect(
        ScopeMatcher(
          include: ['10.0.0.0/8'],
        ).coversAllSubdomainsOf('example.com'),
        isFalse,
      );
    });
  });
}
