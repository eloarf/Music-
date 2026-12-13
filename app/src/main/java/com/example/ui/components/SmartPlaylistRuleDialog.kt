package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.database.entity.GenreEntity
import com.example.data.database.entity.TagEntity
import com.example.playlists.RuleMatchMode
import com.example.playlists.SmartPlaylistRuleSet
import com.example.ui.theme.LocalPersonalThemeTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SmartPlaylistRuleBuilderDialog(
    initialName: String = "",
    initialDescription: String = "",
    initialRules: SmartPlaylistRuleSet = SmartPlaylistRuleSet(),
    availableGenres: List<GenreEntity>,
    availableTags: List<TagEntity>,
    isEdit: Boolean = false,
    onSave: (name: String, description: String, ruleSet: SmartPlaylistRuleSet) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    var name by remember { mutableStateOf(initialName) }
    var description by remember { mutableStateOf(initialDescription) }
    var matchMode by remember { mutableStateOf(initialRules.matchMode) }
    var includeGenres by remember { mutableStateOf(initialRules.includeGenres.toSet()) }
    var excludeGenres by remember { mutableStateOf(initialRules.excludeGenres.toSet()) }
    var includeTags by remember { mutableStateOf(initialRules.includeTags.toSet()) }
    var excludeTags by remember { mutableStateOf(initialRules.excludeTags.toSet()) }
    var artistContains by remember { mutableStateOf(initialRules.artistContains) }
    var albumContains by remember { mutableStateOf(initialRules.albumContains) }
    var minRating by remember { mutableIntStateOf(initialRules.minRating) }
    var favoritesOnly by remember { mutableStateOf(initialRules.favoritesOnly) }
    var minPlayCountText by remember { mutableStateOf(if (initialRules.minPlayCount > 0) initialRules.minPlayCount.toString() else "") }
    var unplayedOnly by remember { mutableStateOf(initialRules.unplayedOnly) }
    var recentDaysOption by remember { mutableStateOf(initialRules.recentlyPlayedDays) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEdit) "Edit Smart Playlist Rules" else "Smart Playlist Rules Builder") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Playlist name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("smart_rule_name_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Boolean Logic", style = MaterialTheme.typography.labelLarge, color = tokens.primary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RuleMatchMode.entries.forEach { mode ->
                        FilterChip(
                            selected = matchMode == mode,
                            onClick = { matchMode = mode },
                            label = { Text(mode.label) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Favorites Only", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = favoritesOnly, onCheckedChange = { favoritesOnly = it })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Unplayed Only", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = unplayedOnly, onCheckedChange = { unplayedOnly = it })
                }

                Text("Minimum Rating", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        0 to "Any",
                        5 to "5/10+",
                        7 to "7/10+",
                        8 to "8/10+",
                        9 to "9/10+",
                        10 to "10/10"
                    ).forEach { (r, label) ->
                        FilterChip(
                            selected = minRating == r,
                            onClick = { minRating = r },
                            label = { Text(label) }
                        )
                    }
                }

                Text("Recently Played Window", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(null to "Any time", 7 to "7 days", 30 to "30 days").forEach { (days, label) ->
                        FilterChip(
                            selected = recentDaysOption == days,
                            onClick = { recentDaysOption = days },
                            label = { Text(label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = minPlayCountText,
                    onValueChange = { minPlayCountText = it.filter { ch -> ch.isDigit() }.take(4) },
                    label = { Text("Minimum Play Count (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = artistContains,
                    onValueChange = { artistContains = it },
                    label = { Text("Artist contains (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = albumContains,
                    onValueChange = { albumContains = it },
                    label = { Text("Album contains (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (availableGenres.isNotEmpty()) {
                    Text("Include Genres", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        availableGenres.take(24).forEach { g ->
                            val selected = g.name in includeGenres
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    includeGenres = if (selected) includeGenres - g.name else includeGenres + g.name
                                    excludeGenres = excludeGenres - g.name
                                },
                                label = { Text(g.name) }
                            )
                        }
                    }
                    Text("Exclude Genres (NOT)", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        availableGenres.take(24).forEach { g ->
                            val selected = g.name in excludeGenres
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    excludeGenres = if (selected) excludeGenres - g.name else excludeGenres + g.name
                                    includeGenres = includeGenres - g.name
                                },
                                label = { Text("-${g.name}") }
                            )
                        }
                    }
                }

                if (availableTags.isNotEmpty()) {
                    Text("Include #Hashtags", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        availableTags.forEach { t ->
                            val selected = t.name in includeTags
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    includeTags = if (selected) includeTags - t.name else includeTags + t.name
                                    excludeTags = excludeTags - t.name
                                },
                                label = { Text("#${t.name}") }
                            )
                        }
                    }
                    Text("Exclude #Hashtags (NOT)", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        availableTags.forEach { t ->
                            val selected = t.name in excludeTags
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    excludeTags = if (selected) excludeTags - t.name else excludeTags + t.name
                                    includeTags = includeTags - t.name
                                },
                                label = { Text("-#${t.name}") }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    val rules = SmartPlaylistRuleSet(
                        matchMode = matchMode,
                        includeGenres = includeGenres.toList(),
                        excludeGenres = excludeGenres.toList(),
                        includeTags = includeTags.toList(),
                        excludeTags = excludeTags.toList(),
                        artistContains = artistContains.trim(),
                        albumContains = albumContains.trim(),
                        minRating = minRating,
                        favoritesOnly = favoritesOnly,
                        minPlayCount = minPlayCountText.toIntOrNull() ?: 0,
                        unplayedOnly = unplayedOnly,
                        recentlyPlayedDays = recentDaysOption
                    )
                    onSave(name.trim(), description.trim(), rules)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = tokens.primary,
                    contentColor = tokens.onPrimary
                ),
                modifier = Modifier.testTag("smart_rule_save_btn")
            ) {
                Text(if (isEdit) "Save Rules" else "Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
