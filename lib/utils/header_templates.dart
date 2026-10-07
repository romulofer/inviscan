import '../models/program_profile.dart';

/// Modelos de cabeçalho por plataforma.
///
/// São apenas sugestões: o cabeçalho exigido varia por programa e deve ser
/// confirmado no brief. Plataformas sem modelo fixo devolvem lista vazia.
List<HttpHeader> headerTemplatesFor(ProgramPlatform platform, String username) {
  final user = username.trim();
  switch (platform) {
    case ProgramPlatform.hackerone:
      return [HttpHeader(name: 'X-HackerOne-Research', value: user)];
    case ProgramPlatform.bugcrowd:
      return [HttpHeader(name: 'X-Bug-Bounty', value: user)];
    case ProgramPlatform.intigriti:
    case ProgramPlatform.yeswehack:
    case ProgramPlatform.other:
      return const [];
  }
}
