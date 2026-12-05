package com.example.ui.home

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AppContainer
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.TagEntity
import com.example.data.model.PlaylistModel
import com.example.data.model.Song
import com.example.data.scanner.ScanSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val recentSongs: List<Song> = emptyList(),
    val allAvailableSongs: List<Song> = emptyList(),
    val smartPlaylists: List<PlaylistModel> = emptyList(),
    val tags: List<TagEntity> = emptyList(),
    val recentSessions: List<ListeningSessionEntity> = emptyList(),
    val todayListenedMs: Long = 0L,
    val streakDays: Int = 0,
    val isScanning: Boolean = false,
    val scanMessage: String? = null
)

class HomeViewModel(private val container: AppContainer) : ViewModel() {

    private val isScanning = MutableStateFlow(false)
    private val scanMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<HomeUiState> = combine(
        container.musicRepository.observeAvailableSongs(),
        container.playlistRepository.observePlaylistsWithCounts(),
        container.tagRepository.allTags,
        container.analyticsRepository.observeStats(daysWindow = 1),
        container.analyticsRepository.observeStats(daysWindow = null),
        isScanning,
        scanMessage
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val available = values[0] as List<Song>
        @Suppress("UNCHECKED_CAST")
        val playlists = values[1] as List<PlaylistModel>
        @Suppress("UNCHECKED_CAST")
        val tags = values[2] as List<TagEntity>
        val todayStats = values[3] as com.example.data.model.ListeningStatsSummary
        val allStats = values[4] as com.example.data.model.ListeningStatsSummary
        val scanning = values[5] as Boolean
        val msg = values[6] as String?

        HomeUiState(
            recentSongs = available.sortedByDescending { it.dateAdded }.take(10),
            allAvailableSongs = available,
            smartPlaylists = playlists.filter { it.isSmart }.take(6),
            tags = tags,
            recentSessions = allStats.recentSessions.take(6),
            todayListenedMs = todayStats.totalListenedMs,
            streakDays = allStats.currentStreakDays,
            isScanning = scanning,
            scanMessage = msg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HomeUiState()
    )

    fun scanMediaStore() {
        if (isScanning.value) return
        viewModelScope.launch {
            isScanning.value = true
            try {
                val settings = container.settingsRepository.getSettingsOnce()
                val result: ScanSummary = container.scanner.scanMediaStore(settings.minScanDurationSec)
                scanMessage.value = "Scan complete: ${result.totalAvailableCount} tracks ready (${result.addedCount} added)."
            } catch (e: Exception) {
                scanMessage.value = "Scan error: ${e.message ?: "Unable to read audio files"}"
            } finally {
                isScanning.value = false
            }
        }
    }

    fun importFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            isScanning.value = true
            try {
                val result = container.scanner.importSafFiles(uris)
                scanMessage.value = "Imported ${result.addedCount} new file(s)."
            } catch (e: Exception) {
                scanMessage.value = "Import failed: ${e.message}"
            } finally {
                isScanning.value = false
            }
        }
    }

    fun importFolder(treeUri: Uri) {
        viewModelScope.launch {
            isScanning.value = true
            try {
                val result = container.scanner.importSafFolder(treeUri)
                scanMessage.value = "Folder scan complete: ${result.addedCount} added."
            } catch (e: Exception) {
                scanMessage.value = "Folder import failed: ${e.message}"
            } finally {
                isScanning.value = false
            }
        }
    }

    fun playAllShuffled() {
        val songs = uiState.value.allAvailableSongs
        if (songs.isEmpty()) return
        container.playbackController.playSongs(songs.shuffled(), 0, "HOME_SHUFFLE")
    }

    fun playTagMix(tagName: String) {
        val matched = uiState.value.allAvailableSongs.filter { song ->
            song.tags.any { it.name.equals(tagName, ignoreCase = true) }
        }
        if (matched.isNotEmpty()) {
            container.playbackController.playSongs(matched, 0, "TAG:#$tagName")
        }
    }

    fun clearScanMessage() {
        scanMessage.value = null
    }
}
