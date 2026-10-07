import 'package:flutter_test/flutter_test.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'package:inviscan/models/program_profile.dart';
import 'package:inviscan/providers/profile_provider.dart';
import 'package:inviscan/repositories/profile_repository.dart';
import 'package:inviscan/repositories/secret_store.dart';

ProgramProfile _p(String id) => ProgramProfile(
  id: id,
  name: 'P$id',
  headers: const [
    HttpHeader(name: 'Authorization', value: 'seg', sensitive: true),
  ],
);

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  late ProfileProvider provider;
  setUp(() {
    SharedPreferences.setMockInitialValues({});
    provider = ProfileProvider(
      repository: ProfileRepository(secrets: InMemorySecretStore()),
    );
  });

  test('começa vazio e sem ativo', () async {
    await provider.load();
    expect(provider.loaded, isTrue);
    expect(provider.profiles, isEmpty);
    expect(provider.active, isNull);
    expect(provider.activeForScan, isNull);
  });

  test('save adiciona, atualiza e notifica', () async {
    var n = 0;
    provider.addListener(() => n++);
    await provider.save(_p('a'));
    await provider.save(_p('a').copyWith(name: 'Novo'));
    expect(provider.profiles, hasLength(1));
    expect(provider.profiles.single.name, 'Novo');
    expect(n, 2);
  });

  test('ativar e desativar', () async {
    await provider.save(_p('a'));
    await provider.setActive('a');
    expect(provider.active?.id, 'a');
    await provider.setActive(null);
    expect(provider.active, isNull);
  });

  test('activeForScan traz o valor sensível da sessão; active não', () async {
    await provider.save(_p('a'));
    await provider.setActive('a');
    expect(provider.active!.headers.single.value, 'seg');
    expect(provider.activeForScan!.headers.single.value, 'seg');

    // Perfil lido do disco numa nova sessão não traz o segredo.
    final nova = ProfileProvider(
      repository: ProfileRepository(secrets: InMemorySecretStore()),
    );
    await nova.load();
    expect(nova.active!.headers.single.value, '');
    expect(nova.activeForScan!.headers.single.value, '');
  });

  test('excluir o ativo limpa o ativo', () async {
    await provider.save(_p('a'));
    await provider.setActive('a');
    await provider.delete('a');
    expect(provider.profiles, isEmpty);
    expect(provider.activeId, isNull);
  });

  test('load descarta ativo que não existe mais', () async {
    SharedPreferences.setMockInitialValues({'active_program_id': 'fantasma'});
    await provider.load();
    expect(provider.activeId, isNull);
  });

  test('profiles não é modificável de fora', () async {
    await provider.load();
    expect(() => provider.profiles.add(_p('x')), throwsUnsupportedError);
  });
}
