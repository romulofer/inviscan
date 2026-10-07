import '../models/program_profile.dart';

/// Motivos pelos quais um cabeçalho é rejeitado.
enum HeaderError {
  emptyName,
  invalidName,
  forbiddenName,
  invalidValue,
  valueTooLong,
  duplicate,
}

/// Máximo de cabeçalhos por perfil.
const int kMaxHeaders = 10;

/// Tamanho máximo do valor de um cabeçalho.
const int kMaxHeaderValueLength = 1024;

/// Cabeçalhos que controlam o protocolo e não podem ser definidos pelo usuário.
const Set<String> kForbiddenHeaderNames = {
  'host',
  'content-length',
  'transfer-encoding',
  'connection',
  'upgrade',
};

// Token RFC 7230.
final _tokenRegex = RegExp(r"^[!#$%&'*+.^_`|~0-9A-Za-z-]+$");

/// Valida nome e valor de um cabeçalho. Devolve `null` se válido.
HeaderError? validateHeader(String name, String value) {
  final n = name.trim();
  if (n.isEmpty) return HeaderError.emptyName;
  if (!_tokenRegex.hasMatch(n)) return HeaderError.invalidName;
  if (kForbiddenHeaderNames.contains(n.toLowerCase())) {
    return HeaderError.forbiddenName;
  }
  // CR, LF e NUL permitiriam injetar outros cabeçalhos ou requisições.
  if (value.contains('\r') ||
      value.contains('\n') ||
      value.contains('\u0000')) {
    return HeaderError.invalidValue;
  }
  if (value.trim().length > kMaxHeaderValueLength) {
    return HeaderError.valueTooLong;
  }
  return null;
}

/// Valida a lista inteira e devolve o erro por índice. Detecta duplicados sem
/// diferenciar maiúsculas de minúsculas.
Map<int, HeaderError> validateHeaders(List<HttpHeader> headers) {
  final errors = <int, HeaderError>{};
  final seen = <String>{};
  for (var i = 0; i < headers.length; i++) {
    final h = headers[i];
    final e = validateHeader(h.name, h.value);
    if (e != null) {
      errors[i] = e;
      continue;
    }
    if (!seen.add(h.name.trim().toLowerCase())) {
      errors[i] = HeaderError.duplicate;
    }
  }
  return errors;
}

/// `true` se a lista excede o limite de cabeçalhos.
bool exceedsHeaderLimit(List<HttpHeader> headers) =>
    headers.length > kMaxHeaders;

/// Heurística para nomes de cabeçalho cujo valor é sigiloso.
bool isSensitiveHeaderName(String name) {
  final n = name.trim().toLowerCase();
  if (const {
    'authorization',
    'proxy-authorization',
    'cookie',
    'set-cookie',
    'x-api-key',
  }.contains(n)) {
    return true;
  }
  return n.contains('token') ||
      n.contains('secret') ||
      n.contains('password') ||
      n.contains('api-key') ||
      n.contains('apikey');
}
