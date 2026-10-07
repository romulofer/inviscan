/// Plataforma do programa de bug bounty. Só serve para sugerir modelos de
/// cabeçalho: o que é exigido varia por programa, não por plataforma.
enum ProgramPlatform {
  hackerone,
  bugcrowd,
  intigriti,
  yeswehack,
  other;

  static ProgramPlatform fromName(String? name) {
    for (final p in ProgramPlatform.values) {
      if (p.name == name) return p;
    }
    return ProgramPlatform.other;
  }
}

/// Cabeçalho HTTP enviado em requisições ao alvo.
class HttpHeader {
  const HttpHeader({
    required this.name,
    required this.value,
    this.sensitive = false,
  });

  final String name;
  final String value;

  /// Valor sigiloso (token, cookie). Nunca é gravado em disco nem aparece em
  /// log, prévia, relatório ou exportação.
  final bool sensitive;

  HttpHeader copyWith({String? name, String? value, bool? sensitive}) =>
      HttpHeader(
        name: name ?? this.name,
        value: value ?? this.value,
        sensitive: sensitive ?? this.sensitive,
      );

  /// Serialização para disco: o valor de um cabeçalho sensível é omitido.
  Map<String, dynamic> toJson() => {
    'name': name,
    'value': sensitive ? '' : value,
    'sensitive': sensitive,
  };

  factory HttpHeader.fromJson(Map<String, dynamic> m) => HttpHeader(
    name: m['name'] as String? ?? '',
    value: m['value'] as String? ?? '',
    sensitive: m['sensitive'] as bool? ?? false,
  );

  @override
  bool operator ==(Object other) =>
      other is HttpHeader &&
      other.name == name &&
      other.value == value &&
      other.sensitive == sensitive;

  @override
  int get hashCode => Object.hash(name, value, sensitive);

  /// Não imprime o valor de cabeçalhos sensíveis.
  @override
  String toString() => '$name: ${sensitive ? '****' : value}';
}

/// Regras de escopo do programa. "Fora de escopo" vence "dentro de escopo".
class ScopeRules {
  const ScopeRules({this.include = const [], this.exclude = const []});

  final List<String> include;
  final List<String> exclude;

  bool get isEmpty => include.isEmpty && exclude.isEmpty;

  Map<String, dynamic> toJson() => {'include': include, 'exclude': exclude};

  factory ScopeRules.fromJson(Map<String, dynamic>? m) => ScopeRules(
    include: [...?(m?['include'] as List?)?.whereType<String>()],
    exclude: [...?(m?['exclude'] as List?)?.whereType<String>()],
  );
}

/// Limites de taxa e concorrência. `null` significa "padrão da ferramenta".
class RateLimit {
  const RateLimit({this.requestsPerSecond, this.concurrency});

  final int? requestsPerSecond;
  final int? concurrency;

  bool get isEmpty => requestsPerSecond == null && concurrency == null;

  Map<String, dynamic> toJson() => {
    'requestsPerSecond': requestsPerSecond,
    'concurrency': concurrency,
  };

  factory RateLimit.fromJson(Map<String, dynamic>? m) => RateLimit(
    requestsPerSecond: m?['requestsPerSecond'] as int?,
    concurrency: m?['concurrency'] as int?,
  );
}

/// Perfil de um programa de bug bounty: como identificar o tráfego, o que está
/// no escopo e quanto tráfego gerar.
class ProgramProfile {
  const ProgramProfile({
    required this.id,
    required this.name,
    this.platform = ProgramPlatform.other,
    this.username = '',
    this.headers = const [],
    this.userAgent,
    this.applyHeadersToScreenshots = true,
    this.scope = const ScopeRules(),
    this.rateLimit = const RateLimit(),
    this.notes = '',
  });

  final String id;
  final String name;
  final ProgramPlatform platform;

  /// Handle do pesquisador, usado nos modelos de cabeçalho.
  final String username;

  final List<HttpHeader> headers;
  final String? userAgent;

  /// Se os cabeçalhos não sensíveis vão também ao gowitness. O Chrome os envia
  /// a todos os recursos da página, inclusive de terceiros.
  final bool applyHeadersToScreenshots;

  final ScopeRules scope;
  final RateLimit rateLimit;
  final String notes;

  bool get hasHeaders => headers.isNotEmpty || (userAgent?.isNotEmpty ?? false);

  ProgramProfile copyWith({
    String? name,
    ProgramPlatform? platform,
    String? username,
    List<HttpHeader>? headers,
    String? userAgent,
    bool clearUserAgent = false,
    bool? applyHeadersToScreenshots,
    ScopeRules? scope,
    RateLimit? rateLimit,
    String? notes,
  }) => ProgramProfile(
    id: id,
    name: name ?? this.name,
    platform: platform ?? this.platform,
    username: username ?? this.username,
    headers: headers ?? this.headers,
    userAgent: clearUserAgent ? null : (userAgent ?? this.userAgent),
    applyHeadersToScreenshots:
        applyHeadersToScreenshots ?? this.applyHeadersToScreenshots,
    scope: scope ?? this.scope,
    rateLimit: rateLimit ?? this.rateLimit,
    notes: notes ?? this.notes,
  );

  /// Serialização para disco. Valores sensíveis não são gravados.
  Map<String, dynamic> toJson() => {
    'id': id,
    'name': name,
    'platform': platform.name,
    'username': username,
    'headers': headers.map((h) => h.toJson()).toList(),
    'userAgent': userAgent,
    'applyHeadersToScreenshots': applyHeadersToScreenshots,
    'scope': scope.toJson(),
    'rateLimit': rateLimit.toJson(),
    'notes': notes,
  };

  factory ProgramProfile.fromJson(Map<String, dynamic> m) => ProgramProfile(
    id: m['id'] as String,
    name: m['name'] as String? ?? '',
    platform: ProgramPlatform.fromName(m['platform'] as String?),
    username: m['username'] as String? ?? '',
    headers: [
      for (final h in (m['headers'] as List? ?? const []))
        if (h is Map<String, dynamic>) HttpHeader.fromJson(h),
    ],
    userAgent: m['userAgent'] as String?,
    applyHeadersToScreenshots: m['applyHeadersToScreenshots'] as bool? ?? true,
    scope: ScopeRules.fromJson(m['scope'] as Map<String, dynamic>?),
    rateLimit: RateLimit.fromJson(m['rateLimit'] as Map<String, dynamic>?),
    notes: m['notes'] as String? ?? '',
  );
}
