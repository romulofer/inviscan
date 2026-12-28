package io.github.romulofer.inviscan.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.romulofer.inviscan.i18n.Strings
import io.github.romulofer.inviscan.model.HostAnnotation
import io.github.romulofer.inviscan.model.HostRecord
import io.github.romulofer.inviscan.util.HostFacets
import io.github.romulofer.inviscan.util.HostFilter
import io.github.romulofer.inviscan.util.HostSort
import io.github.romulofer.inviscan.util.label
import io.github.romulofer.inviscan.util.statuses
import io.github.romulofer.inviscan.util.tech
import io.github.romulofer.inviscan.util.titles

private fun sortLabel(s: Strings, sort: HostSort) = when (sort) {
    HostSort.Host -> s.sortHost
    HostSort.Status -> s.sortStatus
    HostSort.FirstSeen -> s.sortFirstSeen
}

@Composable
fun HostSearchField(s: Strings, text: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        text, onChange,
        label = { Text(s.hostSearchLabel) },
        singleLine = true,
        leadingIcon = { Icon(Icons.Filled.Search, null) },
        trailingIcon = {
            if (text.isNotEmpty()) IconButton(onClick = { onChange("") }) { Icon(Icons.Filled.Clear, s.clearField) }
        },
        modifier = modifier.fillMaxWidth(),
    )
}

/** Filtros da lista. Só aparecem os que têm algum valor em [facets]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HostFilterChips(s: Strings, facets: HostFacets, filter: HostFilter, sort: HostSort, onFilter: (HostFilter) -> Unit, onSort: (HostSort) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(filter.favoritesOnly, { onFilter(filter.copy(favoritesOnly = !filter.favoritesOnly)) }, { Text(s.filterFavorites) })
        FilterChip(filter.activeOnly, { onFilter(filter.copy(activeOnly = !filter.activeOnly)) }, { Text(s.filterActive) })
        // Sem hosts fora do escopo, o filtro não separaria nada.
        if (false in facets.inScope) {
            FacetChip(
                s.filterScope, facets.inScope, setOfNotNull(filter.inScope),
                name = { if (it) s.hostInScope else s.hostOutOfScope },
            ) { selected -> onFilter(filter.copy(inScope = (selected - setOfNotNull(filter.inScope)).firstOrNull())) }
        }
        FacetChip(s.filterStatus, facets.statuses, filter.statuses, { it.label }) { onFilter(filter.copy(statuses = it)) }
        FacetChip(s.filterTags, facets.tags, filter.tags, { it }) { onFilter(filter.copy(tags = it)) }
        FacetChip(s.filterSources, facets.sources, filter.sources, { it }) { onFilter(filter.copy(sources = it)) }
        FacetChip(s.filterTech, facets.techs, filter.techs, { it }) { onFilter(filter.copy(techs = it)) }
        FacetChip(s.filterSeverity, facets.severities, filter.severities, { it.name.lowercase() }) { onFilter(filter.copy(severities = it)) }
        SortChip(s, sort, onSort)
        if (!filter.isEmpty) TextButton(onClick = { onFilter(HostFilter()) }) { Text(s.filterClear) }
    }
}

/** Filtro com vários valores: mostra os escolhidos e abre um menu para mudá-los. */
@Composable
private fun <T> FacetChip(label: String, values: Map<T, Int>, selected: Set<T>, name: (T) -> String, onChange: (Set<T>) -> Unit) {
    if (values.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    val chosen = when (selected.size) {
        0 -> label
        1, 2 -> "$label: ${selected.joinToString(transform = name)}"
        else -> "$label: ${selected.size}"
    }
    Box {
        FilterChip(selected.isNotEmpty(), { open = true }, { Text(chosen) }, trailingIcon = { Icon(Icons.Filled.ArrowDropDown, null) })
        DropdownMenu(open, onDismissRequest = { open = false }) {
            for ((value, count) in values) {
                val on = value in selected
                DropdownMenuItem(
                    text = { Text("${name(value)} ($count)") },
                    onClick = { onChange(if (on) selected - value else selected + value) },
                    trailingIcon = { if (on) Icon(Icons.Filled.Check, null) },
                )
            }
        }
    }
}

@Composable
private fun SortChip(s: Strings, sort: HostSort, onSort: (HostSort) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        AssistChip({ open = true }, { Text(s.sortBy(sortLabel(s, sort))) }, trailingIcon = { Icon(Icons.Filled.ArrowDropDown, null) })
        DropdownMenu(open, onDismissRequest = { open = false }) {
            HostSort.entries.forEach {
                DropdownMenuItem(text = { Text(sortLabel(s, it)) }, onClick = { open = false; onSort(it) })
            }
        }
    }
}

@Composable
fun FavoriteButton(s: Strings, favorite: Boolean, onChange: (Boolean) -> Unit) {
    IconButton(onClick = { onChange(!favorite) }) {
        if (favorite) Icon(Icons.Filled.Star, s.favoriteRemove, tint = MaterialTheme.colorScheme.primary)
        else Icon(Icons.Outlined.StarBorder, s.favoriteAdd)
    }
}

@Composable
fun HostRow(s: Strings, host: HostRecord, annotation: HostAnnotation?, onFavorite: (Boolean) -> Unit, onOpen: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onOpen), verticalAlignment = Alignment.CenterVertically) {
        FavoriteButton(s, annotation?.favorite == true, onFavorite)
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(host.host, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium)
            val details = listOf(host.statuses.joinToString(), host.titles.joinToString(), host.tags.joinToString())
                .filter { it.isNotEmpty() }
                .ifEmpty { if (host.isActive) listOf(s.filterActive) else emptyList() }
            if (details.isNotEmpty()) SmallLine(details.joinToString(" · "))
            val origin = listOf(host.tech.joinToString(), host.networks.joinToString { it.label }).filter { it.isNotEmpty() }
            if (origin.isNotEmpty()) SmallLine(origin.joinToString(" · "))
            if (!host.inScope) Text(s.hostOutOfScope, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            annotation?.note?.takeIf { it.isNotBlank() }?.let { SmallLine("${s.hostNoteLabel}: ${it.replace('\n', ' ')}") }
        }
    }
}

@Composable
private fun SmallLine(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
