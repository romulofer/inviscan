package io.github.romulofer.inviscan.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/**
 * Plataforma do programa de bug bounty. Só serve para sugerir modelos de
 * cabeçalho: o que é exigido varia por programa, não por plataforma.
 */
@Serializable
enum class ProgramPlatform(val id: String) {
    @SerialName("hackerone") HackerOne("hackerone"),
    @SerialName("bugcrowd") Bugcrowd("bugcrowd"),
    @SerialName("intigriti") Intigriti("intigriti"),
    @SerialName("yeswehack") YesWeHack("yeswehack"),
    @SerialName("other") Other("other"),
}

/** Cabeçalho HTTP enviado em requisições ao alvo. */
@Serializable(with = HttpHeaderSerializer::class)
data class HttpHeader(
    val name: String,
    val value: String,
    /**
     * Valor sigiloso (token, cookie). Nunca é gravado em disco nem aparece em
     * log, prévia, relatório ou exportação.
     */
    val sensitive: Boolean = false,
) {
    /** Não imprime o valor de cabeçalhos sensíveis. */
    override fun toString(): String = "$name: ${if (sensitive) "****" else value}"
}

@Serializable
private data class HttpHeaderStored(
    val name: String = "",
    val value: String = "",
    val sensitive: Boolean = false,
)

/** Serialização para disco: o valor de um cabeçalho sensível é omitido. */
object HttpHeaderSerializer : KSerializer<HttpHeader> {
    private val delegate = HttpHeaderStored.serializer()
    override val descriptor: SerialDescriptor = delegate.descriptor

    override fun serialize(encoder: Encoder, value: HttpHeader) = encoder.encodeSerializableValue(
        delegate,
        HttpHeaderStored(value.name, if (value.sensitive) "" else value.value, value.sensitive),
    )

    override fun deserialize(decoder: Decoder): HttpHeader {
        val s = decoder.decodeSerializableValue(delegate)
        return HttpHeader(s.name, s.value, s.sensitive)
    }
}

/** Regras de escopo do programa. "Fora de escopo" vence "dentro de escopo". */
@Serializable
data class ScopeRules(
    val include: List<String> = emptyList(),
    val exclude: List<String> = emptyList(),
) {
    val isEmpty: Boolean get() = include.isEmpty() && exclude.isEmpty()
}

/** Limites de taxa e concorrência. `null` significa "padrão da ferramenta". */
@Serializable
data class RateLimit(
    val requestsPerSecond: Int? = null,
    val concurrency: Int? = null,
) {
    val isEmpty: Boolean get() = requestsPerSecond == null && concurrency == null
}

/**
 * Perfil de um programa de bug bounty: como identificar o tráfego, o que está
 * no escopo e quanto tráfego gerar.
 */
@Serializable
data class ProgramProfile(
    val id: String,
    val name: String = "",
    val platform: ProgramPlatform = ProgramPlatform.Other,
    /** Handle do pesquisador, usado nos modelos de cabeçalho. */
    val username: String = "",
    val headers: List<HttpHeader> = emptyList(),
    val userAgent: String? = null,
    /**
     * Se os cabeçalhos não sensíveis vão também ao gowitness. O Chrome os envia
     * a todos os recursos da página, inclusive de terceiros.
     */
    val applyHeadersToScreenshots: Boolean = true,
    val scope: ScopeRules = ScopeRules(),
    val rateLimit: RateLimit = RateLimit(),
    /** Horário em que o programa aceita testes. Nula: qualquer um. */
    val window: MaintenanceWindow? = null,
    val notes: String = "",
) {
    val hasHeaders: Boolean get() = headers.isNotEmpty() || !userAgent.isNullOrEmpty()
}
