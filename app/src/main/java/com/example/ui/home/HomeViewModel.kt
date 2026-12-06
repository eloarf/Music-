package com.example.ui.home

import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.analytics.DiscoveryEngine
import com.example.core.AppContainer
import com.example.core.FormatUtils
import com.example.data.database.entity.DailyListeningSummaryEntity
import com.example.data.database.entity.JournalEntryEntity
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.TagEntity
import com.example.data.model.HomeSections
import com.example.data.model.PlaylistModel
import com.example.data.model.Song
import com.example.data.model.UserSettings
import com.example.data.repository.AnalyticsRepository
import com.example.data.scanner.ScanSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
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
        container.database.listeningDao().observeRecentSessions(100),
        container.database.listeningDao().observeSongListeningAggregates(),
        container.database.listeningDao().observeSessionsSince(FormatUtils.startOfDaysAgoMillis(7)),
        container.database.listeningDao().observeAllDailySummaries(),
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
        @Suppress("UNCHECKED_CAST")
        val recentSessions = values[3] as List<ListeningSessionEntity>
        @Suppress("UNCHECKED_CAST")
        val aggregates = values[4] as List<com.example.data.database.dao.SongListeningAggregate>
        @Suppress("UNCHECKED_CAST")
        val weekSessions = values[5] as List<ListeningSessionEntity>
        @Suppress("UNCHECKED_CAST")
        val dailySummaries = values[6] as List<DailyListeningSummaryEntity>
        @Suppress("UNCHECKED_CAST")
        val journalEntries = values[7] as List<JournalEntryEntity>
        val settings = values[8] as UserSettings
        val scanning = values[9] as Boolean
        val msg = values[10] as String?

        val songsById = available.associateBy { it.id }
        val recentPlayed = recentSessions
            .mapNotNull { s -> s.songId?.let { songsById[it] } }
            .distinctBy { it.id }
            .take(10)
        val continueSong = recentPlayed.firstOrNull()
        val favorites = available
            .filter { it.isFavorite || it.rating >= 4 }
            .sortedWith(compareByDescending<Song> { it.isFavorite }.thenByDescending { it.rating })
            .take(12)
        val discovery = DiscoveryEngine.buildDiscoverySnapshotFromAggregates(
            songs = available,
            aggregates = aggregates,
            recentWeekSessions = weekSessions
        )

        val todayKey = FormatUtils.todayDateKey()
        val todayCutoff = FormatUtils.startOfDaysAgoMillis(0)
        val todayListenedMs = dailySummaries.firstOrNull { it.date == todayKey }?.totalListenedMs
            ?: weekSessions.asSequence()
                .filter { it.sessionStart >= todayCutoff }
                .sumOf { it.actualListenedMs }
        val streakDays = AnalyticsRepository.calculateStreak(
            dailySummaries.mapTo(HashSet(dailySummaries.size)) { it.date }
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
            recentSessions = recentSessions.take(6),
            todayListenedMs = todayListenedMs,
            streakDays = streakDays,
            sectionOrder = settings.homeSectionsOrder,
            hiddenSections = settings.hiddenHomeSections,
            isScanning = scanning,
            scanMessage = msg
        )
    }.flowOn(Dispatchers.Default).stateIn(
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
        viewModelScope.launch {
            val shuffled = withContext(Dispatchers.Default) { songs.shuffled() }
            container.playbackController.playSongs(shuffled, 0, "HOME_SHUFFLE")
        }
    }

    fun playTagMix(tagName: String) {
        val songs = uiState.value.allAvailableSongs
        if (songs.isEmpty()) return
        viewModelScope.launch {
            val matched = withContext(Dispatchers.Default) {
                songs.filter { song ->
                    song.tags.any { it.name.equals(tagName, ignoreCase = true) }
                }
            }
            if (matched.isNotEmpty()) {
                container.playbackController.playSongs(matched, 0, "TAG:#$tagName")
            }
        }
    }

    fun clearScanMessage() {
        scanMessage.value = null
    }
}
