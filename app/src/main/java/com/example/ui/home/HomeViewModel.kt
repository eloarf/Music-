package com.example.ui.home

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.analytics.DiscoveryEngine
import com.example.core.AppContainer
import com.example.data.database.entity.JournalEntryEntity
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.TagEntity
import com.example.data.model.HomeSections
import com.example.data.model.ListeningStatsSummary
import com.example.data.model.PlaylistModel
import com.example.data.model.Song
import com.example.data.model.UserSettings
import com.example.data.scanner.ScanSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val recentSongs: List<Song> = emptyList(),
    val continueListeningSong: Song? = null,
    val recentlyPlayedSongs: List<Song> = emptyList(),
    val favoriteSongs: List<Song> = emptyList(),
    val rediscoverSongs: List<Song> = emptyList(),
    val myPlaylists: List<PlaylistModel> = emptyList(),
    val recentJournalEntries: List<JournalEntryEntity> = emptyList(),
    val allAvailableSongs: List<Song> = emptyList(),
    val smartPlaylists: List<PlaylistModel> = emptyList(),
    val tags: List<TagEntity> = emptyList(),
    val recentSessions: List<ListeningSessionEntity> = emptyList(),
    val todayListenedMs: Long = 0L,
    val streakDays: Int = 0,
    val sectionOrder: List<String> = HomeSections.DEFAULT_ORDER,
    val hiddenSections: Set<String> = emptySet(),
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
        container.database.listeningDao().observeAllSessions(),
        container.journalRepository.allEntries,
        container.settingsRepository.userSettings,
        isScanning,
        scanMessage
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val available = values[0] as List<Song>
        @Suppress("UNCHECKED_CAST")
        val playlists = values[1] as List<PlaylistModel>
        @Suppress("UNCHECKED_CAST")
        val tags = values[2] as List<TagEntity>
        val todayStats = values[3] as ListeningStatsSummary
        val allStats = values[4] as ListeningStatsSummary
        @Suppress("UNCHECKED_CAST")
        val allSessions = values[5] as List<ListeningSessionEntity>
        @Suppress("UNCHECKED_CAST")
        val journalEntries = values[6] as List<JournalEntryEntity>
        val settings = values[7] as UserSettings
        val scanning = values[8] as Boolean
        val msg = values[9] as String?

        val songsById = available.associateBy { it.id }
        val recentPlayed = allSessions
            .mapNotNull { s -> s.songId?.let { songsById[it] } }
            .distinctBy { it.id }
            .take(10)
        val continueSong = recentPlayed.firstOrNull()
        val favorites = available
            .filter { it.isFavorite || it.rating >= 4 }
            .sortedWith(compareByDescending<Song> { it.isFavorite }.thenByDescending { it.rating })
            .take(12)
        val discovery = DiscoveryEngine.buildDiscoverySnapshot(
            songs = available,
            sessions = allSessions
        )

        HomeUiState(
            recentSongs = available.sortedByDescending { it.dateAdded }.take(10),
            continueListeningSong = continueSong,
            recentlyPlayedSongs = recentPlayed,
            favoriteSongs = favorites,
            rediscoverSongs = discovery.rediscover.take(10),
            myPlaylists = playlists.take(8),
            recentJournalEntries = journalEntries.take(5),
            allAvailableSongs = available,
            smartPlaylists = playlists.filter { it.isSmart }.take(6),
            tags = tags,
            recentSessions = allStats.recentSessions.take(6),
            todayListenedMs = todayStats.totalListenedMs,
            streakDays = allStats.currentStreakDays,
            sectionOrder = settings.homeSectionsOrder,
            hiddenSections = settings.hiddenHomeSections,
            isScanning = scanning,
            scanMessage = msg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HomeUiState()
    )

    fun updateHomeDashboard(order: List<String>, hidden: Set<String>) {
        viewModelScope.launch {
            container.settingsRepository.updateSettings {
                it.copy(
                    homeSectionsOrder = order,
                    hiddenHomeSections = hidden
                )
            }
        }
    }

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
