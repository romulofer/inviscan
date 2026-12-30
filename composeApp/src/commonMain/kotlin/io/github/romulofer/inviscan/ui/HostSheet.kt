package io.github.romulofer.inviscan.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.model.HostAnnotation
import io.github.romulofer.inviscan.model.HostRecord
import io.github.romulofer.inviscan.model.TlsCertificate
import io.github.romulofer.inviscan.service.probe.ProbeResult
import io.github.romulofer.inviscan.util.analyticsIds
import io.github.romulofer.inviscan.util.certificates
import io.github.romulofer.inviscan.util.display
import io.github.romulofer.inviscan.util.ips
import io.github.romulofer.inviscan.util.label
import io.github.romulofer.inviscan.util.tech

/** Tudo o que o scan sabe sobre [host], com o favorito e a nota. A nota é gravada ao fechar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HostSheet(
    s: Strings,
    host: HostRecord,
    annotation: HostAnnotation?,
    onFavorite: (Boolean) -> Unit,
    onNote: (String) -> Unit,
    onClose: () -> Unit,
) {
    // Nulo até o usuário digitar: fechar sem editar nunca apaga uma nota que ainda não carregou.
    var draft by remember(host.host) { mutableStateOf<String?>(null) }
    ModalBottomSheet(
        onDismissRequest = {
            draft?.let(onNote)
            onClose()
        },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp).imePadding().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SelectionContainer(Modifier.weight(1f)) { Text(host.host, style = MaterialTheme.typography.titleMedium) }
                FavoriteButton(s, annotation?.favorite == true, onFavorite)
            }
            OutlinedTextField(
                draft ?: annotation?.note.orEmpty(), { draft = it },
                label = { Text(s.hostNoteLabel) },
                supportingText = { Text(s.hostNoteHelp) },
                minLines = 2,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth(),
            )
            SelectionContainer {
                ProvideTextStyle(MaterialTheme.typography.bodyMedium) { HostFacts(s, host) }
            }
        }
    }
}

@Composable
private fun HostFacts(s: Strings, host: HostRecord) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (host.inScope) Text(s.hostInScope) else Text(s.hostOutOfScope, color = MaterialTheme.colorScheme.error)
        Fact(s.hostFirstSeenLabel, host.firstSeen?.display())
        Fact(s.filterSources, host.sources.joinToString())
        Fact(s.filterTags, host.tags.joinToString())
        if (host.dns?.resolves == false) Text(s.hostDnsUnresolved)
        Fact(s.hostLastResolvedLabel, host.lastResolved?.display())
        Fact("IP", host.ips.joinToString())
        Fact(s.hostPortsLabel, host.ports.joinToString())
        Fact("CNAME", host.dns?.cname?.joinToString())
        Fact(s.hostNetworkLabel, host.networks.joinToString { it.label })
        Fact(s.filterTech, host.tech.joinToString())
        Fact(s.hostAnalyticsLabel, host.analyticsIds.joinToString())
        Fact(s.hostFaviconLabel, host.faviconHash?.toString())
        if (host.findings.isNotEmpty()) {
            Text(s.hostFindingsLabel, style = MaterialTheme.typography.titleSmall)
            host.findings.sortedByDescending { it.severity }.forEach { Text("${it.severity.name.lowercase()} ${it.kind}: ${it.evidence}") }
        }
        val probed = host.probes.mapTo(hashSetOf()) { it.url }
        host.probes.forEach { ProbeFacts(s, it) }
        host.certificates.forEach { CertificateFacts(s, it) }
        // O httprobe só informa quais URLs responderam.
        host.activeUrls.filterNot { it in probed }.forEach { Text(it, style = MaterialTheme.typography.titleSmall) }
    }
}

@Composable
private fun ProbeFacts(s: Strings, probe: ProbeResult) {
    Text("${probe.url} (${probe.statusCode})", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall)
    Fact(s.hostTitleLabel, probe.title)
    Fact(s.hostFinalUrlLabel, probe.finalUrl.takeIf { it.trimEnd('/') != probe.url })
    Fact("Server", probe.server)
    Fact("X-Powered-By", probe.poweredBy)
    Fact("Content-Type", probe.contentType)
    Fact("Cookies", probe.cookieNames.joinToString())
    if (probe.tlsInvalid) Text(s.hostTlsInvalid, color = MaterialTheme.colorScheme.error)
    if (probe.redirectBlocked) Text(s.hostRedirectBlocked, color = MaterialTheme.colorScheme.error)
}

@Composable
private fun CertificateFacts(s: Strings, certificate: TlsCertificate) {
    Text(s.hostCertificateLabel, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall)
    Fact(s.certificateSubjectLabel, certificate.subject)
    Fact(s.certificateIssuerLabel, certificate.issuer)
    Fact(s.certificateValidityLabel, "${certificate.notBefore.date} – ${certificate.notAfter.date}")
    Fact(s.certificateNamesLabel, certificate.names.joinToString())
    Fact("SHA-256", certificate.sha256)
}

@Composable
private fun Fact(label: String, value: String?) {
    if (!value.isNullOrBlank()) Text("$label: $value")
}
