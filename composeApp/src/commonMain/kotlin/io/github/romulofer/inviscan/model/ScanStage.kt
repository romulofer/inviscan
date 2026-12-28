package io.github.romulofer.inviscan.model

/**
 * Etapas do scan de subdomínios.
 *
 * Cada etapa é **passiva** (só consulta fontes públicas, sem enviar tráfego ao
 * alvo) ou **ativa** (contata o alvo diretamente). Etapas ativas exigem
 * confirmação de autorização antes de rodar.
 */
enum class ScanStage(val isActive: Boolean, val tool: String? = null) {
    Subfinder(isActive = false, tool = "subfinder"),
    Assetfinder(isActive = false, tool = "assetfinder"),
    Crtsh(isActive = false),
    Ffuf(isActive = true, tool = "ffuf"),
    Dns(isActive = false),
    Httprobe(isActive = true, tool = "httprobe"),
    Gowitness(isActive = true, tool = "gowitness");

    /** Etapas das quais esta depende para ter o que processar. */
    val requires: Set<ScanStage>
        get() = if (this == Gowitness) setOf(Httprobe) else emptySet()

    /** Descobre subdomínios; as demais só trabalham com os já descobertos. */
    val findsHosts: Boolean get() = this != Dns && this != Httprobe && this != Gowitness

    /** Nome estável para persistência. */
    val storedName: String get() = name.lowercase()

    companion object {
        fun fromName(name: String): ScanStage? = entries.firstOrNull { it.storedName == name }
    }
}
