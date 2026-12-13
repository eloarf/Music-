package com.example.ui.playlists

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AppContainer
import com.example.data.database.entity.GenreEntity
import com.example.data.database.entity.PlaylistEntity
import com.example.data.database.entity.TagEntity
import com.example.data.model.PlaylistModel
import com.example.data.model.Song
import com.example.playlists.ContextualPlaylistEngine
import com.example.playlists.ContextualPlaylistSuggestion
import com.example.playlists.MoodPlaylistEngine
import com.example.playlists.MoodPlaylistMix
import com.example.playlists.SmartPlaylistRuleSet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class PlaylistsUiState(
    val playlists: List<PlaylistModel> = emptyList(),
    val allTags: List<TagEntity> = emptyList(),
    val allGenres: List<GenreEntity> = emptyList(),
    val contextualSuggestions: List<ContextualPlaylistSuggestion> = emptyList(),
    val moodMixes: List<MoodPlaylistMix> = emptyList()
)

class PlaylistsViewModel(private val container: AppContainer) : ViewModel() {

    val uiState: StateFlow<PlaylistsUiState> = combine(
        container.playlistRepository.observePlaylistsWithCounts(),
        container.tagRepository.allTags,
        container.genreRepository.allGenres,
        container.musicRepository.observeAvailableSongs(),
        container.database.listeningDao().observeRecentSessions(300)
    ) { playlists, tags, genres, songs, sessions ->
        val contextual = ContextualPlaylistEngine.generateSuggestions(
            songs = songs,
            sessions = sessions
        )
        val moods = MoodPlaylistEngine.generateMoodMixes(
            songs = songs,
            sessions = sessions
        )
        PlaylistsUiState(
            playlists = playlists,
            allTags = tags,
            allGenres = genres,
            contextualSuggestions = contextual,
            moodMixes = moods
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = PlaylistsUiState()
    )

    fun saveMixAsPlaylist(name: String, description: String, songs: List<Song>) {
        if (songs.isEmpty()) return
        viewModelScope.launch {
            val playlistId = container.playlistRepository.createManualPlaylist(name, description)
            container.playlistRepository.addSongsToPlaylist(playlistId, songs.map { it.id })
        }
    }

    fun observePlaylist(playlistId: Long): Flow<PlaylistEntity?> =
        container.playlistRepository.observePlaylistById(playlistId)

    fun observePlaylistSongs(playlistId: Long): Flow<List<Song>> =
        container.playlistRepository.observeSongsForPlaylist(playlistId)

    fun observePlaylistProfile(playlistId: Long): Flow<com.example.analytics.PlaylistIntelligenceProfile> =
        container.analyticsRepository.observePlaylistProfile(playlistId)

    fun createManualPlaylist(name: String, description: String) {
        viewModelScope.launch {
            container.playlistRepository.createManualPlaylist(name, description)
        }
    }

    fun createSmartPlaylist(name: String, description: String, tags: List<String>, matchAll: Boolean) {
        viewModelScope.launch {
            tags.forEach { container.tagRepository.createOrGetTag(it) }
            container.playlistRepository.createSmartPlaylist(name, description, tags, matchAll)
        }
    }

    fun createSmartRulePlaylist(name: String, description: String, ruleSet: SmartPlaylistRuleSet) {
        viewModelScope.launch {
            container.playlistRepository.createSmartRulePlaylist(name, description, ruleSet)
        }
    }

    fun updateSmartRulePlaylist(
        playlist: PlaylistEntity,
        name: String,
        description: String,
        ruleSet: SmartPlaylistRuleSet
    ) {
        viewModelScope.launch {
            container.playlistRepository.updateSmartRulePlaylist(playlist, name, description, ruleSet)
        }
    }

    fun renamePlaylist(playlist: PlaylistEntity, newName: String, newDesc: String) {
        viewModelScope.launch {
            container.playlistRepository.updatePlaylist(
                playlist.copy(name = newName.trim(), description = newDesc.trim())
            )
        }
    }

    fun updateSortPreference(playlist: PlaylistEntity, sortPref: String) {
        viewModelScope.launch {
            container.playlistRepository.updatePlaylist(playlist.copy(sortPreference = sortPref))
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            container.playlistRepository.deletePlaylist(playlistId)
        }
    }

    fun removeSongFromPlaylist(playlistId: Long, songId: Long) {
        viewModelScope.launch {
            container.playlistRepository.removeSongFromPlaylist(playlistId, songId)
        }
    }

    fun moveSongInPlaylist(playlistId: Long, currentSongs: List<Song>, fromIndex: Int, toIndex: Int) {
        if (fromIndex !in currentSongs.indices || toIndex !in currentSongs.indices) return
        val mutable = currentSongs.toMutableList()
        val item = mutable.removeAt(fromIndex)
        mutable.add(toIndex, item)
        viewModelScope.launch {
            container.playlistRepository.reorderPlaylist(playlistId, mutable.map { it.id })
        }
    }
}
