package io.github.romulofer.inviscan.service

import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.model.AuthorizationAck
import io.github.romulofer.inviscan.model.ScanPreset
import io.github.romulofer.inviscan.model.ScanRecord
import io.github.romulofer.inviscan.repository.ProfileRepository
import io.github.romulofer.inviscan.service.scan.LogSink
import io.github.romulofer.inviscan.util.identifyJuicyTargets
import io.github.romulofer.inviscan.util.redactSecrets
import io.github.romulofer.inviscan.util.secretValues
import kotlinx.coroutines.CancellationException

/**
 * O que escanear. Sem [profileId], o scan roda sem perfil. [authorization] só vai
 * para o registro de auditoria: não libera nem bloqueia nada.
 */
data class ScanRequest(
    val domain: String,
    val preset: ScanPreset,
    val profileId: String? = null,
    val authorization: AuthorizationAck? = null,
)

/** Listas ordenadas de um scan terminado. [record] é nulo se o escopo do programa bloqueou o scan. */
class ScanResult(val subdomains: List<String>, val active: List<String>, val juicy: List<String>, val record: ScanRecord?)

sealed interface ScanRunOutcome {
    class Completed(val result: ScanResult) : ScanRunOutcome

    /** [message] já foi para o log, com os segredos mascarados. */
    class Failed(val message: String) : ScanRunOutcome
}

/**
 * Roda um scan completo sem depender da interface. Não pede autorização: quem
 * chama responde por ela. Operações bloqueantes: chame fora da thread de UI.
 */
class ScanRunner(
    private val service: ScanService,
    private val profiles: ProfileRepository,
    /** Chaves de API a mascarar, como em [ScanService]. */
    private val secrets: () -> List<String>,
) {
    /**
     * Erros viram [ScanRunOutcome.Failed]; só o cancelamento é propagado.
     *
     * @param onProbeProgress fração verificada, de 0 a 1, ou `null` ao terminar a verificação.
     */
    suspend fun run(
        request: ScanRequest,
        strings: Strings,
        onLog: LogSink = {},
        onProbeProgress: (Float?) -> Unit = {},
    ): ScanRunOutcome {
        val profile = request.profileId?.let { id ->
            // Sem o perfil não há escopo nem limite de taxa: melhor não escanear.
            profiles.getById(id) ?: return failed(strings.scanProfileNotFound(id), onLog)
        }
        return try {
            val outcome = service.scanDomainWithProgress(
                request.domain, strings, request.preset, profile, request.authorization,
                onLog = onLog,
                onHttprobeStart = { onProbeProgress(0f) },
                onHttprobeProgress = { done, total -> onProbeProgress(if (total == 0) 0f else done.toFloat() / total) },
                onHttprobeEnd = { onProbeProgress(null) },
            )
            ScanRunOutcome.Completed(
                ScanResult(
                    outcome.subdomains.sorted(), outcome.active.sorted(), identifyJuicyTargets(outcome.active).sorted(), outcome.record,
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val hidden = secrets() + secretValues(profile?.headers.orEmpty())
            failed(redactSecrets(strings.errorGeneric(e), hidden), onLog)
        }
    }

    private fun failed(message: String, onLog: LogSink): ScanRunOutcome {
        onLog(message)
        return ScanRunOutcome.Failed(message)
    }
}
