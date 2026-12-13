package com.example.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.example.artists.ArtistCreditParser
import com.example.data.database.AppDatabase
import com.example.data.database.entity.AlbumDefaultGenreEntity
import com.example.data.database.entity.ArtistAliasEntity
import com.example.data.database.entity.ArtistEntity
import com.example.data.database.entity.ArtistExceptionEntity
import com.example.data.database.entity.DailyListeningSummaryEntity
import com.example.data.database.entity.GenreEntity
import com.example.data.database.entity.JournalEntryEntity
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.PlaybackBehaviorEventEntity
import com.example.data.database.entity.PlaylistEntity
import com.example.data.database.entity.PlaylistSongEntity
import com.example.data.database.entity.SavedQueueEntity
import com.example.data.database.entity.SongArtistCrossRef
import com.example.data.database.entity.SongGenreCrossRef
import com.example.data.database.entity.SongLyricsEntity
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
import java.io.File

@Serializable
data class SongMetadataOverrideBackup(
    val audioUri: String,
    val rating: Int = 0,
    val isFavorite: Boolean = false,
    val title: String? = null,
    val artist: String? = null,
    val albumArtist: String? = null,
    val album: String? = null,
    val year: Int? = null,
    val metadataEditedByUser: Boolean = false,
    val genresEditedByUser: Boolean = false,
    val artistsEditedByUser: Boolean = false,
    val isArtistCreditAmbiguous: Boolean = false
)

@Serializable
data class PersonalMusicBackup(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAt: Long = System.currentTimeMillis(),
    val songUriById: Map<Long, String> = emptyMap(),
    val songOverrides: List<SongMetadataOverrideBackup> = emptyList(),
    val playlists: List<PlaylistEntity> = emptyList(),
    val playlistSongs: List<PlaylistSongEntity> = emptyList(),
    val tags: List<TagEntity> = emptyList(),
    val songTags: List<SongTagEntity> = emptyList(),
    val genres: List<GenreEntity> = emptyList(),
    val songGenres: List<SongGenreCrossRef> = emptyList(),
    val albumDefaultGenres: List<AlbumDefaultGenreEntity> = emptyList(),
    val artists: List<ArtistEntity> = emptyList(),
    val songArtists: List<SongArtistCrossRef> = emptyList(),
    val artistAliases: List<ArtistAliasEntity> = emptyList(),
    val artistExceptions: List<ArtistExceptionEntity> = emptyList(),
    val songLyrics: List<SongLyricsEntity> = emptyList(),
    val journalEntries: List<JournalEntryEntity> = emptyList(),
    val listeningSessions: List<ListeningSessionEntity> = emptyList(),
    val dailySummaries: List<DailyListeningSummaryEntity> = emptyList(),
    val playbackBehaviorEvents: List<PlaybackBehaviorEventEntity> = emptyList(),
    val savedQueues: List<SavedQueueEntity> = emptyList(),
    val customThemes: List<AppThemeConfig> = emptyList(),
    val userSettings: UserSettings? = null
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 4
    }
}

enum class RestoreMode {
    MERGE,
    REPLACE
}

data class BackupPreview(
    val schemaVersion: Int,
    val exportedAt: Long,
    val playlistsCount: Int,
    val smartPlaylistsCount: Int,
    val genresCount: Int,
    val tagsCount: Int,
    val songOverridesCount: Int,
    val songLyricsCount: Int,
    val journalEntriesCount: Int,
    val listeningSessionsCount: Int,
    val customThemesCount: Int,
    val matchedLocalSongsCount: Int,
    val totalBackupSongsCount: Int,
    val savedQueuesCount: Int = 0
)

