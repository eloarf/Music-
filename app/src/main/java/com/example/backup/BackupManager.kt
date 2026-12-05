package com.example.backup

import android.content.Context
import android.net.Uri
import com.example.data.database.AppDatabase
import com.example.data.database.entity.AlbumDefaultGenreEntity
import com.example.data.database.entity.DailyListeningSummaryEntity
import com.example.data.database.entity.GenreEntity
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.PlaylistEntity
import com.example.data.database.entity.PlaylistSongEntity
import com.example.data.database.entity.SongGenreCrossRef
import com.example.data.database.entity.SongTagEntity
import com.example.data.database.entity.TagEntity
import com.example.data.model.UserSettings
import com.example.data.repository.SettingsRepository
import com.example.themes.AppThemeConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class PersonalMusicBackup(
    val schemaVersion: Int = 2,
    val exportedAt: Long = System.currentTimeMillis(),
    val songUriById: Map<Long, String> = emptyMap(),
    val playlists: List<PlaylistEntity> = emptyList(),
    val playlistSongs: List<PlaylistSongEntity> = emptyList(),
    val tags: List<TagEntity> = emptyList(),
    val songTags: List<SongTagEntity> = emptyList(),
    val genres: List<GenreEntity> = emptyList(),
    val songGenres: List<SongGenreCrossRef> = emptyList(),
    val albumDefaultGenres: List<AlbumDefaultGenreEntity> = emptyList(),
    val listeningSessions: List<ListeningSessionEntity> = emptyList(),
    val dailySummaries: List<DailyListeningSummaryEntity> = emptyList(),
    val customThemes: List<AppThemeConfig> = emptyList(),
    val userSettings: UserSettings? = null
)

data class BackupRestoreResult(
    val playlistsRestored: Int,
    val tagsRestored: Int,
    val genresRestored: Int,
    val sessionsRestored: Int,
    val themesRestored: Int
)

