package com.example.ui.search

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AppContainer
import com.example.data.search.UnifiedSearchEngine
import com.example.data.search.UnifiedSearchResults
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class SearchScope(val label: String) {
    ALL("All"),
    TRACKS("Tracks"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    PLAYLISTS("Playlists"),
    GENRES("Genres"),
    TAGS("#Tags"),
    LYRICS("Lyrics"),
    JOURNAL("Journal")
}

@Immutable
data class SearchUiState(
    val query: String = "",
    val selectedScope: SearchScope = SearchScope.ALL,
    val recentQueries: List<String> = emptyList(),
    val results: UnifiedSearchResults = UnifiedSearchResults()
)

class SearchViewModel(private val container: AppContainer) : ViewModel() {

    private val rawQuery = MutableStateFlow("")
    val queryText: StateFlow<String> = rawQuery.asStateFlow()

    private val selectedScope = MutableStateFlow(SearchScope.ALL)

    @OptIn(FlowPreview::class)
    private val debouncedQuery = rawQuery
        .debounce { if (it.isBlank()) 0L else 90L }
        .distinctUntilChanged()

    val uiState: StateFlow<SearchUiState> = combine(
        debouncedQuery,
        selectedScope,
        container.musicRepository.observeAllSongs(),
        container.playlistRepository.observePlaylistsWithCounts(),
        container.genreRepository.allGenres,
        container.tagRepository.allTags,
        container.database.lyricsDao().observeAllLyrics(),
        container.database.journalDao().observeAllEntries(),
        container.settingsRepository.userSettings
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val query = values[0] as String
        val scope = values[1] as SearchScope
        @Suppress("UNCHECKED_CAST")
        val songs = values[2] as List<com.example.data.model.Song>
        @Suppress("UNCHECKED_CAST")
        val playlists = values[3] as List<com.example.data.model.PlaylistModel>
        @Suppress("UNCHECKED_CAST")
        val genres = values[4] as List<com.example.data.database.entity.GenreEntity>
        @Suppress("UNCHECKED_CAST")
        val tags = values[5] as List<com.example.data.database.entity.TagEntity>
        @Suppress("UNCHECKED_CAST")
        val lyrics = values[6] as List<com.example.data.database.entity.SongLyricsEntity>
        @Suppress("UNCHECKED_CAST")
        val journals = values[7] as List<com.example.data.database.entity.JournalEntryEntity>
        val settings = values[8] as com.example.data.model.UserSettings

        val visibleSongs = if (settings.showUnavailableTracks) songs else songs.filter { it.isAvailable }
        val results = UnifiedSearchEngine.search(
            query = query,
            songs = visibleSongs,
            playlists = playlists,
            genres = genres,
            tags = tags,
            lyrics = lyrics,
            journalEntries = journals
        )
        SearchUiState(
            query = query,
            selectedScope = scope,
            recentQueries = settings.recentSearchQueries,
            results = results
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SearchUiState()
    )

    fun setQuery(value: String) {
        rawQuery.value = value
    }

    fun setScope(scope: SearchScope) {
        selectedScope.value = scope
    }

    fun submitSearch(query: String = rawQuery.value) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        rawQuery.value = clean
        viewModelScope.launch {
            container.settingsRepository.recordRecentSearchQuery(clean)
        }
    }

    fun selectRecentQuery(query: String) {
        rawQuery.value = query
        viewModelScope.launch {
            container.settingsRepository.recordRecentSearchQuery(query)
        }
    }

    fun clearRecentQueries() {
        viewModelScope.launch {
            container.settingsRepository.clearRecentSearchQueries()
        }
    }
}
