package io.github.romulofer.inviscan.service.pipeline

import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.model.DnsInfo
import io.github.romulofer.inviscan.model.Finding
import io.github.romulofer.inviscan.model.HostRecord
import io.github.romulofer.inviscan.model.NetworkInfo
import io.github.romulofer.inviscan.model.ProgramProfile
import io.github.romulofer.inviscan.model.ScanPreset
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.service.audit.ExecutedCommand
import io.github.romulofer.inviscan.service.dns.Wildcard
import io.github.romulofer.inviscan.service.probe.ProbeResult
import io.github.romulofer.inviscan.service.scan.LogSink
import io.github.romulofer.inviscan.service.takeover.TakeoverRules
import io.github.romulofer.inviscan.util.RecordingSet
import io.github.romulofer.inviscan.util.ScopeMatcher
import io.github.romulofer.inviscan.util.ToolExtras
import io.github.romulofer.inviscan.util.hostOf
import io.github.romulofer.inviscan.util.secretValues
import kotlinx.datetime.LocalDateTime

/** Avisos da verificação de ativos, para a barra de progresso. */
class ProbeProgress(
    val onStart: () -> Unit = {},
    val onProgress: (current: Int, total: Int) -> Unit = { _, _ -> },
    val onEnd: () -> Unit = {},
)

/**
 * Se a verificação de ativos usa o prober nativo. Mesmo com o httprobe preferido, um
 * perfil com cabeçalhos ou limite de taxa exige o nativo: o httprobe não suporta nenhum dos dois.
 */
fun usesNativeProber(stages: Set<ScanStage>, profile: ProgramProfile?, prefersHttprobe: Boolean): Boolean =
    ScanStage.Httprobe in stages &&
        (!prefersHttprobe || profile != null && (profile.hasHeaders || (profile.rateLimit.requestsPerSecond ?: 0) > 0))

private val noScope = ScopeMatcher()

/** Entradas de um scan e o que as etapas já descobriram. Vale para um único scan. */
class ScanContext(
    /** Já validado e normalizado: é interpolado nos comandos das ferramentas. */
    val domain: String,
    val strings: Strings,
    val preset: ScanPreset,
    val profile: ProgramProfile?,
    val startedAt: LocalDateTime,
    val log: LogSink = {},
    val probeProgress: ProbeProgress = ProbeProgress(),
    /** Escolha do usuário, que o perfil pode contrariar: ver [usesNativeProber]. */
    val prefersHttprobe: Boolean = false,
    /** O id do scan no histórico. */
    val scanId: String = "",
) {
    /** Nulo quando o perfil não define escopo: nada é filtrado. */
    val scope: ScopeMatcher? = profile?.scope?.takeUnless { it.isEmpty }
        ?.let { ScopeMatcher(include = it.include, exclude = it.exclude) }

    /** Ver [ScopeMatcher.allowsAddress]. */
    fun allowsAddress(address: String): Boolean = (scope ?: noScope).allowsAddress(address)

    /** Etapas que ainda vão rodar ou já rodaram. */
    val stages: MutableSet<ScanStage> = preset.stages.toMutableSet()

    /** Etapas do preset que não rodam por causa do perfil. */
    val skipped = mutableListOf<ScanStage>()
    val timings = mutableListOf<StageTiming>()

    /** Tudo o que as etapas executaram, em ordem. Contém segredos: ver [ExecutedCommand]. */
    val commands = mutableListOf<ExecutedCommand>()

    val subdomains = linkedSetOf<String>()

    /** Hosts vistos por cada etapa, inclusive os que outra já tinha achado. */
    val sources = mutableMapOf<String, Set<String>>()

    /** Hosts dos scans anteriores deste domínio, por nome. Preenchido por [HistoryStep]. */
    var past: Map<String, PastHost> = emptyMap()

    /** Respostas de [DnsStage], por nome normalizado. Sem a etapa ou sem resposta confiável, o host não está aqui. */
    var dns: Map<String, DnsInfo> = emptyMap()

    /** Nomes de [CandidateStage] que o DNS afirmou não terem endereço, do mais ao menos provável. */
    var unresolvedCandidates: List<String> = emptyList()

    /** Curingas achados até agora. */
    var wildcards: List<Wildcard> = emptyList()

    /** Regras de subdomínio abandonado que o scan usou. Nulas sem respostas de DNS. */
    var takeoverRules: TakeoverRules? = null

    /** Achados por nome normalizado. */
    val findings = mutableMapOf<String, List<Finding>>()

    /** Redes de cada IP em [dns]. Vazio com a consulta de ASN desligada. */
    var networks: Map<String, List<NetworkInfo>> = emptyMap()

    /** Preenchidas por [ScopeFilterStep], depois da descoberta. */
    var inScope: List<String> = emptyList()
    var outOfScope: List<String> = emptyList()

    /** Hosts a verificar: os do escopo, menos os que o DNS afirmou não terem endereço. */
    val probeTargets: List<String> get() = inScope.filter { dns[hostOf(it)]?.resolves != false }

    val active = mutableListOf<String>()
    var probes: List<ProbeResult> = emptyList()

    /** Hash do favicon por nome normalizado. */
    var favicons: Map<String, Int> = emptyMap()

    /** Portas abertas por nome normalizado. */
    var ports: Map<String, List<Int>> = emptyMap()

    /** Tecnologias por nome normalizado, além das de [probes]. */
    val extraTech = mutableMapOf<String, List<String>>()

    /** Saída das ferramentas a guardar na pasta do scan, por nome de arquivo e sem segredos. */
    val toolOutput = mutableMapOf<String, String>()

    /** Preenchidos por [SaveResultsStep]. */
    var scanDir: String? = null
    var juicy: List<String> = emptyList()
    var hosts: List<HostRecord> = emptyList()

    val usesNativeProber: Boolean get() = usesNativeProber(stages, profile, prefersHttprobe)

    fun addFinding(host: String, finding: Finding) {
        val known = findings[host].orEmpty()
        // Um scan retomado repete a conferência dos CNAMEs.
        if (finding !in known) findings[host] = known + finding
    }

    fun addTech(host: String, tech: List<String>) {
        if (tech.isNotEmpty()) extraTech[host] = (extraTech[host].orEmpty() + tech).distinct()
    }

    /** Já terminou, nesta execução ou antes de o scan ser retomado. */
    fun isDone(stage: ScanStage): Boolean = timings.any { it.id == stage }

    fun skip(stage: ScanStage) {
        if (stages.remove(stage)) skipped += stage
    }

    /** Acumulador para [stage]: soma em [subdomains] e registra a fonte de cada host. */
    fun recorderFor(stage: ScanStage): MutableSet<String> =
        RecordingSet(subdomains).also { sources[stage.storedName] = it.seen }

    /** Como [extras], para ferramentas que recebem limites e identificação mesmo sem perfil. */
    fun limitedExtras(args: (ProgramProfile?) -> List<String>): ToolExtras =
        ToolExtras(args(profile), secretValues(profile?.headers.orEmpty()))

    /** Argumentos extras do perfil, com os segredos para mascarar no log. */
    fun extras(args: (ProgramProfile) -> List<String>): ToolExtras =
        if (profile == null) ToolExtras.None else ToolExtras(args(profile), secretValues(profile.headers))
}
