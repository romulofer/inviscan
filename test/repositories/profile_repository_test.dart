import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'package:inviscan/models/program_profile.dart';
import 'package:inviscan/repositories/profile_repository.dart';
import 'package:inviscan/repositories/secret_store.dart';

ProgramProfile _profile(String id, {List<HttpHeader>? headers}) =>
    ProgramProfile(
      id: id,
      name: 'Programa $id',
      headers:
          headers ??
          const [
            HttpHeader(name: 'X-Bug-Bounty', value: 'eu'),
            HttpHeader(
              name: 'Authorization',
              value: 'Bearer SEGREDO',
              sensitive: true,
            ),
          ],
    );

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  late InMemorySecretStore secrets;
  late ProfileRepository repo;

  setUp(() {
    SharedPreferences.setMockInitialValues({});
    secrets = InMemorySecretStore();
    repo = ProfileRepository(secrets: secrets);
  });

  test('começa sem perfis nem perfil ativo', () async {
    expect(await repo.getAll(), isEmpty);
    expect(await repo.getActive(), isNull);
  });

  test('salva, lista e atualiza sem duplicar', () async {
    await repo.save(_profile('a'));
    await repo.save(_profile('b'));
    await repo.save(_profile('a').copyWith(name: 'Renomeado'));

    final all = await repo.getAll();
    expect(all.map((p) => p.id), ['a', 'b']);
    expect(all.first.name, 'Renomeado');
  });

  test('valor sensível NUNCA vai para o disco', () async {
    await repo.save(_profile('a'));
    final prefs = await SharedPreferences.getInstance();
    final raw = prefs.getString('program_profiles')!;
    expect(raw, isNot(contains('SEGREDO')));
    expect(
      prefs.getKeys().any(
        (k) => (prefs.get(k) ?? '').toString().contains('SEGREDO'),
      ),
      isFalse,
    );
  });

  test('valor sensível volta pela sessão via withSecrets/getActive', () async {
    await repo.save(_profile('a'));
    await repo.setActive('a');

    final ativo = (await repo.getActive())!;
    final auth = ativo.headers.firstWhere((h) => h.name == 'Authorization');
    expect(auth.value, 'Bearer SEGREDO');
    expect(auth.sensitive, isTrue);
  });

  test(
    'depois de reiniciar (nova sessão) o valor sensível some, o resto fica',
    () async {
      await repo.save(_profile('a'));
      await repo.setActive('a');

      final novaSessao = ProfileRepository(secrets: InMemorySecretStore());
      final ativo = (await novaSessao.getActive())!;
      expect(
        ativo.headers.firstWhere((h) => h.name == 'X-Bug-Bounty').value,
        'eu',
      );
      expect(
        ativo.headers.firstWhere((h) => h.name == 'Authorization').value,
        '',
      );
    },
  );

  test('renomear o cabeçalho sensível descarta o segredo antigo', () async {
    await repo.save(_profile('a'));
    await repo.save(
      _profile(
        'a',
        headers: const [
          HttpHeader(name: 'X-Token', value: 'novo', sensitive: true),
        ],
      ),
    );
    expect(secrets.read('a::authorization'), isNull);
    expect(secrets.read('a::x-token'), 'novo');
  });

  test('excluir remove o perfil, seus segredos e o ativo', () async {
    await repo.save(_profile('a'));
    await repo.setActive('a');
    await repo.delete('a');

    expect(await repo.getAll(), isEmpty);
    expect(await repo.activeId(), isNull);
    expect(secrets.read('a::authorization'), isNull);
  });

  test('excluir um perfil não mexe nos segredos de outro', () async {
    await repo.save(_profile('a'));
    await repo.save(_profile('b'));
    await repo.delete('a');
    expect(secrets.read('b::authorization'), 'Bearer SEGREDO');
  });

  test('excluir um perfil inativo mantém o ativo', () async {
    await repo.save(_profile('a'));
    await repo.save(_profile('b'));
    await repo.setActive('a');
    await repo.delete('b');
    expect(await repo.activeId(), 'a');
  });

  test('perfil ativo apontando para id inexistente devolve null', () async {
    await repo.setActive('fantasma');
    expect(await repo.getActive(), isNull);
  });

  test('JSON corrompido não derruba o app', () async {
    SharedPreferences.setMockInitialValues({'program_profiles': '{lixo'});
    expect(await ProfileRepository(secrets: secrets).getAll(), isEmpty);
  });

  test('desativar limpa o perfil ativo', () async {
    await repo.save(_profile('a'));
    await repo.setActive('a');
    await repo.setActive(null);
    expect(await repo.activeId(), isNull);
  });
}
