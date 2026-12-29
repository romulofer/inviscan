package io.github.romulofer.inviscan.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.model.ProgramProfile
import io.github.romulofer.inviscan.model.ScanPreset
import io.github.romulofer.inviscan.util.ScopeMatcher
import io.github.romulofer.inviscan.util.validateAndNormalizeDomain

/** Domínio digitado pelo usuário, conferido antes de escanear. */
sealed interface ScanTarget {
    class Ok(val domain: String) : ScanTarget
    class Invalid(val error: String) : ScanTarget
}

/** [preset] já deve trazer só as fontes ligadas. */
fun checkScanTarget(s: Strings, input: String, preset: ScanPreset, profile: ProgramProfile?): ScanTarget {
    val domain = try {
        validateAndNormalizeDomain(input)
    } catch (e: IllegalArgumentException) {
        return ScanTarget.Invalid(e.message.orEmpty())
    }
    if (preset.stages.isEmpty()) return ScanTarget.Invalid(s.customNoStages)
    if (profile != null && !profile.scope.isEmpty && !ScopeMatcher(profile.scope.include, profile.scope.exclude).allowsScanOf(domain)) {
        return ScanTarget.Invalid(s.scopeBlockedSnack(domain, profile.name))
    }
    return ScanTarget.Ok(domain)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileDropdown(state: AppState, selectedId: String?, onSelect: (String?) -> Unit, modifier: Modifier = Modifier) {
    val s = state.strings
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded, { expanded = it }, modifier = modifier) {
        OutlinedTextField(
            value = state.profiles.firstOrNull { it.id == selectedId }?.name ?: s.programNoProfile,
            onValueChange = {},
            readOnly = true,
            label = { Text(s.programProfileLabel) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier.fillMaxWidth().menuAnchor(),
        )
        ExposedDropdownMenu(expanded, { expanded = false }) {
            DropdownMenuItem(text = { Text(s.programNoProfile) }, onClick = { onSelect(null); expanded = false })
            state.profiles.forEach { p ->
                DropdownMenuItem(text = { Text(p.name) }, onClick = { onSelect(p.id); expanded = false })
            }
        }
    }
}
