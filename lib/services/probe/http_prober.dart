import 'dart:async';
import 'dart:convert';
import 'dart:io';

import '../../models/program_profile.dart';
import '../../utils/rate_limiter.dart';
import '../../utils/scope_matcher.dart';

/// Resultado do teste de um host em um esquema (`http` ou `https`).
class ProbeResult {
  const ProbeResult({
    required this.host,
    required this.url,
    required this.statusCode,
    required this.finalUrl,
    this.title,
    this.server,
    this.poweredBy,
    this.contentType,
    this.cookieNames = const [],
    this.tlsInvalid = false,
    this.redirectBlocked = false,
    this.durationMs = 0,
  });

  final String host;

  /// URL testada (`https://host`), no mesmo formato da saída do httprobe.
  final String url;

  final int statusCode;

  /// URL da última resposta, depois dos redirecionamentos seguidos.
  final String finalUrl;

  final String? title;
  final String? server;
  final String? poweredBy;
  final String? contentType;

  /// Somente os nomes dos cookies, nunca os valores.
  final List<String> cookieNames;

  /// Certificado inválido (autoassinado, expirado, nome divergente).
  final bool tlsInvalid;

  /// Um redirecionamento foi interrompido porque o destino estava fora da
  /// política (outro host fora do escopo). Os cabeçalhos do perfil não foram
  /// enviados a ele.
  final bool redirectBlocked;

  final int durationMs;

  Map<String, dynamic> toJson() => {
    'host': host,
    'url': url,
    'statusCode': statusCode,
    'finalUrl': finalUrl,
    'title': title,
    'server': server,
    'poweredBy': poweredBy,
    'contentType': contentType,
    'cookieNames': cookieNames,
    'tlsInvalid': tlsInvalid,
    'redirectBlocked': redirectBlocked,
    'durationMs': durationMs,
  };
}

/// Permite cancelar um probe em andamento.
class CancelToken {
  bool _cancelled = false;
  bool get isCancelled => _cancelled;
  void cancel() => _cancelled = true;
}

/// Testa quais hosts respondem por HTTP/HTTPS, coletando metadados.
///
/// Substitui o httprobe quando é preciso enviar cabeçalhos do perfil de
/// programa, limitar a taxa ou coletar status/título/tecnologias.
class HttpProber {
  HttpProber({
    this.headers = const [],
    this.userAgent,
    this.scope,
    this.concurrency = 20,
    int? requestsPerSecond,
    this.timeout = const Duration(seconds: 8),
    this.maxRedirects = 5,
    this.maxBodyBytes = 64 * 1024,
    HttpClient Function()? clientFactory,
  }) : assert(concurrency > 0),
       _limiter =
           (requestsPerSecond != null && requestsPerSecond > 0)
               ? RateLimiter(perSecond: requestsPerSecond)
               : null,
       _clientFactory = clientFactory ?? HttpClient.new;

  /// Cabeçalhos enviados em toda requisição ao alvo.
  final List<HttpHeader> headers;
  final String? userAgent;

  /// Escopo do programa. Usado para decidir se um redirecionamento para outro
  /// host pode ser seguido (e receber os cabeçalhos).
  final ScopeMatcher? scope;

  final int concurrency;
  final Duration timeout;
  final int maxRedirects;
  final int maxBodyBytes;
  final RateLimiter? _limiter;
  final HttpClient Function() _clientFactory;

  /// Testa [hosts] em `https` e `http`. Devolve um resultado por esquema que
  /// respondeu, na ordem dos hosts (https antes de http).
  Future<List<ProbeResult>> probe(
    Iterable<String> hosts, {
    void Function(int done, int total)? onProgress,
    CancelToken? cancel,
  }) async {
    final targets = <(String host, String scheme)>[
      for (final h in hosts) ...[(h, 'https'), (h, 'http')],
    ];
    final results = List<ProbeResult?>.filled(targets.length, null);
    final invalidTls = <String>{};
    final client =
        _clientFactory()
          ..connectionTimeout = timeout
          ..idleTimeout = const Duration(seconds: 2)
          ..autoUncompress = true
          ..badCertificateCallback = (cert, host, port) {
            invalidTls.add('$host:$port');
            return true;
          };
    if (userAgent != null && userAgent!.isNotEmpty) {
      client.userAgent = userAgent;
    }

    var next = 0;
    var done = 0;
    Future<void> worker() async {
      while (true) {
        if (cancel?.isCancelled ?? false) return;
        final i = next++;
        if (i >= targets.length) return;
        final (host, scheme) = targets[i];
        try {
          results[i] = await _probeOne(
            client,
            host,
            scheme,
            invalidTls,
            cancel,
          );
        } catch (_) {
          // Sem resposta (recusou, timeout, TLS impossível): host não ativo
          // neste esquema.
        }
        done++;
        onProgress?.call(done, targets.length);
      }
    }

    try {
      await Future.wait([
        for (var w = 0; w < concurrency && w < targets.length; w++) worker(),
      ]);
    } finally {
      client.close(force: true);
    }
    return [
      for (final r in results)
        if (r != null) r,
    ];
  }

