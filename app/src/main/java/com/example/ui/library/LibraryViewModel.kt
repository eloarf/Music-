package com.example.ui.library

import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.analytics.DiscoveryEngine
import com.example.analytics.DiscoverySnapshot
import com.example.analytics.DuplicateDetector
import com.example.analytics.DuplicateScanReport
import com.example.artists.ArtistCreditResolver
import com.example.artists.ArtistNormalizer
import com.example.artists.ArtistOperationResult
import com.example.artists.ArtistRole
import com.example.core.AppContainer
import com.example.data.database.entity.ArtistAliasEntity
import com.example.data.database.entity.ArtistEntity
import com.example.data.database.entity.GenreEntity
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.TagEntity
import com.example.data.model.LibrarySortOption
import com.example.data.model.PlaylistModel
import com.example.data.model.Song
import com.example.data.model.UserSettings
import com.example.data.repository.GenreOperationResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class LibraryTab(val label: String) {
    SONGS("Songs"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    GENRES("Genres"),
    FOLDERS("Folders"),
    FORMATS("Formats")
}

object AlphabetIndexHelper {
    val INDEX_LETTERS: List<String> = listOf("#") + ('A'..'Z').map { it.toString() }

    private val diacriticsRegex = Regex("\\p{M}+")

    fun normalizedSortKey(value: String): String {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return ""
        val decomposed = java.text.Normalizer.normalize(trimmed, java.text.Normalizer.Form.NFD)
        return diacriticsRegex.replace(decomposed, "").lowercase(java.util.Locale.US)
    }

    fun sectionBucketForTitle(title: String): String {
        val key = normalizedSortKey(title)
        val firstChar = key.firstOrNull() ?: return "#"
        return if (firstChar in 'a'..'z') firstChar.uppercaseChar().toString() else "#"
    }

    fun sectionSortRank(bucket: String): Int =
        if (bucket == "#") 0 else 1 + (bucket.firstOrNull()?.minus('A') ?: 26)

    val titleComparator: Comparator<Song> = Comparator { a, b ->
        val bucketA = sectionBucketForTitle(a.title)
        val bucketB = sectionBucketForTitle(b.title)
        val rankCmp = sectionSortRank(bucketA).compareTo(sectionSortRank(bucketB))
        if (rankCmp != 0) return@Comparator rankCmp
        val titleCmp = normalizedSortKey(a.title).compareTo(normalizedSortKey(b.title))
        if (titleCmp != 0) return@Comparator titleCmp
        val artistCmp = normalizedSortKey(a.artist).compareTo(normalizedSortKey(b.artist))
        if (artistCmp != 0) return@Comparator artistCmp
        a.id.compareTo(b.id)
    }
}

sealed interface LibrarySongListEntry {
    data class SectionHeader(val letter: String) : LibrarySongListEntry
    data class Track(val song: Song, val indexInSongs: Int) : LibrarySongListEntry
}

data class SectionedSongsResult(
    val entries: List<LibrarySongListEntry>,
    val letterOffsets: Map<String, Int>
)

object AlphabetSectionBuilder {
    fun buildSectionedSongItems(songs: List<Song>): SectionedSongsResult {
        if (songs.isEmpty()) return SectionedSongsResult(emptyList(), emptyMap())
        val entries = ArrayList<LibrarySongListEntry>(songs.size + 27)
        val letterOffsets = LinkedHashMap<String, Int>()
        var currentLetter: String? = null
        songs.forEachIndexed { idx, song ->
            val bucket = AlphabetIndexHelper.sectionBucketForTitle(song.title)
            if (bucket != currentLetter) {
                currentLetter = bucket
                letterOffsets[bucket] = entries.size
                entries.add(LibrarySongListEntry.SectionHeader(bucket))
            }
            entries.add(LibrarySongListEntry.Track(song = song, indexInSongs = idx))
        }
        return SectionedSongsResult(entries = entries, letterOffsets = letterOffsets)
    }

    fun nearestAvailableLetter(
        targetLetter: String,
        availableOffsets: Map<String, Int>
    ): String? {
        if (availableOffsets.isEmpty()) return null
        if (targetLetter in availableOffsets) return targetLetter
        val letters = AlphabetIndexHelper.INDEX_LETTERS
        val idx = letters.indexOf(targetLetter)
        if (idx < 0) return availableOffsets.keys.firstOrNull()
        var delta = 1
        while (idx - delta >= 0 || idx + delta < letters.size) {
            if (idx + delta < letters.size && letters[idx + delta] in availableOffsets) {
                return letters[idx + delta]
            }
            if (idx - delta >= 0 && letters[idx - delta] in availableOffsets) {
                return letters[idx - delta]
            }
            delta++
        }
        return availableOffsets.keys.firstOrNull()
    }
}

@Immutable
data class FolderGroup(
    val folderPath: String,
    val displayName: String,
    val songs: List<Song>,
    val totalDurationMs: Long
)

@Immutable
data class AlbumGroup(
    val name: String,
    val artist: String,
    val artworkPath: String?,
    val songs: List<Song>
)

@Immutable
data class ArtistGroup(
    val name: String,
    val albumCount: Int,
    val songs: List<Song>,
    val normalizedKey: String = "",
    val artistId: Long = 0L,
    val soloCount: Int = 0,
    val collabCount: Int = 0,
    val isUnresolved: Boolean = false,
    val hasAmbiguousTracks: Boolean = false
)

@Immutable
data class GenreBrowserGroup(
    val genre: GenreEntity,
    val songs: List<Song>,
    val previewArtworks: List<String>
)

@Immutable
data class FormatGroup(
    val format: String,
    val songs: List<Song>
)

@Immutable
data class LibraryUiState(
    val songs: List<Song> = emptyList(),
    val albums: List<AlbumGroup> = emptyList(),
    val artists: List<ArtistGroup> = emptyList(),
    val genreGroups: List<GenreBrowserGroup> = emptyList(),
    val folders: List<FolderGroup> = emptyList(),
    val formats: List<FormatGroup> = emptyList(),
    val allTags: List<TagEntity> = emptyList(),
    val allGenres: List<GenreEntity> = emptyList(),
    val manualPlaylists: List<PlaylistModel> = emptyList(),
    val playlistNamesById: Map<Long, String> = emptyMap(),
    val searchQuery: String = "",
    val selectedTab: LibraryTab = LibraryTab.SONGS,
    val sortOption: LibrarySortOption = LibrarySortOption.TITLE,
    val selectedTagFilter: String? = null,
    val selectedGenreFilter: String? = null,
    val selectedFolderFilter: String? = null,
    val excludedFolderPaths: Set<String> = emptySet(),
    val ignoreNomediaFolders: Boolean = true,
    val isSelectionMode: Boolean = false,
    val selectedSongIds: Set<Long> = emptySet(),
    val showUnavailable: Boolean = true,
    val hasSeenQueueGestureHint: Boolean = false,
    val isScanning: Boolean = false,
    val statusBanner: String? = null,
    val allArtists: List<ArtistEntity> = emptyList(),
    val canUndoArtistEdit: Boolean = false,
    val undoArtistEditLabel: String? = null
)

class LibraryViewModel(private val container: AppContainer) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    val searchQueryText: StateFlow<String> = searchQuery.asStateFlow()

    private val selectedTab = MutableStateFlow(LibraryTab.SONGS)
    private val sortOption = MutableStateFlow(LibrarySortOption.TITLE)
    private val selectedTagFilter = MutableStateFlow<String?>(null)
    private val selectedGenreFilter = MutableStateFlow<String?>(null)
    private val selectedFolderFilter = MutableStateFlow<String?>(null)
    private val isSelectionMode = MutableStateFlow(false)
    private val selectedSongIds = MutableStateFlow<Set<Long>>(emptySet())
    private val isScanning = MutableStateFlow(false)
    private val statusBanner = MutableStateFlow<String?>(null)

    init {
        viewModelScope.launch {
            container.musicRepository.observeAllSongs()
                .distinctUntilChanged()
                .collect { allSongs ->
                    container.playbackController.refreshSongsInQueue(allSongs)
                }
        }
    }

    @OptIn(FlowPreview::class)
    private val debouncedQuery = searchQuery
        .debounce { if (it.isBlank()) 0L else 100L }
        .distinctUntilChanged()

    val uiState: StateFlow<LibraryUiState> = combine(
        container.musicRepository.observeAllSongs(),
        container.tagRepository.allTags,
        container.genreRepository.allGenres,
        container.playlistRepository.observePlaylistsWithCounts(),
        container.settingsRepository.userSettings,
        debouncedQuery,
        selectedTab,
        sortOption,
        selectedTagFilter,
        selectedGenreFilter,
        selectedFolderFilter,
        isSelectionMode,
        selectedSongIds,
        isScanning,
        statusBanner,
        container.artistRepository.allArtists,
        container.artistRepository.allAliases,
        container.artistRepository.canUndo,
        container.artistRepository.lastUndoDescription
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val allSongs = values[0] as List<Song>
        @Suppress("UNCHECKED_CAST")
        val tags = values[1] as List<TagEntity>
        @Suppress("UNCHECKED_CAST")
        val genres = values[2] as List<GenreEntity>
        @Suppress("UNCHECKED_CAST")
        val playlists = values[3] as List<PlaylistModel>
        val settings = values[4] as UserSettings
        val query = values[5] as String
        val tab = values[6] as LibraryTab
        val sort = values[7] as LibrarySortOption
        val tagFilter = values[8] as String?
        val genreFilter = values[9] as String?
        val folderFilter = values[10] as String?
        val selectionMode = values[11] as Boolean
        @Suppress("UNCHECKED_CAST")
        val selectionIds = values[12] as Set<Long>
        val scanning = values[13] as Boolean
        val banner = values[14] as String?
        @Suppress("UNCHECKED_CAST")
        val allArtistsList = values[15] as List<ArtistEntity>
        @Suppress("UNCHECKED_CAST")
        val allAliasesList = values[16] as List<ArtistAliasEntity>
        val canUndoEdit = values[17] as Boolean
        val undoLabel = values[18] as String?

        val aliasLookup = ArtistCreditResolver.buildAliasMap(allArtistsList, allAliasesList)
        val artistEntitiesByKey = allArtistsList.associateBy { it.normalizedKey }

        val filtered = allSongs.filter { song ->
            val availOk = settings.showUnavailableTracks || song.isAvailable
            val queryOk = query.isBlank() ||
                song.title.contains(query, ignoreCase = true) ||
                song.artist.contains(query, ignoreCase = true) ||
                song.artistCredits.any { it.name.contains(query, ignoreCase = true) } ||
                song.album.contains(query, ignoreCase = true) ||
                song.folderPath.contains(query, ignoreCase = true) ||
                song.tags.any { it.name.contains(query, ignoreCase = true) } ||
                song.genres.any { it.name.contains(query, ignoreCase = true) }
            val tagOk = tagFilter == null || song.tags.any { it.name.equals(tagFilter, ignoreCase = true) }
            val genreOk = genreFilter == null || song.genres.any { it.name.equals(genreFilter, ignoreCase = true) }
            availOk && queryOk && tagOk && genreOk
        }

        val sorted = when (sort) {
            LibrarySortOption.TITLE -> filtered.sortedWith(AlphabetIndexHelper.titleComparator)
            LibrarySortOption.ARTIST -> filtered.sortedWith(
                compareBy<Song> { AlphabetIndexHelper.normalizedSortKey(it.artist) }
                    .thenBy { AlphabetIndexHelper.normalizedSortKey(it.title) }
                    .thenBy { it.id }
            )
            LibrarySortOption.ALBUM -> filtered.sortedWith(
                compareBy<Song> { AlphabetIndexHelper.normalizedSortKey(it.album) }
                    .thenBy { it.trackNumber }
                    .thenBy { AlphabetIndexHelper.normalizedSortKey(it.title) }
            )
            LibrarySortOption.RECENTLY_ADDED -> filtered.sortedByDescending { it.dateAdded }
            LibrarySortOption.DURATION -> filtered.sortedByDescending { it.durationMs }
        }

        val albums = filtered.groupBy { it.album }.map { (albumName, grp) ->
            AlbumGroup(
                name = albumName,
                artist = grp.firstOrNull()?.albumArtist ?: "Unknown Artist",
                artworkPath = grp.firstOrNull { it.artworkPath != null }?.artworkPath,
                songs = grp.sortedWith(compareBy<Song> { it.trackNumber }.thenBy { it.title.lowercase() })
            )
        }.sortedBy { it.name.lowercase() }

        val songsByArtistKey = linkedMapOf<String, MutableList<Pair<Song, Int>>>()
        val artistDisplayByKey = mutableMapOf<String, String>()
        filtered.forEach { song ->
            val credits = ArtistCreditResolver.creditsForSong(song, aliasLookup)
            val totalCredits = credits.size
            credits.forEach { credit ->
                val key = credit.normalizedKey.ifEmpty { ArtistNormalizer.normalizeKey(credit.name) }
                if (key.isEmpty()) return@forEach
                artistDisplayByKey.putIfAbsent(key, credit.name)
                songsByArtistKey.getOrPut(key) { mutableListOf() }.add(song to totalCredits)
            }
        }
        val artists = songsByArtistKey.map { (normKey, pairs) ->
            val uniqueSongs = pairs.map { it.first }.distinctBy { it.id }
            val entity = artistEntitiesByKey[normKey]
            val soloCount = pairs.count { it.second <= 1 }
            val collabCount = pairs.count { it.second > 1 }
            ArtistGroup(
                name = entity?.name ?: artistDisplayByKey[normKey].orEmpty(),
                albumCount = uniqueSongs.map { it.album }.distinct().size,
                songs = uniqueSongs.sortedBy { it.title.lowercase() },
                normalizedKey = normKey,
                artistId = entity?.id ?: 0L,
                soloCount = soloCount,
                collabCount = collabCount,
                isUnresolved = entity?.isUnresolved == true,
                hasAmbiguousTracks = uniqueSongs.any { it.isArtistCreditAmbiguous }
            )
        }.sortedBy { it.name.lowercase() }

        val folders = filtered.groupBy {
            com.example.data.scanner.FolderPathResolver.normalizeFolderPath(it.folderPath)
        }.map { (path, grp) ->
            FolderGroup(
                folderPath = path,
                displayName = com.example.data.scanner.FolderPathResolver.folderDisplayName(path),
                songs = grp.sortedWith(compareBy<Song> { it.trackNumber }.thenBy { it.title.lowercase() }),
                totalDurationMs = grp.sumOf { it.durationMs }
            )
        }.sortedBy { it.displayName.lowercase() }

        val formats = filtered.groupBy { it.audioFormat }.map { (fmt, grp) ->
            FormatGroup(format = fmt, songs = grp)
        }.sortedByDescending { it.songs.size }

        val genreGroups = genres
            .filter { g -> query.isBlank() || g.name.contains(query, ignoreCase = true) }
            .map { genre ->
                val genreSongs = allSongs.filter { song ->
                    (settings.showUnavailableTracks || song.isAvailable) &&
                        song.genres.any { it.id == genre.id }
                }
                GenreBrowserGroup(
                    genre = genre,
                    songs = genreSongs,
                    previewArtworks = genreSongs.mapNotNull { it.artworkPath }.distinct().take(4)
                )
            }
            .sortedWith(compareByDescending<GenreBrowserGroup> { it.songs.size }.thenBy { it.genre.name.lowercase() })

        LibraryUiState(
            songs = sorted,
            albums = albums,
            artists = artists,
            genreGroups = genreGroups,
            folders = folders,
            formats = formats,
            allTags = tags,
            allGenres = genres,
            manualPlaylists = playlists.filter { !it.isSmart },
            playlistNamesById = playlists.associate { it.id to it.name },
            searchQuery = query,
            selectedTab = tab,
            sortOption = sort,
            selectedTagFilter = tagFilter,
            selectedGenreFilter = genreFilter,
            selectedFolderFilter = folderFilter,
            excludedFolderPaths = settings.excludedFolderPaths,
            ignoreNomediaFolders = settings.ignoreNomediaFolders,
            isSelectionMode = selectionMode,
            selectedSongIds = selectionIds,
            showUnavailable = settings.showUnavailableTracks,
            hasSeenQueueGestureHint = settings.hasSeenQueueGestureHint,
            isScanning = scanning,
            statusBanner = banner,
            allArtists = allArtistsList,
            canUndoArtistEdit = canUndoEdit,
            undoArtistEditLabel = undoLabel
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LibraryUiState()
    )

    fun observeAlbumSongs(albumName: String): Flow<List<Song>> =
        container.musicRepository.observeAllSongs().map { all ->
            all.filter { it.album.equals(albumName, ignoreCase = true) }
                .sortedWith(compareBy<Song> { it.trackNumber }.thenBy { it.title.lowercase() })
        }.flowOn(Dispatchers.Default)

    fun observeAlbumDefaultGenres(albumName: String): Flow<List<GenreEntity>> =
        container.genreRepository.observeAlbumDefaultGenres(albumName)

    fun observeGenreSongs(genreId: Long): Flow<List<Song>> =
        container.musicRepository.observeAllSongs().map { all ->
            all.filter { song -> song.genres.any { it.id == genreId } }
        }.flowOn(Dispatchers.Default)

    fun observeTagSongs(tagName: String): Flow<List<Song>> {
        val normalizedTarget = tagName.trim().removePrefix("#")
        return container.musicRepository.observeAllSongs().map { all ->
            all.filter { song ->
                song.tags.any { it.name.equals(normalizedTarget, ignoreCase = true) }
            }
        }.flowOn(Dispatchers.Default)
    }

    fun observeArtistSongs(artistName: String): Flow<List<Song>> = combine(
        container.musicRepository.observeAllSongs(),
        container.artistRepository.allArtists,
        container.artistRepository.allAliases
    ) { all, allArtistsList, allAliasesList ->
        val aliasMap = ArtistCreditResolver.buildAliasMap(allArtistsList, allAliasesList)
        all.filter { ArtistCreditResolver.matchesArtist(it, artistName, aliasMap) }
            .sortedWith(compareBy<Song> { it.album.lowercase() }.thenBy { it.trackNumber }.thenBy { it.title.lowercase() })
    }.flowOn(Dispatchers.Default)

    fun observeArtistAlbums(artistName: String): Flow<List<AlbumGroup>> =
        observeArtistSongs(artistName).map { songs ->
            songs.groupBy { it.album }.map { (albumName, grp) ->
                AlbumGroup(
                    name = albumName,
                    artist = grp.firstOrNull()?.albumArtist ?: artistName,
                    artworkPath = grp.firstOrNull { it.artworkPath != null }?.artworkPath,
                    songs = grp.sortedWith(compareBy<Song> { it.trackNumber }.thenBy { it.title.lowercase() })
                )
            }.sortedBy { it.name.lowercase() }
        }.flowOn(Dispatchers.Default)

    fun observeArtistProfile(artistName: String): Flow<com.example.analytics.ArtistIntelligenceProfile?> =
        container.analyticsRepository.observeArtistProfile(artistName)

    fun observeAlbumProfile(albumName: String): Flow<com.example.analytics.AlbumIntelligenceProfile?> =
        container.analyticsRepository.observeAlbumProfile(albumName)

    val discoverySnapshot: StateFlow<DiscoverySnapshot> = combine(
        container.musicRepository.observeAllSongs(),
        container.database.listeningDao().observeSongListeningAggregates(),
        container.database.listeningDao().observeSessionsSince(
            com.example.core.FormatUtils.startOfDaysAgoMillis(7)
        ),
        container.database.lyricsDao().observeAllLyrics()
    ) { allSongs, aggregates, weekSessions, allLyrics ->
        val lyricsIds = allLyrics.filter {
            it.sourceType != com.example.data.database.entity.SongLyricsEntity.SOURCE_NONE &&
                (!it.lyricsText.isNullOrBlank() || !it.associatedFileUri.isNullOrBlank())
        }.map { it.songId }.toSet()
        DiscoveryEngine.buildDiscoverySnapshotFromAggregates(
            songs = allSongs,
            aggregates = aggregates,
            recentWeekSessions = weekSessions,
            lyricsSongIds = lyricsIds
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DiscoverySnapshot()
    )

    val duplicateReport: StateFlow<DuplicateScanReport> = container.musicRepository.observeAllSongs()
        .map { DuplicateDetector.detect(it) }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = DuplicateScanReport()
        )

    fun observeSongPlayCounts(): Flow<Map<Long, Int>> =
        container.database.listeningDao().observeSongListeningAggregates().map { aggregates ->
            aggregates.associate { it.songId to it.totalSessions }
        }.flowOn(Dispatchers.Default)

    fun observeSongHistory(songId: Long): Flow<List<ListeningSessionEntity>> =
        container.analyticsRepository.observeSessionsForSong(songId)

    fun dismissQueueGestureHint() {
        viewModelScope.launch {
            container.settingsRepository.updateSettings { it.copy(hasSeenQueueGestureHint = true) }
        }
    }

    fun setSearchQuery(value: String) { searchQuery.value = value }
    fun setTab(tab: LibraryTab) {
        selectedTab.value = tab
        if (tab != LibraryTab.FOLDERS) {
            selectedFolderFilter.value = null
        }
    }
    fun setSortOption(option: LibrarySortOption) { sortOption.value = option }

    fun setTagFilter(tagName: String?) {
        selectedTagFilter.value = if (selectedTagFilter.value == tagName) null else tagName
    }

    fun setGenreFilter(genreName: String?) {
        selectedGenreFilter.value = if (selectedGenreFilter.value == genreName) null else genreName
    }

    fun setFolderFilter(folderPath: String?) {
        selectedFolderFilter.value = folderPath
    }

    fun excludeFolder(folderPath: String) {
        val clean = com.example.data.scanner.FolderPathResolver.normalizeFolderPath(folderPath)
        if (clean.isBlank()) {
            statusBanner.value = "Cannot exclude root storage — exclude a specific subfolder instead."
            return
        }
        viewModelScope.launch {
            container.settingsRepository.addExcludedFolderPath(clean)
            if (selectedFolderFilter.value == clean) {
                selectedFolderFilter.value = null
            }
            val res = container.scanner.scanMediaStore(container.settingsRepository.getSettingsOnce().minScanDurationSec)
            statusBanner.value = "Excluded folder '$clean' (${res.totalAvailableCount} active tracks remaining)."
        }
    }

    fun includeFolder(folderPath: String) {
        viewModelScope.launch {
            container.settingsRepository.removeExcludedFolderPath(folderPath)
            val res = container.scanner.scanMediaStore(container.settingsRepository.getSettingsOnce().minScanDurationSec)
            statusBanner.value = "Re-included '$folderPath' (${res.totalAvailableCount} available tracks)."
        }
    }

    fun startSelectionWithSong(songId: Long) {
        isSelectionMode.value = true
        selectedSongIds.value = selectedSongIds.value + songId
    }

    fun toggleSelectionMode() {
        val next = !isSelectionMode.value
        isSelectionMode.value = next
        if (!next) selectedSongIds.value = emptySet()
    }

    fun toggleSongSelection(songId: Long) {
        val current = selectedSongIds.value
        selectedSongIds.value = if (songId in current) current - songId else current + songId
    }

    fun selectAllVisible() {
        isSelectionMode.value = true
        selectedSongIds.value = uiState.value.songs.map { it.id }.toSet()
    }

    fun clearSelection() {
        isSelectionMode.value = false
        selectedSongIds.value = emptySet()
    }

    fun scanDevice() {
        if (isScanning.value) return
        viewModelScope.launch {
            isScanning.value = true
            try {
                val settings = container.settingsRepository.getSettingsOnce()
                val res = container.scanner.scanMediaStore(settings.minScanDurationSec)
                statusBanner.value = "Found ${res.totalAvailableCount} available tracks (${res.addedCount} new, ${res.unavailableCount} missing)."
            } catch (e: Exception) {
                statusBanner.value = "Scan failed: ${e.message}"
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
                val res = container.scanner.importSafFiles(uris)
                statusBanner.value = "Imported ${res.addedCount} file(s)."
            } catch (e: Exception) {
                statusBanner.value = "Import failed: ${e.message}"
            } finally {
                isScanning.value = false
            }
        }
    }

    fun importFolder(treeUri: Uri) {
        viewModelScope.launch {
            isScanning.value = true
            try {
                val res = container.scanner.importSafFolder(treeUri)
                statusBanner.value = "Imported ${res.addedCount} track(s) from folder."
            } catch (e: Exception) {
                statusBanner.value = "Folder import failed: ${e.message}"
            } finally {
                isScanning.value = false
            }
        }
    }

    fun toggleTagForSong(songId: Long, tagName: String) {
        viewModelScope.launch {
            container.tagRepository.toggleTagForSong(songId, tagName)
        }
    }

    fun removeTagFromSong(songId: Long, tagId: Long) {
        viewModelScope.launch {
            container.tagRepository.detachTag(songId, tagId)
            statusBanner.value = "Removed tag from track."
        }
    }

    fun addSongsToTag(songIds: List<Long>, tagName: String) {
        if (songIds.isEmpty() || tagName.isBlank()) return
        viewModelScope.launch {
            val tag = container.tagRepository.applyTagToSongs(songIds, tagName)
            if (tag != null) {
                statusBanner.value = "Added #${tag.name} to ${songIds.distinct().size} track(s)."
            }
        }
    }

    fun setSongGenres(songId: Long, genreNames: List<String>) {
        viewModelScope.launch {
            container.genreRepository.setSongGenresByNames(songId, genreNames, markAsUserEdited = true)
            statusBanner.value = if (genreNames.isEmpty()) {
                "Cleared genres for track."
            } else {
                "Updated genres (${genreNames.size})."
            }
        }
    }

    fun removeGenreFromSong(songId: Long, genreId: Long) {
        viewModelScope.launch {
            container.genreRepository.removeGenreFromSong(songId, genreId)
        }
    }

    fun applyBulkGenres(genreNames: List<String>, replaceExisting: Boolean) {
        val ids = selectedSongIds.value.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            container.genreRepository.applyGenresToSongsBulk(
                songIds = ids,
                genreNamesToAdd = genreNames,
                replaceExisting = replaceExisting
            )
            statusBanner.value = "Updated genres for ${ids.size} track(s)."
            clearSelection()
        }
    }

    fun createCustomGenre(name: String, colorHex: Long) {
        viewModelScope.launch {
            when (val res = container.genreRepository.createCustomGenre(name, colorHex)) {
                is GenreOperationResult.Success -> statusBanner.value = "Created genre '${res.genre.name}'."
                is GenreOperationResult.Error -> statusBanner.value = res.message
            }
        }
    }

    fun setAlbumDefaultGenres(
        albumName: String,
        genreNames: List<String>,
        applyToTracksWithoutOverride: Boolean
    ) {
        viewModelScope.launch {
            container.genreRepository.setAlbumDefaultGenres(
                albumName = albumName,
                genreNames = genreNames,
                applyToTracksWithoutManualOverride = applyToTracksWithoutOverride
            )
            statusBanner.value = "Saved default genres for $albumName."
        }
    }

    fun applyAlbumDefaultsToAllTracks(albumName: String, overwriteManualOverrides: Boolean) {
        viewModelScope.launch {
            container.genreRepository.applyAlbumDefaultsToAllAlbumTracks(albumName, overwriteManualOverrides)
            statusBanner.value = if (overwriteManualOverrides) {
                "Applied album default genres to all tracks in $albumName."
            } else {
                "Applied album default genres to unedited tracks in $albumName."
            }
        }
    }

    fun updateSongMetadata(
        songId: Long,
        title: String,
        artist: String,
        albumArtist: String,
        album: String,
        year: Int
    ) {
        viewModelScope.launch {
            container.musicRepository.updateSongMetadata(songId, title, artist, albumArtist, album, year)
            statusBanner.value = "Saved track metadata."
        }
    }

    fun addSongToPlaylist(playlistId: Long, songId: Long) {
        viewModelScope.launch {
            container.playlistRepository.addSongToPlaylist(playlistId, songId)
            statusBanner.value = "Added track to playlist."
        }
    }

    fun createPlaylistAndAddSong(name: String, songId: Long) {
        viewModelScope.launch {
            val id = container.playlistRepository.createManualPlaylist(name, "")
            container.playlistRepository.addSongToPlaylist(id, songId)
            statusBanner.value = "Created '$name' and added track."
        }
    }

    fun deleteSongFromLibrary(songId: Long) {
        viewModelScope.launch {
            container.musicRepository.deleteSongFromLibrary(songId)
            statusBanner.value = "Track removed from library (listening history preserved)."
        }
    }

    fun getSelectedSongsSnapshot(): List<Song> {
        val ids = selectedSongIds.value
        return uiState.value.songs.filter { it.id in ids }
    }

    fun addSelectedSongsToPlaylist(playlistId: Long) {
        val ids = selectedSongIds.value.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            container.playlistRepository.addSongsToPlaylist(playlistId, ids)
            statusBanner.value = "Added ${ids.size} track(s) to playlist."
            clearSelection()
        }
    }

    fun createPlaylistWithSelectedSongs(name: String) {
        val ids = selectedSongIds.value.toList()
        if (ids.isEmpty() || name.isBlank()) return
        viewModelScope.launch {
            val plId = container.playlistRepository.createManualPlaylist(name, "")
            container.playlistRepository.addSongsToPlaylist(plId, ids)
            statusBanner.value = "Created '$name' with ${ids.size} track(s)."
            clearSelection()
        }
    }

    fun applyTagToSelectedSongs(tagName: String) {
        val ids = selectedSongIds.value.toList()
        if (ids.isEmpty() || tagName.isBlank()) return
        viewModelScope.launch {
            val tag = container.tagRepository.applyTagToSongs(ids, tagName)
            statusBanner.value = if (tag != null) {
                "Tagged ${ids.size} track(s) with #${tag.name}."
            } else {
                "Could not apply tag."
            }
            clearSelection()
        }
    }

    fun removeSelectedSongsFromLibrary() {
        val ids = selectedSongIds.value.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            container.musicRepository.deleteSongsFromLibrary(ids)
            statusBanner.value = "Removed ${ids.size} track(s) from library (files & history preserved)."
            clearSelection()
        }
    }

    fun postBanner(message: String) {
        statusBanner.value = message
    }

    fun toggleFavorite(songId: Long) {
        viewModelScope.launch {
            container.musicRepository.toggleFavorite(songId)
        }
    }

    fun setSongRating(songId: Long, rating: Int) {
        viewModelScope.launch {
            container.musicRepository.setSongRating(songId, rating)
        }
    }

    fun setSongArtistsManual(
        songId: Long,
        artistSpecs: List<Pair<String, ArtistRole>>,
        protectRawCredit: Boolean = false,
        markUnresolved: Boolean = false
    ) {
        viewModelScope.launch {
            when (
                val res = container.artistRepository.setSongArtistsManual(
                    songId = songId,
                    artistSpecs = artistSpecs,
                    protectRawCreditAsException = protectRawCredit,
                    markUnresolved = markUnresolved
                )
            ) {
                is ArtistOperationResult.Success -> statusBanner.value = res.message
                is ArtistOperationResult.Error -> statusBanner.value = res.message
            }
        }
    }

    fun removeArtistFromSong(songId: Long, artistId: Long) {
        viewModelScope.launch {
            when (val res = container.artistRepository.removeArtistFromSong(songId, artistId)) {
                is ArtistOperationResult.Success -> statusBanner.value = res.message
                is ArtistOperationResult.Error -> statusBanner.value = res.message
            }
        }
    }

    fun markSongCreditUnresolved(songId: Long, unresolved: Boolean) {
        viewModelScope.launch {
            when (val res = container.artistRepository.markSongCreditUnresolved(songId, unresolved)) {
                is ArtistOperationResult.Success -> statusBanner.value = res.message
                is ArtistOperationResult.Error -> statusBanner.value = res.message
            }
        }
    }

    fun renameArtist(artistId: Long, newName: String) {
        viewModelScope.launch {
            when (val res = container.artistRepository.renameArtist(artistId, newName)) {
                is ArtistOperationResult.Success -> statusBanner.value = res.message
                is ArtistOperationResult.Error -> statusBanner.value = res.message
            }
        }
    }

    fun mergeArtists(sourceArtistId: Long, targetArtistId: Long, registerAsAlias: Boolean = true) {
        viewModelScope.launch {
            when (val res = container.artistRepository.mergeArtists(sourceArtistId, targetArtistId, registerAsAlias)) {
                is ArtistOperationResult.Success -> statusBanner.value = res.message
                is ArtistOperationResult.Error -> statusBanner.value = res.message
            }
        }
    }

    fun addArtistAlias(artistId: Long, aliasName: String) {
        viewModelScope.launch {
            when (val res = container.artistRepository.addAlias(artistId, aliasName)) {
                is ArtistOperationResult.Success -> statusBanner.value = res.message
                is ArtistOperationResult.Error -> statusBanner.value = res.message
            }
        }
    }

    fun removeArtistAlias(aliasId: Long) {
        viewModelScope.launch {
            when (val res = container.artistRepository.removeAlias(aliasId)) {
                is ArtistOperationResult.Success -> statusBanner.value = res.message
                is ArtistOperationResult.Error -> statusBanner.value = res.message
            }
        }
    }

    fun addProtectedArtistException(rawCredit: String) {
        viewModelScope.launch {
            when (val res = container.artistRepository.addProtectedException(rawCredit)) {
                is ArtistOperationResult.Success -> statusBanner.value = res.message
                is ArtistOperationResult.Error -> statusBanner.value = res.message
            }
        }
    }

    fun unlockAndReparseSongArtists(songId: Long) {
        viewModelScope.launch {
            when (val res = container.artistRepository.unlockAndReparseSong(songId)) {
                is ArtistOperationResult.Success -> statusBanner.value = res.message
                is ArtistOperationResult.Error -> statusBanner.value = res.message
            }
        }
    }

    fun undoLastArtistEdit() {
        viewModelScope.launch {
            when (val res = container.artistRepository.undoLastAction()) {
                is ArtistOperationResult.Success -> statusBanner.value = res.message
                is ArtistOperationResult.Error -> statusBanner.value = res.message
            }
        }
    }

    fun clearBanner() { statusBanner.value = null }
}
