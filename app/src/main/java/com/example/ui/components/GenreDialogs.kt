package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.database.entity.GenreEntity
import com.example.genres.GenreCatalogue
import com.example.genres.GenreCategory
import com.example.genres.GenreNormalizer
import com.example.ui.theme.LocalPersonalThemeTokens
import com.example.ui.theme.ThemeColorSwatches

private data class SelectableGenreItem(
    val displayName: String,
    val normalizedName: String,
    val categories: Set<GenreCategory>,
    val colorHex: Long,
    val isCustom: Boolean
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddGenresDialog(
    title: String,
    subtitle: String,
    initialSelectedGenres: List<GenreEntity>,
    allExistingGenres: List<GenreEntity>,
    showReplaceToggle: Boolean = false,
    onCreateCustomGenre: (name: String, colorHex: Long) -> Unit,
    onSave: (selectedNames: List<String>, replaceExisting: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<GenreCategory?>(GenreCategory.POPULAR) }
    var selectedMap by remember(initialSelectedGenres) {
        mutableStateOf(
            initialSelectedGenres.associate { it.normalizedName to it.name }
        )
    }
    var customInput by remember { mutableStateOf("") }
    var customColor by remember { mutableLongStateOf(ThemeColorSwatches.primaries.first()) }
    var customError by remember { mutableStateOf<String?>(null) }
    var replaceExisting by remember { mutableStateOf(!showReplaceToggle) }

    // Merge predefined catalogue + user custom/saved genres, deduplicated by normalizedName
    val catalogItems = remember(allExistingGenres) {
        val merged = linkedMapOf<String, SelectableGenreItem>()
        GenreCatalogue.allPredefined.forEach { spec ->
            val key = GenreNormalizer.normalizeKey(spec.name)
            val saved = allExistingGenres.firstOrNull { it.normalizedName == key }
            merged[key] = SelectableGenreItem(
                displayName = saved?.name ?: spec.name,
                normalizedName = key,
                categories = spec.categories,
                colorHex = saved?.colorHex ?: spec.colorHex,
                isCustom = saved?.isCustom ?: false
            )
        }
        allExistingGenres.forEach { entity ->
            if (entity.normalizedName !in merged) {
                val cat = GenreCategory.fromStored(entity.category)
                merged[entity.normalizedName] = SelectableGenreItem(
                    displayName = entity.name,
                    normalizedName = entity.normalizedName,
                    categories = setOf(cat),
                    colorHex = entity.colorHex,
                    isCustom = entity.isCustom
                )
            }
        }
        merged.values.toList()
    }

    val filteredItems = remember(catalogItems, searchQuery, selectedCategory) {
        val q = searchQuery.trim()
        catalogItems.filter { item ->
            val matchesQuery = q.isEmpty() || item.displayName.contains(q, ignoreCase = true)
            val matchesCat = when {
                q.isNotEmpty() -> true // Search across full catalogue + custom genres
                selectedCategory == null -> true
                selectedCategory == GenreCategory.CUSTOM -> item.isCustom
                else -> selectedCategory in item.categories
            }
            matchesQuery && matchesCat
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp),
            shape = tokens.cardShape,
            color = tokens.surface,
            contentColor = tokens.onSurface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = tokens.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.mutedText
                )

                // Search Field
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search predefined or custom genres") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear genre search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = tokens.cardShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("genre_picker_search_input")
                )

                // Selected Genres Strip
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = if (selectedMap.isEmpty()) {
                            "Selected Genres (none — leaves track unclassified)"
                        } else {
                            "Selected Genres (${selectedMap.size})"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.primary
                    )
                    if (selectedMap.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            selectedMap.forEach { (normKey, displayName) ->
                                InputChip(
                                    selected = true,
                                    onClick = { selectedMap = selectedMap - normKey },
                                    label = { Text(displayName) },
                                    trailingIcon = {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "Remove $displayName",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                HorizontalDivider()

                // Category Chips (Popular, R&B/Soul, Hip-Hop, Rock, Electronic, Jazz, African Music, Custom, All)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GenreCatalogue.browseableCategories.forEach { cat ->
                        FilterChip(
                            selected = searchQuery.isBlank() && selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat.displayName) }
                        )
                    }
                    FilterChip(
                        selected = searchQuery.isBlank() && selectedCategory == GenreCategory.CUSTOM,
                        onClick = { selectedCategory = GenreCategory.CUSTOM },
                        label = { Text("Custom") }
                    )
                    FilterChip(
                        selected = searchQuery.isBlank() && selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("All") }
                    )
                }

                // Scrollable Genre Multi-Select Chips + Custom Genre Creation
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 140.dp, max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        if (filteredItems.isEmpty()) {
                            Text(
                                text = "No matching genres in this view. Create it as a custom genre below.",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.mutedText,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                filteredItems.forEach { item ->
                                    val isSelected = item.normalizedName in selectedMap
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = {
                                            selectedMap = if (isSelected) {
                                                selectedMap - item.normalizedName
                                            } else {
                                                selectedMap + (item.normalizedName to item.displayName)
                                            }
                                        },
                                        leadingIcon = {
                                            if (isSelected) {
                                                Icon(
                                                    Icons.Default.Check,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            } else {
                                                Box(
                                                    modifier = Modifier
                                                        .size(10.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(item.colorHex.toInt()))
                                                )
                                            }
                                        },
                                        label = { Text(item.displayName) }
                                    )
                                }
                            }
                        }
                    }

                    item {
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Create Custom Genre",
                            style = MaterialTheme.typography.labelLarge,
                            color = tokens.onSurface
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = customInput,
                                onValueChange = {
                                    customInput = it
                                    customError = null
                                },
                                label = { Text("Custom genre name") },
                                placeholder = { Text("e.g. Ethiopian Psychedelic Soul") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("custom_genre_input")
                            )
                            Button(
                                onClick = {
                                    val clean = GenreNormalizer.cleanDisplayName(customInput)
                                    if (clean.isEmpty()) {
                                        customError = "Enter a genre name."
                                    } else if (GenreNormalizer.isPlaceholderGenre(clean)) {
                                        customError = "Placeholder words like '$clean' cannot be genres."
                                    } else {
                                        val norm = GenreNormalizer.normalizeKey(clean)
                                        val existingCatalog = catalogItems.firstOrNull { it.normalizedName == norm }
                                        if (existingCatalog != null) {
                                            selectedMap = selectedMap + (norm to existingCatalog.displayName)
                                            customInput = ""
                                            customError = null
                                        } else {
                                            onCreateCustomGenre(clean, customColor)
                                            selectedMap = selectedMap + (norm to clean)
                                            customInput = ""
                                            customError = null
                                        }
                                    }
                                },
                                shape = tokens.pillShape,
                                modifier = Modifier.testTag("create_custom_genre_btn")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "Add custom genre")
                            }
                        }
                        customError?.let { err ->
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ThemeColorSwatches.primaries.take(7).forEach { hex ->
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(Color(hex.toInt()))
                                        .border(
                                            width = if (hex == customColor) 2.5.dp else 1.dp,
                                            color = tokens.onSurface,
                                            shape = CircleShape
                                        )
                                        .clickable { customColor = hex }
                                )
                            }
                        }
                    }
                }

                if (showReplaceToggle) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (replaceExisting) "Replace existing track genres" else "Add to existing track genres",
                                style = MaterialTheme.typography.labelMedium
                            )
                            Text(
                                text = if (replaceExisting) "Overwrites previous genres on selected tracks" else "Keeps existing genres and appends selected ones",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.mutedText
                            )
                        }
                        Switch(checked = replaceExisting, onCheckedChange = { replaceExisting = it })
                    }
                }

                // Save and Cancel actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("cancel_genres_btn")
                    ) {
                        Text("Cancel")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onSave(selectedMap.values.toList(), replaceExisting)
                            onDismiss()
                        },
                        shape = tokens.pillShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.primary,
                            contentColor = tokens.onPrimary
                        ),
                        modifier = Modifier.testTag("save_genres_btn")
                    ) {
                        Text("Save (${selectedMap.size})")
                    }
                }
            }
        }
    }
}
