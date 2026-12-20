package com.example.ui.settings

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.analytics.LegacyHistoryRepairPreview
import com.example.backup.BackupPreview
import com.example.backup.CatalogueExportFormat
import com.example.backup.CatalogueExportSummary
import com.example.backup.CatalogueTxtSortOrder
import com.example.backup.RestoreMode
import com.example.core.FormatUtils
import com.example.ui.components.SmartShuffleModeSheet
import com.example.ui.components.ThemedCard
import com.example.ui.theme.LocalPersonalThemeTokens
import java.text.DateFormat
import java.util.Date

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    hasAudioPermission: Boolean,
    onRequestPermission: () -> Unit,
    onOpenThemeStudio: () -> Unit,
    onOpenGenreManager: () -> Unit,
    onOpenTagManager: () -> Unit,
    onOpenArtistManager: () -> Unit = {},
    onOpenJournal: () -> Unit = {},
    onOpenDiscovery: () -> Unit = {},
    onOpenDuplicates: () -> Unit = {},
    onOpenEqualizer: () -> Unit = {},
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onExportCatalogue: (CatalogueExportFormat, CatalogueTxtSortOrder) -> Unit = { _, _ -> },
    onShareCatalogue: (CatalogueExportFormat, CatalogueTxtSortOrder) -> Unit = { _, _ -> }
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val tokens = LocalPersonalThemeTokens.current
    val context = LocalContext.current
    var showFolderRulesDialog by remember { mutableStateOf(false) }
    var showSmartShuffleDialog by remember { mutableStateOf(false) }
    var showCatalogueExportDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = tokens.screenPadding,
            end = tokens.screenPadding,
            top = 14.dp,
            bottom = 110.dp
        ),
        verticalArrangement = Arrangement.spacedBy(tokens.sectionSpacing)
    ) {
        item {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineMedium,
                color = tokens.onBackground
            )
        }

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

        // Theme Studio Card
        item {
            ThemedCard(
                onClick = onOpenThemeStudio,
                containerColor = tokens.surfaceVariant,
                modifier = Modifier.testTag("settings_theme_studio_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Palette, contentDescription = null, tint = tokens.primary)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Theme Studio", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Active: ${state.activeTheme.name} (${state.activeTheme.family.displayName})",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.mutedText
                        )
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null)
                }
            }
        }

        // Genre Manager Card
        item {
            ThemedCard(
                onClick = onOpenGenreManager,
                modifier = Modifier.testTag("settings_genre_manager_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Category, contentDescription = null, tint = tokens.primary)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Genre Manager", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${state.allGenres.size} genres · Predefined catalogue & custom genres",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.mutedText
                        )
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null)
                }
            }
        }

        // Tag Manager Card
        item {
            ThemedCard(
                onClick = onOpenTagManager,
                modifier = Modifier.testTag("settings_tag_manager_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Tag, contentDescription = null, tint = tokens.accent)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Hashtag Manager", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${state.allTags.size} personal hashtags defined",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.mutedText
                        )
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null)
                }
            }
        }

        // Artist & Collaboration Manager Card
        item {
            ThemedCard(
                onClick = onOpenArtistManager,
                modifier = Modifier.testTag("settings_artist_manager_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Group, contentDescription = null, tint = tokens.primary)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Artists & Collaborations", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${state.allArtists.size} canonical artists · ${state.ambiguousSongs.size} needing review",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.mutedText
                        )
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null)
                }
            }
        }

        // Music Journal Card
        item {
            ThemedCard(
                onClick = onOpenJournal,
                modifier = Modifier.testTag("settings_journal_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.EditNote, contentDescription = null, tint = tokens.primary)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Music Journal", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Offline notebook, moods, memories & calendar",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.mutedText
                        )
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null)
                }
            }
        }

        // Offline Discovery & Duplicate Inspector
        item {
            ThemedCard(
                onClick = onOpenDiscovery,
                modifier = Modifier.testTag("settings_discovery_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Explore, contentDescription = null, tint = tokens.accent)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Offline Discovery", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Rediscover dormant tracks, forgotten favorites & missing metadata",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.mutedText
                        )
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null)
                }
            }
        }

        item {
            ThemedCard(
                onClick = onOpenDuplicates,
                modifier = Modifier.testTag("settings_duplicates_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, tint = tokens.primary)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Duplicate & Version Inspector", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Compare SHA-256 content duplicates vs remasters safely",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.mutedText
                        )
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null)
                }
            }
        }

        // Playback & Audio
        item {
            ThemedCard {
                Text("Playback & Audio", style = MaterialTheme.typography.titleMedium, color = tokens.primary)
                Spacer(modifier = Modifier.height(10.dp))
                SettingSwitchRow(
                    title = "Pause on audio focus loss",
                    subtitle = "Automatically pause when another app plays sound",
                    checked = state.settings.pauseOnAudioFocusLoss,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(pauseOnAudioFocusLoss = v) } }
                )
                SettingSwitchRow(
                    title = "Gapless playback",
                    subtitle = "Transition cleanly between album tracks",
                    checked = state.settings.gaplessPlayback,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(gaplessPlayback = v) } }
                )
                SettingSwitchRow(
                    title = "Fade out sleep timer (5s)",
                    subtitle = "Gently lower volume over the last 5 seconds before pausing",
                    checked = state.settings.sleepTimerFadeOutEnabled,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(sleepTimerFadeOutEnabled = v) } }
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenEqualizer() }
                        .padding(vertical = 8.dp)
                        .testTag("settings_equalizer_row"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.GraphicEq, contentDescription = null, tint = tokens.primary)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Equalizer & Audio Effects", style = MaterialTheme.typography.titleSmall)
                        Text(
                            if (state.settings.eqEnabled) "Active preset: ${state.settings.eqPresetName}" else "Off · 5-band EQ, Bass Boost & Loudness",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.mutedText
                        )
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showSmartShuffleDialog = true }
                        .padding(vertical = 8.dp)
                        .testTag("settings_smart_shuffle_row"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Shuffle, contentDescription = null, tint = tokens.accent)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Smart Shuffle Strategy", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${state.settings.smartShuffleMode.label} · ${state.settings.smartShuffleMode.subtitle}",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.mutedText
                        )
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null)
                }
            }
        }

        // Library Scanning & Maintenance
        item {
            ThemedCard {
                Text("Library Scanning", style = MaterialTheme.typography.titleMedium, color = tokens.primary)
                Spacer(modifier = Modifier.height(10.dp))
                SettingSwitchRow(
                    title = "Auto-scan on app launch",
                    subtitle = "Refresh MediaStore audio when opening Personal Music",
                    checked = state.settings.autoScanOnLaunch,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(autoScanOnLaunch = v) } }
                )
                SettingSwitchRow(
                    title = "Ignore .nomedia folders",
                    subtitle = "Skip SAF directories containing a .nomedia marker file",
                    checked = state.settings.ignoreNomediaFolders,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(ignoreNomediaFolders = v) } }
                )
                SettingSwitchRow(
                    title = "Show unavailable tracks",
                    subtitle = "Display tracks whose files were moved or deleted",
                    checked = state.settings.showUnavailableTracks,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(showUnavailableTracks = v) } }
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showFolderRulesDialog = true }
                        .padding(vertical = 8.dp)
                        .testTag("settings_folder_rules_row"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.FolderOff, contentDescription = null, tint = tokens.accent)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Folder Exclusion Rules", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${state.settings.excludedFolderPaths.size} excluded folder(s)",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.mutedText
                        )
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "Ignore clips shorter than ${state.settings.minScanDurationSec}s",
                    style = MaterialTheme.typography.bodySmall
                )
                Slider(
                    value = state.settings.minScanDurationSec.toFloat(),
                    onValueChange = { v ->
                        viewModel.updateSettings { it.copy(minScanDurationSec = v.toInt()) }
                    },
                    valueRange = 0f..60f
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!hasAudioPermission) {
                        Button(
                            onClick = onRequestPermission,
                            shape = tokens.pillShape,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Grant Audio Access")
                        }
                    }
                    OutlinedButton(
                        onClick = { viewModel.runMaintenanceNow(context) },
                        shape = tokens.pillShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Build, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Run Maintenance")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { viewModel.inspectArtistRebuild() },
                    shape = tokens.pillShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rebuild_artist_index_button")
                ) {
                    Icon(Icons.Default.Group, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Rebuild Artist Index")
                }
            }
        }

        // Analytics Preferences
        item {
            ThemedCard {
                Text("Analytics Tracking", style = MaterialTheme.typography.titleMedium, color = tokens.primary)
                Spacer(modifier = Modifier.height(10.dp))
                SettingSwitchRow(
                    title = "Track listening history",
                    subtitle = "Record session durations for statistics & Wrapped",
                    checked = state.settings.trackListeningHistory,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(trackListeningHistory = v) } }
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "Qualified play threshold: ${state.settings.qualifiedPlayMinSeconds}s",
                    style = MaterialTheme.typography.bodySmall
                )
                Slider(
                    value = state.settings.qualifiedPlayMinSeconds.toFloat(),
                    onValueChange = { v ->
                        viewModel.updateSettings { it.copy(qualifiedPlayMinSeconds = v.toInt()) }
                    },
                    valueRange = 5f..60f
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { viewModel.inspectLegacyHistoryRepair() },
                    shape = tokens.pillShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("repair_history_button")
                ) {
                    Icon(Icons.Default.Build, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Repair history (merge scrub-split plays)")
                }
            }
        }

        // Offline Backup, Catalogue Export & Restore
        item {
            ThemedCard {
                Text(
                    "Offline Backup & Restore",
                    style = MaterialTheme.typography.titleMedium,
                    color = tokens.primary
                )
                Spacer(modifier = Modifier.height(10.dp))

                // 1. Full App Backup
                Text(
                    "Full App Backup (v4 JSON)",
                    style = MaterialTheme.typography.titleSmall,
                    color = tokens.onSurface
                )
                Text(
                    "Saves playlists, smart rules, ratings, favorites, lyrics, journal entries, genres, hashtags, listening history, themes & settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.mutedText
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = onExportBackup,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("export_backup_button"),
                    shape = tokens.pillShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.primary,
                        contentColor = tokens.onPrimary
                    )
                ) {
                    Icon(Icons.Default.Backup, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Full App Backup")
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = tokens.surfaceVariant)
                Spacer(modifier = Modifier.height(12.dp))

                // 2. Music Catalogue Export (separate from full app backup)
                Text(
                    "Export Music Catalogue (CSV / JSON / TXT)",
                    style = MaterialTheme.typography.titleSmall,
                    color = tokens.onSurface
                )
                Text(
                    "Creates a portable inventory of every song indexed in your library — separate from app backups. Not limited to playlists or favorites.",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.mutedText
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { showCatalogueExportDialog = true },
                    enabled = !state.isExportingCatalogue,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("export_catalogue_button"),
                    shape = tokens.pillShape
                ) {
                    if (state.isExportingCatalogue) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Exporting catalogue…")
                    } else {
                        Icon(Icons.Default.TableChart, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export Music Catalogue")
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = tokens.surfaceVariant)
                Spacer(modifier = Modifier.height(12.dp))

                // 3. Restore Backup
                Text(
                    "Restore Backup",
                    style = MaterialTheme.typography.titleSmall,
                    color = tokens.onSurface
                )
                Text(
                    "Restores a previously saved Personal Music backup file (v1–v4) with a preview before applying changes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.mutedText
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onImportBackup,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_backup_button"),
                    shape = tokens.pillShape
                ) {
                    Icon(Icons.Default.Restore, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Restore Backup")
                }
            }
        }
    }

    if (showCatalogueExportDialog) {
        CatalogueExportDialog(
            onDismiss = { showCatalogueExportDialog = false },
            onSaveToDevice = { format, sortOrder ->
                showCatalogueExportDialog = false
                onExportCatalogue(format, sortOrder)
            },
            onShareFile = { format, sortOrder ->
                showCatalogueExportDialog = false
                onShareCatalogue(format, sortOrder)
            }
        )
    }

    state.lastCatalogueExportSummary?.let { summary ->
        CatalogueExportSummaryDialog(
            summary = summary,
            onDismiss = { viewModel.clearCatalogueExportSummary() }
        )
    }

    state.catalogueExportError?.let { errorMsg ->
        AlertDialog(
            onDismissRequest = { viewModel.clearCatalogueExportError() },
            title = { Text("Catalogue Export Failed") },
            text = {
                Text(
                    errorMsg,
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.onSurface
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.clearCatalogueExportError() },
                    modifier = Modifier.testTag("dismiss_catalogue_error_button")
                ) {
                    Text("OK")
                }
            }
        )
    }

    state.pendingBackupPreview?.let { preview ->
        BackupRestorePreviewDialog(
            preview = preview,
            onConfirm = { mode -> viewModel.confirmBackupRestore(mode) },
            onDismiss = { viewModel.cancelBackupRestore() }
        )
    }

    state.pendingHistoryRepairPreview?.let { repairPreview ->
        HistoryRepairPreviewDialog(
            preview = repairPreview,
            onConfirm = { viewModel.confirmLegacyHistoryRepair() },
            onDismiss = { viewModel.cancelLegacyHistoryRepair() }
        )
    }

    state.pendingArtistRebuildPreview?.let { rebuildPreview ->
        AlertDialog(
            onDismissRequest = { viewModel.cancelArtistRebuild() },
            title = { Text("Rebuild Artist Index") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Re-parses track credits into individual artists while preserving playlists, listening history, and your manual artist edits.",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.mutedText
                    )
                    Text("• Tracks to parse: ${rebuildPreview.songsToProcess} / ${rebuildPreview.totalSongs}", style = MaterialTheme.typography.bodySmall)
                    Text("• User-edited tracks preserved: ${rebuildPreview.userLockedSongs}", style = MaterialTheme.typography.bodySmall)
                    Text("• Estimated artist links: ${rebuildPreview.estimatedRelationships}", style = MaterialTheme.typography.bodySmall)
                    Text("• Safe variant consolidations: ${rebuildPreview.safeConsolidations}", style = MaterialTheme.typography.bodySmall)
                    Text(
                        "• Flagged for manual review: ${rebuildPreview.ambiguousCredits.size}",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (rebuildPreview.ambiguousCredits.isNotEmpty()) tokens.accent else tokens.primary
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.confirmArtistRebuild() },
                    modifier = Modifier.testTag("settings_confirm_artist_rebuild_btn")
                ) {
                    Text("Rebuild Index")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.cancelArtistRebuild() }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showFolderRulesDialog) {
        var newPathInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showFolderRulesDialog = false },
            title = { Text("Folder Exclusion Rules") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Audio files in excluded folders or subfolders are skipped during scans without deleting past history.",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.mutedText
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = newPathInput,
                            onValueChange = { newPathInput = it },
                            placeholder = { Text("e.g. Recordings/Voice") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                viewModel.addExcludedFolderPath(newPathInput)
                                newPathInput = ""
                            },
                            enabled = newPathInput.isNotBlank()
                        ) {
                            Text("Add")
                        }
                    }
                    if (state.settings.excludedFolderPaths.isEmpty()) {
                        Text(
                            "No excluded folders configured.",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.mutedText
                        )
                    } else {
                        state.settings.excludedFolderPaths.sorted().forEach { path ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(path, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                IconButton(onClick = { viewModel.removeExcludedFolderPath(path) }) {
                                    Icon(Icons.Default.Close, contentDescription = "Re-include $path")
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.rescanLibraryNow()
                        showFolderRulesDialog = false
                    }
                ) {
                    Text("Rescan Library")
                }
            },
            dismissButton = {
                TextButton(onClick = { showFolderRulesDialog = false }) { Text("Close") }
            }
        )
    }

    if (showSmartShuffleDialog) {
        SmartShuffleModeSheet(
            currentMode = state.settings.smartShuffleMode,
            onSelectMode = { mode ->
                viewModel.updateSettings { it.copy(smartShuffleMode = mode) }
            },
            onDismiss = { showSmartShuffleDialog = false }
        )
    }
}

