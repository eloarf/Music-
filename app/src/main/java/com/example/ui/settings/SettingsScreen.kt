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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.backup.BackupPreview
import com.example.backup.RestoreMode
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
    onOpenJournal: () -> Unit = {},
    onOpenDiscovery: () -> Unit = {},
    onOpenDuplicates: () -> Unit = {},
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val tokens = LocalPersonalThemeTokens.current
    val context = LocalContext.current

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
                    title = "Show unavailable tracks",
                    subtitle = "Display tracks whose files were moved or deleted",
                    checked = state.settings.showUnavailableTracks,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(showUnavailableTracks = v) } }
                )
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
            }
        }

        // Backup & Restore
        item {
            ThemedCard {
                Text("Offline Backup & Restore (v3)", style = MaterialTheme.typography.titleMedium, color = tokens.primary)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Export or restore playlists, smart rules, ratings, favorites, lyrics, journal entries, genres, hashtags, history, themes & settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.mutedText
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onExportBackup,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("export_backup_button"),
                        shape = tokens.pillShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.primary,
                            contentColor = tokens.onPrimary
                        )
                    ) {
                        Icon(Icons.Default.Backup, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export")
                    }
                    OutlinedButton(
                        onClick = onImportBackup,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("import_backup_button"),
                        shape = tokens.pillShape
                    ) {
                        Icon(Icons.Default.Restore, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Restore")
                    }
                }
            }
        }
    }

    state.pendingBackupPreview?.let { preview ->
        BackupRestorePreviewDialog(
            preview = preview,
            onConfirm = { mode -> viewModel.confirmBackupRestore(mode) },
            onDismiss = { viewModel.cancelBackupRestore() }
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
