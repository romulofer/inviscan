import '../models/program_profile.dart';

const String kMask = '****';

/// Texto do cabeçalho seguro para exibir ou registrar.
String maskedHeaderLine(HttpHeader h) =>
    '${h.name}: ${h.sensitive ? kMask : h.value}';

/// Troca cada segredo presente em [text] por [kMask].
String redactSecrets(String text, Iterable<String> secrets) {
  var out = text;
  // Mais longos primeiro: evita deixar resto de um segredo que contém outro.
  final ordered =
      secrets.where((s) => s.isNotEmpty).toList()
        ..sort((a, b) => b.length.compareTo(a.length));
  for (final s in ordered) {
    out = out.replaceAll(s, kMask);
  }
  return out;
}

/// Valores sigilosos de uma lista de cabeçalhos.
List<String> secretValues(Iterable<HttpHeader> headers) => [
  for (final h in headers)
    if (h.sensitive && h.value.isNotEmpty) h.value,
];
