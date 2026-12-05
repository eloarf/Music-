package com.example.ui.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AppContainer
import com.example.data.database.entity.TagEntity
import com.example.data.model.LibrarySortOption
import com.example.data.model.PlaylistModel
import com.example.data.model.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class LibraryTab(val label: String) {
    SONGS("Songs"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    FORMATS("Formats")
}

data class AlbumGroup(
    val name: String,
    val artist: String,
    val artworkPath: String?,
    val songs: List<Song>
)

data class ArtistGroup(
    val name: String,
    val albumCount: Int,
    val songs: List<Song>
)

data class FormatGroup(
    val format: String,
    val songs: List<Song>
)

data class LibraryUiState(
    val songs: List<Song> = emptyList(),
    val albums: List<AlbumGroup> = emptyList(),
    val artists: List<ArtistGroup> = emptyList(),
    val formats: List<FormatGroup> = emptyList(),
    val allTags: List<TagEntity> = emptyList(),
    val manualPlaylists: List<PlaylistModel> = emptyList(),
    val searchQuery: String = "",
    val selectedTab: LibraryTab = LibraryTab.SONGS,
    val sortOption: LibrarySortOption = LibrarySortOption.TITLE,
    val selectedTagFilter: String? = null,
    val showUnavailable: Boolean = true,
    val isScanning: Boolean = false,
    val statusBanner: String? = null
)

class LibraryViewModel(private val container: AppContainer) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val selectedTab = MutableStateFlow(LibraryTab.SONGS)
    private val sortOption = MutableStateFlow(LibrarySortOption.TITLE)
    private val selectedTagFilter = MutableStateFlow<String?>(null)
    private val isScanning = MutableStateFlow(false)
    private val statusBanner = MutableStateFlow<String?>(null)

    val uiState: StateFlow<LibraryUiState> = combine(
        container.musicRepository.observeAllSongs(),
        container.tagRepository.allTags,
        container.playlistRepository.observePlaylistsWithCounts(),
        container.settingsRepository.userSettings,
        searchQuery,
        selectedTab,
        sortOption,
        selectedTagFilter,
        isScanning,
        statusBanner
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val allSongs = values[0] as List<Song>
        @Suppress("UNCHECKED_CAST")
        val tags = values[1] as List<TagEntity>
        @Suppress("UNCHECKED_CAST")
        val playlists = values[2] as List<PlaylistModel>
        val settings = values[3] as com.example.data.model.UserSettings
        val query = values[4] as String
        val tab = values[5] as LibraryTab
        val sort = values[6] as LibrarySortOption
        val tagFilter = values[7] as String?
        val scanning = values[8] as Boolean
        val banner = values[9] as String?

        container.playbackController.refreshSongsInQueue(allSongs)

        val filtered = allSongs.filter { song ->
            val availOk = settings.showUnavailableTracks || song.isAvailable
            val queryOk = query.isBlank() ||
                song.title.contains(query, ignoreCase = true) ||
                song.artist.contains(query, ignoreCase = true) ||
                song.album.contains(query, ignoreCase = true) ||
                song.tags.any { it.name.contains(query, ignoreCase = true) }
            val tagOk = tagFilter == null || song.tags.any { it.name.equals(tagFilter, ignoreCase = true) }
            availOk && queryOk && tagOk
        }

        val sorted = when (sort) {
            LibrarySortOption.TITLE -> filtered.sortedBy { it.title.lowercase() }
            LibrarySortOption.ARTIST -> filtered.sortedBy { it.artist.lowercase() }
            LibrarySortOption.ALBUM -> filtered.sortedBy { it.album.lowercase() }
            LibrarySortOption.RECENTLY_ADDED -> filtered.sortedByDescending { it.dateAdded }
            LibrarySortOption.DURATION -> filtered.sortedByDescending { it.durationMs }
        }

        val albums = filtered.groupBy { it.album }.map { (albumName, grp) ->
            AlbumGroup(
                name = albumName,
                artist = grp.firstOrNull()?.albumArtist ?: "Unknown Artist",
                artworkPath = grp.firstOrNull { it.artworkPath != null }?.artworkPath,
                songs = grp.sortedBy { it.trackNumber }
            )
        }.sortedBy { it.name.lowercase() }

        val artists = filtered.groupBy { it.artist }.map { (artistName, grp) ->
            ArtistGroup(
                name = artistName,
                albumCount = grp.map { it.album }.distinct().size,
                songs = grp.sortedBy { it.title.lowercase() }
            )
        }.sortedBy { it.name.lowercase() }

        val formats = filtered.groupBy { it.audioFormat }.map { (fmt, grp) ->
            FormatGroup(format = fmt, songs = grp)
        }.sortedByDescending { it.songs.size }

        LibraryUiState(
            songs = sorted,
            albums = albums,
            artists = artists,
            formats = formats,
            allTags = tags,
            manualPlaylists = playlists.filter { !it.isSmart },
            searchQuery = query,
            selectedTab = tab,
            sortOption = sort,
            selectedTagFilter = tagFilter,
            showUnavailable = settings.showUnavailableTracks,
            isScanning = scanning,
            statusBanner = banner
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = LibraryUiState()
    )

    fun setSearchQuery(value: String) { searchQuery.value = value }
    fun setTab(tab: LibraryTab) { selectedTab.value = tab }
    fun setSortOption(option: LibrarySortOption) { sortOption.value = option }
    fun setTagFilter(tagName: String?) {
        selectedTagFilter.value = if (selectedTagFilter.value == tagName) null else tagName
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

    fun clearBanner() { statusBanner.value = null }
}
