package com.example.ui.home

import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.analytics.AnalyticsTimeUtils
import com.example.analytics.DiscoveryEngine
import com.example.analytics.GenreAnalyticsCalculator
import com.example.core.AppContainer
import com.example.core.FormatUtils
import com.example.data.database.dao.PlaylistListeningAggregate
import com.example.data.database.dao.SongListeningAggregate
import com.example.data.database.entity.DailyListeningSummaryEntity
import com.example.data.database.entity.GenreEntity
import com.example.data.database.entity.JournalEntryEntity
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.TagEntity
import com.example.data.model.GlanceStatMetric
import com.example.data.model.HomeLayoutDensity
import com.example.data.model.HomeSections
import com.example.data.model.PlaybackResumeSnapshot
import com.example.data.model.PlaylistListeningStat
import com.example.data.model.PlaylistModel
import com.example.data.model.Song
import com.example.data.model.UserSettings
import com.example.data.repository.AnalyticsRepository
import com.example.data.scanner.ScanSummary
import com.example.playback.SmartShuffleMode
import com.example.playlists.ContextualPlaylistEngine
import com.example.playlists.ContextualPlaylistSuggestion
import com.example.playlists.MoodPlaylistEngine
import com.example.playlists.MoodPlaylistMix
import com.example.ui.library.AlbumGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class HomeUiState(
    val resumeSnapshot: PlaybackResumeSnapshot? = null,
    val resumeSong: Song? = null,
    val recentSongs: List<Song> = emptyList(),
    val recentlyAddedAlbums: List<AlbumGroup> = emptyList(),
    val continueListeningSong: Song? = null,
    val recentlyPlayedSongs: List<Song> = emptyList(),
    val recentAlbums: List<AlbumGroup> = emptyList(),
    val favoriteSongs: List<Song> = emptyList(),
    val favoriteAlbums: List<AlbumGroup> = emptyList(),
    val rediscoverSongs: List<Song> = emptyList(),
    val mostListenedPlaylists: List<PlaylistListeningStat> = emptyList(),
    val myPlaylists: List<PlaylistModel> = emptyList(),
    val recentJournalEntries: List<JournalEntryEntity> = emptyList(),
    val allAvailableSongs: List<Song> = emptyList(),
    val smartPlaylists: List<PlaylistModel> = emptyList(),
    val topGenres: List<Pair<GenreEntity, Int>> = emptyList(),
    val tags: List<TagEntity> = emptyList(),
    val recentSessions: List<ListeningSessionEntity> = emptyList(),
    val todayListenedMs: Long = 0L,
    val weekListenedMs: Long = 0L,
    val songsTodayCount: Int = 0,
    val topArtistWeek: String? = null,
    val topGenreMonth: String? = null,
    val uniqueSongsMonthCount: Int = 0,
    val streakDays: Int = 0,
    val sectionOrder: List<String> = HomeSections.DEFAULT_ORDER,
    val hiddenSections: Set<String> = emptySet(),
    val layoutDensity: HomeLayoutDensity = HomeLayoutDensity.SPACIOUS,
    val playlistCardCount: Int = 8,
    val visibleGlanceMetrics: Set<String> = GlanceStatMetric.DEFAULT_NAMES,
    val smartShuffleMode: SmartShuffleMode = SmartShuffleMode.BALANCED,
    val contextualSuggestions: List<ContextualPlaylistSuggestion> = emptyList(),
    val moodMixes: List<MoodPlaylistMix> = emptyList(),
    val hasSeenQueueGestureHint: Boolean = false,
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
        container.genreRepository.allGenres,
        container.database.listeningDao().observeRecentSessions(100),
        container.database.listeningDao().observeSongListeningAggregates(),
        container.database.listeningDao().observePlaylistListeningAggregates(),
        container.database.listeningDao().observeSessionsSince(FormatUtils.startOfDaysAgoMillis(29)),
        container.database.listeningDao().observeAllDailySummaries(),
        container.journalRepository.allEntries,
        container.settingsRepository.userSettings,
        container.settingsRepository.playbackResumeSnapshot,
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
        val allGenres = values[3] as List<GenreEntity>
        @Suppress("UNCHECKED_CAST")
        val recentSessions = values[4] as List<ListeningSessionEntity>
        @Suppress("UNCHECKED_CAST")
        val songAggregates = values[5] as List<SongListeningAggregate>
        @Suppress("UNCHECKED_CAST")
        val playlistAggregates = values[6] as List<PlaylistListeningAggregate>
        @Suppress("UNCHECKED_CAST")
        val monthSessions = values[7] as List<ListeningSessionEntity>
        @Suppress("UNCHECKED_CAST")
        val dailySummaries = values[8] as List<DailyListeningSummaryEntity>
        @Suppress("UNCHECKED_CAST")
        val journalEntries = values[9] as List<JournalEntryEntity>
        val settings = values[10] as UserSettings
        val resumeSnapshot = values[11] as PlaybackResumeSnapshot?
        val scanning = values[12] as Boolean
        val msg = values[13] as String?

        val songsById = available.associateBy { it.id }
        val playlistsById = playlists.associateBy { it.id }

        val recentPlayed = recentSessions
            .mapNotNull { s -> s.songId?.let { songsById[it] } }
            .distinctBy { it.id }
            .take(12)

        val resumeSong = resumeSnapshot
            ?.let { snap -> snap.songIds.getOrNull(snap.currentIndex) }
            ?.let { id -> songsById[id] }
        val continueSong = resumeSong ?: recentPlayed.firstOrNull()

        val favorites = available
            .filter { it.isFavorite || it.rating >= 8 }
            .sortedWith(compareByDescending<Song> { it.isFavorite }.thenByDescending { it.rating })
            .take(12)

        val albumsByName = available.groupBy { it.album }
        val recentAlbums = recentPlayed
            .mapNotNull { s ->
                val grp = albumsByName[s.album] ?: return@mapNotNull null
                AlbumGroup(
                    name = s.album,
                    artist = grp.firstOrNull()?.albumArtist ?: s.artist,
                    artworkPath = grp.firstOrNull { it.artworkPath != null }?.artworkPath,
                    songs = grp.sortedWith(compareBy<Song> { it.trackNumber }.thenBy { it.title.lowercase() })
                )
            }
            .distinctBy { it.name.lowercase() }
            .take(8)

        val favoriteAlbums = favorites
            .mapNotNull { s ->
                val grp = albumsByName[s.album] ?: return@mapNotNull null
                AlbumGroup(
                    name = s.album,
                    artist = grp.firstOrNull()?.albumArtist ?: s.artist,
                    artworkPath = grp.firstOrNull { it.artworkPath != null }?.artworkPath,
                    songs = grp.sortedWith(compareBy<Song> { it.trackNumber }.thenBy { it.title.lowercase() })
                )
            }
            .distinctBy { it.name.lowercase() }
            .take(8)

        val recentlyAddedSongs = available.sortedByDescending { it.dateAdded }.take(10)
        val recentlyAddedAlbums = recentlyAddedSongs
            .mapNotNull { s ->
                val grp = albumsByName[s.album] ?: return@mapNotNull null
                AlbumGroup(
                    name = s.album,
                    artist = grp.firstOrNull()?.albumArtist ?: s.artist,
                    artworkPath = grp.firstOrNull { it.artworkPath != null }?.artworkPath,
                    songs = grp.sortedWith(compareBy<Song> { it.trackNumber }.thenBy { it.title.lowercase() })
                )
            }
            .distinctBy { it.name.lowercase() }
            .take(8)

        val weekCutoff = FormatUtils.startOfDaysAgoMillis(6)
        val todayCutoff = FormatUtils.startOfDaysAgoMillis(0)
        val weekSessions = monthSessions.filter { it.sessionStart >= weekCutoff }
        val todaySessions = monthSessions.filter { it.sessionStart >= todayCutoff }

        val discovery = DiscoveryEngine.buildDiscoverySnapshotFromAggregates(
            songs = available,
            aggregates = songAggregates,
            recentWeekSessions = weekSessions
        )

        val mostListenedPlaylists = playlistAggregates
            .mapNotNull { agg ->
                val pl = playlistsById[agg.playlistId] ?: return@mapNotNull null
                PlaylistListeningStat(
                    playlist = pl,
                    totalListenedMs = agg.totalListenedMs,
                    qualifiedPlays = agg.qualifiedPlays,
                    totalSessions = agg.totalSessions,
                    lastPlayedMs = agg.lastPlayedMs
                )
            }
            .take(settings.homePlaylistCardCount)

        val songGenreCounts = HashMap<Long, Int>()
        available.forEach { song ->
            song.genres.forEach { g ->
                songGenreCounts[g.id] = (songGenreCounts[g.id] ?: 0) + 1
            }
        }
        val topGenres = allGenres
            .mapNotNull { g ->
                val count = songGenreCounts[g.id] ?: 0
                if (count > 0) g to count else null
            }
            .sortedByDescending { it.second }
            .take(10)

        val todayKey = FormatUtils.todayDateKey()
        val todayListenedMs = dailySummaries.firstOrNull { it.date == todayKey }?.totalListenedMs
            ?: todaySessions.sumOf { it.actualListenedMs }
        val weekListenedMs = weekSessions.sumOf { it.actualListenedMs }
        val songsTodayCount = todaySessions
            .filter { AnalyticsTimeUtils.resolvedIsQualifiedPlay(it) }
            .map { it.songId ?: it.songTitleSnapshot }
            .distinct()
            .size
        val weekArtistMs = mutableMapOf<String, Pair<String, Long>>()
        weekSessions.forEach { session ->
            val songCredits = session.songId?.let { id ->
                songsById[id]?.let { com.example.artists.ArtistCreditResolver.creditsForSong(it) }
            } ?: com.example.artists.ArtistCreditParser.parse(session.artistSnapshot).tokens.map {
                com.example.artists.SongArtistCredit(
                    name = it.name,
                    normalizedKey = it.normalizedKey,
                    position = it.position,
                    isPrimary = it.isPrimary,
                    role = it.role
                )
            }
            songCredits
                .filter { !com.example.artists.ArtistNormalizer.isPlaceholderArtist(it.name) }
                .distinctBy { it.normalizedKey }
                .forEach { credit ->
                    val prev = weekArtistMs[credit.normalizedKey]
                    weekArtistMs[credit.normalizedKey] = (prev?.first ?: credit.name) to
                        ((prev?.second ?: 0L) + session.actualListenedMs)
                }
        }
        val topArtistWeek = weekArtistMs.values
            .maxByOrNull { it.second }
            ?.first

        val genreColorMap = allGenres.associate { it.normalizedName to it.colorHex }
        val topGenreMonth = GenreAnalyticsCalculator.computeBreakdown(
            sessions = monthSessions,
            songsById = emptyMap(),
            genreColorsByNormalized = genreColorMap
        ).firstOrNull { !it.isUnclassified }?.name

        val uniqueSongsMonthCount = monthSessions
            .filter { AnalyticsTimeUtils.resolvedIsQualifiedPlay(it) }
            .map { it.songId ?: it.songTitleSnapshot }
            .distinct()
            .size

        val streakDays = AnalyticsRepository.calculateStreak(
            dailySummaries.mapTo(HashSet(dailySummaries.size)) { it.date }
        )

        val contextualSuggestions = ContextualPlaylistEngine.generateSuggestions(
            songs = available,
            sessions = monthSessions.ifEmpty { recentSessions }
        )
        val moodMixes = MoodPlaylistEngine.generateMoodMixes(
            songs = available,
            sessions = monthSessions.ifEmpty { recentSessions }
        )

        HomeUiState(
            resumeSnapshot = resumeSnapshot,
            resumeSong = resumeSong,
            recentSongs = recentlyAddedSongs,
            recentlyAddedAlbums = recentlyAddedAlbums,
            continueListeningSong = continueSong,
            recentlyPlayedSongs = recentPlayed,
            recentAlbums = recentAlbums,
            favoriteSongs = favorites,
            favoriteAlbums = favoriteAlbums,
            rediscoverSongs = discovery.rediscover.take(10),
            mostListenedPlaylists = mostListenedPlaylists,
            myPlaylists = playlists.take(settings.homePlaylistCardCount),
            recentJournalEntries = journalEntries.take(5),
            allAvailableSongs = available,
            smartPlaylists = playlists.filter { it.isSmart }.take(6),
            topGenres = topGenres,
            tags = tags,
            recentSessions = recentSessions.take(6),
            todayListenedMs = todayListenedMs,
            weekListenedMs = weekListenedMs,
            songsTodayCount = songsTodayCount,
            topArtistWeek = topArtistWeek,
            topGenreMonth = topGenreMonth,
            uniqueSongsMonthCount = uniqueSongsMonthCount,
            streakDays = streakDays,
            sectionOrder = settings.homeSectionsOrder,
            hiddenSections = settings.hiddenHomeSections,
            layoutDensity = settings.homeLayoutDensity,
            playlistCardCount = settings.homePlaylistCardCount,
            visibleGlanceMetrics = settings.homeGlanceMetrics,
            smartShuffleMode = settings.smartShuffleMode,
            contextualSuggestions = contextualSuggestions,
            moodMixes = moodMixes,
            hasSeenQueueGestureHint = settings.hasSeenQueueGestureHint,
            isScanning = scanning,
            scanMessage = msg
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HomeUiState()
    )

    fun updateHomeDashboard(
        order: List<String>,
        hidden: Set<String>,
        density: HomeLayoutDensity = uiState.value.layoutDensity,
        playlistCardCount: Int = uiState.value.playlistCardCount,
        glanceMetrics: Set<String> = uiState.value.visibleGlanceMetrics
    ) {
        viewModelScope.launch {
            container.settingsRepository.updateSettings {
                it.copy(
                    homeSectionsOrder = order,
                    hiddenHomeSections = hidden,
                    homeLayoutDensity = density,
                    homePlaylistCardCount = playlistCardCount.coerceIn(3, 20),
                    homeGlanceMetrics = glanceMetrics
                )
            }
        }
    }

    fun playPlaylistFromHome(playlist: PlaylistModel, shuffle: Boolean = false) {
        viewModelScope.launch {
            val songs = container.playlistRepository.observeSongsForPlaylist(playlist.id).first()
            if (songs.isNotEmpty()) {
                if (shuffle) {
                    container.playbackController.playPlaylistShuffled(
                        songs = songs,
                        playlistId = playlist.id,
                        playlistName = playlist.name
                    )
                } else {
                    container.playbackController.playPlaylist(
                        songs = songs,
                        startIndex = 0,
                        playlistId = playlist.id,
                        playlistName = playlist.name
                    )
                }
            }
        }
    }

    fun resumeSavedQueue(snapshot: PlaybackResumeSnapshot) {
        container.playbackController.resumeFromSnapshot(snapshot)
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
        container.playbackController.playShuffled(songs, "HOME_SHUFFLE")
    }

    fun setSmartShuffleMode(mode: SmartShuffleMode) {
        container.playbackController.setSmartShuffleMode(mode)
    }

    fun playMixShuffled(songs: List<Song>, source: String) {
        if (songs.isEmpty()) return
        container.playbackController.playShuffled(songs, source)
    }

    fun saveMixAsPlaylist(name: String, description: String, songs: List<Song>) {
        if (songs.isEmpty()) return
        viewModelScope.launch {
            val playlistId = container.playlistRepository.createManualPlaylist(name, description)
            container.playlistRepository.addSongsToPlaylist(playlistId, songs.map { it.id })
            scanMessage.value = "Saved '$name' (${songs.size} tracks) to Playlists."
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

    fun dismissQueueGestureHint() {
        viewModelScope.launch {
            container.settingsRepository.updateSettings { it.copy(hasSeenQueueGestureHint = true) }
        }
    }

    fun clearScanMessage() {
        scanMessage.value = null
    }
}