  Future<ProbeResult?> _probeOne(
    HttpClient client,
    String host,
    String scheme,
    Set<String> invalidTls,
    CancelToken? cancel,
  ) async {
    final sw = Stopwatch()..start();
    final startUri = Uri.parse('$scheme://$host');
    var uri = startUri;
    var redirectBlocked = false;
    HttpClientResponse? response;
    var body = const <int>[];

    for (var hop = 0; hop <= maxRedirects; hop++) {
      if (cancel?.isCancelled ?? false) return null;
      await _limiter?.acquire();

      final request = await client.getUrl(uri).timeout(timeout);
      request.followRedirects = false;
      for (final h in headers) {
        if (h.name.trim().isEmpty || h.value.isEmpty) continue;
        request.headers.set(h.name.trim(), h.value, preserveHeaderCase: true);
      }
      response = await request.close().timeout(timeout);

      final isRedirect =
          response.statusCode >= 300 &&
          response.statusCode < 400 &&
          response.headers.value(HttpHeaders.locationHeader) != null;
      if (!isRedirect) {
        body = await _readLimited(response);
        break;
      }

      final target = uri.resolve(
        response.headers.value(HttpHeaders.locationHeader)!,
      );
      await response.drain<void>().timeout(timeout);

      if (!_mayFollow(startUri, target)) {
        redirectBlocked = true;
        break;
      }
      if (hop == maxRedirects) break;
      uri = target;
    }

    final r = response;
    if (r == null) return null;
    final port = uri.hasPort ? uri.port : (uri.scheme == 'https' ? 443 : 80);
    final tls =
        uri.scheme == 'https' && invalidTls.contains('${uri.host}:$port');
    final contentType = r.headers.contentType?.mimeType;
    return ProbeResult(
      host: host,
      url: '$scheme://$host',
      statusCode: r.statusCode,
      finalUrl: uri.toString(),
      title: contentType == 'text/html' ? _extractTitle(body) : null,
      server: r.headers.value(HttpHeaders.serverHeader),
      poweredBy: r.headers.value('x-powered-by'),
      contentType: contentType,
      cookieNames: _cookieNames(r.headers[HttpHeaders.setCookieHeader]),
      tlsInvalid: tls,
      redirectBlocked: redirectBlocked,
      durationMs: sw.elapsedMilliseconds,
    );
  }

  /// Um redirecionamento só é seguido (e só recebe os cabeçalhos do perfil) se
  /// o destino for o mesmo host ou estiver explicitamente no escopo.
  bool _mayFollow(Uri origin, Uri target) {
    if (target.scheme != 'http' && target.scheme != 'https') return false;
    if (target.host == origin.host && _portOf(target) == _portOf(origin)) {
      return true;
    }
    final s = scope;
    return s != null && s.hasIncludeRules && s.isInScope(target.host);
  }

  static int _portOf(Uri u) =>
      u.hasPort ? u.port : (u.scheme == 'https' ? 443 : 80);

  /// Lê até [maxBodyBytes] e interrompe a transferência.
  Future<List<int>> _readLimited(HttpClientResponse response) async {
    final out = <int>[];
    final completer = Completer<void>();
    late StreamSubscription<List<int>> sub;
    sub = response.listen(
      (chunk) {
        out.addAll(chunk);
        if (out.length >= maxBodyBytes) {
          sub.cancel();
          if (!completer.isCompleted) completer.complete();
        }
      },
      onDone: () {
        if (!completer.isCompleted) completer.complete();
      },
      onError: (_) {
        if (!completer.isCompleted) completer.complete();
      },
      cancelOnError: true,
    );
    await completer.future.timeout(timeout, onTimeout: () => sub.cancel());
    return out.length > maxBodyBytes ? out.sublist(0, maxBodyBytes) : out;
  }

  static final _titleRegex = RegExp(
    r'<title[^>]*>(.*?)</title>',
    caseSensitive: false,
    dotAll: true,
  );

  static String? _extractTitle(List<int> body) {
    final text = utf8.decode(body, allowMalformed: true);
    final m = _titleRegex.firstMatch(text);
    if (m == null) return null;
    final t = m.group(1)!.replaceAll(RegExp(r'\s+'), ' ').trim();
    if (t.isEmpty) return null;
    return t.length > 256 ? t.substring(0, 256) : t;
  }

  static List<String> _cookieNames(List<String>? setCookies) => [
    for (final c in setCookies ?? const <String>[])
      if (c.contains('=')) c.substring(0, c.indexOf('=')).trim(),
  ];
}
