package com.example.ui.settings

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.themes.AppThemeConfig
import com.example.themes.ArtworkPresentation
import com.example.themes.FontOption
import com.example.themes.NowPlayingStyle
import com.example.themes.PlaybackControlStyle
import com.example.themes.PlaylistCardStyle
import com.example.themes.ThemeFamily
import com.example.themes.ThemePresets
import com.example.ui.components.ThemedCard
import com.example.ui.theme.LocalPersonalThemeTokens
import com.example.ui.theme.ThemeColorSwatches
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemeStudioScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val tokens = LocalPersonalThemeTokens.current
    val active = state.activeTheme

    var selectedFamily by remember(active.family) { mutableStateOf(active.family) }
    var draftTheme by remember(active.id) { mutableStateOf(active) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<AppThemeConfig?>(null) }
    var deleteTarget by remember { mutableStateOf<AppThemeConfig?>(null) }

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
                modifier = Modifier.testTag("theme_studio_back_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = tokens.onBackground)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Theme Studio", style = MaterialTheme.typography.titleLarge, color = tokens.onBackground)
                Text(
                    "Active: ${active.name} · ${active.family.displayName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.mutedText
                )
            }
            Button(
                onClick = { showSaveDialog = true },
                shape = tokens.pillShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = tokens.primary,
                    contentColor = tokens.onPrimary
                ),
                modifier = Modifier
                    .padding(end = 8.dp)
                    .testTag("save_custom_theme_btn")
            ) {
                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Save")
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = tokens.screenPadding,
                end = tokens.screenPadding,
                top = 6.dp,
                bottom = 48.dp
            ),
            verticalArrangement = Arrangement.spacedBy(tokens.sectionSpacing)
        ) {
            // 0. Curated Collection (Featured 8 Presets)
            item {
                ThemedCard(containerColor = tokens.surfaceVariant) {
                    Text("Curated Presets", style = MaterialTheme.typography.titleMedium, color = tokens.primary)
                    Text(
                        "8 signature visual environments ready to use or remix.",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.mutedText
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ThemePresets.curatedCollection.forEach { preset ->
                            val isSelected = active.id == preset.id
                            ThemePaletteCard(
                                config = preset,
                                isSelected = isSelected,
                                onSelect = {
                                    viewModel.selectTheme(preset.id)
                                    draftTheme = preset.copy(presetOriginId = preset.id)
                                }
                            )
                        }
                    }
                }
            }

            // 1. Design Families & Ready-Made Palettes
            item {
                ThemedCard {
                    Text("Design Families", style = MaterialTheme.typography.titleMedium, color = tokens.primary)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThemeFamily.entries.forEach { family ->
                            FilterChip(
                                selected = selectedFamily == family,
                                onClick = { selectedFamily = family },
                                label = { Text(family.displayName) },
                                modifier = Modifier.testTag("theme_family_${family.name.lowercase()}")
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        selectedFamily.tagline,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.mutedText
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    val presets = ThemePresets.byFamily(selectedFamily)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        presets.forEach { preset ->
                            val isSelected = active.id == preset.id
                            ThemePaletteCard(
                                config = preset,
                                isSelected = isSelected,
                                onSelect = {
                                    viewModel.selectTheme(preset.id)
                                    draftTheme = preset.copy(presetOriginId = preset.id)
                                }
                            )
                        }
                    }
                }
            }

            // 2. Saved Custom Themes
            if (state.customThemes.isNotEmpty()) {
                item {
                    ThemedCard {
                        Text("Your Custom Themes", style = MaterialTheme.typography.titleMedium, color = tokens.primary)
                        Spacer(modifier = Modifier.height(10.dp))
                        state.customThemes.forEach { custom ->
                            val isCurrent = active.id == custom.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.selectTheme(custom.id)
                                        draftTheme = custom
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(Color(custom.primaryHex.toInt()))
                                        .border(2.dp, Color(custom.backgroundHex.toInt()), CircleShape)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isCurrent) "${custom.name} (Active)" else custom.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (isCurrent) tokens.primary else tokens.onSurface
                                    )
                                    Text(
                                        text = "${custom.family.displayName} · ${custom.nowPlayingStyle.label}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tokens.mutedText
                                    )
                                }
                                IconButton(onClick = { renameTarget = custom }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Rename ${custom.name}")
                                }
                                IconButton(onClick = {
                                    val copy = custom.copy(
                                        id = "custom_${UUID.randomUUID().toString().take(8)}",
                                        name = "${custom.name} Copy",
                                        isBuiltIn = false
                                    )
                                    viewModel.saveCustomTheme(copy, selectImmediately = true)
                                    draftTheme = copy
                                }) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate ${custom.name}")
                                }
                                IconButton(onClick = { deleteTarget = custom }) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Delete ${custom.name}",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Live Custom Theme Builder
            item {
                ThemedCard(containerColor = tokens.surfaceVariant) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Custom Theme Builder", style = MaterialTheme.typography.titleMedium, color = tokens.primary)
                            Text("Preview changes live, then tap Save.", style = MaterialTheme.typography.bodySmall, color = tokens.mutedText)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val originPreset = ThemePresets.findBuiltIn(draftTheme.presetOriginId ?: active.presetOriginId ?: active.id)
                                ?: ThemePresets.findBuiltIn(active.family.let { fam -> ThemePresets.byFamily(fam).firstOrNull()?.id.orEmpty() })
                            if (originPreset != null) {
                                OutlinedButton(
                                    onClick = {
                                        viewModel.selectTheme(originPreset.id)
                                        draftTheme = originPreset.copy(presetOriginId = originPreset.id)
                                    },
                                    shape = tokens.pillShape,
                                    modifier = Modifier.testTag("reset_preset_btn")
                                ) {
                                    Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Reset")
                                }
                            }
                            OutlinedButton(
                                onClick = { applyLiveDraft(viewModel, draftTheme) },
                                shape = tokens.pillShape,
                                modifier = Modifier.testTag("apply_live_draft_btn")
                            ) {
                                Text("Preview")
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Dark / Light mode toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Dark Surface Mode", style = MaterialTheme.typography.titleSmall)
                        Switch(
                            checked = draftTheme.isDark,
                            onCheckedChange = { isDark ->
                                val bg = if (isDark) 0xFF0E0E12 else 0xFFFAFAFA
                                val surf = if (isDark) 0xFF18181F else 0xFFFFFFFF
                                val updated = draftTheme.copy(
                                    isDark = isDark,
                                    backgroundHex = bg,
                                    surfaceHex = surf,
                                    onBackgroundHex = ThemeColorSwatches.contrastTextFor(bg),
                                    onSurfaceHex = ThemeColorSwatches.contrastTextFor(surf)
                                )
                                draftTheme = updated
                                applyLiveDraft(viewModel, updated)
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    SwatchSelectorRow(
                        label = "Primary Color",
                        swatches = ThemeColorSwatches.primaries,
                        selected = draftTheme.primaryHex,
                        onSelect = { hex ->
                            val updated = draftTheme.copy(
                                primaryHex = hex,
                                onPrimaryHex = ThemeColorSwatches.contrastTextFor(hex)
                            )
                            draftTheme = updated
                            applyLiveDraft(viewModel, updated)
                        }
                    )
                    SwatchSelectorRow(
                        label = "Secondary Color",
                        swatches = ThemeColorSwatches.primaries,
                        selected = draftTheme.secondaryHex,
                        onSelect = { hex ->
                            val updated = draftTheme.copy(secondaryHex = hex)
                            draftTheme = updated
                            applyLiveDraft(viewModel, updated)
                        }
                    )
                    SwatchSelectorRow(
                        label = "Accent Color",
                        swatches = ThemeColorSwatches.primaries,
                        selected = draftTheme.accentHex,
                        onSelect = { hex ->
                            val updated = draftTheme.copy(accentHex = hex)
                            draftTheme = updated
                            applyLiveDraft(viewModel, updated)
                        }
                    )
                    SwatchSelectorRow(
                        label = "Background Color",
                        swatches = ThemeColorSwatches.backgrounds,
                        selected = draftTheme.backgroundHex,
                        onSelect = { hex ->
                            val contrast = ThemeColorSwatches.contrastTextFor(hex)
                            val isDark = contrast == 0xFFF8F8FAL
                            val updated = draftTheme.copy(
                                isDark = isDark,
                                backgroundHex = hex,
                                onBackgroundHex = contrast
                            )
                            draftTheme = updated
                            applyLiveDraft(viewModel, updated)
                        }
                    )
                    SwatchSelectorRow(
                        label = "Surface Color",
                        swatches = ThemeColorSwatches.surfaces,
                        selected = draftTheme.surfaceHex,
                        onSelect = { hex ->
                            val updated = draftTheme.copy(
                                surfaceHex = hex,
                                onSurfaceHex = ThemeColorSwatches.contrastTextFor(hex)
                            )
                            draftTheme = updated
                            applyLiveDraft(viewModel, updated)
                        }
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Display Typography", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FontOption.entries.forEach { font ->
                            FilterChip(
                                selected = draftTheme.displayFont == font,
                                onClick = {
                                    val updated = draftTheme.copy(displayFont = font)
                                    draftTheme = updated
                                    applyLiveDraft(viewModel, updated)
                                },
                                label = { Text(font.displayName) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Body Typography", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FontOption.entries.forEach { font ->
                            FilterChip(
                                selected = draftTheme.bodyFont == font,
                                onClick = {
                                    val updated = draftTheme.copy(bodyFont = font)
                                    draftTheme = updated
                                    applyLiveDraft(viewModel, updated)
                                },
                                label = { Text(font.displayName) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Corner Roundness: ${draftTheme.cornerRadiusDp.toInt()} dp", style = MaterialTheme.typography.titleSmall)
                    Slider(
                        value = draftTheme.cornerRadiusDp,
                        onValueChange = { draftTheme = draftTheme.copy(cornerRadiusDp = it) },
                        onValueChangeFinished = { applyLiveDraft(viewModel, draftTheme) },
                        valueRange = 0f..32f
                    )

                    Text("Interface Density: ${"%.2f".format(draftTheme.densityScale)}x", style = MaterialTheme.typography.titleSmall)
                    Slider(
                        value = draftTheme.densityScale,
                        onValueChange = { draftTheme = draftTheme.copy(densityScale = it) },
                        onValueChangeFinished = { applyLiveDraft(viewModel, draftTheme) },
                        valueRange = 0.85f..1.25f
                    )

                    Text("Animation Intensity: ${"%.2f".format(draftTheme.animationIntensity)}x", style = MaterialTheme.typography.titleSmall)
                    Slider(
                        value = draftTheme.animationIntensity,
                        onValueChange = { draftTheme = draftTheme.copy(animationIntensity = it) },
                        onValueChangeFinished = { applyLiveDraft(viewModel, draftTheme) },
                        valueRange = 0.5f..1.5f
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Now Playing Appearance", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        NowPlayingStyle.entries.forEach { style ->
                            FilterChip(
                                selected = draftTheme.nowPlayingStyle == style,
                                onClick = {
                                    val updated = draftTheme.copy(nowPlayingStyle = style)
                                    draftTheme = updated
                                    applyLiveDraft(viewModel, updated)
                                },
                                label = { Text(style.label) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Artwork Backdrop in Now Playing", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Blurred album art & color-matched scrim behind player",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.mutedText
                            )
                        }
                        Switch(
                            checked = state.settings.nowPlayingArtworkBackground,
                            onCheckedChange = { enabled ->
                                viewModel.updateSettings { it.copy(nowPlayingArtworkBackground = enabled) }
                            },
                            modifier = Modifier.testTag("theme_studio_artwork_bg_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Album Artwork Presentation", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ArtworkPresentation.entries.forEach { pres ->
                            FilterChip(
                                selected = draftTheme.artworkPresentation == pres,
                                onClick = {
                                    val updated = draftTheme.copy(artworkPresentation = pres)
                                    draftTheme = updated
                                    applyLiveDraft(viewModel, updated)
                                },
                                label = { Text(pres.label) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Playback Control Style", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PlaybackControlStyle.entries.forEach { ctrlStyle ->
                            FilterChip(
                                selected = draftTheme.playbackControlStyle == ctrlStyle,
                                onClick = {
                                    val updated = draftTheme.copy(playbackControlStyle = ctrlStyle)
                                    draftTheme = updated
                                    applyLiveDraft(viewModel, updated)
                                },
                                label = { Text(ctrlStyle.label) }
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Playlist Card Style", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PlaylistCardStyle.entries.forEach { cardStyle ->
                            FilterChip(
                                selected = draftTheme.playlistCardStyle == cardStyle,
                                onClick = {
                                    val updated = draftTheme.copy(playlistCardStyle = cardStyle)
                                    draftTheme = updated
                                    applyLiveDraft(viewModel, updated)
                                },
                                label = { Text(cardStyle.label) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSaveDialog) {
        var saveName by remember {
            mutableStateOf(
                if (draftTheme.isBuiltIn) "${draftTheme.name} Custom" else draftTheme.name
            )
        }
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Save Custom Theme") },
            text = {
                OutlinedTextField(
                    value = saveName,
                    onValueChange = { saveName = it },
                    label = { Text("Theme name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    enabled = saveName.isNotBlank(),
                    onClick = {
                        val targetId = if (draftTheme.isBuiltIn || draftTheme.id == "live_preview_draft") {
                            "custom_${UUID.randomUUID().toString().take(8)}"
                        } else {
                            draftTheme.id
                        }
                        val saved = draftTheme.copy(
                            id = targetId,
                            name = saveName.trim(),
                            isBuiltIn = false
                        )
                        viewModel.saveCustomTheme(saved, selectImmediately = true)
                        draftTheme = saved
                        showSaveDialog = false
                    }
                ) { Text("Save Theme") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Cancel") }
            }
        )
    }

    renameTarget?.let { target ->
        var newName by remember(target) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Theme") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Theme name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    enabled = newName.isNotBlank(),
                    onClick = {
                        viewModel.saveCustomTheme(target.copy(name = newName.trim()), selectImmediately = false)
                        renameTarget = null
                    }
                ) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete '${target.name}'?") },
            text = { Text("Remove this saved custom theme? Your playlists, music, and stats are unaffected.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteCustomTheme(target.id)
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

private fun applyLiveDraft(viewModel: SettingsViewModel, draft: AppThemeConfig) {
    val origin = draft.presetOriginId ?: if (draft.isBuiltIn) draft.id else null
    val id = if (draft.isBuiltIn) "live_preview_draft" else draft.id
    val name = if (draft.isBuiltIn) "${draft.name} (Draft)" else draft.name
    viewModel.saveCustomTheme(
        draft.copy(id = id, name = name, isBuiltIn = false, presetOriginId = origin),
        selectImmediately = true
    )
}

@Composable
private fun ThemePaletteCard(
    config: AppThemeConfig,
    isSelected: Boolean,
    onSelect: () -> Unit
) {
    Surface(
        modifier = Modifier
            .width(146.dp)
            .clickable(onClick = onSelect)
            .testTag("theme_preset_${config.id}"),
        shape = MaterialTheme.shapes.medium,
        color = Color(config.backgroundHex.toInt()),
        border = BorderStroke(
            width = if (isSelected) 2.5.dp else 1.dp,
            color = if (isSelected) Color(config.primaryHex.toInt()) else Color(config.onBackgroundHex.toInt()).copy(alpha = 0.2f)
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.size(16.dp).clip(CircleShape).background(Color(config.primaryHex.toInt())))
                    Box(Modifier.size(16.dp).clip(CircleShape).background(Color(config.secondaryHex.toInt())))
                    Box(Modifier.size(16.dp).clip(CircleShape).background(Color(config.accentHex.toInt())))
                }
                if (isSelected) {
                    Icon(
                        Icons.Default.Check,
                        contentDescription = "Selected",
                        tint = Color(config.primaryHex.toInt()),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = config.name,
                style = MaterialTheme.typography.titleSmall,
                color = Color(config.onBackgroundHex.toInt())
            )
            Text(
                text = config.nowPlayingStyle.label,
                style = MaterialTheme.typography.labelSmall,
                color = Color(config.onBackgroundHex.toInt()).copy(alpha = 0.7f)
            )
        }
    }
}

@Composable
private fun SwatchSelectorRow(
    label: String,
    swatches: List<Long>,
    selected: Long,
    onSelect: (Long) -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    Column(modifier = Modifier.padding(vertical = 6.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            swatches.forEach { hex ->
                val active = hex == selected
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(hex.toInt()))
                        .border(
                            width = if (active) 3.dp else 1.dp,
                            color = if (active) tokens.onSurface else tokens.onSurface.copy(alpha = 0.25f),
                            shape = CircleShape
                        )
                        .clickable { onSelect(hex) }
                )
            }
        }
    }
}
