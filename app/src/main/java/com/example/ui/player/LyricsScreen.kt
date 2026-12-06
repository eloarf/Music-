package com.example.ui.player

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.FormatUtils
import com.example.data.database.entity.SongLyricsEntity
import com.example.data.lyrics.LyricLine
import com.example.data.lyrics.LyricsParser
import com.example.playback.PlaybackProgress
import com.example.playback.PlaybackUiState
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ThemedCard
import com.example.ui.theme.LocalPersonalThemeTokens
import kotlinx.coroutines.flow.StateFlow

private enum class LyricsEditorTab(val label: String) {
    TEXT("Edit Text"),
    SYNC("Sync Timestamps"),
    PREVIEW("Live Preview")
}

@Composable
fun LyricsScreen(
    songId: Long,
    viewModel: LyricsViewModel,
    playbackState: PlaybackUiState,
    progressFlow: StateFlow<PlaybackProgress>,
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit
) {
    LaunchedEffect(songId) {
        viewModel.bindSongId(songId)
    }

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val tokens = LocalPersonalThemeTokens.current
    val song = state.song
    val resolved = state.resolved

    var isEditMode by remember { mutableStateOf(false) }
    BackHandler(enabled = isEditMode) {
        isEditMode = false
    }
    var editorTab by remember { mutableStateOf(LyricsEditorTab.TEXT) }
    var editorText by remember(song?.id) { mutableStateOf("") }
    var syncLines by remember(song?.id) { mutableStateOf<List<LyricLine>>(emptyList()) }
    var syncCursorIndex by remember(song?.id) { mutableIntStateOf(0) }

    val attachFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            if (uri != null && song != null) {
                viewModel.attachExternalFile(song.id, uri)
            }
        }
    )

    val exportLrcLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
        onResult = { uri ->
            if (uri != null && song != null) {
                val linesToExport = if (isEditMode && syncLines.isNotEmpty()) {
                    syncLines
                } else {
                    resolved?.parsed?.lines.orEmpty()
                }
                viewModel.exportLrc(uri, linesToExport, song)
            }
        }
    )

    fun enterEditMode(startTab: LyricsEditorTab = LyricsEditorTab.TEXT) {
        val existingLines = resolved?.parsed?.lines.orEmpty()
        val raw = if (resolved?.isSynchronized == true) {
            LyricsParser.toLrcString(existingLines)
        } else {
            resolved?.parsed?.rawText.orEmpty()
        }
        editorText = raw
        syncLines = existingLines.ifEmpty { listOf(LyricLine(null, "")) }
        syncCursorIndex = 0
        editorTab = startTab
        isEditMode = true
    }

    val effectiveLines = if (isEditMode && editorTab == LyricsEditorTab.PREVIEW) {
        syncLines
    } else {
        resolved?.parsed?.lines.orEmpty()
    }
    val effectiveSynced = if (isEditMode && editorTab == LyricsEditorTab.PREVIEW) {
        syncLines.any { it.timeMs != null }
    } else {
        resolved?.isSynchronized == true
    }
    val offsetMs = resolved?.offsetMs ?: 0L
    val isTrackingCurrentPlayback = song != null && playbackState.currentSong?.id == song.id

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    if (isEditMode) isEditMode = false else onBack()
                },
                modifier = Modifier.testTag("lyrics_back_btn")
            ) {
                Icon(
                    imageVector = if (isEditMode) Icons.Default.Close else Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = if (isEditMode) "Close editor" else "Back",
                    tint = tokens.onBackground
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song?.title ?: "Lyrics",
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = song?.let { "${it.artist} · ${sourceLabel(resolved?.sourceType, resolved?.associatedFileName)}" }
                        ?: "No active track",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (song != null && !isEditMode) {
                IconButton(
                    onClick = { enterEditMode(LyricsEditorTab.TEXT) },
                    modifier = Modifier.testTag("lyrics_edit_btn")
                ) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit lyrics", tint = tokens.primary)
                }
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
                        "OK",
                        style = MaterialTheme.typography.labelLarge,
                        color = tokens.primary,
                        modifier = Modifier
                            .clickable { viewModel.clearStatusMessage() }
                            .padding(6.dp)
                    )
                }
            }
        }

        if (song == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(tokens.screenPadding),
                contentAlignment = Alignment.Center
            ) {
                EmptyStateCard(
                    title = "No track selected",
                    subtitle = "Play any local track to view or attach local .lrc / .txt lyrics."
                )
            }
            return@Column
        }

        // Action Bar (Reader Mode)
        if (!isEditMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = tokens.screenPadding, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = false,
                    onClick = { attachFileLauncher.launch(arrayOf("text/*", "application/octet-stream", "*/*")) },
                    leadingIcon = { Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = {
                        Text(if (resolved?.sourceType == SongLyricsEntity.SOURCE_USER_FILE) "Replace File" else "Attach .lrc / .txt")
                    },
                    modifier = Modifier.testTag("lyrics_attach_file_btn")
                )
                if (resolved?.isUserControlled == true) {
                    FilterChip(
                        selected = false,
                        onClick = { viewModel.unlinkExternalOrEditedLyrics(song.id) },
                        leadingIcon = { Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Unlink") },
                        modifier = Modifier.testTag("lyrics_unlink_btn")
                    )
                }
                FilterChip(
                    selected = false,
                    onClick = { enterEditMode(LyricsEditorTab.SYNC) },
                    leadingIcon = { Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Sync & Timestamps") },
                    modifier = Modifier.testTag("lyrics_sync_editor_btn")
                )
                if (resolved?.hasLyrics == true) {
                    FilterChip(
                        selected = false,
                        onClick = {
                            val base = song.fileName.substringBeforeLast('.').ifBlank { song.title }
                            exportLrcLauncher.launch("$base.lrc")
                        },
                        leadingIcon = { Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Export .lrc") },
                        modifier = Modifier.testTag("lyrics_export_lrc_btn")
                    )
                }
            }

            if (resolved?.hasLyrics != true) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(tokens.screenPadding),
                    contentAlignment = Alignment.Center
                ) {
                    ThemedCard {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lyrics,
                                contentDescription = null,
                                tint = tokens.primary,
                                modifier = Modifier.size(44.dp)
                            )
                            Text("No local lyrics found", style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = "Personal Music stays 100% offline. Place a matching '${song.fileName.substringBeforeLast('.')}.lrc' file in the song's folder, attach a downloaded file, or write & sync lyrics manually.",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.mutedText
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { attachFileLauncher.launch(arrayOf("text/*", "*/*")) },
                                    shape = tokens.pillShape,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Browse File")
                                }
                                Button(
                                    onClick = { enterEditMode(LyricsEditorTab.TEXT) },
                                    shape = tokens.pillShape,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Write Lyrics")
                                }
                            }
                        }
                    }
                }
            } else if (effectiveSynced) {
                SyncedLyricsReaderSection(
                    lines = effectiveLines,
                    offsetMs = offsetMs,
                    isTrackingCurrentPlayback = isTrackingCurrentPlayback,
                    isPlaying = playbackState.isPlaying,
                    progressFlow = progressFlow,
                    onSeekTo = onSeekTo,
                    onTogglePlayPause = onTogglePlayPause,
                    onAdjustOffset = { newOffset -> viewModel.adjustOffset(song.id, newOffset) },
                    modifier = Modifier.weight(1f)
                )
            } else {
                // Plain / Unsynchronized Lyrics View (clean editorial layout, NO fake sync)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = tokens.screenPadding, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = tokens.pillShape,
                        color = tokens.surfaceVariant
                    ) {
                        Text(
                            text = "Plain Lyrics (Unsynchronized) · Tap 'Sync & Timestamps' above to add timing",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.mutedText,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    effectiveLines.forEach { line ->
                        Text(
                            text = line.text,
                            style = MaterialTheme.typography.bodyLarge.copy(
                                lineHeight = MaterialTheme.typography.bodyLarge.lineHeight * 1.15f
                            ),
                            color = tokens.onBackground
                        )
                    }
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        } else {
            // Manual Lyrics & Timestamp Editor Mode
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = tokens.screenPadding, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LyricsEditorTab.entries.forEach { tab ->
                    FilterChip(
                        selected = editorTab == tab,
                        onClick = {
                            if (editorTab == LyricsEditorTab.TEXT && tab != LyricsEditorTab.TEXT) {
                                val parsed = LyricsParser.parse(editorText)
                                syncLines = parsed.lines.ifEmpty { listOf(LyricLine(null, "")) }
                            } else if (editorTab == LyricsEditorTab.SYNC && tab == LyricsEditorTab.TEXT) {
                                editorText = if (syncLines.any { it.timeMs != null }) {
                                    LyricsParser.toLrcString(syncLines)
                                } else {
                                    LyricsParser.toPlainText(syncLines)
                                }
                            }
                            editorTab = tab
                        },
                        leadingIcon = if (tab == LyricsEditorTab.PREVIEW) {
                            { Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        label = { Text(tab.label) },
                        modifier = Modifier.testTag("lyrics_editor_tab_${tab.name.lowercase()}")
                    )
                }
            }

            when (editorTab) {
                LyricsEditorTab.TEXT -> {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = tokens.screenPadding),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "Paste or edit plain lyrics or LRC lines ([mm:ss.xx] text). Original audio files are never modified.",
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.mutedText
                        )
                        OutlinedTextField(
                            value = editorText,
                            onValueChange = { editorText = it },
                            label = { Text("Lyrics content") },
                            placeholder = { Text("Line 1\nLine 2\nor [00:12.50] Synchronized line") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .testTag("lyrics_text_editor_input")
                        )
                    }
                }

                LyricsEditorTab.SYNC -> {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = tokens.screenPadding),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Mini Playback & Global Shift Controls (isolated progress collection)
                        LyricsSyncControlsCard(
                            isTrackingCurrentPlayback = isTrackingCurrentPlayback,
                            isPlaying = playbackState.isPlaying,
                            progressFlow = progressFlow,
                            syncCursorIndex = syncCursorIndex,
                            lineCount = syncLines.size,
                            onSeekTo = onSeekTo,
                            onTogglePlayPause = onTogglePlayPause,
                            onStampCurrentLine = { stampMs ->
                                val idx = syncCursorIndex.coerceIn(0, (syncLines.size - 1).coerceAtLeast(0))
                                syncLines = syncLines.mapIndexed { i, line ->
                                    if (i == idx) line.copy(timeMs = stampMs) else line
                                }
                                if (idx + 1 < syncLines.size) {
                                    syncCursorIndex = idx + 1
                                }
                            },
                            onShiftAll = { deltaMs ->
                                syncLines = LyricsParser.shiftAllTimestamps(syncLines, deltaMs)
                            }
                        )

                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            itemsIndexed(
                                items = syncLines,
                                key = { idx, line -> "${idx}_${line.text.hashCode()}" },
                                contentType = { _, _ -> "sync_edit_line" }
                            ) { idx, line ->
                                val isCursor = idx == syncCursorIndex
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(tokens.cardShape)
                                        .background(if (isCursor) tokens.primary.copy(alpha = 0.14f) else tokens.surface)
                                        .border(
                                            width = if (isCursor) 1.5.dp else 1.dp,
                                            color = if (isCursor) tokens.primary else tokens.mutedText.copy(alpha = 0.2f),
                                            shape = tokens.cardShape
                                        )
                                        .clickable { syncCursorIndex = idx }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = line.timeMs?.let { FormatUtils.formatDuration(it) } ?: "--:--",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (line.timeMs != null) tokens.primary else tokens.mutedText,
                                        modifier = Modifier.width(46.dp)
                                    )
                                    Text(
                                        text = line.text.ifBlank { "(blank line)" },
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = {
                                            val cur = line.timeMs ?: 0L
                                            syncLines = syncLines.mapIndexed { i, l ->
                                                if (i == idx) l.copy(timeMs = (cur - 100L).coerceAtLeast(0L)) else l
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 6.dp)
                                    ) { Text("-0.1") }
                                    TextButton(
                                        onClick = {
                                            val cur = line.timeMs ?: 0L
                                            syncLines = syncLines.mapIndexed { i, l ->
                                                if (i == idx) l.copy(timeMs = cur + 100L) else l
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 6.dp)
                                    ) { Text("+0.1") }
                                }
                            }
                        }
                    }
                }

                LyricsEditorTab.PREVIEW -> {
                    LyricsSyncPreviewSection(
                        lines = syncLines,
                        offsetMs = offsetMs,
                        isTrackingCurrentPlayback = isTrackingCurrentPlayback,
                        progressFlow = progressFlow,
                        onSeekTo = onSeekTo,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                }
            }

            // Bottom Save / Export Bar in Editor
            Surface(color = tokens.surface, tonalElevation = 3.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = tokens.screenPadding, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (editorTab == LyricsEditorTab.TEXT) {
                                syncLines = LyricsParser.parse(editorText).lines
                            }
                            val base = song.fileName.substringBeforeLast('.').ifBlank { song.title }
                            exportLrcLauncher.launch("$base.lrc")
                        },
                        shape = tokens.pillShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export .lrc")
                    }
                    Button(
                        onClick = {
                            if (editorTab == LyricsEditorTab.TEXT) {
                                viewModel.saveRawLyricsText(song.id, editorText, offsetMs)
                            } else {
                                val hasAnyTs = syncLines.any { it.timeMs != null }
                                viewModel.saveManualLyrics(song.id, syncLines, hasAnyTs, offsetMs)
                            }
                            isEditMode = false
                        },
                        shape = tokens.pillShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = tokens.primary,
                            contentColor = tokens.onPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("lyrics_save_btn")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save Lyrics")
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncedLyricsReaderSection(
    lines: List<LyricLine>,
    offsetMs: Long,
    isTrackingCurrentPlayback: Boolean,
    isPlaying: Boolean,
    progressFlow: StateFlow<PlaybackProgress>,
    onSeekTo: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    onAdjustOffset: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalPersonalThemeTokens.current
    val listState = rememberLazyListState()
    val prog by progressFlow.collectAsStateWithLifecycle()
    val activePositionMs = if (isTrackingCurrentPlayback) prog.positionMs else -1L
    val activeLineIndex = remember(lines, activePositionMs, offsetMs) {
        if (activePositionMs >= 0L) {
            LyricsParser.findActiveLineIndex(lines, activePositionMs, offsetMs)
        } else {
            -1
        }
    }

    LaunchedEffect(activeLineIndex) {
        if (activeLineIndex >= 0 && activeLineIndex < lines.size) {
            val target = (activeLineIndex - 2).coerceAtLeast(0)
            runCatching { listState.animateScrollToItem(target) }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(
                horizontal = tokens.screenPadding,
                vertical = 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(
                items = lines,
                key = { index, line -> "${index}_${line.timeMs ?: -1L}" },
                contentType = { _, _ -> "synced_lyric_line" }
            ) { index, line ->
                val isActive = index == activeLineIndex
                val lineColor by animateColorAsState(
                    targetValue = when {
                        isActive -> tokens.primary
                        activeLineIndex >= 0 && index < activeLineIndex -> tokens.mutedText.copy(alpha = 0.72f)
                        else -> tokens.onBackground.copy(alpha = 0.85f)
                    },
                    animationSpec = tween(220),
                    label = "lyric_line_color"
                )
                val containerBg by animateColorAsState(
                    targetValue = if (isActive) tokens.primary.copy(alpha = 0.14f) else tokens.background,
                    animationSpec = tween(220),
                    label = "lyric_line_bg"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(tokens.cardShape)
                        .background(containerBg)
                        .clickable(enabled = line.timeMs != null && isTrackingCurrentPlayback) {
                            line.timeMs?.let { t ->
                                onSeekTo((t + offsetMs).coerceAtLeast(0L))
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    line.timeMs?.let { t ->
                        Text(
                            text = FormatUtils.formatDuration((t + offsetMs).coerceAtLeast(0L)),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isActive) tokens.primary else tokens.mutedText,
                            modifier = Modifier.width(48.dp)
                        )
                    }
                    Text(
                        text = line.text.ifBlank { "♪" },
                        style = if (isActive) {
                            MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        } else {
                            MaterialTheme.typography.bodyLarge
                        },
                        color = lineColor,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        Surface(
            color = tokens.surface,
            tonalElevation = 2.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = tokens.screenPadding, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TextButton(onClick = { onAdjustOffset(offsetMs - 100L) }) {
                        Text("-0.1s")
                    }
                    Text(
                        text = "Sync ${if (offsetMs >= 0) "+" else ""}${offsetMs}ms",
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.mutedText
                    )
                    TextButton(onClick = { onAdjustOffset(offsetMs + 100L) }) {
                        Text("+0.1s")
                    }
                }
                if (isTrackingCurrentPlayback) {
                    FilledIconButton(
                        onClick = onTogglePlayPause,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = tokens.primary,
                            contentColor = tokens.onPrimary
                        )
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricsSyncControlsCard(
    isTrackingCurrentPlayback: Boolean,
    isPlaying: Boolean,
    progressFlow: StateFlow<PlaybackProgress>,
    syncCursorIndex: Int,
    lineCount: Int,
    onSeekTo: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    onStampCurrentLine: (Long) -> Unit,
    onShiftAll: (Long) -> Unit
) {
    val tokens = LocalPersonalThemeTokens.current
    val prog by progressFlow.collectAsStateWithLifecycle()

    ThemedCard(containerColor = tokens.surfaceVariant) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = if (isTrackingCurrentPlayback) {
                        "Player: ${FormatUtils.formatDuration(prog.positionMs)}"
                    } else {
                        "Start playing this track to stamp live timestamps"
                    },
                    style = MaterialTheme.typography.labelLarge
                )
                Text(
                    text = "Line ${(syncCursorIndex + 1).coerceAtMost(lineCount)} of $lineCount",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.mutedText
                )
            }
            if (isTrackingCurrentPlayback) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { onSeekTo((prog.positionMs - 5_000L).coerceAtLeast(0L)) }) {
                        Icon(Icons.Default.FastRewind, contentDescription = "Back 5s")
                    }
                    FilledIconButton(
                        onClick = onTogglePlayPause,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = tokens.primary,
                            contentColor = tokens.onPrimary
                        )
                    ) {
                        Icon(
                            if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = "Play or pause"
                        )
                    }
                    IconButton(onClick = { onSeekTo(prog.positionMs + 5_000L) }) {
                        Icon(Icons.Default.FastForward, contentDescription = "Forward 5s")
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    val stampMs = if (isTrackingCurrentPlayback) prog.positionMs else 0L
                    onStampCurrentLine(stampMs)
                },
                enabled = lineCount > 0,
                shape = tokens.pillShape,
                modifier = Modifier
                    .weight(1f)
                    .testTag("lyrics_stamp_line_btn")
            ) {
                Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Stamp Current Line")
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { onShiftAll(-250L) },
                shape = tokens.pillShape,
                modifier = Modifier.weight(1f)
            ) { Text("Shift All -0.25s") }
            OutlinedButton(
                onClick = { onShiftAll(250L) },
                shape = tokens.pillShape,
                modifier = Modifier.weight(1f)
            ) { Text("Shift All +0.25s") }
        }
    }
}

@Composable
private fun LyricsSyncPreviewSection(
    lines: List<LyricLine>,
    offsetMs: Long,
    isTrackingCurrentPlayback: Boolean,
    progressFlow: StateFlow<PlaybackProgress>,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalPersonalThemeTokens.current
    val listState = rememberLazyListState()
    val prog by progressFlow.collectAsStateWithLifecycle()
    val hasSynced = lines.any { it.timeMs != null }
    val activePositionMs = if (isTrackingCurrentPlayback) prog.positionMs else -1L
    val activeLineIndex = remember(lines, activePositionMs, offsetMs, hasSynced) {
        if (hasSynced && activePositionMs >= 0L) {
            LyricsParser.findActiveLineIndex(lines, activePositionMs, offsetMs)
        } else {
            -1
        }
    }

    LaunchedEffect(activeLineIndex) {
        if (hasSynced && activeLineIndex >= 0 && activeLineIndex < lines.size) {
            val target = (activeLineIndex - 2).coerceAtLeast(0)
            runCatching { listState.animateScrollToItem(target) }
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(tokens.screenPadding),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        itemsIndexed(
            items = lines,
            key = { index, line -> "prev_${index}_${line.timeMs ?: -1L}" },
            contentType = { _, _ -> "preview_lyric_line" }
        ) { index, line ->
            val isActive = index == activeLineIndex
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(tokens.cardShape)
                    .background(if (isActive) tokens.primary.copy(alpha = 0.16f) else tokens.surface)
                    .clickable(enabled = line.timeMs != null && isTrackingCurrentPlayback) {
                        line.timeMs?.let { onSeekTo(it) }
                    }
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = line.timeMs?.let { FormatUtils.formatDuration(it) } ?: "PLAIN",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isActive) tokens.primary else tokens.mutedText,
                    modifier = Modifier.width(50.dp)
                )
                Text(
                    text = line.text.ifBlank { "♪" },
                    style = if (isActive) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                    color = if (isActive) tokens.primary else tokens.onBackground
                )
            }
        }
    }
}

private fun sourceLabel(sourceType: String?, fileName: String?): String = when (sourceType) {
    SongLyricsEntity.SOURCE_USER_FILE -> "External File (${fileName ?: "linked"})"
    SongLyricsEntity.SOURCE_USER_EDITED -> "Saved Local Edit"
    SongLyricsEntity.SOURCE_AUTO_EXTERNAL -> "Auto-detected (${fileName ?: ".lrc"})"
    SongLyricsEntity.SOURCE_EMBEDDED_SYNCED -> "Embedded Synced Lyrics"
    SongLyricsEntity.SOURCE_EMBEDDED_PLAIN -> "Embedded Plain Lyrics"
    else -> "No Lyrics"
}
