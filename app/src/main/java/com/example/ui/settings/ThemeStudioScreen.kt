package com.example.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.themes.AppThemeConfig
import com.example.themes.ArtworkPresentation
import com.example.themes.ButtonVariant
import com.example.themes.CardVariant
import com.example.themes.FontOption
import com.example.themes.MiniPlayerStyle
import com.example.themes.NavBarStyle
import com.example.themes.NowPlayingStyle
import com.example.themes.PlaybackControlStyle
import com.example.themes.PlaylistCardStyle
import com.example.themes.SearchFieldStyle
import com.example.themes.SkinCatalog
import com.example.themes.SliderStyle
import com.example.themes.SwitchStyle
import com.example.themes.TextRole
import com.example.themes.TextRoleStyle
import com.example.themes.ThemeEditCategory
import com.example.themes.ThemeFamily
import com.example.themes.ThemePresets
import com.example.ui.components.ThemedCard
import com.example.ui.theme.LocalPersonalThemeTokens
import com.example.ui.theme.ThemeColorSwatches
import java.util.UUID

private enum class StudioSection(val label: String) {
    SKINS("Skins"),
    PALETTE("Palette"),
    TYPOGRAPHY("Typography"),
    COMPONENTS("Components"),
    MOTION("Motion"),
    PRESETS("Presets")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemeStudioScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val tokens = LocalPersonalThemeTokens.current
    val active = state.activeTheme

    var currentSection by remember { mutableStateOf(StudioSection.SKINS) }
    var selectedFamily by remember(active.family) { mutableStateOf(active.family) }
    var draftTheme by remember(active.id) { mutableStateOf(active) }
    var keepPaletteOnSkinSwitch by remember { mutableStateOf(false) }
    var selectedRole by remember { mutableStateOf(TextRole.HEADING) }