data class BackupRestoreResult(
    val playlistsRestored: Int,
    val tagsRestored: Int,
    val genresRestored: Int,
    val sessionsRestored: Int,
    val themesRestored: Int,
    val lyricsRestored: Int = 0,
    val journalsRestored: Int = 0,
    val overridesRestored: Int = 0,
    val savedQueuesRestored: Int = 0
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

    suspend fun buildBackupPayload(): PersonalMusicBackup = withContext(Dispatchers.IO) {
        val songs = database.songDao().getAllSongsOnce()
        val playlists = database.playlistDao().getAllPlaylistsOnce()
        val playlistSongs = database.playlistDao().getAllPlaylistSongsOnce()
        val tags = database.tagDao().getAllTagsOnce()
        val songTags = database.tagDao().getAllSongTagsOnce()
        val genres = database.genreDao().getAllGenresOnce()
        val songGenres = database.genreDao().getAllSongGenresOnce()
        val albumDefaultGenres = database.genreDao().getAllAlbumDefaultGenresOnce()
        val artists = database.artistDao().getAllArtistsOnce()
        val songArtists = database.artistDao().getAllSongArtistCrossRefsOnce()
        val artistAliases = database.artistDao().getAllAliasesOnce()
        val artistExceptions = database.artistDao().getAllExceptionsOnce()
        val songLyrics = database.lyricsDao().getAllLyricsOnce()
            .filter { it.sourceType != SongLyricsEntity.SOURCE_NONE }
        val journalEntries = database.journalDao().getAllEntriesOnce()
        val sessions = database.listeningDao().getAllSessionsOnce()
        val daily = database.listeningDao().getAllDailySummariesOnce()
        val behaviorEvents = database.listeningDao().getAllBehaviorEventsOnce()
        val savedQueues = database.savedQueueDao().getAllQueuesOnce()
        val customThemes = settingsRepository.getCustomThemesOnce()
        val settings = settingsRepository.getSettingsOnce()

        val overrides = songs.filter {
            it.rating > 0 || it.isFavorite || it.metadataEditedByUser || it.genresEditedByUser ||
                it.artistsEditedByUser || it.isArtistCreditAmbiguous
        }.map { song ->
            SongMetadataOverrideBackup(
                audioUri = song.audioUri,
                rating = song.rating,
                isFavorite = song.isFavorite,
                title = if (song.metadataEditedByUser) song.title else null,
                artist = if (song.metadataEditedByUser) song.artist else null,
                albumArtist = if (song.metadataEditedByUser) song.albumArtist else null,
                album = if (song.metadataEditedByUser) song.album else null,
                year = if (song.metadataEditedByUser) song.year else null,
                metadataEditedByUser = song.metadataEditedByUser,
                genresEditedByUser = song.genresEditedByUser,
                artistsEditedByUser = song.artistsEditedByUser,
                isArtistCreditAmbiguous = song.isArtistCreditAmbiguous
            )
        }

        PersonalMusicBackup(
            schemaVersion = PersonalMusicBackup.CURRENT_SCHEMA_VERSION,
            songUriById = songs.associate { it.id to it.audioUri },
            songOverrides = overrides,
            playlists = playlists,
            playlistSongs = playlistSongs,
            tags = tags,
            songTags = songTags,
            genres = genres,
            songGenres = songGenres,
            albumDefaultGenres = albumDefaultGenres,
            artists = artists,
            songArtists = songArtists,
            artistAliases = artistAliases,
            artistExceptions = artistExceptions,
            songLyrics = songLyrics,
            journalEntries = journalEntries,
            listeningSessions = sessions,
            dailySummaries = daily,
            playbackBehaviorEvents = behaviorEvents,
            savedQueues = savedQueues,
            customThemes = customThemes,
            userSettings = settings
        )
    }

    suspend fun exportBackupToUri(uri: Uri): Int = withContext(Dispatchers.IO) {
        val payload = buildBackupPayload()
        val encoded = json.encodeToString(payload)
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(encoded.toByteArray(Charsets.UTF_8))
        } ?: throw IllegalStateException("Could not open destination file for writing.")

        payload.playlists.size +
            payload.tags.size +
            payload.genres.size +
            payload.songOverrides.size +
            payload.songLyrics.size +
            payload.journalEntries.size +
            payload.listeningSessions.size +
            payload.savedQueues.size +
            payload.customThemes.size
    }

    suspend fun createPreRepairSafetyBackup(): File = withContext(Dispatchers.IO) {
        val payload = buildBackupPayload()
        val encoded = json.encodeToString(payload)
        if (encoded.isBlank()) {
            throw IllegalStateException("Encoded safety backup payload was empty.")
        }
        val dir = File(context.filesDir, "safety_backups")
        if (!dir.exists() && !dir.mkdirs()) {
            throw IllegalStateException("Unable to create safety backup directory.")
        }
        val outFile = File(dir, "pre_repair_backup_${System.currentTimeMillis()}.json")
        outFile.writeText(encoded, Charsets.UTF_8)
        if (!outFile.exists() || outFile.length() == 0L) {
            throw IllegalStateException("Safety backup file verification failed.")
        }
        outFile
    }

    suspend fun previewBackupFromUri(uri: Uri): BackupPreview = withContext(Dispatchers.IO) {
        val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            ?: throw IllegalStateException("Could not open backup file for reading.")
        val backup = json.decodeFromString<PersonalMusicBackup>(raw)
        val localUris = database.songDao().getAllSongsOnce().map { it.audioUri }.toHashSet()
        val matchedCount = backup.songUriById.values.count { it in localUris }

        BackupPreview(
            schemaVersion = backup.schemaVersion,
            exportedAt = backup.exportedAt,
            playlistsCount = backup.playlists.size,
            smartPlaylistsCount = backup.playlists.count {
                it.playlistType == PlaylistEntity.TYPE_SMART_TAG ||
                    it.playlistType == PlaylistEntity.TYPE_SMART_RULES
            },
            genresCount = backup.genres.size,
            tagsCount = backup.tags.size,
            songOverridesCount = backup.songOverrides.size,
            songLyricsCount = backup.songLyrics.size,
            journalEntriesCount = backup.journalEntries.size,
            listeningSessionsCount = backup.listeningSessions.size,
            customThemesCount = backup.customThemes.size,
            matchedLocalSongsCount = matchedCount,
            totalBackupSongsCount = backup.songUriById.size,
            savedQueuesCount = backup.savedQueues.size
        )
    }

    suspend fun importBackupFromUri(
        uri: Uri,
        mode: RestoreMode = RestoreMode.MERGE
    ): BackupRestoreResult = withContext(Dispatchers.IO) {
        val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            ?: throw IllegalStateException("Could not open backup file for reading.")
        val backup = json.decodeFromString<PersonalMusicBackup>(raw)
        importBackupPayload(backup, mode)
    }

    suspend fun importBackupPayload(
        backup: PersonalMusicBackup,
        mode: RestoreMode = RestoreMode.MERGE
    ): BackupRestoreResult = withContext(Dispatchers.IO) {
        var tagsRestored = 0
        var genresRestored = 0
        var playlistsRestored = 0
        var sessionsRestored = 0
        var lyricsRestored = 0
        var journalsRestored = 0
        var overridesRestored = 0
        var savedQueuesRestored = 0

        database.withTransaction {
            val allSongs = database.songDao().getAllSongsOnce()
            val currentSongsByUri = allSongs.associateBy { it.audioUri }
            val oldIdToNewSongId = mutableMapOf<Long, Long>()
            backup.songUriById.forEach { (oldId, audioUri) ->
                currentSongsByUri[audioUri]?.let { song ->
                    oldIdToNewSongId[oldId] = song.id
                }
            }

            if (mode == RestoreMode.REPLACE) {
                database.playlistDao().getAllPlaylistsOnce().forEach {
                    database.playlistDao().deletePlaylistById(it.id)
                }
                database.savedQueueDao().clearAllQueues()
                database.tagDao().getAllTagsOnce().forEach {
                    database.tagDao().deleteTagById(it.id)
                }
                database.genreDao().getAllGenresOnce().forEach {
                    database.genreDao().deleteGenreById(it.id)
                }
                database.artistDao().clearAllSongArtistCrossRefs()
                database.artistDao().clearAllAliases()
                database.artistDao().clearAllExceptions()
                database.artistDao().clearAllArtists()
                database.lyricsDao().getAllLyricsOnce().forEach {
                    database.lyricsDao().deleteLyricsForSong(it.songId)
                }
                database.journalDao().getAllEntriesOnce().forEach {
                    database.journalDao().deleteEntryById(it.id)
                }
                database.listeningDao().clearAllSessions()
                database.listeningDao().clearActiveCheckpoint()
                database.listeningDao().clearAllDailySummaries()
                database.listeningDao().clearAllBehaviorEvents()
                allSongs.forEach { song ->
                    if (song.rating != 0 || song.isFavorite || song.artistsEditedByUser || song.isArtistCreditAmbiguous) {
                        database.songDao().updateSong(
                            song.copy(
                                rating = 0,
                                isFavorite = false,
                                artistsEditedByUser = false,
                                isArtistCreditAmbiguous = false
                            )
                        )
                    }
                }
            }

            val legacyFivePointScale = backup.schemaVersion < 4

            // 1. Song ratings, favorites & manual metadata overrides
            backup.songOverrides.forEach { ov ->
                val target = currentSongsByUri[ov.audioUri] ?: return@forEach
                val scaledRating = if (legacyFivePointScale && ov.rating in 1..5) {
                    ov.rating * 2
                } else {
                    ov.rating.coerceIn(0, 10)
                }
                val updated = target.copy(
                    rating = scaledRating,
                    isFavorite = ov.isFavorite,
                    title = if (ov.metadataEditedByUser && !ov.title.isNullOrBlank()) ov.title else target.title,
                    artist = if (ov.metadataEditedByUser && !ov.artist.isNullOrBlank()) ov.artist else target.artist,
                    albumArtist = if (ov.metadataEditedByUser && !ov.albumArtist.isNullOrBlank()) ov.albumArtist else target.albumArtist,
                    album = if (ov.metadataEditedByUser && !ov.album.isNullOrBlank()) ov.album else target.album,
                    year = if (ov.metadataEditedByUser && ov.year != null) ov.year else target.year,
                    metadataEditedByUser = target.metadataEditedByUser || ov.metadataEditedByUser,
                    genresEditedByUser = target.genresEditedByUser || ov.genresEditedByUser,
                    artistsEditedByUser = target.artistsEditedByUser || ov.artistsEditedByUser,
                    isArtistCreditAmbiguous = ov.isArtistCreditAmbiguous
                )
                database.songDao().updateSong(updated)
                overridesRestored++
            }

            // 2. Restore Tags & SongTags
            val oldTagIdToNewTagId = mutableMapOf<Long, Long>()
            backup.tags.forEach { tag ->
                val existing = database.tagDao().getTagByName(tag.name)
                val newId = existing?.id ?: database.tagDao().insertTag(tag.copy(id = 0L))
                if (newId > 0L) {
                    oldTagIdToNewTagId[tag.id] = newId
                    tagsRestored++
                }
            }
            backup.songTags.forEach { st ->
                val newSongId = oldIdToNewSongId[st.songId]
                val newTagId = oldTagIdToNewTagId[st.tagId]
                if (newSongId != null && newTagId != null) {
                    database.tagDao().attachTagToSong(SongTagEntity(newSongId, newTagId))
                }
            }

            // 3. Restore Genres, SongGenres, AlbumDefaultGenres
            val oldGenreIdToNewGenreId = mutableMapOf<Long, Long>()
            backup.genres.forEach { genre ->
                val existing = database.genreDao().getGenreByNormalizedName(genre.normalizedName)
                val newId = existing?.id ?: database.genreDao().insertGenre(genre.copy(id = 0L))
                if (newId > 0L) {
                    oldGenreIdToNewGenreId[genre.id] = newId
                    genresRestored++
                }
            }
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
            val mappedAlbumDefaults = backup.albumDefaultGenres.mapNotNull { adg ->
                val newGenreId = oldGenreIdToNewGenreId[adg.genreId]
                if (newGenreId != null) AlbumDefaultGenreEntity(adg.albumKey, newGenreId) else null
            }
            if (mappedAlbumDefaults.isNotEmpty()) {
                database.genreDao().insertAlbumDefaultGenres(mappedAlbumDefaults)
            }

            // 3b. Restore Artists, SongArtists, Aliases & Protected Exceptions
            val oldArtistIdToNewArtistId = mutableMapOf<Long, Long>()
            backup.artists.forEach { artist ->
                val existing = database.artistDao().getArtistByNormalizedKey(artist.normalizedKey)
                val newId = existing?.id ?: database.artistDao().insertArtist(artist.copy(id = 0L))
                if (newId > 0L) {
                    oldArtistIdToNewArtistId[artist.id] = newId
                }
            }
            if (backup.songArtists.isNotEmpty()) {
                val restoredRefs = backup.songArtists.mapNotNull { sa ->
                    val newSongId = oldIdToNewSongId[sa.songId]
                    val newArtistId = oldArtistIdToNewArtistId[sa.artistId]
                    if (newSongId != null && newArtistId != null) {
                        sa.copy(songId = newSongId, artistId = newArtistId)
                    } else null
                }
                if (restoredRefs.isNotEmpty()) {
                    restoredRefs.groupBy { it.songId }.forEach { (songId, refs) ->
                        database.artistDao().replaceArtistsForSong(songId, refs)
                    }
                }
            } else if (mode == RestoreMode.REPLACE) {
                // Backward-compatible v3 backup without artist entities: re-derive parsed artists cleanly
                val artistCache = mutableMapOf<String, Long>()
                database.songDao().getAllSongsOnce().forEach { song ->
                    val parse = ArtistCreditParser.parse(song.artist)
                    val refs = mutableListOf<SongArtistCrossRef>()
                    parse.tokens.forEach { token ->
                        val artistId = artistCache.getOrPut(token.normalizedKey) {
                            database.artistDao().getArtistByNormalizedKey(token.normalizedKey)?.id
                                ?: database.artistDao().insertArtist(
                                    ArtistEntity(name = token.name, normalizedKey = token.normalizedKey)
                                )
                        }
                        if (artistId > 0L) {
                            refs += SongArtistCrossRef(
                                songId = song.id,
                                artistId = artistId,
                                position = token.position,
                                isPrimary = token.isPrimary,
                                role = token.role.name
                            )
                        }
                    }
                    database.artistDao().replaceArtistsForSong(song.id, refs)
                }
            }
            backup.artistAliases.forEach { alias ->
                val newArtistId = oldArtistIdToNewArtistId[alias.artistId] ?: return@forEach
                database.artistDao().insertAlias(alias.copy(id = 0L, artistId = newArtistId))
            }
            if (backup.artistExceptions.isNotEmpty()) {
                database.artistDao().insertExceptions(
                    backup.artistExceptions.map { it.copy(id = 0L) }
                )
            }

            // 4. Restore Playlists & PlaylistSongs (preserving smartRulesJson)
            val existingPlaylistsByKey = database.playlistDao().getAllPlaylistsOnce()
                .associateBy { "${it.name.trim().lowercase()}_${it.playlistType}" }
            val oldPlaylistIdToNewId = mutableMapOf<Long, Long>()
            backup.playlists.forEach { pl ->
                val migratedRulesJson = if (legacyFivePointScale && pl.smartRulesJson != null && !pl.smartRulesJson.contains("\"ratingScale\"")) {
                    com.example.playlists.SmartPlaylistEngine.decode(pl.smartRulesJson)?.let { decoded ->
                        com.example.playlists.SmartPlaylistEngine.encode(
                            com.example.playlists.SmartPlaylistEngine.rescaleLegacyRuleSetIfNeeded(decoded, true)
                        )
                    } ?: pl.smartRulesJson
                } else pl.smartRulesJson
                val key = "${pl.name.trim().lowercase()}_${pl.playlistType}"
                val existing = if (mode == RestoreMode.MERGE) existingPlaylistsByKey[key] else null
                val resolvedId = if (existing != null) {
                    if (migratedRulesJson != null && existing.smartRulesJson == null) {
                        database.playlistDao().updatePlaylist(
                            existing.copy(smartRulesJson = migratedRulesJson)
                        )
                    }
                    existing.id
                } else {
                    playlistsRestored++
                    database.playlistDao().insertPlaylist(pl.copy(id = 0L, smartRulesJson = migratedRulesJson))
                }
                oldPlaylistIdToNewId[pl.id] = resolvedId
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

            // 5. Restore SongLyrics (mapped safely via songUriById -> local song ID)
            backup.songLyrics.forEach { lyric ->
                val newSongId = oldIdToNewSongId[lyric.songId] ?: return@forEach
                val existing = database.lyricsDao().getLyricsForSongOnce(newSongId)
                val shouldWrite = existing == null ||
                    mode == RestoreMode.REPLACE ||
                    existing.sourceType == SongLyricsEntity.SOURCE_NONE ||
                    lyric.updatedAt > existing.updatedAt
                if (shouldWrite) {
                    database.lyricsDao().upsertLyrics(lyric.copy(songId = newSongId))
                    lyricsRestored++
                }
            }

            // 6. Restore JournalEntries (preserve snapshots even if linked song isn't on this device yet)
            val existingJournalKeys = database.journalDao().getAllEntriesOnce()
                .map { "${it.createdAt}_${it.title}_${it.content.take(40)}" }
                .toHashSet()
            backup.journalEntries.forEach { entry ->
                val key = "${entry.createdAt}_${entry.title}_${entry.content.take(40)}"
                if (mode == RestoreMode.REPLACE || key !in existingJournalKeys) {
                    val mappedSongId = entry.songId?.let { oldIdToNewSongId[it] }
                    val scaledEntryRating = if (legacyFivePointScale && entry.rating in 1..5) {
                        entry.rating * 2
                    } else {
                        entry.rating.coerceIn(0, 10)
                    }
                    database.journalDao().insertEntry(
                        entry.copy(id = 0L, songId = mappedSongId, rating = scaledEntryRating)
                    )
                    existingJournalKeys.add(key)
                    journalsRestored++
                }
            }

            // 7. Restore ListeningSessions & DailySummaries
            val existingSessions = database.listeningDao().getAllSessionsOnce()
                .map { "${it.sessionStart}_${it.songTitleSnapshot}" }
                .toHashSet()
            backup.listeningSessions.forEach { session ->
                val key = "${session.sessionStart}_${session.songTitleSnapshot}"
                if (mode == RestoreMode.REPLACE || key !in existingSessions) {
                    val mappedSongId = session.songId?.let { oldIdToNewSongId[it] }
                    val mappedPlaylistId = session.sourcePlaylistId?.let { oldPlaylistIdToNewId[it] }
                    val resolvedSourceType = session.sourceType.takeIf {
                        it.isNotBlank() && it != ListeningSessionEntity.SOURCE_OTHER
                    } ?: ListeningSessionEntity.inferSourceType(session.playbackSource)
                    val normalizedReason = session.endReason.ifBlank { ListeningSessionEntity.REASON_UNKNOWN }
                    val normalizedOffset = com.example.analytics.AnalyticsTimeUtils.effectiveUtcOffsetMinutes(session)
                    val normalizedDayKey = com.example.analytics.AnalyticsTimeUtils.resolvedLocalDayKey(session)
                    val normalizedHour = com.example.analytics.AnalyticsTimeUtils.localHourFor(session.sessionStart, normalizedOffset)
                    val normalizedWeekday = com.example.analytics.AnalyticsTimeUtils.weekdayMon0For(session.sessionStart, normalizedOffset)
                    val normalizedQualified = com.example.analytics.AnalyticsTimeUtils.resolvedIsQualifiedPlay(session)
                    val insertedId = database.listeningDao().insertSessionIfAbsent(
                        session.copy(
                            id = 0L,
                            songId = mappedSongId,
                            endReason = normalizedReason,
                            localDayKey = normalizedDayKey,
                            utcOffsetMinutes = normalizedOffset,
                            isQualifiedPlay = normalizedQualified,
                            sourceType = resolvedSourceType,
                            sourcePlaylistId = mappedPlaylistId,
                            localStartHour = normalizedHour,
                            weekdayMon0 = normalizedWeekday,
                            wasInterrupted = session.wasInterrupted || normalizedReason == ListeningSessionEntity.REASON_INTERRUPTED
                        )
                    )
                    if (insertedId != -1L) {
                        existingSessions.add(key)
                        sessionsRestored++
                    }
                }
            }
            backup.dailySummaries.forEach { summary ->
                database.listeningDao().upsertDailySummary(summary)
            }
            val existingBehaviorKeys = database.listeningDao().getAllBehaviorEventsOnce()
                .map { "${it.timestampMs}_${it.eventType}_${it.detail}" }
                .toHashSet()
            backup.playbackBehaviorEvents.forEach { ev ->
                val key = "${ev.timestampMs}_${ev.eventType}_${ev.detail}"
                if (mode == RestoreMode.REPLACE || key !in existingBehaviorKeys) {
                    val mappedSongId = ev.songId?.let { oldIdToNewSongId[it] }
                    database.listeningDao().insertBehaviorEvent(
                        ev.copy(id = 0L, songId = mappedSongId)
                    )
                    existingBehaviorKeys.add(key)
                }
            }

            // 7b. Restore Saved Queues mapped via oldIdToNewSongId
            val existingQueueNames = database.savedQueueDao().getAllQueuesOnce()
                .map { it.name.trim().lowercase() }
                .toHashSet()
            backup.savedQueues.forEach { queue ->
                val remappedIds = queue.songIdsCsv.split(',')
                    .mapNotNull { it.trim().toLongOrNull() }
                    .mapNotNull { oldIdToNewSongId[it] }
                if (remappedIds.isEmpty()) return@forEach
                val normalizedKey = queue.name.trim().lowercase()
                if (mode == RestoreMode.REPLACE || normalizedKey !in existingQueueNames) {
                    database.savedQueueDao().insertQueue(
                        queue.copy(
                            id = 0L,
                            songIdsCsv = remappedIds.joinToString(","),
                            currentIndex = queue.currentIndex.coerceIn(0, remappedIds.lastIndex)
                        )
                    )
                    existingQueueNames.add(normalizedKey)
                    savedQueuesRestored++
                }
            }
        }

        // 8. Restore Custom Themes & User Settings (outside SQLite tx since stored in DataStore)
        if (backup.customThemes.isNotEmpty()) {
            val updatedThemes = if (mode == RestoreMode.REPLACE) {
                backup.customThemes.distinctBy { it.id }
            } else {
                (settingsRepository.getCustomThemesOnce() + backup.customThemes).distinctBy { it.id }
            }
            settingsRepository.replaceCustomThemes(updatedThemes)
        } else if (mode == RestoreMode.REPLACE) {
            settingsRepository.replaceCustomThemes(emptyList())
        }

        backup.userSettings?.let { restoredSettings ->
            settingsRepository.updateSettings { restoredSettings }
        }

        BackupRestoreResult(
            playlistsRestored = playlistsRestored,
            tagsRestored = tagsRestored,
            genresRestored = genresRestored,
            sessionsRestored = sessionsRestored,
            themesRestored = backup.customThemes.size,
            lyricsRestored = lyricsRestored,
            journalsRestored = journalsRestored,
            overridesRestored = overridesRestored,
            savedQueuesRestored = savedQueuesRestored
        )
    }
}
