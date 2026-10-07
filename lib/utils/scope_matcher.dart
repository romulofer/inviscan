import 'dart:io';

/// Forma normalizada de um padrão de escopo.
sealed class ScopePattern {
  const ScopePattern();

  bool matches(String host);

  /// `true` se o padrão alcança [domain] ou algum subdomínio dele.
  bool touches(String domain) => false;

  /// `true` se o padrão cobre **todos** os subdomínios de [domain].
  bool coversAllSubdomainsOf(String domain) => false;
}

class _ExactHost extends ScopePattern {
  const _ExactHost(this.host);
  final String host;
  @override
  bool matches(String h) => h == host;

  @override
  bool touches(String domain) => host == domain || host.endsWith('.$domain');
}

/// `*.example.com`: casa subdomínios, nunca o domínio raiz.
class _Wildcard extends ScopePattern {
  const _Wildcard(this.suffix);
  final String suffix; // ".example.com"
  @override
  bool matches(String h) => h.length > suffix.length && h.endsWith(suffix);

  @override
  bool touches(String domain) =>
      suffix == '.$domain' ||
      suffix.endsWith('.$domain') ||
      domain.endsWith(suffix);

  @override
  bool coversAllSubdomainsOf(String domain) =>
      suffix == '.$domain' || domain.endsWith(suffix);
}

class _Ipv4 extends ScopePattern {
  const _Ipv4(this.value);
  final int value;
  @override
  bool matches(String h) => _ipv4ToInt(h) == value;
}

class _Cidr extends ScopePattern {
  const _Cidr(this.network, this.mask);
  final int network;
  final int mask;
  @override
  bool matches(String h) {
    final ip = _ipv4ToInt(h);
    return ip != null && (ip & mask) == network;
  }
}

int? _ipv4ToInt(String s) {
  final addr = InternetAddress.tryParse(s);
  if (addr == null || addr.type != InternetAddressType.IPv4) return null;
  final b = addr.rawAddress;
  return (b[0] << 24) | (b[1] << 16) | (b[2] << 8) | b[3];
}

final _hostRegex = RegExp(
  r'^(?:[a-z0-9](?:[a-z0-9\-]{0,61}[a-z0-9])?\.)*[a-z0-9](?:[a-z0-9\-]{0,61}[a-z0-9])?$',
);

/// Interpreta um padrão de escopo. Devolve `null` se for inválido.
///
/// Aceita host exato, curinga `*.dominio`, IPv4 e CIDR IPv4.
ScopePattern? parseScopePattern(String raw) {
  var s = raw.trim().toLowerCase();
  if (s.isEmpty) return null;

  // CIDR: guarda o prefixo antes de remover caminho.
  final cidr = RegExp(r'^(\d{1,3}(?:\.\d{1,3}){3})/(\d{1,2})$').firstMatch(s);
  if (cidr != null) {
    final base = _ipv4ToInt(cidr.group(1)!);
    final bits = int.parse(cidr.group(2)!);
    if (base == null || bits > 32) return null;
    final mask = bits == 0 ? 0 : (0xFFFFFFFF << (32 - bits)) & 0xFFFFFFFF;
    return _Cidr(base & mask, mask);
  }

  s = s.replaceAll(RegExp(r'^[a-z][a-z0-9+.\-]*://'), '');
  s = s.split('/').first.split('?').first.split('#').first;
  // Porta (host:porta). IPv6 não é suportado no escopo.
  if (s.contains(':')) s = s.substring(0, s.lastIndexOf(':'));
  if (s.isEmpty) return null;

  final ip = _ipv4ToInt(s);
  if (ip != null) return _Ipv4(ip);

  if (s.startsWith('*.')) {
    final rest = s.substring(2);
    if (rest.contains('*') ||
        !rest.contains('.') ||
        !_hostRegex.hasMatch(rest)) {
      return null;
    }
    return _Wildcard('.$rest');
  }
  if (s.contains('*') || !_hostRegex.hasMatch(s)) return null;
  return _ExactHost(s);
}

/// `true` se [raw] é um padrão de escopo válido.
bool isValidScopePattern(String raw) => parseScopePattern(raw) != null;

/// Decide se um host está no escopo de um programa.
///
/// "Fora de escopo" sempre vence "dentro de escopo". Sem regras de inclusão,
/// nada é bloqueado (exceto o que estiver na lista de exclusão).
class ScopeMatcher {
  ScopeMatcher({
    Iterable<String> include = const [],
    Iterable<String> exclude = const [],
  }) : _include = _parseAll(include),
       _exclude = _parseAll(exclude);

  static List<ScopePattern> _parseAll(Iterable<String> raw) => [
    for (final r in raw)
      if (parseScopePattern(r) case final p?) p,
  ];

  final List<ScopePattern> _include;
  final List<ScopePattern> _exclude;

  /// `true` se há regras de inclusão definidas.
  bool get hasIncludeRules => _include.isNotEmpty;

  /// `true` se não há nenhuma regra.
  bool get isEmpty => _include.isEmpty && _exclude.isEmpty;

  bool isInScope(String host) {
    final h = _hostOf(host);
    if (_exclude.any((p) => p.matches(h))) return false;
    if (_include.isEmpty) return true;
    return _include.any((p) => p.matches(h));
  }

  /// `true` se o escopo permite varrer [domain]: ele (ou algum subdomínio) está
  /// incluído e o próprio [domain] não está excluído. Sem regras de inclusão,
  /// só a exclusão explícita do domínio bloqueia.
  bool allowsScanOf(String domain) {
    final d = _hostOf(domain);
    if (_exclude.any((p) => p.matches(d))) return false;
    if (_include.isEmpty) return true;
    return _include.any((p) => p.touches(d));
  }

  /// `true` se o escopo cobre todos os subdomínios de [domain] e nenhuma
  /// exclusão toca neles. Ferramentas que testam nomes em massa (ffuf) só são
  /// seguras nesse caso, porque não dá para filtrar as requisições uma a uma.
  bool coversAllSubdomainsOf(String domain) {
    final d = _hostOf(domain);
    if (_exclude.any((p) => p.touches(d))) return false;
    if (_include.isEmpty) return true;
    return _include.any((p) => p.coversAllSubdomainsOf(d));
  }

  /// Hosts de [hosts] dentro do escopo, preservando a ordem.
  List<String> filterInScope(Iterable<String> hosts) => [
    for (final h in hosts)
      if (isInScope(h)) h,
  ];

  /// Extrai o host de uma URL ou `host:porta`.
  static String _hostOf(String input) {
    var s = input.trim().toLowerCase();
    s = s.replaceAll(RegExp(r'^[a-z][a-z0-9+.\-]*://'), '');
    s = s.split('/').first.split('?').first.split('#').first;
    if (s.contains(':')) s = s.substring(0, s.lastIndexOf(':'));
    return s;
  }
}
