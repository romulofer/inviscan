/// Guarda valores sigilosos (tokens, cookies) fora do disco.
///
/// Na v1 o armazenamento é só em memória: o valor vale para a sessão e o app
/// pede de novo ao reabrir. A interface permite trocar por armazenamento seguro
/// do sistema sem mexer em quem a usa.
abstract class SecretStore {
  String? read(String key);
  void write(String key, String value);
  void delete(String key);

  /// Remove todos os segredos cujo identificador começa com [prefix].
  void deleteWithPrefix(String prefix);
}

class InMemorySecretStore implements SecretStore {
  final Map<String, String> _values = {};

  /// Instância compartilhada pelo app durante a sessão.
  static final InMemorySecretStore session = InMemorySecretStore();

  @override
  String? read(String key) => _values[key];

  @override
  void write(String key, String value) => _values[key] = value;

  @override
  void delete(String key) => _values.remove(key);

  @override
  void deleteWithPrefix(String prefix) =>
      _values.removeWhere((k, _) => k.startsWith(prefix));
}
