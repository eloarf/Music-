package com.example.ui.journal

import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AppContainer
import com.example.core.FormatUtils
import com.example.data.database.entity.JournalEntryEntity
import com.example.data.model.Song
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

enum class JournalViewMode(val label: String) {
    TIMELINE("Timeline"),
    CALENDAR("Calendar")
}

@Immutable
data class JournalUiState(
    val entries: List<JournalEntryEntity> = emptyList(),
    val allEntriesCount: Int = 0,
    val allSongs: List<Song> = emptyList(),
    val availableMoods: List<String> = emptyList(),
    val availableTags: List<String> = emptyList(),
    val availableArtists: List<String> = emptyList(),
    val availableAlbums: List<String> = emptyList(),
    val entryCountsByDate: Map<String, Int> = emptyMap(),
    val searchQuery: String = "",
    val selectedMood: String? = null,
    val selectedTag: String? = null,
    val selectedArtist: String? = null,
    val selectedAlbum: String? = null,
    val selectedDateKey: String? = null,
    val linkedSongsOnly: Boolean = false,
    val viewMode: JournalViewMode = JournalViewMode.TIMELINE,
    val statusMessage: String? = null
)

class JournalViewModel(private val container: AppContainer) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    val searchQueryText: StateFlow<String> = searchQuery.asStateFlow()

    @OptIn(FlowPreview::class)
    private val debouncedQuery = searchQuery
        .debounce { if (it.isBlank()) 0L else 100L }
        .distinctUntilChanged()

    private val selectedMood = MutableStateFlow<String?>(null)
    private val selectedTag = MutableStateFlow<String?>(null)
    private val selectedArtist = MutableStateFlow<String?>(null)
    private val selectedAlbum = MutableStateFlow<String?>(null)
    private val selectedDateKey = MutableStateFlow<String?>(null)
    private val linkedSongsOnly = MutableStateFlow(false)
    private val viewMode = MutableStateFlow(JournalViewMode.TIMELINE)
    private val statusMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<JournalUiState> = combine(
        container.journalRepository.allEntries,
        container.musicRepository.observeAllSongs(),
        debouncedQuery,
        selectedMood,
        selectedTag,
        selectedArtist,
        selectedAlbum,
        selectedDateKey,
        linkedSongsOnly,
        viewMode,
        statusMessage
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val allEntries = values[0] as List<JournalEntryEntity>
        @Suppress("UNCHECKED_CAST")
        val allSongs = values[1] as List<Song>
        val query = values[2] as String
        val mood = values[3] as String?
        val tag = values[4] as String?
        val artist = values[5] as String?
        val album = values[6] as String?
        val dateKey = values[7] as String?
        val onlySongs = values[8] as Boolean
        val mode = values[9] as JournalViewMode
        val banner = values[10] as String?

        val countsByDate = allEntries.groupingBy { FormatUtils.todayDateKey(it.createdAt) }.eachCount()

        val filtered = allEntries.filter { entry ->
            val qOk = query.isBlank() ||
                entry.title.contains(query, ignoreCase = true) ||
                entry.content.contains(query, ignoreCase = true) ||
                (entry.songTitleSnapshot?.contains(query, ignoreCase = true) == true) ||
                (entry.artistSnapshot?.contains(query, ignoreCase = true) == true) ||
                (entry.albumSnapshot?.contains(query, ignoreCase = true) == true) ||
                entry.tagsCsv.contains(query, ignoreCase = true)
            val moodOk = mood == null || entry.mood.equals(mood, ignoreCase = true)
            val tagList = entry.tagsCsv.split(",").map { it.trim().lowercase() }.filter { it.isNotEmpty() }
            val tagOk = tag == null || tag.lowercase() in tagList
            val artistOk = artist == null || entry.artistSnapshot.equals(artist, ignoreCase = true)
            val albumOk = album == null || entry.albumSnapshot.equals(album, ignoreCase = true)
            val dateOk = dateKey == null || FormatUtils.todayDateKey(entry.createdAt) == dateKey
            val songOnlyOk = !onlySongs || entry.songId != null || !entry.songTitleSnapshot.isNullOrBlank()
            qOk && moodOk && tagOk && artistOk && albumOk && dateOk && songOnlyOk
        }

        val moods = allEntries.mapNotNull { it.mood?.trim()?.takeIf { m -> m.isNotEmpty() } }
            .distinct()
            .sorted()
        val tags = allEntries.flatMap { e ->
            e.tagsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        }.distinct().sorted()
        val artists = allEntries.mapNotNull { it.artistSnapshot?.trim()?.takeIf { a -> a.isNotEmpty() } }
            .distinct()
            .sorted()
        val albums = allEntries.mapNotNull { it.albumSnapshot?.trim()?.takeIf { al -> al.isNotEmpty() } }
            .distinct()
            .sorted()

        JournalUiState(
            entries = filtered,
            allEntriesCount = allEntries.size,
            allSongs = allSongs,
            availableMoods = moods,
            availableTags = tags,
            availableArtists = artists,
            availableAlbums = albums,
            entryCountsByDate = countsByDate,
            searchQuery = query,
            selectedMood = mood,
            selectedTag = tag,
            selectedArtist = artist,
            selectedAlbum = album,
            selectedDateKey = dateKey,
            linkedSongsOnly = onlySongs,
            viewMode = mode,
            statusMessage = banner
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = JournalUiState()
    )

    fun setSearchQuery(q: String) { searchQuery.value = q }
    fun setViewMode(mode: JournalViewMode) { viewMode.value = mode }
    fun toggleMoodFilter(mood: String) {
        selectedMood.value = if (selectedMood.value == mood) null else mood
    }
    fun toggleTagFilter(tag: String) {
        selectedTag.value = if (selectedTag.value == tag) null else tag
    }
    fun setArtistFilter(artist: String?) {
        selectedArtist.value = if (selectedArtist.value == artist) null else artist
    }
    fun setAlbumFilter(album: String?) {
        selectedAlbum.value = if (selectedAlbum.value == album) null else album
    }
    fun setDateKeyFilter(dateKey: String?) {
        selectedDateKey.value = if (selectedDateKey.value == dateKey) null else dateKey
    }
    fun toggleLinkedSongsOnly() {
        linkedSongsOnly.value = !linkedSongsOnly.value
    }
    fun clearAllFilters() {
        searchQuery.value = ""
        selectedMood.value = null
        selectedTag.value = null
        selectedArtist.value = null
        selectedAlbum.value = null
        selectedDateKey.value = null
        linkedSongsOnly.value = false
    }

    fun createEntry(
        title: String,
        content: String,
        mood: String?,
        tags: List<String>,
        rating: Int,
        linkedSong: Song?,
        customArtist: String? = null,
        customAlbum: String? = null
    ) {
        if (content.isBlank()) return
        viewModelScope.launch {
            container.journalRepository.createEntry(
                title = title,
                content = content,
                mood = mood,
                tags = tags,
                rating = rating,
                linkedSong = linkedSong,
                customArtist = customArtist,
                customAlbum = customAlbum
            )
            statusMessage.value = "Saved journal memory."
        }
    }

    fun updateEntry(
        existing: JournalEntryEntity,
        title: String,
        content: String,
        mood: String?,
        tags: List<String>,
        rating: Int,
        linkedSong: Song?,
        clearSongAssociation: Boolean,
        customArtist: String? = null,
        customAlbum: String? = null
    ) {
        if (content.isBlank()) return
        viewModelScope.launch {
            container.journalRepository.updateEntry(
                existing = existing,
                title = title,
                content = content,
                mood = mood,
                tags = tags,
                rating = rating,
                linkedSong = linkedSong,
                clearSongAssociation = clearSongAssociation,
                customArtist = customArtist,
                customAlbum = customAlbum
            )
            statusMessage.value = "Updated journal entry."
        }
    }

    fun deleteEntry(entryId: Long) {
        viewModelScope.launch {
            container.journalRepository.deleteEntry(entryId)
            statusMessage.value = "Deleted journal entry."
        }
    }

    fun exportMarkdown(uri: Uri) {
        viewModelScope.launch {
            try {
                val entries = container.journalRepository.getAllEntriesOnce()
                container.journalRepository.exportJournalMarkdown(uri, entries)
                statusMessage.value = "Exported ${entries.size} journal entries as Markdown."
            } catch (e: Exception) {
                statusMessage.value = "Export failed: ${e.message}"
            }
        }
    }

    fun exportJson(uri: Uri) {
        viewModelScope.launch {
            try {
                val entries = container.journalRepository.getAllEntriesOnce()
                container.journalRepository.exportJournalJson(uri, entries)
                statusMessage.value = "Exported ${entries.size} journal entries as JSON."
            } catch (e: Exception) {
                statusMessage.value = "Export failed: ${e.message}"
            }
        }
    }

    fun clearStatusMessage() { statusMessage.value = null }
}