    var showSaveDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<AppThemeConfig?>(null) }
    var deleteTarget by remember { mutableStateOf<AppThemeConfig?>(null) }

    val exportThemeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
        onResult = { uri ->
            if (uri != null) viewModel.exportThemePreset(context, uri, draftTheme)
        }
    )
    val importThemeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            if (uri != null) viewModel.importThemePreset(context, uri)
        }
    )

    val skinBase = remember(draftTheme.skinId) { SkinCatalog.bySkinId(draftTheme.skinId) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Header Bar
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
                    "${active.name} · ${active.skinId.displayName}",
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

        // 6 Studio Category Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = tokens.screenPadding, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StudioSection.entries.forEach { sec ->
                FilterChip(
                    selected = currentSection == sec,
                    onClick = { currentSection = sec },
                    label = { Text(sec.label) },
                    modifier = Modifier.testTag("studio_tab_${sec.name.lowercase()}")
                )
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
            // Live Interactive Preview Header
            item {
                ThemeLiveInteractivePreview(draftTheme = draftTheme)
            }

            when (currentSection) {
                StudioSection.SKINS -> {
                    item {
                        ThemedCard(containerColor = tokens.surfaceVariant) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text("Keep Current Palette", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Apply the new skin's shapes, borders, components & typography while keeping your colors.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = tokens.mutedText
                                    )
                                }
                                Switch(
                                    checked = keepPaletteOnSkinSwitch,
                                    onCheckedChange = { keepPaletteOnSkinSwitch = it },
                                    modifier = Modifier.testTag("keep_palette_skin_switch")
                                )
                            }
                        }
                    }

                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("6 Complete Skins", style = MaterialTheme.typography.titleLarge, color = tokens.onBackground)
                            SkinCatalog.allSkins.forEach { skinPreset ->
                                val selected = draftTheme.skinId == skinPreset.skinId
                                SkinSignatureCard(
                                    skinPreset = skinPreset,
                                    isSelected = selected,
                                    onSelect = {
                                        if (!keepPaletteOnSkinSwitch) {
                                            viewModel.selectTheme(skinPreset.id)
                                            draftTheme = skinPreset.copy(presetOriginId = skinPreset.id)
                                        } else {
                                            val merged = draftTheme.applySkinArchitecture(skinPreset, keepPalette = true)
                                            draftTheme = merged
                                            applyLiveDraft(viewModel, merged)
                                        }
                                    }
                                )
                            }
                        }
                    }

                    item {
                        ThemedCard {
                            Text("Classic Color Themes by Family", style = MaterialTheme.typography.titleMedium, color = tokens.primary)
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
                            Spacer(modifier = Modifier.height(6.dp))
                            val presets = ThemePresets.byFamily(selectedFamily)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                presets.forEach { preset ->
                                    ThemePaletteCardCompact(
                                        config = preset,
                                        isSelected = active.id == preset.id,
                                        onSelect = {
                                            viewModel.selectTheme(preset.id)
                                            draftTheme = preset.copy(presetOriginId = preset.id)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                StudioSection.PALETTE -> {
                    item {
                        ThemedCard(containerColor = tokens.surfaceVariant) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Color Tokens", style = MaterialTheme.typography.titleMedium, color = tokens.primary)
                                TextButton(
                                    onClick = {
                                        val updated = draftTheme.resetCategoryFrom(skinBase, ThemeEditCategory.PALETTE)
                                        draftTheme = updated
                                        applyLiveDraft(viewModel, updated)
                                    }
                                ) {
                                    Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Reset Palette")
                                }
                            }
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
                            ThemeSwatchSelectorRow(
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
                            ThemeSwatchSelectorRow(
                                label = "Secondary Color",
                                swatches = ThemeColorSwatches.primaries,
                                selected = draftTheme.secondaryHex,
                                onSelect = { hex ->
                                    val updated = draftTheme.copy(secondaryHex = hex)
                                    draftTheme = updated
                                    applyLiveDraft(viewModel, updated)
                                }
                            )
                            ThemeSwatchSelectorRow(
                                label = "Accent Color",
                                swatches = ThemeColorSwatches.primaries,
                                selected = draftTheme.accentHex,
                                onSelect = { hex ->
                                    val updated = draftTheme.copy(accentHex = hex)
                                    draftTheme = updated
                                    applyLiveDraft(viewModel, updated)
                                }
                            )
                            ThemeSwatchSelectorRow(
                                label = "Card Border Highlight",
                                swatches = ThemeColorSwatches.primaries,
                                selected = draftTheme.cardBorderHex ?: draftTheme.primaryHex,
                                onSelect = { hex ->
                                    val updated = draftTheme.copy(cardBorderHex = hex)
                                    draftTheme = updated
                                    applyLiveDraft(viewModel, updated)
                                }
                            )
                            ThemeSwatchSelectorRow(
                                label = "Background Canvas",
                                swatches = ThemeColorSwatches.backgrounds,
                                selected = draftTheme.backgroundHex,
                                onSelect = { hex ->
                                    val contrast = ThemeColorSwatches.contrastTextFor(hex)
                                    val updated = draftTheme.copy(
                                        isDark = contrast == 0xFFF8F8FAL,
                                        backgroundHex = hex,
                                        onBackgroundHex = contrast
                                    )
                                    draftTheme = updated
                                    applyLiveDraft(viewModel, updated)
                                }
                            )
                            ThemeSwatchSelectorRow(
                                label = "Card Surface",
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
                        }
                    }
                }

                StudioSection.TYPOGRAPHY -> {
                    item {
                        ThemedCard(containerColor = tokens.surfaceVariant) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Global Typefaces", style = MaterialTheme.typography.titleMedium, color = tokens.primary)
                                TextButton(
                                    onClick = {
                                        val updated = draftTheme.resetCategoryFrom(skinBase, ThemeEditCategory.TYPOGRAPHY)
                                        draftTheme = updated
                                        applyLiveDraft(viewModel, updated)
                                    }
                                ) {
                                    Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Reset Type")
                                }
                            }
                            Text("Display Font", style = MaterialTheme.typography.titleSmall)
                            Spacer(modifier = Modifier.height(6.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FontOption.entries.forEach { font ->
                                    FontSamplePill(
                                        font = font,
                                        selected = draftTheme.displayFont == font,
                                        onClick = {
                                            val updated = draftTheme.copy(displayFont = font)
                                            draftTheme = updated
                                            applyLiveDraft(viewModel, updated)
                                        }
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text("Body Font", style = MaterialTheme.typography.titleSmall)
                            Spacer(modifier = Modifier.height(6.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FontOption.entries.forEach { font ->
                                    FontSamplePill(
                                        font = font,
                                        selected = draftTheme.bodyFont == font,
                                        onClick = {
                                            val updated = draftTheme.copy(bodyFont = font)
                                            draftTheme = updated
                                            applyLiveDraft(viewModel, updated)
                                        }
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Tabular Numerics (Timers & Stats)", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = draftTheme.typographyConfig.tabularNumbers,
                                    onCheckedChange = { checked ->
                                        val updated = draftTheme.copy(
                                            typographyConfig = draftTheme.typographyConfig.copy(tabularNumbers = checked)
                                        )
                                        draftTheme = updated
                                        applyLiveDraft(viewModel, updated)
                                    }
                                )
                            }
                        }
                    }

                    item {
                        val roleStyle = draftTheme.typographyConfig.roles[selectedRole] ?: TextRoleStyle()
                        ThemedCard {
                            Text("Per-Role Fine Tuning", style = MaterialTheme.typography.titleMedium, color = tokens.primary)
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                TextRole.entries.forEach { role ->
                                    FilterChip(
                                        selected = selectedRole == role,
                                        onClick = { selectedRole = role },
                                        label = { Text(role.label) }
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text("Role Override Font", style = MaterialTheme.typography.labelLarge)
                            Spacer(modifier = Modifier.height(6.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = roleStyle.font == null,
                                    onClick = {
                                        val nextRoles = draftTheme.typographyConfig.roles.toMutableMap().apply {
                                            put(selectedRole, roleStyle.copy(font = null))
                                        }
                                        val updated = draftTheme.copy(
                                            typographyConfig = draftTheme.typographyConfig.copy(roles = nextRoles)
                                        )
                                        draftTheme = updated
                                        applyLiveDraft(viewModel, updated)
                                    },
                                    label = { Text("Inherit Theme") }
                                )
                                FontOption.entries.forEach { font ->
                                    FontSamplePill(
                                        font = font,
                                        selected = roleStyle.font == font,
                                        onClick = {
                                            val nextRoles = draftTheme.typographyConfig.roles.toMutableMap().apply {
                                                put(selectedRole, roleStyle.copy(font = font))
                                            }
                                            val updated = draftTheme.copy(
                                                typographyConfig = draftTheme.typographyConfig.copy(roles = nextRoles)
                                            )
                                            draftTheme = updated
                                            applyLiveDraft(viewModel, updated)
                                        }
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Size Scale: ${"%.2f".format(roleStyle.sizeScale)}x", style = MaterialTheme.typography.titleSmall)
                            Slider(
                                value = roleStyle.sizeScale,
                                onValueChange = { v ->
                                    val nextRoles = draftTheme.typographyConfig.roles.toMutableMap().apply {
                                        put(selectedRole, roleStyle.copy(sizeScale = v))
                                    }
                                    draftTheme = draftTheme.copy(
                                        typographyConfig = draftTheme.typographyConfig.copy(roles = nextRoles)
                                    )
                                },
                                onValueChangeFinished = { applyLiveDraft(viewModel, draftTheme) },
                                valueRange = 0.72f..1.35f
                            )
                            Text("Letter Spacing: ${"%.1f".format(roleStyle.letterSpacingSp)} sp", style = MaterialTheme.typography.titleSmall)
                            Slider(
                                value = roleStyle.letterSpacingSp,
                                onValueChange = { v ->
                                    val nextRoles = draftTheme.typographyConfig.roles.toMutableMap().apply {
                                        put(selectedRole, roleStyle.copy(letterSpacingSp = v))
                                    }
                                    draftTheme = draftTheme.copy(
                                        typographyConfig = draftTheme.typographyConfig.copy(roles = nextRoles)
                                    )
                                },
                                onValueChangeFinished = { applyLiveDraft(viewModel, draftTheme) },
                                valueRange = -1.0f..2.5f
                            )
                            Text("Line Height: ${"%.2f".format(roleStyle.lineHeightMultiplier)}x", style = MaterialTheme.typography.titleSmall)
                            Slider(
                                value = roleStyle.lineHeightMultiplier,
                                onValueChange = { v ->
                                    val nextRoles = draftTheme.typographyConfig.roles.toMutableMap().apply {
                                        put(selectedRole, roleStyle.copy(lineHeightMultiplier = v))
                                    }
                                    draftTheme = draftTheme.copy(
                                        typographyConfig = draftTheme.typographyConfig.copy(roles = nextRoles)
                                    )
                                },
                                onValueChangeFinished = { applyLiveDraft(viewModel, draftTheme) },
                                valueRange = 1.05f..1.6f
                            )
                            Text("Weight", style = MaterialTheme.typography.labelLarge)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(400 to "Regular", 500 to "Medium", 600 to "SemiBold", 700 to "Bold", 800 to "Heavy").forEach { (w, lbl) ->
                                    FilterChip(
                                        selected = roleStyle.weightValue in (w - 49)..(w + 49),
                                        onClick = {
                                            val nextRoles = draftTheme.typographyConfig.roles.toMutableMap().apply {
                                                put(selectedRole, roleStyle.copy(weightValue = w))
                                            }
                                            val updated = draftTheme.copy(
                                                typographyConfig = draftTheme.typographyConfig.copy(roles = nextRoles)
                                            )
                                            draftTheme = updated
                                            applyLiveDraft(viewModel, updated)
                                        },
                                        label = { Text(lbl) }
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Italic Emphasis", style = MaterialTheme.typography.titleSmall)
                                Switch(
                                    checked = roleStyle.italic,
                                    onCheckedChange = { checked ->
                                        val nextRoles = draftTheme.typographyConfig.roles.toMutableMap().apply {
                                            put(selectedRole, roleStyle.copy(italic = checked))
                                        }
                                        val updated = draftTheme.copy(
                                            typographyConfig = draftTheme.typographyConfig.copy(roles = nextRoles)
                                        )
                                        draftTheme = updated
                                        applyLiveDraft(viewModel, updated)
                                    }
                                )
                            }
                        }
                    }
                }

                StudioSection.COMPONENTS -> {
                    item {
                        ThemedCard(containerColor = tokens.surfaceVariant) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("UI Architecture & Chrome", style = MaterialTheme.typography.titleMedium, color = tokens.primary)
                                TextButton(
                                    onClick = {
                                        val updated = draftTheme.resetCategoryFrom(skinBase, ThemeEditCategory.COMPONENTS)
                                        draftTheme = updated
                                        applyLiveDraft(viewModel, updated)
                                    }
                                ) {
                                    Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Reset UI")
                                }
                            }

                            Text("Card Container Style", style = MaterialTheme.typography.titleSmall)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                CardVariant.entries.forEach { cv ->
                                    FilterChip(
                                        selected = draftTheme.componentStyle.cardVariant == cv,
                                        onClick = {
                                            val updated = draftTheme.copy(
                                                componentStyle = draftTheme.componentStyle.copy(cardVariant = cv)
                                            )
                                            draftTheme = updated
                                            applyLiveDraft(viewModel, updated)
                                        },
                                        label = { Text(cv.label) }
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Button Chrome", style = MaterialTheme.typography.titleSmall)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                ButtonVariant.entries.forEach { bv ->
                                    FilterChip(
                                        selected = draftTheme.componentStyle.buttonVariant == bv,
                                        onClick = {
                                            val updated = draftTheme.copy(
                                                componentStyle = draftTheme.componentStyle.copy(buttonVariant = bv)
                                            )
                                            draftTheme = updated
                                            applyLiveDraft(viewModel, updated)
                                        },
                                        label = { Text(bv.label) }
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Scrubber & Slider Style", style = MaterialTheme.typography.titleSmall)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                SliderStyle.entries.forEach { ss ->
                                    FilterChip(
                                        selected = draftTheme.componentStyle.sliderStyle == ss,
                                        onClick = {
                                            val updated = draftTheme.copy(
                                                componentStyle = draftTheme.componentStyle.copy(sliderStyle = ss)
                                            )
                                            draftTheme = updated
                                            applyLiveDraft(viewModel, updated)
                                        },
                                        label = { Text(ss.label) }
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Switch & Toggle Style", style = MaterialTheme.typography.titleSmall)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                SwitchStyle.entries.forEach { sw ->
                                    FilterChip(
                                        selected = draftTheme.componentStyle.switchStyle == sw,
                                        onClick = {
                                            val updated = draftTheme.copy(
                                                componentStyle = draftTheme.componentStyle.copy(switchStyle = sw)
                                            )
                                            draftTheme = updated
                                            applyLiveDraft(viewModel, updated)
                                        },
                                        label = { Text(sw.label) }
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Navigation Bar Style", style = MaterialTheme.typography.titleSmall)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                NavBarStyle.entries.forEach { nb ->
                                    FilterChip(
                                        selected = draftTheme.componentStyle.navBarStyle == nb,
                                        onClick = {
                                            val updated = draftTheme.copy(
                                                componentStyle = draftTheme.componentStyle.copy(navBarStyle = nb)
                                            )
                                            draftTheme = updated
                                            applyLiveDraft(viewModel, updated)
                                        },
                                        label = { Text(nb.label) }
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Mini-Player Presentation", style = MaterialTheme.typography.titleSmall)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                MiniPlayerStyle.entries.forEach { mp ->
                                    FilterChip(
                                        selected = draftTheme.componentStyle.miniPlayerStyle == mp,
                                        onClick = {
                                            val updated = draftTheme.copy(
                                                componentStyle = draftTheme.componentStyle.copy(miniPlayerStyle = mp)
                                            )
                                            draftTheme = updated
                                            applyLiveDraft(viewModel, updated)
                                        },
                                        label = { Text(mp.label) }
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Search Field Style", style = MaterialTheme.typography.titleSmall)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                SearchFieldStyle.entries.forEach { sf ->
                                    FilterChip(
                                        selected = draftTheme.componentStyle.searchFieldStyle == sf,
                                        onClick = {
                                            val updated = draftTheme.copy(
                                                componentStyle = draftTheme.componentStyle.copy(searchFieldStyle = sf)
                                            )
                                            draftTheme = updated
                                            applyLiveDraft(viewModel, updated)
                                        },
                                        label = { Text(sf.label) }
                                    )
                                }
                            }

                            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                            Text("Corner Radius: ${draftTheme.cornerRadiusDp.toInt()} dp", style = MaterialTheme.typography.titleSmall)
                            Slider(
                                value = draftTheme.cornerRadiusDp,
                                onValueChange = { draftTheme = draftTheme.copy(cornerRadiusDp = it) },
                                onValueChangeFinished = { applyLiveDraft(viewModel, draftTheme) },
                                valueRange = 0f..32f
                            )
                            Text("Border Weight: ${"%.1f".format(draftTheme.componentStyle.borderWidthDp)} dp", style = MaterialTheme.typography.titleSmall)
                            Slider(
                                value = draftTheme.componentStyle.borderWidthDp,
                                onValueChange = {
                                    draftTheme = draftTheme.copy(
                                        componentStyle = draftTheme.componentStyle.copy(borderWidthDp = it)
                                    )
                                },
                                onValueChangeFinished = { applyLiveDraft(viewModel, draftTheme) },
                                valueRange = 0f..3f
                            )
                            Text("Interface Density: ${"%.2f".format(draftTheme.densityScale)}x", style = MaterialTheme.typography.titleSmall)
                            Slider(
                                value = draftTheme.densityScale,
                                onValueChange = { draftTheme = draftTheme.copy(densityScale = it) },
                                onValueChangeFinished = { applyLiveDraft(viewModel, draftTheme) },
                                valueRange = 0.85f..1.25f
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Chamfered / Cut Corners", style = MaterialTheme.typography.titleSmall)
                                Switch(
                                    checked = draftTheme.componentStyle.cutCorners,
                                    onCheckedChange = { checked ->
                                        val updated = draftTheme.copy(
                                            componentStyle = draftTheme.componentStyle.copy(cutCorners = checked)
                                        )
                                        draftTheme = updated
                                        applyLiveDraft(viewModel, updated)
                                    }
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Organic Asymmetric Curves", style = MaterialTheme.typography.titleSmall)
                                Switch(
                                    checked = draftTheme.componentStyle.asymmetricCorners,
                                    onCheckedChange = { checked ->
                                        val updated = draftTheme.copy(
                                            componentStyle = draftTheme.componentStyle.copy(asymmetricCorners = checked)
                                        )
                                        draftTheme = updated
                                        applyLiveDraft(viewModel, updated)
                                    }
                                )
                            }

                            HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                            Text("Now Playing Visual Mode", style = MaterialTheme.typography.titleSmall)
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
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Blurred Artwork Backdrop", style = MaterialTheme.typography.titleSmall)
                                Switch(
                                    checked = state.settings.nowPlayingArtworkBackground,
                                    onCheckedChange = { enabled ->
                                        viewModel.updateSettings { it.copy(nowPlayingArtworkBackground = enabled) }
                                    },
                                    modifier = Modifier.testTag("theme_studio_artwork_bg_switch")
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Album Artwork Frame", style = MaterialTheme.typography.titleSmall)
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
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Transport Control Bar", style = MaterialTheme.typography.titleSmall)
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
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Playlist Card Frame", style = MaterialTheme.typography.titleSmall)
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

                StudioSection.MOTION -> {
                    item {
                        ThemedCard(containerColor = tokens.surfaceVariant) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Motion & Tactile Effects", style = MaterialTheme.typography.titleMedium, color = tokens.primary)
                                TextButton(
                                    onClick = {
                                        val updated = draftTheme.resetCategoryFrom(skinBase, ThemeEditCategory.MOTION)
                                        draftTheme = updated
                                        applyLiveDraft(viewModel, updated)
                                    }
                                ) {
                                    Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Reset Motion")
                                }
                            }

                            Text("Animation Pace: ${"%.2f".format(draftTheme.animationIntensity)}x", style = MaterialTheme.typography.titleSmall)
                            Slider(
                                value = draftTheme.animationIntensity,
                                onValueChange = { draftTheme = draftTheme.copy(animationIntensity = it) },
                                onValueChangeFinished = { applyLiveDraft(viewModel, draftTheme) },
                                valueRange = 0.5f..1.5f
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Reduced Motion Mode", style = MaterialTheme.typography.titleSmall)
                                    Text("Minimize spinning artwork & transitions for peak battery/90Hz focus", style = MaterialTheme.typography.bodySmall, color = tokens.mutedText)
                                }
                                Switch(
                                    checked = draftTheme.motionConfig.reducedMotion,
                                    onCheckedChange = { checked ->
                                        val updated = draftTheme.copy(
                                            motionConfig = draftTheme.motionConfig.copy(reducedMotion = checked)
                                        )
                                        draftTheme = updated
                                        applyLiveDraft(viewModel, updated)
                                    }
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Spinning Vinyl Disc Motion", style = MaterialTheme.typography.titleSmall)
                                Switch(
                                    checked = draftTheme.motionConfig.vinylSpinEnabled,
                                    onCheckedChange = { checked ->
                                        val updated = draftTheme.copy(
                                            motionConfig = draftTheme.motionConfig.copy(vinylSpinEnabled = checked)
                                        )
                                        draftTheme = updated
                                        applyLiveDraft(viewModel, updated)
                                    }
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Cassette Tape Reel Rotation", style = MaterialTheme.typography.titleSmall)
                                Switch(
                                    checked = draftTheme.motionConfig.cassetteReelSpinEnabled,
                                    onCheckedChange = { checked ->
                                        val updated = draftTheme.copy(
                                            motionConfig = draftTheme.motionConfig.copy(cassetteReelSpinEnabled = checked)
                                        )
                                        draftTheme = updated
                                        applyLiveDraft(viewModel, updated)
                                    }
                                )
                            }
                        }
                    }
                }

                StudioSection.PRESETS -> {
                    item {
                        ThemedCard(containerColor = tokens.surfaceVariant) {
                            Text("Preset Management & Offline Sharing", style = MaterialTheme.typography.titleMedium, color = tokens.primary)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                "Save named variants, export themes as local JSON files, or import presets anytime offline.",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.mutedText
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        val slug = draftTheme.name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
                                        exportThemeLauncher.launch("${slug.ifBlank { "theme" }}_preset.json")
                                    },
                                    shape = tokens.pillShape,
                                    modifier = Modifier.weight(1f).testTag("export_theme_json_btn")
                                ) {
                                    Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Export JSON")
                                }
                                OutlinedButton(
                                    onClick = { importThemeLauncher.launch(arrayOf("application/json", "*/*")) },
                                    shape = tokens.pillShape,
                                    modifier = Modifier.weight(1f).testTag("import_theme_json_btn")
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Import JSON")
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        viewModel.selectTheme(skinBase.id)
                                        draftTheme = skinBase.copy(presetOriginId = skinBase.id)
                                    },
                                    shape = tokens.pillShape,
                                    modifier = Modifier.weight(1f).testTag("reset_skin_base_btn")
                                ) {
                                    Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Reset Skin")
                                }
                                OutlinedButton(
                                    onClick = {
                                        viewModel.selectTheme(ThemePresets.MinimalObsidian.id)
                                        draftTheme = ThemePresets.MinimalObsidian
                                    },
                                    shape = tokens.pillShape,
                                    modifier = Modifier.weight(1f).testTag("return_system_default_theme_btn")
                                ) {
                                    Text("App Default")
                                }
                            }
                        }
                    }

                    item {
                        ThemedCard {
                            Text("Your Saved Custom Themes (${state.customThemes.size})", style = MaterialTheme.typography.titleMedium, color = tokens.primary)
                            Spacer(modifier = Modifier.height(10.dp))
                            if (state.customThemes.isEmpty()) {
                                Text(
                                    "No custom themes saved yet. Customize any skin and tap Save in the top corner.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.mutedText
                                )
                            } else {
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
                                                text = "${custom.skinId.displayName} · ${custom.nowPlayingStyle.label}",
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
                }
            }
        }
    }

    if (showSaveDialog) {
        var saveName by remember {
            mutableStateOf(
                if (draftTheme.isBuiltIn) "${draftTheme.name} Remix" else draftTheme.name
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
