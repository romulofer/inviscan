package io.github.romulofer.inviscan.model

/** Quanto tráfego/ruído o preset gera no alvo. */
enum class ScanNoise { None, Low, High }

/** Conjunto de etapas pré-definido para o scan de subdomínios. */
data class ScanPreset(
    /** Identificador estável (persistido no histórico e nas preferências). */
    val id: String,
    val stages: Set<ScanStage>,
    val noise: ScanNoise,
    /** Conexões simultâneas da verificação de ativos (`-c` do httprobe). `null` usa o padrão. */
    val httprobeConcurrency: Int? = null,
) {
    /** Etapas que contatam o alvo diretamente. */
    val activeStages: Set<ScanStage> get() = stages.filter { it.isActive }.toSet()

    /** `true` se nenhuma etapa envia tráfego ao alvo. */
    val isPassiveOnly: Boolean get() = activeStages.isEmpty()

    /**
     * O que roda com as fontes [enabled] ligadas: os presets prontos usam todas elas; o
     * personalizado, só as que ele escolheu.
     */
    fun withSources(enabled: Set<ScanStage>): ScanPreset = copy(
        stages = if (id == CustomId) stages.filterTo(linkedSetOf()) { !it.isSource || it in enabled } else stages + enabled,
    )

    companion object {
        val Passive = ScanPreset(
            id = "passive",
            stages = setOf(ScanStage.Subfinder, ScanStage.Assetfinder, ScanStage.Crtsh, ScanStage.Dns),
            noise = ScanNoise.None,
        )

        val Quick = ScanPreset(
            id = "quick",
            stages = setOf(ScanStage.Subfinder, ScanStage.Assetfinder, ScanStage.Crtsh, ScanStage.Dns, ScanStage.Httprobe),
            noise = ScanNoise.Low,
        )

        val Complete = ScanPreset(
            id = "complete",
            stages = setOf(
                ScanStage.Subfinder,
                ScanStage.Assetfinder,
                ScanStage.Crtsh,
                ScanStage.Ffuf,
                ScanStage.Dns,
                ScanStage.Candidates,
                ScanStage.Httprobe,
                ScanStage.Takeover,
                ScanStage.Favicon,
                ScanStage.Gowitness,
            ),
            noise = ScanNoise.High,
        )

        /** Como o Rápido, com poucas conexões simultâneas. */
        val Discreet = ScanPreset(
            id = "discreet",
            stages = setOf(ScanStage.Subfinder, ScanStage.Assetfinder, ScanStage.Crtsh, ScanStage.Dns, ScanStage.Httprobe),
            noise = ScanNoise.Low,
            httprobeConcurrency = 5,
        )

        const val CustomId = "custom"

        /** Presets selecionáveis, na ordem de exibição. */
        val BuiltIn = listOf(Passive, Quick, Complete, Discreet)

        val Default = Quick

        /**
         * Preset personalizado com as etapas escolhidas. Remove etapas cujas
         * dependências não estão presentes (ex.: gowitness sem httprobe).
         */
        fun custom(chosen: Set<ScanStage>): ScanPreset {
            val stages = normalize(chosen)
            val hasActive = stages.any { it.isActive }
            return ScanPreset(
                id = CustomId,
                stages = stages,
                noise = when {
                    stages.any { it in noisyStages } -> ScanNoise.High
                    hasActive -> ScanNoise.Low
                    else -> ScanNoise.None
                },
            )
        }

        private val noisyStages = setOf(ScanStage.Ffuf, ScanStage.VirtualHosts, ScanStage.Naabu, ScanStage.Nuclei)

        /** Remove etapas sem suas dependências, repetindo até estabilizar. */
        fun normalize(stages: Set<ScanStage>): Set<ScanStage> {
            var current = stages.toSet()
            while (true) {
                val next = current.filter { s -> s.requires.all { it in current } }.toSet()
                if (next.size == current.size) return next
                current = next
            }
        }

        fun byId(id: String?): ScanPreset? = BuiltIn.firstOrNull { it.id == id }
    }
}
