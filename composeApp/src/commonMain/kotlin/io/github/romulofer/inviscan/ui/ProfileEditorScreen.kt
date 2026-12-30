package io.github.romulofer.inviscan.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.model.HttpHeader
import io.github.romulofer.inviscan.model.ProgramPlatform
import io.github.romulofer.inviscan.model.ProgramProfile
import io.github.romulofer.inviscan.model.RateLimit
import io.github.romulofer.inviscan.model.ScopeRules
import io.github.romulofer.inviscan.util.HeaderError
import io.github.romulofer.inviscan.util.MAX_HEADERS
import io.github.romulofer.inviscan.util.MAX_HEADER_VALUE_LENGTH
import io.github.romulofer.inviscan.util.appendScope
import io.github.romulofer.inviscan.util.exceedsHeaderLimit
import io.github.romulofer.inviscan.util.headerTemplatesFor
import io.github.romulofer.inviscan.util.isSensitiveHeaderName
import io.github.romulofer.inviscan.util.newId
import io.github.romulofer.inviscan.util.parseScopeText
import io.github.romulofer.inviscan.util.validateHeaders

private fun platformLabel(s: Strings, p: ProgramPlatform) = when (p) {
    ProgramPlatform.HackerOne -> "HackerOne"
    ProgramPlatform.Bugcrowd -> "Bugcrowd"
    ProgramPlatform.Intigriti -> "Intigriti"
    ProgramPlatform.YesWeHack -> "YesWeHack"
    ProgramPlatform.Other -> s.platformOther
}

private fun headerErrorText(s: Strings, e: HeaderError) = when (e) {
    HeaderError.EmptyName -> s.headerErrorEmptyName
    HeaderError.InvalidName -> s.headerErrorInvalidName
    HeaderError.ForbiddenName -> s.headerErrorForbidden
    HeaderError.InvalidValue -> s.headerErrorInvalidValue
    HeaderError.ValueTooLong -> s.headerErrorTooLong(MAX_HEADER_VALUE_LENGTH)
    HeaderError.Duplicate -> s.headerErrorDuplicate
}

