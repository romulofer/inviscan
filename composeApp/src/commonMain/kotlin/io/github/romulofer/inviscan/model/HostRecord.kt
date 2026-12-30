package io.github.romulofer.inviscan.model

import io.github.romulofer.inviscan.service.probe.ProbeResult
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Tudo o que um scan sabe sobre um host. Gravado em `hosts.json` na pasta do scan. */
@Serializable
data class HostRecord(
    /** Nome normalizado: minúsculo, sem esquema, porta ou caminho. */
    val host: String,
    /** Etapas ou fontes que encontraram o host (`subfinder`, `crtsh`...), ou só [HISTORY]. Vazio em scans reconstruídos dos `.txt`. */
    val sources: List<String> = emptyList(),
    /** Resultado do escopo no momento do scan. */
    val inScope: Boolean = true,
    /** Nulo quando o host não foi resolvido por DNS neste scan. */
    val dns: DnsInfo? = null,
    /** Redes que anunciam os IPs do host. Vazio sem DNS ou com a consulta desligada. */
    val networks: List<NetworkInfo> = emptyList(),
    /** URLs que responderam, como no `subdominios_unicos_ativos.txt`. */
    val activeUrls: List<String> = emptyList(),
    /** Um resultado por esquema que respondeu; vazio quando o prober nativo não rodou. */
    val probes: List<ProbeResult> = emptyList(),
    /** Portas TCP que o naabu encontrou abertas, em ordem. */
    val ports: List<Int> = emptyList(),
    /** Tecnologias que o httpx e o nuclei reconheceram, além das de [probes]. */
    val extraTech: List<String> = emptyList(),
    /** Hash do favicon, como em `http.favicon.hash` no Shodan. */
    val faviconHash: Int? = null,
    val findings: List<Finding> = emptyList(),
    /** Rótulos livres; ver [HostTags]. */
    val tags: List<String> = emptyList(),
    val firstSeen: LocalDateTime? = null,
    /** Último scan em que uma fonte achou o host ou ele resolvia. */
    val lastSeen: LocalDateTime? = null,
    /** Último scan anterior em que o nome resolvia. Nulo se ele resolve agora ou se nenhum scan guardado o viu resolver. */
    val lastResolved: LocalDateTime? = null,
) {
    val isActive: Boolean get() = activeUrls.isNotEmpty()

    companion object {
        /** Fonte dos hosts que só scans anteriores conheciam. */
        const val HISTORY = "history"
    }
}

object HostTags {
    const val JUICY = "juicy"

    /** Ver [DnsInfo.wildcard]. */
    const val WILDCARD = "wildcard"

    /** Uma fonte conhece o nome, mas ele não existe mais no DNS ou não tem endereço. */
    const val GHOST = "ghost"
}

@Serializable
data class DnsInfo(
    val resolves: Boolean,
    val a: List<String> = emptyList(),
    val aaaa: List<String> = emptyList(),
    /** Cadeia de CNAME, na ordem em que foi seguida. */
    val cname: List<String> = emptyList(),
    /** A resposta coincide com a do curinga da zona. */
    val wildcard: Boolean = false,
    /** O nome, ou o último destino em [cname], não existe no DNS. `false` também quando não se sabe. */
    val nxdomain: Boolean = false,
)

/** Sistema autônomo (ASN): quem anuncia um bloco de IPs na internet. */
@Serializable
data class NetworkInfo(
    val asn: Long,
    /** Como registrado, com sigla e país (`CLOUDFLARENET - Cloudflare, Inc., US`). Nulo se desconhecida. */
    val organization: String? = null,
)

@Serializable
enum class Severity {
    @SerialName("info") Info,
    @SerialName("low") Low,
    @SerialName("medium") Medium,
    @SerialName("high") High,
    @SerialName("critical") Critical,
}

@Serializable
data class Finding(
    /** Tipo do achado (`takeover`, `nuclei`, `exposure`). */
    val kind: String,
    val severity: Severity,
    /** O que sustenta o achado. Nunca inclui segredos nem o corpo da resposta. */
    val evidence: String,
    /** Etapa que produziu o achado. */
    val source: String,
)
