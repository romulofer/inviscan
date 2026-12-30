package io.github.romulofer.inviscan.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.i18n.windowName
import io.github.romulofer.inviscan.model.ProgramProfile

/**
 * Linhas do resumo do que o perfil aplica a um scan: nomes dos cabeçalhos
 * (nunca os valores), escopo, limites e cabeçalhos sensíveis sem valor.
 */
fun profileSummaryLines(s: Strings, profile: ProgramProfile): List<String> {
    val names = profile.headers.map { it.name.trim() }.filter { it.isNotEmpty() } +
        if (!profile.userAgent.isNullOrEmpty()) listOf("User-Agent") else emptyList()
    val missing = profile.headers
        .filter { it.sensitive && it.value.isBlank() && it.name.isNotBlank() }
        .map { it.name.trim() }
    val rate = profile.rateLimit
    return buildList {
        add(if (names.isEmpty()) s.summaryNoHeaders else s.summaryHeadersLine(names.joinToString(", ")))
        if (names.isNotEmpty()) add(s.summaryAffected)
        add(s.summaryNotAffected)
        add(
            if (profile.scope.isEmpty) s.summaryNoScope
            else s.summaryScope(profile.scope.include.size, profile.scope.exclude.size),
        )
        if (!rate.isEmpty) {
            add(
                s.summaryRate(
                    rate.requestsPerSecond?.toString() ?: s.summaryRateDefault,
                    rate.concurrency?.toString() ?: s.summaryRateDefault,
                ),
            )
        }
        profile.window?.let { add(s.summaryWindow(windowName(s, it))) }
        if (missing.isNotEmpty()) add(s.sensitiveMissingNote(missing.joinToString(", ")))
    }
}

@Composable
fun ProfileSummary(strings: Strings, profile: ProgramProfile) {
    Column {
        Text(strings.summaryTitle, style = MaterialTheme.typography.titleSmall)
        profileSummaryLines(strings, profile).forEach { line ->
            Row(Modifier.padding(vertical = 1.dp)) {
                Text("• ", style = MaterialTheme.typography.bodySmall)
                Text(line, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