class BackupManager(
    private val context: Context,
    private val database: AppDatabase,
    private val settingsRepository: SettingsRepository
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun exportBackupToUri(uri: Uri): Int = withContext(Dispatchers.IO) {
        val songs = database.songDao().getAllSongsOnce()
        val playlists = database.playlistDao().getAllPlaylistsOnce()
        val playlistSongs = database.playlistDao().getAllPlaylistSongsOnce()
        val tags = database.tagDao().getAllTagsOnce()
        val songTags = database.tagDao().getAllSongTagsOnce()
        val genres = database.genreDao().getAllGenresOnce()
        val songGenres = database.genreDao().getAllSongGenresOnce()
        val albumDefaultGenres = database.genreDao().getAllAlbumDefaultGenresOnce()
        val sessions = database.listeningDao().getAllSessionsOnce()
        val daily = database.listeningDao().getAllDailySummariesOnce()
        val customThemes = settingsRepository.getCustomThemesOnce()
        val settings = settingsRepository.getSettingsOnce()

        val payload = PersonalMusicBackup(
            schemaVersion = 2,
            songUriById = songs.associate { it.id to it.audioUri },
            playlists = playlists,
            playlistSongs = playlistSongs,
            tags = tags,
            songTags = songTags,
            genres = genres,
            songGenres = songGenres,
            albumDefaultGenres = albumDefaultGenres,
            listeningSessions = sessions,
            dailySummaries = daily,
            customThemes = customThemes,
            userSettings = settings
        )

        val encoded = json.encodeToString(payload)
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(encoded.toByteArray(Charsets.UTF_8))
        } ?: throw IllegalStateException("Could not open destination file for writing.")

        playlists.size + tags.size + genres.size + sessions.size + customThemes.size
    }

    suspend fun importBackupFromUri(uri: Uri): BackupRestoreResult = withContext(Dispatchers.IO) {
        val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            ?: throw IllegalStateException("Could not open backup file for reading.")

        val backup = json.decodeFromString<PersonalMusicBackup>(raw)

        val currentSongsByUri = database.songDao().getAllSongsOnce().associateBy { it.audioUri }
        val oldIdToNewSongId = mutableMapOf<Long, Long>()
        backup.songUriById.forEach { (oldId, audioUri) ->
            currentSongsByUri[audioUri]?.let { song ->
                oldIdToNewSongId[oldId] = song.id
            }
        }

        // Restore Tags
        val oldTagIdToNewTagId = mutableMapOf<Long, Long>()
        var tagsRestored = 0
        backup.tags.forEach { tag ->
            val existing = database.tagDao().getTagByName(tag.name)
            val newId = existing?.id ?: database.tagDao().insertTag(tag.copy(id = 0L))
            if (newId > 0L) {
                oldTagIdToNewTagId[tag.id] = newId
                tagsRestored++
            }
        }

        // Restore SongTags
        backup.songTags.forEach { st ->
            val newSongId = oldIdToNewSongId[st.songId]
            val newTagId = oldTagIdToNewTagId[st.tagId]
            if (newSongId != null && newTagId != null) {
                database.tagDao().attachTagToSong(SongTagEntity(newSongId, newTagId))
            }
        }

        // Restore Genres
        val oldGenreIdToNewGenreId = mutableMapOf<Long, Long>()
        var genresRestored = 0
        backup.genres.forEach { genre ->
            val existing = database.genreDao().getGenreByNormalizedName(genre.normalizedName)
            val newId = existing?.id ?: database.genreDao().insertGenre(genre.copy(id = 0L))
            if (newId > 0L) {
                oldGenreIdToNewGenreId[genre.id] = newId
                genresRestored++
            }
        }

        // Restore SongGenres
        val mappedSongGenres = backup.songGenres.mapNotNull { sg ->
            val newSongId = oldIdToNewSongId[sg.songId]
            val newGenreId = oldGenreIdToNewGenreId[sg.genreId]
            if (newSongId != null && newGenreId != null) {
                SongGenreCrossRef(newSongId, newGenreId, sg.addedAt)
            } else null
        }
        if (mappedSongGenres.isNotEmpty()) {
            database.genreDao().attachGenresToSongs(mappedSongGenres)
            mappedSongGenres.map { it.songId }.distinct().chunked(500).forEach { chunk ->
                database.songDao().markGenresEditedByUserBulk(chunk, true)
            }
        }

        // Restore AlbumDefaultGenres
        val mappedAlbumDefaults = backup.albumDefaultGenres.mapNotNull { adg ->
            val newGenreId = oldGenreIdToNewGenreId[adg.genreId]
            if (newGenreId != null) {
                AlbumDefaultGenreEntity(adg.albumKey, newGenreId)
            } else null
        }
        if (mappedAlbumDefaults.isNotEmpty()) {
            database.genreDao().insertAlbumDefaultGenres(mappedAlbumDefaults)
        }

        // Restore Playlists & PlaylistSongs
        val oldPlaylistIdToNewId = mutableMapOf<Long, Long>()
        var playlistsRestored = 0
        backup.playlists.forEach { pl ->
            val newId = database.playlistDao().insertPlaylist(pl.copy(id = 0L))
            oldPlaylistIdToNewId[pl.id] = newId
            playlistsRestored++
        }
        backup.playlistSongs.forEach { entry ->
            val newPlaylistId = oldPlaylistIdToNewId[entry.playlistId]
            val newSongId = oldIdToNewSongId[entry.songId]
            if (newPlaylistId != null && newSongId != null) {
                database.playlistDao().insertPlaylistSong(
                    entry.copy(playlistId = newPlaylistId, songId = newSongId)
                )
            }
        }

        // Restore ListeningSessions & DailySummaries
        var sessionsRestored = 0
        val existingSessions = database.listeningDao().getAllSessionsOnce()
            .map { "${it.sessionStart}_${it.songTitleSnapshot}" }
            .toHashSet()
        backup.listeningSessions.forEach { session ->
            val key = "${session.sessionStart}_${session.songTitleSnapshot}"
            if (key !in existingSessions) {
                val mappedSongId = session.songId?.let { oldIdToNewSongId[it] }
                database.listeningDao().insertSession(
                    session.copy(id = 0L, songId = mappedSongId)
                )
                sessionsRestored++
            }
        }
        backup.dailySummaries.forEach { summary ->
            database.listeningDao().upsertDailySummary(summary)
        }

        // Restore Custom Themes & User Settings
        if (backup.customThemes.isNotEmpty()) {
            val merged = (settingsRepository.getCustomThemesOnce() + backup.customThemes)
                .distinctBy { it.id }
            settingsRepository.replaceCustomThemes(merged)
        }
        backup.userSettings?.let { restoredSettings ->
            settingsRepository.updateSettings { restoredSettings }
        }

        BackupRestoreResult(
            playlistsRestored = playlistsRestored,
            tagsRestored = tagsRestored,
            genresRestored = genresRestored,
            sessionsRestored = sessionsRestored,
            themesRestored = backup.customThemes.size
        )
    }
}
