package com.example.ui.library

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.analytics.DuplicateGroup
import com.example.analytics.DuplicateMatchKind
import com.example.core.FormatUtils
import com.example.data.model.Song
import com.example.ui.components.ArtworkImage
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ThemedCard
import com.example.ui.theme.LocalPersonalThemeTokens

@Composable
fun DuplicatesScreen(
    viewModel: LibraryViewModel,
    onBack: () -> Unit,
    onPlaySong: (Song) -> Unit
) {
    val report by viewModel.duplicateReport.collectAsStateWithLifecycle()
    val tokens = LocalPersonalThemeTokens.current
    var removeCandidate by remember { mutableStateOf<Song?>(null) }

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
                modifier = Modifier.testTag("duplicates_back_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = tokens.onBackground)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Duplicate & Version Inspector",
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.onBackground
                )
                Text(
                    text = "SHA-256 content matches & alternate editions (manual confirmation required)",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.mutedText
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = tokens.screenPadding,
                end = tokens.screenPadding,
                top = 8.dp,
                bottom = 110.dp
            ),
            verticalArrangement = Arrangement.spacedBy(tokens.itemSpacing)
        ) {
            if (report.exactAndLikelyDuplicates.isEmpty() && report.alternateVersions.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "No duplicate files detected",
                        subtitle = "Every scanned track has unique content or title/artist metadata."
                    )
                }
            }

            if (report.exactAndLikelyDuplicates.isNotEmpty()) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, tint = tokens.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Duplicate Candidates (${report.exactAndLikelyDuplicates.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.primary
                        )
                    }
                }
                items(report.exactAndLikelyDuplicates, key = { it.groupKey }) { group ->
                    DuplicateGroupCard(
                        group = group,
                        onPlaySong = onPlaySong,
                        onRequestRemove = { removeCandidate = it }
                    )
                }
            }

            if (report.alternateVersions.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = tokens.accent)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Alternate Versions / Remasters (${report.alternateVersions.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.accent
                        )
                    }
                    Text(
                        text = "Detected distinct editions (Live, Remaster, Acoustic, Deluxe, Remix) — kept separate from true duplicates.",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.mutedText
                    )
                }
                items(report.alternateVersions, key = { it.groupKey }) { group ->
                    DuplicateGroupCard(
                        group = group,
                        onPlaySong = onPlaySong,
                        onRequestRemove = { removeCandidate = it }
                    )
                }
            }
        }
    }

    removeCandidate?.let { song ->
        AlertDialog(
            onDismissRequest = { removeCandidate = null },
            title = { Text("Remove Duplicate Entry?") },
            text = {
                Text(
                    "Remove '${song.title}' (${song.audioFormat}, ${FormatUtils.formatFileSize(song.fileSizeBytes)}) from the Personal Music library?\n\nYour original audio file on device storage will NOT be deleted, and listening history stays intact."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteSongFromLibrary(song.id)
                        removeCandidate = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Remove Entry")
                }
            },
            dismissButton = {
                TextButton(onClick = { removeCandidate = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun DuplicateGroupCard(
    group: DuplicateGroup,
    onPlaySong: (Song) -> Unit,
    onRequestRemove: (Song) -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    val badgeColor = when (group.matchKind) {
        DuplicateMatchKind.EXACT_HASH -> MaterialTheme.colorScheme.error
        DuplicateMatchKind.TITLE_ARTIST -> tokens.primary
        DuplicateMatchKind.ALTERNATE_VERSION -> tokens.accent
    }
    ThemedCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(group.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(group.subtitle, style = MaterialTheme.typography.bodySmall, color = tokens.mutedText)
                }
                Surface(
                    shape = tokens.pillShape,
                    color = badgeColor.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = group.matchKind.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            HorizontalDivider()
            group.songs.forEach { song ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ArtworkImage(artworkPath = song.artworkPath, title = song.title, size = 38.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${song.fileName} (${song.audioFormat})",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${FormatUtils.formatFileSize(song.fileSizeBytes)} · ${FormatUtils.formatDuration(song.durationMs)} · ${song.sourceType}",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.mutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        song.contentHash?.let { hash ->
                            Text(
                                text = "SHA-256: ${hash.take(12)}…",
                                style = MaterialTheme.typography.labelSmall,
                                color = tokens.mutedText
                            )
                        }
                    }
                    IconButton(onClick = { onPlaySong(song) }) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Play ${song.fileName}", tint = tokens.primary)
                    }
                    IconButton(onClick = { onRequestRemove(song) }) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = "Remove ${song.fileName} from library",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}
