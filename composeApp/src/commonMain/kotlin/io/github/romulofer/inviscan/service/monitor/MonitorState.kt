package io.github.romulofer.inviscan.service.monitor

import io.github.romulofer.inviscan.model.ChangeList
import io.github.romulofer.inviscan.model.Finding
import io.github.romulofer.inviscan.model.HostRecord
import io.github.romulofer.inviscan.model.MonitorChanges
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.Serializable

/** O que um monitor sabe de um host. */
@Serializable
data class KnownHost(
    /** Apareceu na última execução. */
    val present: Boolean = true,
    /** Respondia na última execução que verificou isso. */
    val live: Boolean = false,
    /** Já respondeu alguma vez: voltar a responder não é novidade. */
    val everLive: Boolean = false,
    val findings: Set<String> = emptySet(),
)

/** Resultado da comparação do scan [scanId] e tudo o que o monitor viu até ele. */
@Serializable
data class MonitorState(
    val scanId: String,
    /** Nulo na primeira execução. */
    val changes: MonitorChanges? = null,
    val hosts: Map<String, KnownHost> = emptyMap(),
) {
    companion object {
        /**
         * Compara os [found] do scan [scanId] com [previous]. As fontes falham com frequência, e isso não
         * pode gerar avisos falsos: um host que some e volta não é novo, e o que o scan não conseguiu
         * verificar fica como estava. Devolve `null` se o scan não achou nada e antes havia algo: é
         * mais provável que a rede tenha falhado.
         */
        fun compare(previous: MonitorState?, scanId: String, startedAt: LocalDateTime, found: List<HostRecord>): MonitorState? {
            val now = found.filter { it.inScope }.associateBy { it.host }
            val before = previous?.hosts.orEmpty()
            if (now.isEmpty() && before.isNotEmpty()) return null
            val livenessKnown = now.values.any { it.isActive } || before.values.none { it.live }

            val hosts = HashMap<String, KnownHost>(before.size + now.size)
            for ((name, known) in before) if (name !in now) hosts[name] = known.copy(present = false, live = known.live && !livenessKnown)
            for ((name, host) in now) {
                val known = before[name]
                val live = if (livenessKnown) host.isActive else known?.live == true
                val findings = host.findings.mapTo(sortedSetOf(), ::keyOf)
                hosts[name] = KnownHost(
                    live = live,
                    everLive = live || known?.everLive == true,
                    // Sem resposta do DNS, os achados não foram conferidos.
                    findings = if (host.dns == null) findings + known?.findings.orEmpty() else findings,
                )
            }
            if (previous == null) return MonitorState(scanId, null, hosts)

            fun changed(test: (before: KnownHost?, now: KnownHost) -> Boolean) =
                ChangeList.of(hosts.filter { (name, host) -> test(before[name], host) }.keys)
            return MonitorState(
                scanId,
                MonitorChanges(
                    // Um host que o usuário já viu em outro scan do domínio também não é novo.
                    newHosts = ChangeList.of(now.values.filter { it.host !in before && (it.firstSeen ?: startedAt) >= startedAt }.map { it.host }),
                    newLive = changed { old, host -> host.live && old?.everLive != true },
                    newFindings = changed { old, host -> (host.findings - old?.findings.orEmpty()).isNotEmpty() },
                    goneHosts = changed { old, host -> old?.present == true && !host.present },
                    goneLive = changed { old, host -> old?.live == true && !host.live },
                    goneFindings = changed { old, host -> (old?.findings.orEmpty() - host.findings).isNotEmpty() },
                ),
                hosts,
            )
        }

        private fun keyOf(finding: Finding) = "${finding.kind}: ${finding.evidence}"
    }
}
