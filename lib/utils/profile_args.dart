import '../models/program_profile.dart';
import 'redaction.dart';

/// Argumentos extras passados a uma ferramenta, mais os valores que devem ser
/// mascarados ao registrar o comando no log.
class ToolExtras {
  const ToolExtras({this.args = const [], this.secrets = const []});

  final List<String> args;
  final List<String> secrets;

  static const none = ToolExtras();

  /// Texto seguro para log.
  String redact(String text) => redactSecrets(text, secrets);
}

/// Ferramenta que vai receber os cabeçalhos do perfil.
enum HeaderTarget { ffuf, prober, gowitness }

/// Cabeçalhos do perfil que podem ser enviados a [target].
///
/// - Cabeçalhos sem nome, ou sensíveis sem valor, nunca são enviados.
/// - gowitness (Chrome) envia o cabeçalho a todos os recursos da página,
///   inclusive de terceiros. Por isso nunca recebe cabeçalhos sensíveis, e só
///   recebe os demais se o perfil permitir.
List<HttpHeader> headersFor(ProgramProfile profile, HeaderTarget target) {
  if (target == HeaderTarget.gowitness && !profile.applyHeadersToScreenshots) {
    return const [];
  }
  return [
    for (final h in profile.headers)
      if (h.name.trim().isNotEmpty &&
          h.value.trim().isNotEmpty &&
          !(target == HeaderTarget.gowitness && h.sensitive))
        h.copyWith(name: h.name.trim(), value: h.value.trim()),
  ];
}

/// User-Agent do perfil para [target], ou `null`.
String? userAgentFor(ProgramProfile profile, HeaderTarget target) {
  final ua = profile.userAgent?.trim();
  if (ua == null || ua.isEmpty) return null;
  if (target == HeaderTarget.gowitness && !profile.applyHeadersToScreenshots) {
    return null;
  }
  return ua;
}

/// Argumentos extras para o ffuf: cabeçalhos, User-Agent e taxa.
///
/// Devolve uma lista de argumentos (nunca uma string), então valores com
/// espaços ou aspas não quebram nem injetam opções.
List<String> ffufProfileArgs(ProgramProfile profile) {
  final args = <String>[];
  for (final h in headersFor(profile, HeaderTarget.ffuf)) {
    args.addAll(['-H', '${h.name}: ${h.value}']);
  }
  final ua = userAgentFor(profile, HeaderTarget.ffuf);
  if (ua != null) args.addAll(['-H', 'User-Agent: $ua']);
  final rps = profile.rateLimit.requestsPerSecond;
  if (rps != null && rps > 0) args.addAll(['-rate', '$rps']);
  final c = profile.rateLimit.concurrency;
  if (c != null && c > 0) args.addAll(['-t', '$c']);
  return args;
}

/// Argumentos extras para o gowitness: cabeçalhos, User-Agent e threads.
List<String> gowitnessProfileArgs(ProgramProfile profile) {
  final args = <String>[];
  for (final h in headersFor(profile, HeaderTarget.gowitness)) {
    args.addAll(['--chrome-header', '${h.name}: ${h.value}']);
  }
  final ua = userAgentFor(profile, HeaderTarget.gowitness);
  if (ua != null) args.addAll(['--chrome-user-agent', ua]);
  final c = profile.rateLimit.concurrency;
  if (c != null && c > 0) args.addAll(['--threads', '$c']);
  return args;
}

/// Argumentos extras para o subfinder. `-rl` limita as consultas às fontes
/// passivas, não o tráfego ao alvo.
List<String> subfinderProfileArgs(ProgramProfile profile) {
  final rps = profile.rateLimit.requestsPerSecond;
  return rps != null && rps > 0 ? ['-rl', '$rps'] : const [];
}

/// Argumentos extras para o httprobe (só concorrência; não há cabeçalho nem
/// taxa).
List<String> httprobeProfileArgs(ProgramProfile profile) {
  final c = profile.rateLimit.concurrency;
  return c != null && c > 0 ? ['-c', '$c'] : const [];
}

/// Argumentos extras para o nmap (apenas taxa; cabeçalhos HTTP não se
/// aplicam).
List<String> nmapProfileArgs(ProgramProfile profile) {
  final rps = profile.rateLimit.requestsPerSecond;
  return rps != null && rps > 0 ? ['--max-rate', '$rps'] : const [];
}
