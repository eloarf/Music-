package com.example.ui.artists

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CallMerge
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.artists.ArtistRole
import com.example.data.database.entity.ArtistEntity
import com.example.data.model.Song
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ThemedCard
import com.example.ui.settings.SettingsViewModel
import com.example.ui.theme.LocalPersonalThemeTokens

@Composable
fun ArtistManagerScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onOpenArtist: (String) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val tokens = LocalPersonalThemeTokens.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var exceptionInput by remember { mutableStateOf("") }

    var renameTarget by remember { mutableStateOf<ArtistEntity?>(null) }
    var mergeSource by remember { mutableStateOf<ArtistEntity?>(null) }
    var aliasTarget by remember { mutableStateOf<ArtistEntity?>(null) }
    var editCreditsSong by remember { mutableStateOf<Song?>(null) }

    val trackCountByArtistId = remember(state.artistCrossRefs) {
        state.artistCrossRefs.groupingBy { it.artistId }.eachCount()
    }
    val artistsById = remember(state.allArtists) {
        state.allArtists.associateBy { it.id }
    }
    val filteredArtists = remember(state.allArtists, searchQuery) {
        val q = searchQuery.trim()
        state.allArtists
            .filter { q.isEmpty() || it.name.contains(q, ignoreCase = true) }
            .sortedBy { it.name.lowercase() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("artist_manager_back_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = tokens.onBackground)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Artists & Collaborations",
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.onBackground
                )
                Text(
                    text = "${state.allArtists.size} artists · ${state.artistAliases.size} aliases · ${state.artistExceptions.size} protected",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.mutedText
                )
            }
            if (state.canUndoArtistEdit) {
                TextButton(
                    onClick = { viewModel.undoLastArtistAction() },
                    modifier = Modifier.testTag("artist_manager_undo_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo last artist change")
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Undo")
                }
            }
            IconButton(
                onClick = { viewModel.inspectArtistRebuild() },
                modifier = Modifier.testTag("artist_manager_rebuild_btn")
            ) {
                Icon(Icons.Default.Build, contentDescription = "Rebuild artist index", tint = tokens.primary)
            }
        }

        state.statusMessage?.let { msg ->
            ThemedCard(
                containerColor = tokens.surfaceVariant,
                modifier = Modifier.padding(horizontal = tokens.screenPadding, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Text(
                        text = "OK",
                        color = tokens.primary,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier
                            .clickable { viewModel.clearStatusMessage() }
                            .padding(6.dp)
                    )
                }
            }
        }

        val tabs = listOf(
            "Artists (${state.allArtists.size})",
            "Needs Review (${state.ambiguousSongs.size})",
            "Rules & Aliases"
        )
        TabRow(selectedTabIndex = selectedTab) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = {
                        Text(
                            text = title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelMedium
                        )
                    },
                    modifier = Modifier.testTag("artist_manager_tab_$index")
                )
            }
        }

        when (selectedTab) {
            0 -> {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Filter canonical artists...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear filter")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = tokens.screenPadding, vertical = 8.dp)
                        .testTag("artist_manager_search_input")
                )

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = tokens.screenPadding,
                        end = tokens.screenPadding,
                        bottom = 100.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(tokens.itemSpacing)
                ) {
                    if (filteredArtists.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "No matching artists",
                                subtitle = "Scan audio files or tap Rebuild Artist Index to index track credits."
                            )
                        }
                    } else {
                        items(filteredArtists, key = { it.id }) { artist ->
                            val trackCount = trackCountByArtistId[artist.id] ?: 0
                            ThemedCard(
                                onClick = { onOpenArtist(artist.name) },
                                modifier = Modifier.testTag("artist_mgr_card_${artist.id}")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = artist.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (artist.isUnresolved) {
                                                Surface(
                                                    shape = tokens.pillShape,
                                                    color = MaterialTheme.colorScheme.errorContainer
                                                ) {
                                                    Text(
                                                        text = "Review",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = "$trackCount linked track(s)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = tokens.mutedText
                                        )
                                    }
                                    IconButton(
                                        onClick = { aliasTarget = artist },
                                        modifier = Modifier.testTag("artist_mgr_alias_btn_${artist.id}")
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.Label, contentDescription = "Add alias for ${artist.name}")
                                    }
                                    IconButton(
                                        onClick = { renameTarget = artist },
                                        modifier = Modifier.testTag("artist_mgr_rename_btn_${artist.id}")
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = "Rename ${artist.name}")
                                    }
                                    IconButton(
                                        onClick = { mergeSource = artist },
                                        modifier = Modifier.testTag("artist_mgr_merge_btn_${artist.id}")
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.CallMerge, contentDescription = "Merge ${artist.name}")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = tokens.screenPadding,
                        end = tokens.screenPadding,
                        top = 10.dp,
                        bottom = 100.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(tokens.itemSpacing)
                ) {
                    if (state.ambiguousSongs.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "No ambiguous credits",
                                subtitle = "All tracks currently have confident artist assignments."
                            )
                        }
                    } else {
                        items(state.ambiguousSongs, key = { it.id }) { song ->
                            ThemedCard(modifier = Modifier.testTag("ambiguous_song_card_${song.id}")) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.WarningAmber,
                                        contentDescription = null,
                                        tint = tokens.accent
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = song.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Raw credit: ${song.artist}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = tokens.mutedText
                                        )
                                        val parsedNames = song.artistCredits.joinToString(", ") { it.name }
                                        if (parsedNames.isNotBlank()) {
                                            Text(
                                                text = "Parsed as: $parsedNames",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = tokens.primary
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { editCreditsSong = song },
                                        shape = tokens.pillShape,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("fix_ambiguous_song_btn_${song.id}")
                                    ) {
                                        Text("Fix Credits")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            viewModel.setSongArtistsManual(
                                                songId = song.id,
                                                artistSpecs = listOf(song.artist to ArtistRole.PRIMARY),
                                                protectRawCredit = true,
                                                markUnresolved = false
                                            )
                                        },
                                        shape = tokens.pillShape,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Keep Whole")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = tokens.screenPadding,
                        end = tokens.screenPadding,
                        top = 10.dp,
                        bottom = 100.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(tokens.itemSpacing)
                ) {
                    item {
                        ThemedCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Shield, contentDescription = null, tint = tokens.primary)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Protected Artist Names", style = MaterialTheme.typography.titleMedium)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Add band or duo names containing '/', '&', ',', or 'x' so they stay intact instead of splitting (in addition to built-in groups like AC/DC or Earth, Wind & Fire).",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.mutedText
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = exceptionInput,
                                    onValueChange = { exceptionInput = it },
                                    placeholder = { Text("e.g. Sun & Moon") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("protected_exception_input")
                                )
                                Button(
                                    onClick = {
                                        viewModel.addProtectedArtistException(exceptionInput)
                                        exceptionInput = ""
                                    },
                                    enabled = exceptionInput.isNotBlank(),
                                    modifier = Modifier.testTag("add_protected_exception_btn")
                                ) {
                                    Text("Protect")
                                }
                            }
                        }
                    }

                    if (state.artistExceptions.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "No custom protected credits",
                                subtitle = "Built-in exceptions (AC/DC, Simon & Garfunkel, etc.) are already active automatically."
                            )
                        }
                    } else {
                        items(state.artistExceptions, key = { "exc_${it.id}" }) { exc ->
                            ThemedCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(exc.rawCredit, style = MaterialTheme.typography.titleSmall)
                                        Text("Protected from auto-splitting", style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
                                    }
                                    IconButton(onClick = { viewModel.removeProtectedArtistException(exc.id) }) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Remove protection for ${exc.rawCredit}")
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Text(
                            text = "Artist Aliases (${state.artistAliases.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                    if (state.artistAliases.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "No aliases saved yet",
                                subtitle = "Merging or renaming an artist creates an alias automatically, or add one manually from the Artists tab."
                            )
                        }
                    } else {
                        items(state.artistAliases, key = { "al_${it.id}" }) { alias ->
                            val canonicalName = artistsById[alias.artistId]?.name ?: "Artist #${alias.artistId}"
                            ThemedCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${alias.aliasName} → $canonicalName", style = MaterialTheme.typography.titleSmall)
                                        Text("Canonical artist mapping", style = MaterialTheme.typography.labelSmall, color = tokens.mutedText)
                                    }
                                    IconButton(onClick = { viewModel.removeArtistAlias(alias.id) }) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Remove alias ${alias.aliasName}")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    renameTarget?.let { target ->
        ArtistRenameDialog(
            artist = target,
            onConfirm = { newName -> viewModel.renameArtist(target.id, newName) },
            onDismiss = { renameTarget = null }
        )
    }

    aliasTarget?.let { target ->
        ArtistAliasDialog(
            artist = target,
            onConfirm = { alias -> viewModel.addArtistAlias(target.id, alias) },
            onDismiss = { aliasTarget = null }
        )
    }

    mergeSource?.let { source ->
        ArtistMergeDialog(
            sourceArtist = source,
            candidateTargets = state.allArtists,
            onConfirmMerge = { targetId, registerAlias ->
                viewModel.mergeArtists(source.id, targetId, registerAlias)
            },
            onDismiss = { mergeSource = null }
        )
    }

    editCreditsSong?.let { song ->
        ArtistCreditEditorDialog(
            song = song,
            allArtists = state.allArtists,
            onSave = { specs, protectRaw, markUnresolved ->
                viewModel.setSongArtistsManual(song.id, specs, protectRaw, markUnresolved)
            },
            onResetToAutoParse = {
                viewModel.unlockAndReparseSongArtists(song.id)
            },
            onDismiss = { editCreditsSong = null }
        )
    }

    state.pendingArtistRebuildPreview?.let { preview ->
        AlertDialog(
            onDismissRequest = { viewModel.cancelArtistRebuild() },
            title = { Text("Rebuild Artist Index") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Re-parses track artist credits into normalized individual artists without touching playlists, history, ratings, or manual overrides.",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.mutedText
                    )
                    Text("• Tracks to parse: ${preview.songsToProcess} / ${preview.totalSongs}", style = MaterialTheme.typography.bodySmall)
                    Text("• User-edited locks preserved: ${preview.userLockedSongs}", style = MaterialTheme.typography.bodySmall)
                    Text("• Estimated track-artist links: ${preview.estimatedRelationships}", style = MaterialTheme.typography.bodySmall)
                    Text("• Safe spelling consolidations: ${preview.safeConsolidations}", style = MaterialTheme.typography.bodySmall)
                    Text(
                        text = "• Ambiguous credits flagged for review: ${preview.ambiguousCredits.size}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (preview.ambiguousCredits.isNotEmpty()) tokens.accent else tokens.mutedText
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.confirmArtistRebuild() },
                    modifier = Modifier.testTag("confirm_artist_rebuild_btn")
                ) {
                    Text("Rebuild Index")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.cancelArtistRebuild() }) { Text("Cancel") }
            }
        )
    }
}
