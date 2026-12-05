package com.example.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.database.entity.GenreEntity
import com.example.genres.GenreCatalogue
import com.example.genres.GenreCategory
import com.example.genres.GenreNormalizer
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ThemedCard
import com.example.ui.theme.LocalPersonalThemeTokens
import com.example.ui.theme.ThemeColorSwatches

import androidx.compose.material.icons.automirrored.filled.CallMerge
import androidx.compose.material3.RadioButton

private enum class GenreManagerTab(val label: String) {
    CUSTOM("Custom Genres"),
    ACTIVE("Library Genres"),
    CATALOGUE("Predefined Catalogue")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GenreManagerScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onOpenGenre: (Long) -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val tokens = LocalPersonalThemeTokens.current

    var selectedTab by remember { mutableStateOf(GenreManagerTab.CUSTOM) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(GenreCategory.POPULAR) }
    var newGenreName by remember { mutableStateOf("") }
    var selectedColor by remember { mutableLongStateOf(ThemeColorSwatches.primaries.first()) }
    var renameTarget by remember { mutableStateOf<GenreEntity?>(null) }
    var mergeTarget by remember { mutableStateOf<GenreEntity?>(null) }
    var deleteTarget by remember { mutableStateOf<GenreEntity?>(null) }

    val customGenres = remember(state.allGenres, searchQuery) {
        state.allGenres.filter { g ->
            g.isCustom && (searchQuery.isBlank() || g.name.contains(searchQuery, ignoreCase = true))
        }
    }
    val activeGenres = remember(state.allGenres, searchQuery) {
        state.allGenres.filter { g ->
            searchQuery.isBlank() || g.name.contains(searchQuery, ignoreCase = true)
        }
    }
    val catalogueItems = remember(selectedCategory, searchQuery) {
        val q = searchQuery.trim()
        if (q.isNotEmpty()) {
            GenreCatalogue.allPredefined.filter { it.name.contains(q, ignoreCase = true) }
        } else {
            GenreCatalogue.byCategory(selectedCategory)
        }
    }
    val savedNormalizedSet = remember(state.allGenres) {
        state.allGenres.map { it.normalizedName }.toSet()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("genre_manager_back_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = tokens.onBackground)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Genre Manager", style = MaterialTheme.typography.titleLarge, color = tokens.onBackground)
                Text(
                    "Predefined catalogue & custom genres (separate from #hashtags)",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.mutedText
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(tokens.screenPadding),
            verticalArrangement = Arrangement.spacedBy(tokens.itemSpacing)
        ) {
            state.statusMessage?.let { msg ->
                item {
                    ThemedCard(containerColor = tokens.surfaceVariant) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Text(
                                "OK",
                                color = tokens.primary,
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier
                                    .clickable { viewModel.clearStatusMessage() }
                                    .padding(6.dp)
                            )
                        }
                    }
                }
            }

