package io.github.romulofer.inviscan.model

/**
 * Etapas do scan de subdomínios.
 *
 * Cada etapa é **passiva** (só consulta fontes públicas, sem enviar tráfego ao
 * alvo) ou **ativa** (contata o alvo diretamente). Etapas ativas exigem
 * confirmação de autorização antes de rodar.
 */
enum class ScanStage(
    val isActive: Boolean,
    val tool: String? = null,
    /** Nome do serviço, nas fontes que só rodam se ligadas nas Configurações. */
    val sourceLabel: String? = null,
) {
    Subfinder(isActive = false, tool = "subfinder"),
    Assetfinder(isActive = false, tool = "assetfinder"),
    Crtsh(isActive = false),
    CertSpotter(isActive = false, sourceLabel = "Cert Spotter"),
    Wayback(isActive = false, sourceLabel = "Wayback Machine"),
    CommonCrawl(isActive = false, sourceLabel = "CommonCrawl"),
    SecurityTrails(isActive = false, sourceLabel = "SecurityTrails"),
    Shodan(isActive = false, sourceLabel = "Shodan"),
    VirusTotal(isActive = false, sourceLabel = "VirusTotal"),
    Ffuf(isActive = true, tool = "ffuf"),
    Dns(isActive = false),
    Candidates(isActive = false),
    VirtualHosts(isActive = true, tool = "ffuf"),
    Httprobe(isActive = true, tool = "httprobe"),
    Naabu(isActive = true, tool = "naabu"),
    Httpx(isActive = true, tool = "httpx"),
    Takeover(isActive = true),
    Favicon(isActive = true),
    Nuclei(isActive = true, tool = "nuclei"),
    Gowitness(isActive = true, tool = "gowitness");

    /** Etapas das quais esta depende para ter o que processar. */
    val requires: Set<ScanStage>
        get() = when (this) {
            Candidates, VirtualHosts, Takeover, Naabu -> setOf(Dns)
            Httpx, Favicon, Nuclei, Gowitness -> setOf(Httprobe)
            else -> emptySet()
        }

    /** Fonte passiva opcional; ver [ScanPreset.withSources]. */
    val isSource: Boolean get() = sourceLabel != null

    /** Descobre subdomínios; as demais só trabalham com os já descobertos. */
    val findsHosts: Boolean get() = this <= VirtualHosts && this != Dns

    /** Nome estável para persistência. */
    val storedName: String get() = name.lowercase()

    companion object {
        /** Todas as fontes passivas opcionais, na ordem em que rodam. */
        val Sources: List<ScanStage> = entries.filter { it.isSource }

        fun fromName(name: String): ScanStage? = entries.firstOrNull { it.storedName == name }
    }
}
