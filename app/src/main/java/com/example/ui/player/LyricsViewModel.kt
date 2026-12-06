package com.example.ui.player

import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AppContainer
import com.example.data.lyrics.LyricLine
import com.example.data.lyrics.LyricsParser
import com.example.data.model.Song
import com.example.data.repository.ResolvedLyrics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class LyricsUiState(
    val song: Song? = null,
    val resolved: ResolvedLyrics? = null,
    val statusMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class LyricsViewModel(private val container: AppContainer) : ViewModel() {

    private val explicitSongId = MutableStateFlow<Long?>(null)
    private val statusMessage = MutableStateFlow<String?>(null)

    private val currentPlaybackSongFlow = container.playbackController.uiState
        .map { it.currentSong }
        .distinctUntilChanged()

    private val activeSongFlow = combine(
        explicitSongId,
        currentPlaybackSongFlow,
        container.musicRepository.observeAllSongs()
    ) { targetId, currentPlaybackSong, allSongs ->
        if (targetId != null && targetId > 0L) {
            allSongs.firstOrNull { it.id == targetId } ?: currentPlaybackSong
        } else {
            currentPlaybackSong
        }
    }.distinctUntilChanged().flowOn(Dispatchers.Default)

    val uiState: StateFlow<LyricsUiState> = activeSongFlow
        .flatMapLatest { song ->
            if (song == null) {
                flowOf(LyricsUiState(song = null, resolved = null, statusMessage = statusMessage.value))
            } else {
                combine(
                    container.lyricsRepository.observeResolvedLyrics(song),
                    statusMessage
                ) { resolved, msg ->
                    LyricsUiState(song = song, resolved = resolved, statusMessage = msg)
                }
            }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = LyricsUiState()
        )

    fun bindSongId(songId: Long) {
        explicitSongId.value = if (songId > 0L) songId else null
    }

    fun attachExternalFile(songId: Long, uri: Uri) {
        viewModelScope.launch {
            val res = container.lyricsRepository.associateExternalFile(songId, uri)
            statusMessage.value = if (res != null && res.hasLyrics) {
                "Associated external lyrics (${res.associatedFileName ?: "file"})."
            } else {
                "Could not read lyrics from the selected file."
            }
        }
    }

    fun unlinkExternalOrEditedLyrics(songId: Long) {
        viewModelScope.launch {
            container.lyricsRepository.unlinkExternalOrUserLyrics(songId)
            statusMessage.value = "Unlinked manual/external lyrics."
        }
    }

    fun saveManualLyrics(
        songId: Long,
        lines: List<LyricLine>,
        isSynchronized: Boolean,
        offsetMs: Long = 0L
    ) {
        viewModelScope.launch {
            val raw = if (isSynchronized) {
                LyricsParser.toLrcString(lines)
            } else {
                LyricsParser.toPlainText(lines)
            }
            container.lyricsRepository.saveManualLyrics(
                songId = songId,
                rawText = raw,
                isSynchronized = isSynchronized,
                offsetMs = offsetMs
            )
            statusMessage.value = "Lyrics saved locally."
        }
    }

    fun saveRawLyricsText(songId: Long, rawText: String, offsetMs: Long = 0L) {
        viewModelScope.launch {
            val parsed = LyricsParser.parse(rawText)
            container.lyricsRepository.saveManualLyrics(
                songId = songId,
                rawText = rawText,
                isSynchronized = parsed.isSynchronized,
                offsetMs = offsetMs
            )
            statusMessage.value = "Lyrics saved locally."
        }
    }

    fun adjustOffset(songId: Long, newOffsetMs: Long) {
        viewModelScope.launch {
            container.lyricsRepository.updateOffset(songId, newOffsetMs)
        }
    }

    fun exportLrc(uri: Uri, lines: List<LyricLine>, song: Song) {
        viewModelScope.launch {
            try {
                val header = buildString {
                    appendLine("[ti:${song.title}]")
                    appendLine("[ar:${song.artist}]")
                    appendLine("[al:${song.album}]")
                }
                val body = if (lines.any { it.timeMs != null }) {
                    LyricsParser.toLrcString(lines)
                } else {
                    LyricsParser.toPlainText(lines)
                }
                container.lyricsRepository.exportLyricsToUri(uri, header + body + "\n")
                statusMessage.value = "Exported lyrics file."
            } catch (e: Exception) {
                statusMessage.value = "Export failed: ${e.message}"
            }
        }
    }

    fun clearStatusMessage() {
        statusMessage.value = null
    }
}
