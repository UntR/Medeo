package com.untr.medeo.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.untr.medeo.data.model.Episode
import com.untr.medeo.data.model.episodeNumber
import kotlinx.coroutines.launch

internal fun visibleEpisodes(episodes: List<Episode>, query: String, reversed: Boolean): List<IndexedValue<Episode>> {
    val cleanQuery = query.trim()
    val number = cleanQuery.toIntOrNull()
    val indexed = episodes.withIndex().toList()
    val ordered = if (episodes.all { episodeNumber(it.name) != null }) {
        indexed.sortedBy { episodeNumber(it.value.name) }
    } else indexed
    val filtered = ordered.filter {
        if (number != null) episodeNumber(it.value.name) == number || it.value.name.contains(cleanQuery)
        else it.value.name.contains(cleanQuery, ignoreCase = true)
    }
    return if (reversed) filtered.reversed() else filtered
}

@Composable
internal fun EpisodePicker(
    episodes: List<Episode>,
    selectedIndex: Int?,
    onSelectEpisode: (Int) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    var query by rememberSaveable(episodes) { mutableStateOf("") }
    var reversed by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val visible = visibleEpisodes(episodes, query, reversed)
    Column(modifier = modifier) {
        if (!compact || episodes.size > 12) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text("查找集名 / 集号") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { reversed = !reversed }) {
                    val numbered = episodes.all { episodeNumber(it.name) != null }
                    Text(if (numbered) { if (reversed) "倒序" else "正序" } else { if (reversed) "反向排列" else "原顺序" })
                }
                if (selectedIndex != null && selectedIndex in episodes.indices) {
                    TextButton(onClick = {
                        query = ""
                        val index = visibleEpisodes(episodes, "", reversed).indexOfFirst { it.index == selectedIndex }
                        scope.launch { listState.scrollToItem(index.coerceAtLeast(0)) }
                    }) { Text("定位当前集") }
                }
            }
        }
        LazyVerticalGrid(
            columns = if (compact) GridCells.Adaptive(96.dp) else GridCells.Fixed(1),
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (visible.isEmpty()) item { Text("没有匹配的集数", Modifier.padding(12.dp)) }
            items(visible, key = { it.index }) { indexed ->
                val selected = indexed.index == selectedIndex
                if (compact) {
                    Surface(
                        modifier = Modifier.heightIn(min = 48.dp).selectable(
                            selected = selected, role = Role.Button, onClick = { onSelectEpisode(indexed.index) }
                        ),
                        shape = MaterialTheme.shapes.medium,
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    ) {
                        Text(indexed.value.name, Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                } else {
                    EpisodeListRow(indexed.value, indexed.index, selected, onClick = { onSelectEpisode(indexed.index) })
                }
            }
        }
    }
}
