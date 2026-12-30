package io.github.romulofer.inviscan.service.checkpoint

import io.github.romulofer.inviscan.model.AuditProfile
import io.github.romulofer.inviscan.model.ProgramProfile
import io.github.romulofer.inviscan.model.ScanRecord
import io.github.romulofer.inviscan.model.ScanStage
import io.github.romulofer.inviscan.repository.ProfileRepository
import io.github.romulofer.inviscan.service.ScanRequest

sealed interface ResumePlan {
    /** [request] sai sem autorização: com etapas ativas em [remaining], quem chama precisa pedir uma nova. */
    class Ready(
        val request: ScanRequest,
        val remaining: List<ScanStage>,
        val profile: ProgramProfile?,
        /** O perfil mudou desde o início do scan. Vale o atual. */
        val profileChanged: Boolean,
    ) : ResumePlan

    class ProfileMissing(val name: String) : ResumePlan

    /** O progresso não foi gravado, se perdeu ou é de outra versão do app. */
    data object Unavailable : ResumePlan
}

/** Diz o que falta para terminar um scan interrompido. Bloqueante. */
class ResumePlanner(private val checkpoints: CheckpointStore, private val profiles: ProfileRepository) {
    fun plan(record: ScanRecord): ResumePlan {
        val saved = checkpoints.load(record.id) ?: return ResumePlan.Unavailable
        val preset = saved.preset.toPreset() ?: return ResumePlan.Unavailable
        val profile = saved.profile?.let { profiles.getById(it.id) ?: return ResumePlan.ProfileMissing(it.name) }
        return ResumePlan.Ready(
            ScanRequest(saved.domain, preset, profile?.id, window = saved.window?.monitor),
            (preset.stages - saved.done).sorted(),
            profile,
            profileChanged = profile != null && AuditProfile.of(profile).copy(name = "") != saved.profile.copy(name = ""),
        )
    }
}
