package com.example.ui.artists

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.artists.ArtistCreditResolver
import com.example.artists.ArtistNormalizer
import com.example.artists.ArtistRole
import com.example.data.database.entity.ArtistEntity
import com.example.data.model.Song
import com.example.ui.theme.LocalPersonalThemeTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ArtistCreditEditorDialog(
    song: Song,
    allArtists: List<ArtistEntity>,
    onSave: (
        artistSpecs: List<Pair<String, ArtistRole>>,
        protectRawCredit: Boolean,
        markUnresolved: Boolean
    ) -> Unit,
    onResetToAutoParse: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    val initialCredits = remember(song.id, song.artistCredits) {
        ArtistCreditResolver.creditsForSong(song)
            .map { it.name to it.role }
            .ifEmpty { listOf(song.artist to ArtistRole.PRIMARY) }
    }
    val editableCredits = remember(song.id) {
        mutableStateListOf<Pair<String, ArtistRole>>().apply { addAll(initialCredits) }
    }
    var newArtistInput by remember { mutableStateOf("") }
    var protectRawCredit by remember(song.id) { mutableStateOf(false) }
    var markUnresolved by remember(song.id, song.isArtistCreditAmbiguous) {
        mutableStateOf(song.isArtistCreditAmbiguous)
    }

    val normalizedSuggestions = remember(allArtists, newArtistInput, editableCredits.size) {
        val q = newArtistInput.trim()
        val existingKeys = editableCredits.map { ArtistNormalizer.normalizeKey(it.first) }.toSet()
        allArtists
            .filter {
                it.normalizedKey !in existingKeys &&
                    (q.isEmpty() || it.name.contains(q, ignoreCase = true))
            }
            .take(8)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Track Artists") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Surface(
                    shape = tokens.cardShape,
                    color = tokens.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Original credit: ${song.artist}",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.onSurface
                        )
                        if (song.albumArtist.isNotBlank() &&
                            !song.albumArtist.equals(song.artist, ignoreCase = true)
                        ) {
                            Text(
                                text = "Album artist (kept separate): ${song.albumArtist}",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.mutedText
                            )
                        }
                    }
                }

                Text(
                    text = "Linked Artists (${editableCredits.size})",
                    style = MaterialTheme.typography.labelLarge
                )
                editableCredits.forEachIndexed { idx, (name, role) ->
                    Surface(
                        shape = tokens.cardShape,
                        color = tokens.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = name,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            FilterChip(
                                selected = role == ArtistRole.PRIMARY,
                                onClick = {
                                    val nextRole = if (role == ArtistRole.PRIMARY) {
                                        ArtistRole.FEATURED
                                    } else {
                                        ArtistRole.PRIMARY
                                    }
                                    editableCredits[idx] = name to nextRole
                                },
                                label = { Text(role.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("credit_role_chip_$idx")
                            )
                            if (editableCredits.size > 1) {
                                IconButton(
                                    onClick = { editableCredits.removeAt(idx) },
                                    modifier = Modifier.testTag("remove_credit_btn_$idx")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = "Remove $name",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newArtistInput,
                        onValueChange = { newArtistInput = it },
                        label = { Text("Add or split artist") },
                        placeholder = { Text("Artist name") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("add_artist_credit_input")
                    )
                    Button(
                        onClick = {
                            val clean = ArtistNormalizer.cleanDisplayName(newArtistInput)
                            val key = ArtistNormalizer.normalizeKey(clean)
                            if (clean.isNotEmpty() && key.isNotEmpty() &&
                                editableCredits.none { ArtistNormalizer.normalizeKey(it.first) == key }
                            ) {
                                val role = if (editableCredits.isEmpty()) {
                                    ArtistRole.PRIMARY
                                } else {
                                    ArtistRole.COLLABORATOR
                                }
                                editableCredits.add(clean to role)
                                newArtistInput = ""
                            }
                        },
                        enabled = newArtistInput.isNotBlank(),
                        modifier = Modifier.testTag("add_artist_credit_btn")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add artist")
                    }
                }

                if (normalizedSuggestions.isNotEmpty()) {
                    Text(
                        text = "Quick pick existing artist",
                        style = MaterialTheme.typography.labelSmall,
                        color = tokens.mutedText
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        normalizedSuggestions.forEach { artist ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    val role = if (editableCredits.isEmpty()) {
                                        ArtistRole.PRIMARY
                                    } else {
                                        ArtistRole.COLLABORATOR
                                    }
                                    editableCredits.add(artist.name to role)
                                    newArtistInput = ""
                                },
                                label = { Text("+ ${artist.name}", maxLines = 1) }
                            )
                        }
                    }
                }

                HorizontalDivider()

                if (editableCredits.size == 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { protectRawCredit = !protectRawCredit },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = protectRawCredit,
                            onCheckedChange = { protectRawCredit = it },
                            modifier = Modifier.testTag("protect_raw_artist_checkbox")
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Protect '${song.artist}' from auto-splitting",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "Treat future tracks with this exact credit as a single band/duo",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.mutedText
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { markUnresolved = !markUnresolved },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = markUnresolved,
                        onCheckedChange = { markUnresolved = it },
                        modifier = Modifier.testTag("unresolved_artist_checkbox")
                    )
                    Text(
                        text = "Keep flagged for review",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                if (onResetToAutoParse != null && song.artistsEditedByUser) {
                    OutlinedButton(
                        onClick = {
                            onResetToAutoParse()
                            onDismiss()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reset_artist_autoparse_btn"),
                        shape = tokens.pillShape
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reset to Auto-Parsed Credits")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val specs = editableCredits.toList()
                    if (specs.isNotEmpty()) {
                        onSave(specs, protectRawCredit && specs.size == 1, markUnresolved)
                        onDismiss()
                    }
                },
                enabled = editableCredits.isNotEmpty(),
                shape = tokens.pillShape,
                modifier = Modifier.testTag("save_artist_credits_btn")
            ) {
                Text("Save Artists")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun ArtistRenameDialog(
    artist: ArtistEntity,
    onConfirm: (newName: String) -> Unit,
    onDismiss: () -> Unit
) {
    var nameInput by remember(artist.id) { mutableStateOf(artist.name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename Artist") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Renames '${artist.name}' across your catalog and keeps its old name as an alias so future scans match cleanly.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Canonical artist name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rename_artist_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(nameInput.trim())
                    onDismiss()
                },
                enabled = nameInput.isNotBlank() && !nameInput.trim().equals(artist.name, ignoreCase = false),
                modifier = Modifier.testTag("confirm_rename_artist_btn")
            ) {
                Text("Rename")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun ArtistAliasDialog(
    artist: ArtistEntity,
    onConfirm: (aliasName: String) -> Unit,
    onDismiss: () -> Unit
) {
    var aliasInput by remember(artist.id) { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Alias for ${artist.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Tracks credited to this alias during future library scans or rebuilds will automatically resolve to ${artist.name}.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = aliasInput,
                    onValueChange = { aliasInput = it },
                    label = { Text("Alternate spelling or alias") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("artist_alias_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(aliasInput.trim())
                    onDismiss()
                },
                enabled = aliasInput.isNotBlank(),
                modifier = Modifier.testTag("confirm_add_alias_btn")
            ) {
                Text("Add Alias")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun ArtistMergeDialog(
    sourceArtist: ArtistEntity,
    candidateTargets: List<ArtistEntity>,
    onConfirmMerge: (targetArtistId: Long, registerAsAlias: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    var search by remember { mutableStateOf("") }
    var selectedTargetId by remember(sourceArtist.id) { mutableStateOf<Long?>(null) }
    var registerAlias by remember { mutableStateOf(true) }

    val filteredTargets = remember(candidateTargets, search, sourceArtist.id) {
        val q = search.trim()
        candidateTargets
            .filter { it.id != sourceArtist.id && (q.isEmpty() || it.name.contains(q, ignoreCase = true)) }
            .sortedBy { it.name.lowercase() }
    }
    val selectedTarget = candidateTargets.firstOrNull { it.id == selectedTargetId }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Merge '${sourceArtist.name}'") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Move all track credits and listening attribution from '${sourceArtist.name}' into another canonical artist. You can undo immediately afterward if needed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.mutedText
                )
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    label = { Text("Search target artist") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("merge_artist_search_input")
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp)
                ) {
                    items(filteredTargets, key = { it.id }) { target ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedTargetId = target.id }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedTargetId == target.id,
                                onClick = { selectedTargetId = target.id }
                            )
                            Text(
                                text = target.name,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { registerAlias = !registerAlias },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = registerAlias,
                        onCheckedChange = { registerAlias = it }
                    )
                    Text(
                        text = "Save '${sourceArtist.name}' as an alias",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (selectedTarget != null) {
                    Text(
                        text = "Confirm: merge '${sourceArtist.name}' -> '${selectedTarget.name}'.",
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.primary
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val targetId = selectedTargetId
                    if (targetId != null) {
                        onConfirmMerge(targetId, registerAlias)
                        onDismiss()
                    }
                },
                enabled = selectedTargetId != null,
                colors = ButtonDefaults.buttonColors(
                    containerColor = tokens.primary,
                    contentColor = tokens.onPrimary
                ),
                modifier = Modifier.testTag("confirm_merge_artists_btn")
            ) {
                Text("Confirm Merge")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