/** Cria (`profileId == null`) ou edita um perfil de programa. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileEditorScreen(state: AppState, profileId: String?, onBack: () -> Unit) {
    val s = state.strings
    val existing = remember(profileId) { profileId?.let { state.profileForEdit(it) } }

    var name by remember { mutableStateOf(existing?.name ?: "") }
    var platform by remember { mutableStateOf(existing?.platform ?: ProgramPlatform.Other) }
    var username by remember { mutableStateOf(existing?.username ?: "") }
    val headers = remember { mutableStateListOf<HttpHeader>().apply { existing?.let { addAll(it.headers) } } }
    var userAgent by remember { mutableStateOf(existing?.userAgent ?: "") }
    var applyToShots by remember { mutableStateOf(existing?.applyHeadersToScreenshots ?: true) }
    var include by remember { mutableStateOf(existing?.scope?.include?.joinToString("\n") ?: "") }
    var exclude by remember { mutableStateOf(existing?.scope?.exclude?.joinToString("\n") ?: "") }
    var rps by remember { mutableStateOf(existing?.rateLimit?.requestsPerSecond?.toString() ?: "") }
    var conc by remember { mutableStateOf(existing?.rateLimit?.concurrency?.toString() ?: "") }
    var window by remember { mutableStateOf(WindowDraft.of(existing?.window)) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }

    var submitted by remember { mutableStateOf(false) }
    var templateMsg by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var importingScope by remember { mutableStateOf(false) }

    val headerErrors = validateHeaders(headers)
    val includeParsed = parseScopeText(include)
    val excludeParsed = parseScopeText(exclude)
    val invalidScope = includeParsed.invalid + excludeParsed.invalid
    fun parseRate(text: String): Pair<Int?, Boolean> {
        val t = text.trim()
        if (t.isEmpty()) return null to true
        val n = t.toIntOrNull()
        return if (n != null && n > 0) n to true else null to false
    }
    val (rpsValue, rpsOk) = parseRate(rps)
    val (concValue, concOk) = parseRate(conc)
    val nameOk = name.isNotBlank()
    val valid = nameOk && headerErrors.isEmpty() && !exceedsHeaderLimit(headers) &&
        invalidScope.isEmpty() && rpsOk && concOk && window.isValid

    fun save() {
        submitted = true
        if (!valid) return
        val profile = ProgramProfile(
            id = existing?.id ?: newId(),
            name = name.trim(),
            platform = platform,
            username = username.trim(),
            headers = headers.map { it.copy(name = it.name.trim()) },
            userAgent = userAgent.trim().ifEmpty { null },
            applyHeadersToScreenshots = applyToShots,
            scope = ScopeRules(includeParsed.valid, excludeParsed.valid),
            rateLimit = RateLimit(rpsValue, concValue),
            window = window.window,
            notes = notes.trim(),
        )
        if (existing != null) state.updateProfile(profile) else state.addProfile(profile)
        onBack()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (existing == null) s.programNewTitle else s.programEditTitle) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, s.cancel) } },
                actions = {
                    if (existing != null) {
                        IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, s.remove) }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).padding(horizontal = 16.dp).fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                name, { name = it },
                label = { Text(s.programNameLabel) },
                singleLine = true,
                isError = submitted && !nameOk,
                supportingText = if (submitted && !nameOk) ({ Text(s.programNameRequired) }) else null,
                modifier = Modifier.fillMaxWidth(),
            )

            var platformOpen by remember { mutableStateOf(false) }
            ExposedDropdownMenuBox(platformOpen, { platformOpen = it }) {
                OutlinedTextField(
                    platformLabel(s, platform), {},
                    readOnly = true,
                    label = { Text(s.programPlatformLabel) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(platformOpen) },
                    modifier = Modifier.fillMaxWidth().menuAnchor(),
                )
                ExposedDropdownMenu(platformOpen, { platformOpen = false }) {
                    ProgramPlatform.entries.forEach { p ->
                        DropdownMenuItem(text = { Text(platformLabel(s, p)) }, onClick = { platform = p; platformOpen = false })
                    }
                }
            }

            OutlinedTextField(
                username, { username = it },
                label = { Text(s.programUsernameLabel) },
                supportingText = { Text(s.programUsernameHelper) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            // Cabeçalhos
            Text(s.headersSection, style = MaterialTheme.typography.titleMedium)
            Text(s.headersHelp, style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = {
                val templates = headerTemplatesFor(platform, username)
                templateMsg = when {
                    templates.isEmpty() -> s.programTemplateNone
                    username.isBlank() -> s.programTemplateNeedsUser
                    else -> {
                        templates.forEach { t ->
                            val i = headers.indexOfFirst { it.name.equals(t.name, ignoreCase = true) }
                            if (i >= 0) headers[i] = t else if (headers.size < MAX_HEADERS) headers += t
                        }
                        s.programTemplateNote
                    }
                }
            }) { Text(s.programTemplateButton) }
            templateMsg?.let { Text(it, style = MaterialTheme.typography.bodySmall) }

            headers.forEachIndexed { i, h ->
                val err = headerErrors[i]
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                        OutlinedTextField(
                            h.name,
                            { v -> headers[i] = h.copy(name = v, sensitive = h.sensitive || isSensitiveHeaderName(v)) },
                            label = { Text(s.headerNameLabel) },
                            singleLine = true,
                            isError = err != null,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            h.value,
                            { v -> headers[i] = h.copy(value = v) },
                            label = { Text(s.headerValueLabel) },
                            singleLine = true,
                            isError = err != null,
                            visualTransformation = if (h.sensitive) PasswordVisualTransformation() else VisualTransformation.None,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { headers.removeAt(i) }) { Icon(Icons.Filled.Delete, s.headerRemove) }
                    }
                    if (err != null) {
                        Text(headerErrorText(s, err), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(h.sensitive, { headers[i] = h.copy(sensitive = it) })
                        Column {
                            Text(s.headerSensitiveLabel)
                            if (h.sensitive) Text(s.headerSensitiveHelp, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            if (headers.size >= MAX_HEADERS) {
                Text(s.headerLimit(MAX_HEADERS), style = MaterialTheme.typography.bodySmall)
            } else {
                OutlinedButton(onClick = { headers += HttpHeader("", "") }) { Text(s.headerAdd) }
            }

            OutlinedTextField(
                userAgent, { userAgent = it },
                label = { Text(s.userAgentLabel) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(s.screenshotsHeadersLabel)
                    Text(s.screenshotsHeadersHelp, style = MaterialTheme.typography.bodySmall)
                }
                Switch(applyToShots, { applyToShots = it })
            }

            // Escopo
            Text(s.scopeSection, style = MaterialTheme.typography.titleMedium)
            Text(s.scopeHelp, style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = { importingScope = true }) { Text(s.scopeImport) }
            OutlinedTextField(
                include, { include = it },
                label = { Text(s.scopeIncludeLabel) },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                exclude, { exclude = it },
                label = { Text(s.scopeExcludeLabel) },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
            if (invalidScope.isNotEmpty()) {
                Text(
                    s.scopeInvalidEntries(invalidScope.joinToString(", ")),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            // Taxa
            Text(s.rateSection, style = MaterialTheme.typography.titleMedium)
            Text(s.rateHelp, style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    rps, { rps = it },
                    label = { Text(s.rateRpsLabel) },
                    singleLine = true,
                    isError = !rpsOk,
                    supportingText = if (!rpsOk) ({ Text(s.rateInvalid) }) else null,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    conc, { conc = it },
                    label = { Text(s.rateConcurrencyLabel) },
                    singleLine = true,
                    isError = !concOk,
                    supportingText = if (!concOk) ({ Text(s.rateInvalid) }) else null,
                    modifier = Modifier.weight(1f),
                )
            }

            Text(s.windowSection, style = MaterialTheme.typography.titleMedium)
            WindowEditor(s, window, s.windowProfileEnable, s.windowProfileHelp) { window = it }

            OutlinedTextField(
                notes, { notes = it },
                label = { Text(s.notesLabel) },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )

            Button(onClick = ::save, modifier = Modifier.fillMaxWidth()) { Text(s.profileSave) }
            androidx.compose.foundation.layout.Spacer(Modifier.padding(8.dp))
        }
    }

    if (importingScope) {
        ScopeImportDialog(s, onDismiss = { importingScope = false }) { included, excluded ->
            include = appendScope(include, included)
            exclude = appendScope(exclude, excluded)
            importingScope = false
        }
    }

    if (confirmDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(s.programDeleteQuestion) },
            text = { Text(s.programDeleteConfirm) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    state.deleteProfile(existing.id)
                    onBack()
                }) { Text(s.remove) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(s.cancel) } },
        )
    }
}
