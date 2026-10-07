import 'scan_stage.dart';

/// Quanto tráfego/ruído o preset gera no alvo.
enum ScanNoise { none, low, high }

/// Conjunto de etapas pré-definido para o scan de subdomínios.
class ScanPreset {
  const ScanPreset({
    required this.id,
    required this.stages,
    required this.noise,
    this.httprobeConcurrency,
  });

  /// Identificador estável (persistido no histórico e nas preferências).
  final String id;

  final Set<ScanStage> stages;

  final ScanNoise noise;

  /// Conexões simultâneas do httprobe (`-c`). `null` usa o padrão da
  /// ferramenta.
  final int? httprobeConcurrency;

  /// Etapas que contatam o alvo diretamente.
  Set<ScanStage> get activeStages => stages.where((s) => s.isActive).toSet();

  /// `true` se nenhuma etapa envia tráfego ao alvo.
  bool get isPassiveOnly => activeStages.isEmpty;

  static const passive = ScanPreset(
    id: 'passive',
    stages: {ScanStage.subfinder, ScanStage.assetfinder, ScanStage.crtsh},
    noise: ScanNoise.none,
  );

  static const quick = ScanPreset(
    id: 'quick',
    stages: {
      ScanStage.subfinder,
      ScanStage.assetfinder,
      ScanStage.crtsh,
      ScanStage.httprobe,
    },
    noise: ScanNoise.low,
  );

  static const complete = ScanPreset(
    id: 'complete',
    stages: {
      ScanStage.subfinder,
      ScanStage.assetfinder,
      ScanStage.crtsh,
      ScanStage.ffuf,
      ScanStage.httprobe,
      ScanStage.gowitness,
    },
    noise: ScanNoise.high,
  );

  /// Como o Rápido, com poucas conexões simultâneas.
  static const discreet = ScanPreset(
    id: 'discreet',
    stages: {
      ScanStage.subfinder,
      ScanStage.assetfinder,
      ScanStage.crtsh,
      ScanStage.httprobe,
    },
    noise: ScanNoise.low,
    httprobeConcurrency: 5,
  );

  static const customId = 'custom';

  /// Presets selecionáveis, na ordem de exibição.
  static const builtIn = [passive, quick, complete, discreet];

  static const defaultPreset = quick;

  /// Preset personalizado com as etapas escolhidas. Remove etapas cujas
  /// dependências não estão presentes (ex.: gowitness sem httprobe).
  factory ScanPreset.custom(Set<ScanStage> chosen) {
    final stages = normalize(chosen);
    final hasActive = stages.any((s) => s.isActive);
    return ScanPreset(
      id: customId,
      stages: stages,
      noise:
          stages.contains(ScanStage.ffuf)
              ? ScanNoise.high
              : (hasActive ? ScanNoise.low : ScanNoise.none),
    );
  }

  /// Remove etapas sem suas dependências, repetindo até estabilizar.
  static Set<ScanStage> normalize(Set<ScanStage> stages) {
    var current = {...stages};
    while (true) {
      final next =
          current.where((s) => s.requires.every(current.contains)).toSet();
      if (next.length == current.length) return next;
      current = next;
    }
  }

  static ScanPreset? byId(String? id) {
    for (final p in builtIn) {
      if (p.id == id) return p;
    }
    return null;
  }
}