            // Create Custom Genre Card
            item {
                ThemedCard {
                    Text("Create Custom Genre", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = newGenreName,
                            onValueChange = { newGenreName = it },
                            label = { Text("Genre name") },
                            placeholder = { Text("e.g. Ethiopian Psychedelic Soul") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("genre_manager_create_input")
                        )
                        Button(
                            onClick = {
                                if (newGenreName.isNotBlank()) {
                                    viewModel.createCustomGenre(newGenreName, selectedColor)
                                    newGenreName = ""
                                }
                            },
                            shape = tokens.pillShape,
                            modifier = Modifier.testTag("genre_manager_create_btn")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Create genre")
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeColorSwatches.primaries.take(7).forEach { hex ->
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(hex.toInt()))
                                    .border(
                                        width = if (hex == selectedColor) 3.dp else 1.dp,
                                        color = tokens.onSurface,
                                        shape = CircleShape
                                    )
                                    .clickable { selectedColor = hex }
                            )
                        }
                    }
                }
            }

            // Search & Tabs
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search genres") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = tokens.cardShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("genre_manager_search_input")
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GenreManagerTab.entries.forEach { tab ->
                            FilterChip(
                                selected = selectedTab == tab,
                                onClick = { selectedTab = tab },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("genre_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            when (selectedTab) {
                GenreManagerTab.CUSTOM -> {
                    if (customGenres.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "No custom genres yet",
                                subtitle = "Create genres like Alternative Ethiopian R&B, Experimental Soul, or Melodic Rap above."
                            )
                        }
                    } else {
                        items(customGenres, key = { it.id }) { genre ->
                            GenreManagerRow(
                                genre = genre,
                                songCount = state.genreUsageCounts[genre.id] ?: 0,
                                canMerge = state.allGenres.size > 1,
                                onOpen = { onOpenGenre(genre.id) },
                                onEdit = { renameTarget = genre },
                                onMerge = { mergeTarget = genre },
                                onDelete = { deleteTarget = genre }
                            )
                        }
                    }
                }

                GenreManagerTab.ACTIVE -> {
                    if (activeGenres.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = "No active genres in library",
                                subtitle = "Songs have zero genres by default. Assign genres from any track, album, or browse the Predefined Catalogue tab."
                            )
                        }
                    } else {
                        items(activeGenres, key = { it.id }) { genre ->
                            GenreManagerRow(
                                genre = genre,
                                songCount = state.genreUsageCounts[genre.id] ?: 0,
                                canMerge = state.allGenres.size > 1,
                                onOpen = { onOpenGenre(genre.id) },
                                onEdit = { renameTarget = genre },
                                onMerge = { mergeTarget = genre },
                                onDelete = { deleteTarget = genre }
                            )
                        }
                    }
                }

                GenreManagerTab.CATALOGUE -> {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GenreCatalogue.browseableCategories.forEach { cat ->
                                FilterChip(
                                    selected = selectedCategory == cat && searchQuery.isBlank(),
                                    onClick = { selectedCategory = cat },
                                    label = { Text(cat.displayName) }
                                )
                            }
                        }
                    }
                    item {
                        ThemedCard {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                catalogueItems.forEach { spec ->
                                    val saved = GenreNormalizer.normalizeKey(spec.name) in savedNormalizedSet
                                    FilterChip(
                                        selected = saved,
                                        onClick = { viewModel.addPredefinedGenreToLibrary(spec.name) },
                                        leadingIcon = {
                                            if (saved) {
                                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                            } else {
                                                Box(
                                                    modifier = Modifier
                                                        .size(10.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(spec.colorHex.toInt()))
                                                )
                                            }
                                        },
                                        label = { Text(spec.name) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    renameTarget?.let { target ->
        var editedName by remember(target) { mutableStateOf(target.name) }
        var editedColor by remember(target) { mutableLongStateOf(target.colorHex) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Edit Genre") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editedName,
                        onValueChange = { editedName = it },
                        label = { Text("Genre name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeColorSwatches.primaries.take(7).forEach { hex ->
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(hex.toInt()))
                                    .border(
                                        width = if (hex == editedColor) 3.dp else 1.dp,
                                        color = tokens.onSurface,
                                        shape = CircleShape
                                    )
                                    .clickable { editedColor = hex }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = editedName.isNotBlank(),
                    onClick = {
                        viewModel.renameGenre(target.id, editedName, editedColor)
                        renameTarget = null
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    mergeTarget?.let { source ->
        val candidates = remember(state.allGenres, source) {
            state.allGenres.filter { it.id != source.id }
        }
        var selectedDestinationId by remember(source) {
            mutableLongStateOf(candidates.firstOrNull()?.id ?: -1L)
        }
        AlertDialog(
            onDismissRequest = { mergeTarget = null },
            title = { Text("Merge '${source.name}'") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Move all tracks and album defaults from '${source.name}' into the chosen genre. '${source.name}' will then be removed without losing any songs or listening history.",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.mutedText
                    )
                    LazyColumn(
                        modifier = Modifier.height(220.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(candidates, key = { it.id }) { target ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedDestinationId = target.id }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = selectedDestinationId == target.id,
                                    onClick = { selectedDestinationId = target.id }
                                )
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(Color(target.colorHex.toInt()))
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "${target.name} (${state.genreUsageCounts[target.id] ?: 0})",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = selectedDestinationId > 0L,
                    onClick = {
                        viewModel.mergeGenres(source.id, selectedDestinationId)
                        mergeTarget = null
                    },
                    modifier = Modifier.testTag("confirm_merge_genre_btn")
                ) { Text("Merge") }
            },
            dismissButton = {
                TextButton(onClick = { mergeTarget = null }) { Text("Cancel") }
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete '${target.name}'?") },
            text = {
                Text("This removes '${target.name}' from all tracks and album defaults. Your songs and listening history will NOT be deleted.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteGenre(target.id)
                        deleteTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun GenreManagerRow(
    genre: GenreEntity,
    songCount: Int,
    canMerge: Boolean,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onMerge: () -> Unit,
    onDelete: () -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    ThemedCard(onClick = onOpen) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(Color(genre.colorHex.toInt()))
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(genre.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "${if (genre.isCustom) "Custom" else GenreCategory.fromStored(genre.category).displayName} · $songCount track(s)",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.mutedText
                )
            }
            if (canMerge) {
                IconButton(onClick = onMerge) {
                    Icon(
                        Icons.AutoMirrored.Filled.CallMerge,
                        contentDescription = "Merge ${genre.name}",
                        tint = tokens.primary
                    )
                }
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Default.Edit, contentDescription = "Rename ${genre.name}", tint = tokens.onSurface)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "Delete ${genre.name}", tint = tokens.mutedText)
            }
        }
    }
}
