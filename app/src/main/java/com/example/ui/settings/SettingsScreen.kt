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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.ThemedCard
import com.example.ui.theme.LocalPersonalThemeTokens

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    hasAudioPermission: Boolean,
    onRequestPermission: () -> Unit,
    onOpenThemeStudio: () -> Unit,
    onOpenGenreManager: () -> Unit,
    onOpenTagManager: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val tokens = LocalPersonalThemeTokens.current
    val context = LocalContext.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background),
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
                Text("Offline Backup & Restore", style = MaterialTheme.typography.titleMedium, color = tokens.primary)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Export or restore your playlists, hashtags, listening history, and custom themes as a local JSON file.",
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
