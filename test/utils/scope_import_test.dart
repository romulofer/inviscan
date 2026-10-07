import 'package:flutter_test/flutter_test.dart';
import 'package:inviscan/utils/scope_import.dart';

void main() {
  test('lista simples: uma entrada por linha', () {
    final r = parseScopeText('example.com\n*.example.com\n10.0.0.0/24\n');
    expect(r.valid, ['example.com', '*.example.com', '10.0.0.0/24']);
    expect(r.invalid, isEmpty);
  });

  test('ignora linhas vazias e comentários', () {
    final r = parseScopeText('# escopo\n\n  \nexample.com\n# fim');
    expect(r.valid, ['example.com']);
  });

  test('remove repetidos sem diferenciar caixa e preserva a ordem', () {
    final r = parseScopeText('B.com\na.com\nb.COM');
    expect(r.valid, ['b.com', 'a.com']);
  });

  test('separa entradas inválidas', () {
    final r = parseScopeText('ok.com\n*.com\nexa mple.com\n*');
    expect(r.valid, ['ok.com']);
    expect(r.invalid, ['*.com', 'exa mple.com', '*']);
  });

  test('aceita fim de linha do Windows', () {
    final r = parseScopeText('a.com\r\nb.com\r\n');
    expect(r.valid, ['a.com', 'b.com']);
  });

  test('CSV com coluna identifier', () {
    final r = parseScopeText(
      'identifier,asset_type,eligible\n"a.example.com",URL,true\n*.example.org,WILDCARD,true',
    );
    expect(r.valid, ['a.example.com', '*.example.org']);
  });

  test('CSV com cabeçalho reconhecido em outra posição', () {
    final r = parseScopeText(
      'type,asset,notes\nurl,a.example.com,x\nurl,b.example.com,y',
    );
    expect(r.valid, ['a.example.com', 'b.example.com']);
  });

  test('CSV sem cabeçalho reconhecido usa a primeira coluna', () {
    final r = parseScopeText('a.example.com,nota\nb.example.com,outra');
    expect(r.valid, ['a.example.com', 'b.example.com']);
  });

  test('célula entre aspas com vírgula não quebra a coluna', () {
    final r = parseScopeText('identifier,notes\na.example.com,"x, y"');
    expect(r.valid, ['a.example.com']);
  });

  test('texto vazio devolve listas vazias', () {
    final r = parseScopeText('');
    expect(r.valid, isEmpty);
    expect(r.invalid, isEmpty);
  });
}