@Composable
private fun BackupRestorePreviewDialog(
    preview: BackupPreview,
    onConfirm: (RestoreMode) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    var selectedMode by remember { mutableStateOf(RestoreMode.MERGE) }
    val exportedDate = remember(preview.exportedAt) {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(preview.exportedAt))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Backup Preview (v${preview.schemaVersion})") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Exported: $exportedDate", style = MaterialTheme.typography.bodySmall, color = tokens.mutedText)
                Text(
                    "Matched on device: ${preview.matchedLocalSongsCount} / ${preview.totalBackupSongsCount} tracks",
                    style = MaterialTheme.typography.labelLarge,
                    color = tokens.primary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text("• ${preview.playlistsCount} playlists (${preview.smartPlaylistsCount} smart)", style = MaterialTheme.typography.bodySmall)
                Text("• ${preview.genresCount} genres · ${preview.tagsCount} hashtags", style = MaterialTheme.typography.bodySmall)
                Text("• ${preview.songOverridesCount} track ratings/favorites/edits", style = MaterialTheme.typography.bodySmall)
                Text("• ${preview.songLyricsCount} lyrics associations", style = MaterialTheme.typography.bodySmall)
                Text("• ${preview.journalEntriesCount} music journal entries", style = MaterialTheme.typography.bodySmall)
                Text("• ${preview.listeningSessionsCount} listening sessions", style = MaterialTheme.typography.bodySmall)
                Text("• ${preview.savedQueuesCount} saved queues", style = MaterialTheme.typography.bodySmall)
                Text("• ${preview.customThemesCount} custom themes", style = MaterialTheme.typography.bodySmall)
                Spacer(modifier = Modifier.height(6.dp))
                Text("Restore Mode", style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedMode = RestoreMode.MERGE },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = selectedMode == RestoreMode.MERGE,
                        onClick = { selectedMode = RestoreMode.MERGE }
                    )
                    Column {
                        Text("Merge (Recommended)", style = MaterialTheme.typography.bodyMedium)
                        Text("Keep existing data & add missing records", style = MaterialTheme.typography.bodySmall, color = tokens.mutedText)
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedMode = RestoreMode.REPLACE },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = selectedMode == RestoreMode.REPLACE,
                        onClick = { selectedMode = RestoreMode.REPLACE }
                    )
                    Column {
                        Text("Replace Collections", style = MaterialTheme.typography.bodyMedium)
                        Text("Clear playlists, tags, genres, lyrics, journals & history first", style = MaterialTheme.typography.bodySmall, color = tokens.mutedText)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedMode) },
                modifier = Modifier.testTag("confirm_restore_backup_button")
            ) {
                Text("Restore Now")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun HistoryRepairPreviewDialog(
    preview: LegacyHistoryRepairPreview,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Repair Listening History") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Merges consecutive listening sessions for the same song that were split by seeking during playback.",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.mutedText
                )
                Text(
                    "• ${preview.splitChainsFound} split play chains detected (${preview.sessionsToDeleteCount} duplicate rows removed)",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "• Affected plays recomputed: ${preview.affectedPlaysCount}",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "• Total sessions: ${preview.totalSessionsBefore} → ${preview.totalSessionsAfter}",
                    style = MaterialTheme.typography.labelLarge,
                    color = tokens.primary
                )
                Text(
                    "A full local v4 JSON safety backup will be created and verified automatically before any sessions are modified.",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.mutedText
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                modifier = Modifier.testTag("confirm_repair_history_button")
            ) {
                Text("Back Up & Repair")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = tokens.mutedText)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun CatalogueExportDialog(
    onDismiss: () -> Unit,
    onSaveToDevice: (CatalogueExportFormat, CatalogueTxtSortOrder) -> Unit,
    onShareFile: (CatalogueExportFormat, CatalogueTxtSortOrder) -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    var selectedFormat by remember { mutableStateOf(CatalogueExportFormat.CSV) }
    var selectedSortOrder by remember { mutableStateOf(CatalogueTxtSortOrder.ARTIST) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Export Music Catalogue") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Exports every song indexed in your local library with normalized artist credits, genres, tags, duration, ratings & file info. Does not export audio files or listening history.",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.mutedText
                )
                Text("Format", style = MaterialTheme.typography.labelLarge, color = tokens.primary)
                CatalogueExportFormat.entries.forEach { format ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedFormat = format }
                            .padding(vertical = 2.dp)
                            .testTag("catalogue_format_${format.extension}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedFormat == format,
                            onClick = { selectedFormat = format }
                        )
                        Column {
                            Text(format.label, style = MaterialTheme.typography.bodyMedium)
                            val desc = when (format) {
                                CatalogueExportFormat.CSV -> "UTF-8 spreadsheet, one row per song"
                                CatalogueExportFormat.JSON -> "Structured schema preserving artist/genre/tag arrays"
                                CatalogueExportFormat.TXT -> "Clean human-readable list"
                            }
                            Text(desc, style = MaterialTheme.typography.bodySmall, color = tokens.mutedText)
                        }
                    }
                }
                if (selectedFormat == CatalogueExportFormat.TXT) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Text Sort Order", style = MaterialTheme.typography.labelLarge, color = tokens.primary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CatalogueTxtSortOrder.entries.forEach { order ->
                            FilterChip(
                                selected = selectedSortOrder == order,
                                onClick = { selectedSortOrder = order },
                                label = {
                                    Text(
                                        if (order == CatalogueTxtSortOrder.ARTIST) "By Artist" else "By Title"
                                    )
                                },
                                modifier = Modifier.testTag("catalogue_sort_${order.name.lowercase()}")
                            )
                        }
                    }
                }
                Text(
                    "Disc number, bitrate, and sample rate are not indexed locally and are left blank/null.",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.mutedText
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onShareFile(selectedFormat, selectedSortOrder) },
                    modifier = Modifier.testTag("catalogue_share_button")
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Share")
                }
                Button(
                    onClick = { onSaveToDevice(selectedFormat, selectedSortOrder) },
                    modifier = Modifier.testTag("catalogue_save_button")
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Save")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun CatalogueExportSummaryDialog(
    summary: CatalogueExportSummary,
    onDismiss: () -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    val dateLabel = remember(summary.exportedAtEpochMs) {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
            .format(Date(summary.exportedAtEpochMs))
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (summary.isShared) "Catalogue Ready to Share" else "Catalogue Exported")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Format: ${summary.format.label}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.primary
                )
                Text(
                    "Songs exported: ${summary.totalSongs} (${summary.availableSongs} available" +
                        if (summary.unavailableSongs > 0) ", ${summary.unavailableSongs} unavailable)" else ")",
                    style = MaterialTheme.typography.bodySmall
                )
                Text("Unique artists: ${summary.uniqueArtists}", style = MaterialTheme.typography.bodySmall)
                Text("Unique albums: ${summary.uniqueAlbums}", style = MaterialTheme.typography.bodySmall)
                Text("Unique genres: ${summary.uniqueGenres}", style = MaterialTheme.typography.bodySmall)
                Text(
                    "Songs with incomplete metadata: ${summary.incompleteMetadataCount}",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (summary.incompleteMetadataCount > 0) tokens.mutedText else tokens.onSurface
                )
                Text(
                    "File size: ${FormatUtils.formatFileSize(summary.bytesWritten)}",
                    style = MaterialTheme.typography.bodySmall
                )
                Text(
                    "Destination: ${summary.destinationLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.mutedText
                )
                Text(
                    "Completed: $dateLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = tokens.mutedText
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier.testTag("catalogue_summary_ok_button")
            ) {
                Text("Done")
            }
        }
    )
}
