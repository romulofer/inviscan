/// Etapas do scan de subdomínios.
///
/// Cada etapa é **passiva** (só consulta fontes públicas, sem enviar tráfego ao
/// alvo) ou **ativa** (contata o alvo diretamente). Etapas ativas exigem
/// confirmação de autorização antes de rodar.
enum ScanStage {
  subfinder(isActive: false, tool: 'subfinder'),
  assetfinder(isActive: false, tool: 'assetfinder'),
  crtsh(isActive: false),
  ffuf(isActive: true, tool: 'ffuf'),
  httprobe(isActive: true, tool: 'httprobe'),
  gowitness(isActive: true, tool: 'gowitness');

  const ScanStage({required this.isActive, this.tool});

  /// `true` se a etapa envia tráfego direto ao alvo.
  final bool isActive;

  /// Nome da ferramenta no manifesto, ou `null` se a etapa não usa binário.
  final String? tool;

  /// Etapas das quais esta depende para ter o que processar.
  Set<ScanStage> get requires =>
      this == ScanStage.gowitness ? {ScanStage.httprobe} : const {};

  /// Nome estável para persistência.
  static ScanStage? fromName(String name) {
    for (final s in ScanStage.values) {
      if (s.name == name) return s;
    }
    return null;
  }
}
