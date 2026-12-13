package com.example.data.repository

import com.example.analytics.GenreAnalyticsCalculator
import com.example.artists.ArtistCreditResolver
import com.example.core.FormatUtils
import com.example.data.database.dao.ArtistDao
import com.example.data.database.dao.GenreDao
import com.example.data.database.dao.ListeningDao
import com.example.data.database.dao.PlaylistDao
import com.example.data.database.dao.SavedQueueDao
import com.example.data.database.dao.SongDao
import com.example.data.database.dao.TagDao
import com.example.data.database.entity.ActiveSessionCheckpointEntity
import com.example.data.database.entity.DailyListeningSummaryEntity
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.PlaylistEntity
import com.example.data.database.entity.PlaylistSongEntity
import com.example.data.database.entity.SavedQueueEntity
import com.example.data.database.entity.SongEntity
import com.example.data.database.entity.SongTagEntity
import com.example.data.database.entity.TagEntity
import com.example.data.model.DailyStatPoint
import com.example.data.model.ListeningStatsSummary
import com.example.data.model.PlaylistModel
import com.example.data.model.Song
import com.example.data.model.TopEntityStat
import com.example.data.model.toDomain
import com.example.playlists.SmartPlaylistEngine
import com.example.playlists.SmartPlaylistRuleSet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MusicRepository(
    private val songDao: SongDao,
    private val artistDao: ArtistDao? = null,
    private val artistRepository: ArtistRepository? = null
) {
    private val crossRefsBySongFlow = artistDao?.observeAllSongArtistCrossRefs()
        ?.map { refs -> refs.groupBy { it.songId } }
        ?: flowOf(emptyMap())

    private val protectedCreditsFlow = artistDao?.observeAllExceptions()
        ?.map { list -> list.map { it.normalizedCredit }.toSet() }
        ?: flowOf(emptySet())

    fun observeAllSongs(): Flow<List<Song>> = combine(
        songDao.observeAllSongsWithRelations(),
        crossRefsBySongFlow,
        protectedCreditsFlow
    ) { list, refsBySong, protections ->
        list.map { rel ->
            val credits = ArtistCreditResolver.buildOrderedCredits(
                song = rel.song,
                artists = rel.artists,
                crossRefsForSong = refsBySong[rel.song.id].orEmpty(),
                protectedExceptions = protections
            )
            rel.song.toDomain(rel.tags, rel.genres, rel.artists, credits)
        }
    }.flowOn(Dispatchers.Default)

    fun observeAvailableSongs(): Flow<List<Song>> = combine(
        songDao.observeAvailableSongsWithRelations(),
        crossRefsBySongFlow,
        protectedCreditsFlow
    ) { list, refsBySong, protections ->
        list.map { rel ->
            val credits = ArtistCreditResolver.buildOrderedCredits(
                song = rel.song,
                artists = rel.artists,
                crossRefsForSong = refsBySong[rel.song.id].orEmpty(),
                protectedExceptions = protections
            )
            rel.song.toDomain(rel.tags, rel.genres, rel.artists, credits)
        }
    }.flowOn(Dispatchers.Default)

    suspend fun getSongById(id: Long): SongEntity? = songDao.getSongById(id)

    suspend fun getSongWithRelationsById(id: Long): Song? {
        val rel = songDao.getSongWithRelationsById(id) ?: return null
        val refs = artistDao?.getCrossRefsForSongOnce(id).orEmpty()
        val protections = artistDao?.getAllExceptionsOnce()?.map { it.normalizedCredit }?.toSet().orEmpty()
        val credits = ArtistCreditResolver.buildOrderedCredits(rel.song, rel.artists, refs, protections)
        return rel.song.toDomain(rel.tags, rel.genres, rel.artists, credits)
    }

    suspend fun getAllSongsOnce(): List<SongEntity> = songDao.getAllSongsOnce()

    suspend fun updateSongMetadata(
        songId: Long,
        title: String,
        artist: String,
        albumArtist: String,
        album: String,
        year: Int
    ) {
        val current = songDao.getSongById(songId) ?: return
        val newArtist = artist.trim().ifEmpty { "Unknown Artist" }
        songDao.updateSong(
            current.copy(
                title = title.trim().ifEmpty { current.title },
                artist = newArtist,
                albumArtist = albumArtist.trim().ifEmpty { newArtist },
                album = album.trim().ifEmpty { "Unknown Album" },
                year = year.coerceAtLeast(0),
                metadataEditedByUser = true
            )
        )
        if (!current.artistsEditedByUser) {
            artistRepository?.syncArtistsForSong(songId, newArtist, respectUserOverride = true)
        }
    }

    suspend fun deleteSongFromLibrary(id: Long) {
        songDao.deleteSongById(id)
    }

    suspend fun deleteSongsFromLibrary(ids: List<Long>) {
        ids.distinct().forEach { id -> songDao.deleteSongById(id) }
    }

    suspend fun markSongAvailability(id: Long, isAvailable: Boolean) {
        songDao.setAvailability(id, isAvailable)
    }

    suspend fun setSongRating(id: Long, rating: Int) {
        songDao.setRating(id, rating.coerceIn(0, 10))
    }

    suspend fun setSongFavorite(id: Long, isFavorite: Boolean) {
        songDao.setFavorite(id, isFavorite)
    }

    suspend fun toggleFavorite(id: Long): Boolean {
        val current = songDao.getSongById(id) ?: return false
        val next = !current.isFavorite
        songDao.setFavorite(id, next)
        return next
    }

    fun observeIsFavorite(id: Long): Flow<Boolean> =
        songDao.observeIsFavorite(id).map { it == true }
}

class PlaylistRepository(
    private val playlistDao: PlaylistDao,
    private val songDao: SongDao,
    private val listeningDao: ListeningDao? = null
) {
    private val playStatsFlow: Flow<Map<Long, com.example.playlists.SongPlayStats>> =
        listeningDao?.observeSongListeningAggregates()?.map { list ->
            list.associate { agg ->
                agg.songId to com.example.playlists.SongPlayStats(
                    playCount = agg.qualifiedPlayCount.coerceAtLeast(if (agg.totalSessions > 0) 1 else 0),
                    lastPlayedAt = agg.lastPlayedMs
                )
            }
        } ?: flowOf(emptyMap())

    fun observePlaylists(): Flow<List<PlaylistModel>> = combine(
        playlistDao.observeAllPlaylists(),
        songDao.observeAllSongsWithRelations(),
        playStatsFlow
    ) { playlists, allSongs, playStats ->
        val songs = allSongs.map { it.song.toDomain(it.tags, it.genres) }
        playlists.map { playlist ->
            if (playlist.playlistType == PlaylistEntity.TYPE_SMART_TAG ||
                playlist.playlistType == PlaylistEntity.TYPE_SMART_RULES
            ) {
                val matched = matchSmartSongs(playlist, songs, playStats)
                PlaylistModel(
                    entity = playlist,
                    songCount = matched.size,
                    previewArtworkPath = matched.firstOrNull { it.artworkPath != null }?.artworkPath
                )
            } else {
                PlaylistModel(entity = playlist, songCount = 0)
            }
        }
    }.flowOn(Dispatchers.Default)

    fun observePlaylistsWithCounts(): Flow<List<PlaylistModel>> = combine(
        playlistDao.observeAllPlaylists(),
        songDao.observeAllSongsWithRelations(),
        observeAllManualEntriesFlow(),
        playStatsFlow
    ) { playlists, allSongs, manualMap, playStats ->
        val songs = allSongs.map { it.song.toDomain(it.tags, it.genres) }
        val songsById = songs.associateBy { it.id }
        playlists.map { playlist ->
            if (playlist.playlistType == PlaylistEntity.TYPE_SMART_TAG ||
                playlist.playlistType == PlaylistEntity.TYPE_SMART_RULES
            ) {
                val matched = matchSmartSongs(playlist, songs, playStats)
                PlaylistModel(
                    entity = playlist,
                    songCount = matched.size,
                    previewArtworkPath = matched.firstOrNull { it.artworkPath != null }?.artworkPath
                )
            } else {
                val entries = manualMap[playlist.id].orEmpty()
                val art = entries.firstNotNullOfOrNull { songsById[it.songId]?.artworkPath }
                PlaylistModel(
                    entity = playlist,
                    songCount = entries.size,
                    previewArtworkPath = art
                )
            }
        }
    }.flowOn(Dispatchers.Default)

    private fun observeAllManualEntriesFlow(): Flow<Map<Long, List<PlaylistSongEntity>>> =
        playlistDao.observeAllPlaylists().map { playlists ->
            val allEntries = playlistDao.getAllPlaylistSongsOnce()
            val grouped = allEntries.groupBy { it.playlistId }
            playlists.associate { it.id to (grouped[it.id].orEmpty()) }
        }

    fun observePlaylistById(playlistId: Long): Flow<PlaylistEntity?> =
        playlistDao.observePlaylistById(playlistId)

    fun observeSongsForPlaylist(playlistId: Long): Flow<List<Song>> = combine(
        playlistDao.observePlaylistById(playlistId),
        playlistDao.observeSongsInPlaylist(playlistId),
        songDao.observeAllSongsWithRelations(),
        playStatsFlow
    ) { playlist, manualSongs, allSongs, playStats ->
        if (playlist == null) return@combine emptyList()
        val domainById = allSongs.associate { it.song.id to it.song.toDomain(it.tags, it.genres) }
        val baseSongs = if (playlist.playlistType == PlaylistEntity.TYPE_SMART_TAG ||
            playlist.playlistType == PlaylistEntity.TYPE_SMART_RULES
        ) {
            matchSmartSongs(playlist, domainById.values.toList(), playStats)
        } else {
            manualSongs.mapNotNull { domainById[it.id] }
        }
        applySort(baseSongs, playlist.sortPreference)
    }.flowOn(Dispatchers.Default)

    suspend fun createManualPlaylist(name: String, description: String): Long {
        val now = System.currentTimeMillis()
        return playlistDao.insertPlaylist(
            PlaylistEntity(
                name = name.trim(),
                description = description.trim(),
                createdAt = now,
                modifiedAt = now,
                playlistType = PlaylistEntity.TYPE_MANUAL
            )
        )
    }

    suspend fun createSmartPlaylist(
        name: String,
        description: String,
        tags: List<String>,
        matchAll: Boolean
    ): Long {
        val now = System.currentTimeMillis()
        val normalizedQuery = tags.map { it.trim().removePrefix("#").lowercase() }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(",")
        return playlistDao.insertPlaylist(
            PlaylistEntity(
                name = name.trim(),
                description = description.trim(),
                createdAt = now,
                modifiedAt = now,
                playlistType = PlaylistEntity.TYPE_SMART_TAG,
                smartTagQuery = normalizedQuery,
                smartMatchAll = matchAll
            )
        )
    }

    suspend fun createSmartRulePlaylist(
        name: String,
        description: String,
        ruleSet: SmartPlaylistRuleSet
    ): Long {
        val now = System.currentTimeMillis()
        return playlistDao.insertPlaylist(
            PlaylistEntity(
                name = name.trim(),
                description = description.trim(),
                createdAt = now,
                modifiedAt = now,
                playlistType = PlaylistEntity.TYPE_SMART_RULES,
                smartRulesJson = SmartPlaylistEngine.encode(ruleSet)
            )
        )
    }

    suspend fun updateSmartRulePlaylist(
        playlist: PlaylistEntity,
        name: String,
        description: String,
        ruleSet: SmartPlaylistRuleSet
    ) {
        playlistDao.updatePlaylist(
            playlist.copy(
                name = name.trim(),
                description = description.trim(),
                modifiedAt = System.currentTimeMillis(),
                playlistType = PlaylistEntity.TYPE_SMART_RULES,
                smartRulesJson = SmartPlaylistEngine.encode(ruleSet)
            )
        )
    }

    suspend fun updatePlaylist(playlist: PlaylistEntity) {
        playlistDao.updatePlaylist(playlist.copy(modifiedAt = System.currentTimeMillis()))
    }

    suspend fun deletePlaylist(playlistId: Long) {
        playlistDao.deletePlaylistById(playlistId)
    }

    suspend fun addSongToPlaylist(playlistId: Long, songId: Long) {
        val maxPos = playlistDao.getMaxPosition(playlistId)
        playlistDao.insertPlaylistSong(
            PlaylistSongEntity(
                playlistId = playlistId,
                songId = songId,
                position = maxPos + 1
            )
        )
        playlistDao.touchPlaylist(playlistId)
    }

    suspend fun addSongsToPlaylist(playlistId: Long, songIds: List<Long>) {
        var nextPos = playlistDao.getMaxPosition(playlistId) + 1
        songIds.distinct().forEach { songId ->
            playlistDao.insertPlaylistSong(
                PlaylistSongEntity(
                    playlistId = playlistId,
                    songId = songId,
                    position = nextPos++
                )
            )
        }
        playlistDao.touchPlaylist(playlistId)
    }

    suspend fun removeSongFromPlaylist(playlistId: Long, songId: Long) {
        playlistDao.removeSongFromPlaylist(playlistId, songId)
        playlistDao.touchPlaylist(playlistId)
    }

    suspend fun reorderPlaylist(playlistId: Long, orderedSongIds: List<Long>) {
        playlistDao.reorderPlaylist(playlistId, orderedSongIds)
    }

    private fun matchSmartSongs(
        playlist: PlaylistEntity,
        songs: List<Song>,
        playStats: Map<Long, com.example.playlists.SongPlayStats>
    ): List<Song> {
        if (playlist.playlistType == PlaylistEntity.TYPE_SMART_RULES) {
            val rules = SmartPlaylistEngine.decode(playlist.smartRulesJson) ?: return emptyList()
            return SmartPlaylistEngine.evaluate(rules, songs, playStats)
        }
        val requiredTags = playlist.smartTagQuery
            ?.split(",")
            ?.map { it.trim().removePrefix("#").lowercase() }
            ?.filter { it.isNotEmpty() }
            .orEmpty()
        if (requiredTags.isEmpty()) return emptyList()
        return songs.filter { song ->
            val songTagNames = song.tags.map { it.name.lowercase() }.toSet()
            if (playlist.smartMatchAll) {
                requiredTags.all { it in songTagNames }
            } else {
                requiredTags.any { it in songTagNames }
            }
        }
    }

    private fun applySort(songs: List<Song>, sortPref: String): List<Song> {
        return when (sortPref) {
            PlaylistEntity.SORT_TITLE_ASC -> songs.sortedBy { it.title.lowercase() }
            PlaylistEntity.SORT_ARTIST_ASC -> songs.sortedBy { it.artist.lowercase() }
            PlaylistEntity.SORT_RECENTLY_ADDED -> songs.sortedByDescending { it.dateAdded }
            PlaylistEntity.SORT_DURATION_DESC -> songs.sortedByDescending { it.durationMs }
            else -> songs
        }
    }
}

class TagRepository(private val tagDao: TagDao) {
    val allTags: Flow<List<TagEntity>> = tagDao.observeAllTags()
    val allSongTags: Flow<List<SongTagEntity>> = tagDao.observeAllSongTags()

    fun observeTagsForSong(songId: Long): Flow<List<TagEntity>> =
        tagDao.observeTagsForSong(songId)

    suspend fun createOrGetTag(rawName: String, colorHex: Long = defaultPaletteColor(rawName)): TagEntity {
        val normalized = rawName.trim().removePrefix("#").lowercase().replace(" ", "_")
        val existing = tagDao.getTagByName(normalized)
        if (existing != null) return existing
        val id = tagDao.insertTag(TagEntity(name = normalized, colorHex = colorHex))
        return tagDao.getTagByName(normalized) ?: TagEntity(id = id, name = normalized, colorHex = colorHex)
    }

    suspend fun attachTag(songId: Long, tagId: Long) {
        tagDao.attachTagToSong(SongTagEntity(songId = songId, tagId = tagId))
    }

    suspend fun detachTag(songId: Long, tagId: Long) {
        tagDao.detachTagFromSong(songId, tagId)
    }

    suspend fun toggleTagForSong(songId: Long, rawTagName: String): Boolean {
        val tag = createOrGetTag(rawTagName)
        val existing = tagDao.getAllSongTagsOnce().any { it.songId == songId && it.tagId == tag.id }
        if (existing) {
            tagDao.detachTagFromSong(songId, tag.id)
            return false
        } else {
            tagDao.attachTagToSong(SongTagEntity(songId = songId, tagId = tag.id))
            return true
        }
    }

    suspend fun applyTagToSongs(songIds: List<Long>, rawTagName: String): TagEntity? {
        if (songIds.isEmpty() || rawTagName.isBlank()) return null
        val tag = createOrGetTag(rawTagName)
        songIds.distinct().forEach { songId ->
            tagDao.attachTagToSong(SongTagEntity(songId = songId, tagId = tag.id))
        }
        return tag
    }

    suspend fun deleteTag(tagId: Long) {
        tagDao.deleteTagById(tagId)
    }

    companion object {
        private val tagColors = listOf(
            0xFFE94E8A, 0xFF8E6BFF, 0xFF4ECDC4, 0xFFFF8C32,
            0xFF9CD926, 0xFF3A86FF, 0xFFFFBE0B, 0xFFFF006E
        )

        fun defaultPaletteColor(name: String): Long {
            val idx = kotlin.math.abs(name.hashCode()) % tagColors.size
            return tagColors[idx]
        }
    }
}

class AnalyticsRepository(
    private val listeningDao: ListeningDao,
    private val songDao: SongDao,
    private val genreDao: GenreDao,
    private val artistDao: ArtistDao? = null
) {
    fun observeAvailableSessionYears(): Flow<List<Int>> =
        listeningDao.observeAvailableSessionYears()
            .map { years -> years.filter { it in 1970..2100 } }

    suspend fun getAvailableSessionYearsOnce(): List<Int> =
        listeningDao.getAvailableSessionYearsOnce().filter { it in 1970..2100 }

    fun observeAvailableSessionYearMonths(): Flow<List<String>> =
        listeningDao.observeAvailableSessionYearMonths()
            .map { yms -> yms.filter { it.length == 7 && it[4] == '-' } }

    suspend fun getAvailableSessionYearMonthsOnce(): List<String> =
        listeningDao.getAvailableSessionYearMonthsOnce()
            .filter { it.length == 7 && it[4] == '-' }

    fun observeStats(daysWindow: Int? = null): Flow<ListeningStatsSummary> {
        val windowCutoff = daysWindow?.let { FormatUtils.startOfDaysAgoMillis(it - 1) }
        val sessionsFlow = if (windowCutoff != null) {
            listeningDao.observeSessionsSince(windowCutoff)
        } else {
            listeningDao.observeAllSessions()
        }
        val artistsFlow = artistDao?.observeAllArtists() ?: flowOf(emptyList())
        val aliasesFlow = artistDao?.observeAllAliases() ?: flowOf(emptyList())
        val exceptionsFlow = artistDao?.observeAllExceptions() ?: flowOf(emptyList())

        return combine(
            sessionsFlow,
            listeningDao.observeAllDailySummaries(),
            songDao.observeAllSongsWithRelations(),
            genreDao.observeAllGenres(),
            artistsFlow,
            aliasesFlow,
            exceptionsFlow
        ) { values ->
            @Suppress("UNCHECKED_CAST")
            val sessions = values[0] as List<ListeningSessionEntity>
            @Suppress("UNCHECKED_CAST")
            val dailySummaries = values[1] as List<DailyListeningSummaryEntity>
            @Suppress("UNCHECKED_CAST")
            val songsWithRelations = values[2] as List<com.example.data.database.dao.SongWithRelations>
            @Suppress("UNCHECKED_CAST")
            val allGenres = values[3] as List<com.example.data.database.entity.GenreEntity>
            @Suppress("UNCHECKED_CAST")
            val allArtists = values[4] as List<com.example.data.database.entity.ArtistEntity>
            @Suppress("UNCHECKED_CAST")
            val allAliases = values[5] as List<com.example.data.database.entity.ArtistAliasEntity>
            @Suppress("UNCHECKED_CAST")
            val allExceptions = values[6] as List<com.example.data.database.entity.ArtistExceptionEntity>

            val songsById = songsWithRelations.associateBy { it.song.id }
            val genreColorMap = allGenres.associate { it.normalizedName to it.colorHex }
            val aliasMap = ArtistCreditResolver.buildAliasMap(allArtists, allAliases)
            val protections = allExceptions.map { it.normalizedCredit }.toSet()

            val totalMs = sessions.sumOf { it.actualListenedMs }
            val qualified = sessions.count {
                it.completionStatus == ListeningSessionEntity.STATUS_COMPLETED ||
                    it.completionStatus == ListeningSessionEntity.STATUS_PARTIAL
            }
            val completed = sessions.count { it.completionStatus == ListeningSessionEntity.STATUS_COMPLETED }
            val skipped = sessions.count { it.completionStatus == ListeningSessionEntity.STATUS_SKIPPED }
            val uniqueSongs = sessions.map { it.songId ?: it.songTitleSnapshot }.toSet().size

            data class ArtistStatsAcc(
                var displayName: String,
                var totalMs: Long = 0L,
                var playCount: Int = 0,
                val trackKeys: MutableSet<String> = HashSet(),
                var artworkPath: String? = null
            )
            val artistAcc = LinkedHashMap<String, ArtistStatsAcc>()
            sessions.forEach { session ->
                val resolved = ArtistCreditResolver.resolveSessionArtists(
                    session = session,
                    songsById = songsById,
                    aliasMap = aliasMap,
                    protectedExceptions = protections
                )
                val art = session.songId?.let { songsById[it]?.song?.artworkPath }
                val trackKey = session.songId?.let { "id:$it" } ?: session.songTitleSnapshot.lowercase()
                resolved.forEach { (normKey, displayName) ->
                    val entry = artistAcc.getOrPut(normKey) { ArtistStatsAcc(displayName = displayName) }
                    entry.totalMs += session.actualListenedMs
                    entry.playCount += 1
                    entry.trackKeys += trackKey
                    if (entry.artworkPath == null && art != null) entry.artworkPath = art
                }
            }
            val uniqueArtists = artistAcc.size

            val topSongs = sessions
                .groupBy { it.songId ?: (-1L * it.songTitleSnapshot.hashCode()) }
                .map { (_, group) ->
                    val first = group.first()
                    val songEntity = first.songId?.let { songsById[it]?.song }
                    TopEntityStat(
                        name = songEntity?.title ?: first.songTitleSnapshot,
                        subtitle = songEntity?.artist ?: first.artistSnapshot,
                        playCount = group.count { it.completionStatus != ListeningSessionEntity.STATUS_SKIPPED }
                            .coerceAtLeast(1),
                        totalMs = group.sumOf { it.actualListenedMs },
                        artworkPath = songEntity?.artworkPath,
                        songId = first.songId
                    )
                }
                .sortedByDescending { it.totalMs }
                .take(10)

            val topArtists = artistAcc.values
                .map { acc ->
                    TopEntityStat(
                        name = acc.displayName,
                        subtitle = "${acc.trackKeys.size} tracks",
                        playCount = acc.playCount,
                        totalMs = acc.totalMs,
                        artworkPath = acc.artworkPath
                    )
                }
                .sortedByDescending { it.totalMs }
                .take(8)

            val topAlbums = sessions
                .mapNotNull { session ->
                    val song = session.songId?.let { songsById[it]?.song }
                    val albumName = song?.album?.takeIf { it.isNotBlank() && it != "Unknown Album" }
                        ?: return@mapNotNull null
                    albumName to session
                }
                .groupBy({ it.first }, { it.second })
                .map { (albumName, group) ->
                    val firstSong = group.firstNotNullOfOrNull { s -> s.songId?.let { songsById[it]?.song } }
                    val art = group.firstNotNullOfOrNull { s -> s.songId?.let { songsById[it]?.song?.artworkPath } }
                    TopEntityStat(
                        name = albumName,
                        subtitle = "${firstSong?.albumArtist ?: firstSong?.artist ?: "Unknown Artist"} · ${group.map { it.songTitleSnapshot }.toSet().size} tracks",
                        playCount = group.count { it.completionStatus != ListeningSessionEntity.STATUS_SKIPPED }.coerceAtLeast(1),
                        totalMs = group.sumOf { it.actualListenedMs },
                        artworkPath = art
                    )
                }
                .sortedByDescending { it.totalMs }
                .take(8)

            // Fractional multi-genre breakdown (no double counting + Unclassified bucket in analytics only)
            val genreBreakdown = GenreAnalyticsCalculator.computeBreakdown(
                sessions = sessions,
                songsById = songsById,
                genreColorsByNormalized = genreColorMap
            )
            val topGenres = genreBreakdown
                .filter { !it.isUnclassified }
                .map { stat ->
                    TopEntityStat(
                        name = stat.name,
                        subtitle = "${"%.1f".format(stat.percentage)}% · ${stat.uniqueSongCount} tracks",
                        playCount = stat.playCount,
                        totalMs = stat.totalMs
                    )
                }

            val (trendLabels, genreTrends) = GenreAnalyticsCalculator.computeRecentMonthTrends(
                sessions = sessions,
                songsById = songsById,
                genreColorsByNormalized = genreColorMap
            )
            val monthlyDist = GenreAnalyticsCalculator.computeMonthlyDistributions(
                sessions = sessions,
                songsById = songsById,
                genreColorsByNormalized = genreColorMap
            )
            val yearlyDist = GenreAnalyticsCalculator.computeYearlyDistributions(
                sessions = sessions,
                songsById = songsById,
                genreColorsByNormalized = genreColorMap
            )

            val hourMs = LongArray(24)
            val weekdayMs = LongArray(7)
            sessions.forEach { session ->
                com.example.analytics.AnalyticsTimeUtils.splitSessionAcrossLocalHours(session).forEach { slice ->
                    hourMs[slice.hourOfDay] += slice.durationMs
                    weekdayMs[slice.weekdayMon0] += slice.durationMs
                }
            }

            val summaryMap = dailySummaries.associateBy { it.date }
            val bars = (6 downTo 0).map { offset ->
                val dateKey = FormatUtils.dateKeyDaysAgo(offset)
                val cached = summaryMap[dateKey]
                DailyStatPoint(
                    dateKey = dateKey,
                    label = FormatUtils.shortDayLabel(dateKey),
                    totalMs = cached?.totalListenedMs ?: 0L,
                    playCount = cached?.qualifiedPlayCount ?: 0
                )
            }

            val streak = calculateStreak(summaryMap.keys)

            ListeningStatsSummary(
                totalListenedMs = totalMs,
                qualifiedPlays = qualified,
                totalSessions = sessions.size,
                completedSessions = completed,
                skippedSessions = skipped,
                uniqueSongs = uniqueSongs,
                uniqueArtists = uniqueArtists,
                currentStreakDays = streak,
                topSongs = topSongs,
                topArtists = topArtists,
                topAlbums = topAlbums,
                topGenres = topGenres,
                genreBreakdown = genreBreakdown,
                genreTrendLabels = trendLabels,
                genreTrends = genreTrends,
                monthlyGenreDistributions = monthlyDist,
                yearlyGenreDistributions = yearlyDist,
                dailyBars = bars,
                hourlyMinutes = hourMs.map { it / 60_000L },
                weekdayMinutes = weekdayMs.map { it / 60_000L },
                recentSessions = sessions.take(30)
            )
        }.flowOn(Dispatchers.Default)
    }

    fun observeAllSessions(): Flow<List<ListeningSessionEntity>> =
        listeningDao.observeAllSessions()

    fun observeDeepReport(daysWindow: Int? = null): Flow<com.example.analytics.DeepListeningReport> {
        val windowCutoff = daysWindow?.let { FormatUtils.startOfDaysAgoMillis(it - 1) }
        val windowFlow = if (windowCutoff != null) {
            listeningDao.observeSessionsSince(windowCutoff)
        } else {
            listeningDao.observeAllSessions()
        }
        return combine(
            windowFlow,
            listeningDao.observeAllSessions(),
            songDao.observeAllSongsWithRelations(),
            genreDao.observeAllGenres()
        ) { windowSessions, allSessions, songsWithRelations, allGenres ->
            val songsById = songsWithRelations.associateBy { it.song.id }
            val genreColorMap = allGenres.associate { it.normalizedName to it.colorHex }
            com.example.analytics.DeepListeningIntelligenceEngine.buildDeepReport(
                windowSessions = windowSessions,
                allSessions = allSessions,
                songsById = songsById,
                genreColorsByNormalized = genreColorMap
            )
        }.flowOn(Dispatchers.Default)
    }

    fun observeComparison(
        preset: com.example.analytics.ComparisonPreset
    ): Flow<com.example.analytics.ComparisonResult> = combine(
        listeningDao.observeAllSessions(),
        songDao.observeAllSongsWithRelations(),
        genreDao.observeAllGenres()
    ) { allSessions, songsWithRelations, allGenres ->
        val songsById = songsWithRelations.associateBy { it.song.id }
        val genreColorMap = allGenres.associate { it.normalizedName to it.colorHex }
        com.example.analytics.DeepListeningIntelligenceEngine.computeComparison(
            preset = preset,
            allSessions = allSessions,
            songsById = songsById,
            genreColorsByNormalized = genreColorMap
        )
    }.flowOn(Dispatchers.Default)

    fun observeArtistProfile(
        artistName: String
    ): Flow<com.example.analytics.ArtistIntelligenceProfile?> = combine(
        listeningDao.observeAllSessions(),
        songDao.observeAllSongsWithRelations()
    ) { allSessions, songsWithRelations ->
        val songsById = songsWithRelations.associateBy { it.song.id }
        com.example.analytics.DeepListeningIntelligenceEngine.computeArtistProfile(
            artistName = artistName,
            allSessions = allSessions,
            songsById = songsById
        )
    }.flowOn(Dispatchers.Default)

    fun observeAlbumProfile(
        albumName: String
    ): Flow<com.example.analytics.AlbumIntelligenceProfile?> = combine(
        listeningDao.observeAllSessions(),
        songDao.observeAllSongsWithRelations()
    ) { allSessions, songsWithRelations ->
        val songsById = songsWithRelations.associateBy { it.song.id }
        com.example.analytics.DeepListeningIntelligenceEngine.computeAlbumProfile(
            albumName = albumName,
            allSessions = allSessions,
            songsById = songsById
        )
    }.flowOn(Dispatchers.Default)

    fun observePlaylistProfile(
        playlistId: Long
    ): Flow<com.example.analytics.PlaylistIntelligenceProfile> = combine(
        listeningDao.observeSessionsForPlaylist(playlistId),
        songDao.observeAllSongsWithRelations()
    ) { playlistSessions, songsWithRelations ->
        val songsById = songsWithRelations.associateBy { it.song.id }
        com.example.analytics.DeepListeningIntelligenceEngine.computePlaylistProfile(
            playlistId = playlistId,
            sessions = playlistSessions,
            songsById = songsById
        )
    }.flowOn(Dispatchers.Default)

    fun observeSessionsForSong(songId: Long): Flow<List<ListeningSessionEntity>> =
        listeningDao.observeSessionsForSong(songId)

    suspend fun getSessionsForSongOnce(songId: Long): List<ListeningSessionEntity> =
        listeningDao.getSessionsForSongOnce(songId)

    fun observeSessionsForPlaylist(playlistId: Long): Flow<List<ListeningSessionEntity>> =
        listeningDao.observeSessionsForPlaylist(playlistId)

    suspend fun getAllSessionsOnce(): List<ListeningSessionEntity> =
        listeningDao.getAllSessionsOnce()

    private fun normalizeSessionForStorage(session: ListeningSessionEntity): ListeningSessionEntity {
        val offset = com.example.analytics.AnalyticsTimeUtils.effectiveUtcOffsetMinutes(session)
        val dayKey = com.example.analytics.AnalyticsTimeUtils.resolvedLocalDayKey(session)
        val hour = com.example.analytics.AnalyticsTimeUtils.localHourFor(session.sessionStart, offset)
        val weekday = com.example.analytics.AnalyticsTimeUtils.weekdayMon0For(session.sessionStart, offset)
        val qualified = com.example.analytics.AnalyticsTimeUtils.resolvedIsQualifiedPlay(session)
        val sourceType = session.sourceType.takeIf {
            it.isNotBlank() && it != ListeningSessionEntity.SOURCE_OTHER
        } ?: ListeningSessionEntity.inferSourceType(session.playbackSource)
        return session.copy(
            localDayKey = dayKey,
            utcOffsetMinutes = offset,
            isQualifiedPlay = qualified,
            sourceType = sourceType,
            sourcePlaylistId = if (sourceType == ListeningSessionEntity.SOURCE_PLAYLIST) session.sourcePlaylistId else null,
            localStartHour = hour,
            weekdayMon0 = weekday,
            wasInterrupted = session.wasInterrupted || session.endReason == ListeningSessionEntity.REASON_INTERRUPTED
        )
    }

    suspend fun recordBehaviorEvent(
        eventType: String,
        songId: Long? = null,
        sourceType: String = ListeningSessionEntity.SOURCE_OTHER,
        detail: String = "",
        timestampMs: Long = System.currentTimeMillis(),
        utcOffsetMinutes: Int = com.example.analytics.AnalyticsTimeUtils.utcOffsetMinutesFor(timestampMs)
    ) {
        val dayKey = com.example.analytics.AnalyticsTimeUtils.formatLocalDayKey(timestampMs, utcOffsetMinutes)
        listeningDao.insertBehaviorEvent(
            com.example.data.database.entity.PlaybackBehaviorEventEntity(
                eventType = eventType,
                songId = songId,
                sourceType = sourceType,
                detail = detail,
                timestampMs = timestampMs,
                localDayKey = dayKey,
                utcOffsetMinutes = utcOffsetMinutes
            )
        )
    }

    suspend fun recordSession(session: ListeningSessionEntity) {
        val normalized = normalizeSessionForStorage(session)
        if (normalized.checkpointId != null) {
            val inserted = listeningDao.commitSessionAndClearCheckpoint(normalized.checkpointId, normalized)
            if (!inserted) return
        } else {
            listeningDao.insertSession(normalized)
        }
        recomputeDailySummaryForDate(normalized.localDayKey)
    }

    suspend fun saveActiveCheckpoint(checkpoint: ActiveSessionCheckpointEntity) {
        listeningDao.upsertActiveCheckpoint(checkpoint)
    }

    suspend fun clearCheckpointIfMatches(checkpointId: String) {
        listeningDao.deleteActiveCheckpointIfMatches(
            ActiveSessionCheckpointEntity.SINGLETON_ID,
            checkpointId
        )
    }

    suspend fun commitSessionAndClearCheckpoint(session: ListeningSessionEntity): Boolean {
        val normalized = normalizeSessionForStorage(session)
        val cpId = normalized.checkpointId
        val inserted = if (cpId != null) {
            listeningDao.commitSessionAndClearCheckpoint(cpId, normalized)
        } else {
            listeningDao.insertSession(normalized) > 0L
        }
        if (inserted) {
            recomputeDailySummaryForDate(normalized.localDayKey)
        }
        return inserted
    }

    suspend fun recoverInterruptedCheckpoint(
        qualifiedPlayMinSeconds: Int,
        trackListeningHistory: Boolean
    ): Boolean {
        val checkpoint = listeningDao.getActiveCheckpoint() ?: return false
        if (!trackListeningHistory || checkpoint.accumulatedPlayMs < 1_500L) {
            listeningDao.commitSessionAndClearCheckpoint(checkpoint.checkpointId, null)
            return false
        }
        val minQualifiedMs = qualifiedPlayMinSeconds.coerceAtLeast(5) * 1000L
        val completionStatus = when {
            checkpoint.songDurationMs > 0L && checkpoint.accumulatedPlayMs >= (checkpoint.songDurationMs * 0.80).toLong() ->
                ListeningSessionEntity.STATUS_COMPLETED
            checkpoint.accumulatedPlayMs >= minQualifiedMs ->
                ListeningSessionEntity.STATUS_PARTIAL
            else ->
                ListeningSessionEntity.STATUS_SKIPPED
        }
        val isQualified = completionStatus == ListeningSessionEntity.STATUS_COMPLETED ||
            completionStatus == ListeningSessionEntity.STATUS_PARTIAL
        val sessionEnd = checkpoint.lastUpdatedWallMs.coerceAtLeast(checkpoint.sessionWallStartMs)
        val offset = if (checkpoint.localDayKey.isNotBlank() || checkpoint.utcOffsetMinutes != 0) {
            checkpoint.utcOffsetMinutes
        } else {
            com.example.analytics.AnalyticsTimeUtils.utcOffsetMinutesFor(checkpoint.sessionWallStartMs)
        }
        val dayKey = checkpoint.localDayKey.ifBlank {
            com.example.analytics.AnalyticsTimeUtils.formatLocalDayKey(checkpoint.sessionWallStartMs, offset)
        }
        val localHour = com.example.analytics.AnalyticsTimeUtils.localHourFor(checkpoint.sessionWallStartMs, offset)
        val weekday = com.example.analytics.AnalyticsTimeUtils.weekdayMon0For(checkpoint.sessionWallStartMs, offset)
        val resolvedSourceType = checkpoint.sourceType.takeIf {
            it.isNotBlank() && it != ListeningSessionEntity.SOURCE_OTHER
        } ?: ListeningSessionEntity.inferSourceType(checkpoint.playbackSource)
        val recoveredSession = ListeningSessionEntity(
            songId = checkpoint.songId,
            songTitleSnapshot = checkpoint.songTitleSnapshot,
            artistSnapshot = checkpoint.artistSnapshot,
            albumSnapshot = checkpoint.albumSnapshot,
            genreSnapshot = checkpoint.genreSnapshot,
            sessionStart = checkpoint.sessionWallStartMs,
            sessionEnd = sessionEnd,
            actualListenedMs = checkpoint.accumulatedPlayMs,
            completionStatus = completionStatus,
            playbackSource = checkpoint.playbackSource,
            endReason = ListeningSessionEntity.REASON_INTERRUPTED,
            checkpointId = checkpoint.checkpointId,
            localDayKey = dayKey,
            utcOffsetMinutes = offset,
            isQualifiedPlay = isQualified,
            sourceType = resolvedSourceType,
            sourcePlaylistId = if (resolvedSourceType == ListeningSessionEntity.SOURCE_PLAYLIST) checkpoint.sourcePlaylistId else null,
            durationAtPlaybackMs = checkpoint.durationAtPlaybackMs.takeIf { it > 0L } ?: checkpoint.songDurationMs,
            localStartHour = localHour,
            weekdayMon0 = weekday,
            seekCount = checkpoint.seekCount,
            totalSeekDistanceMs = checkpoint.totalSeekDistanceMs,
            wasInterrupted = true,
            isBackgroundPlayback = checkpoint.isBackgroundPlayback,
            isReplayed = checkpoint.isReplayed,
            forwardSeekCount = checkpoint.forwardSeekCount,
            backwardSeekCount = checkpoint.backwardSeekCount,
            forwardSeekDistanceMs = checkpoint.forwardSeekDistanceMs,
            backwardSeekDistanceMs = checkpoint.backwardSeekDistanceMs,
            resumeCount = checkpoint.resumeCount,
            replayCount = checkpoint.replayCount,
            maxUninterruptedMs = checkpoint.maxUninterruptedMs,
            endPositionMs = checkpoint.lastKnownPositionMs,
            shuffleEnabledUsed = checkpoint.shuffleEnabledUsed,
            repeatModeUsed = checkpoint.repeatModeUsed,
            playbackSpeedUsed = checkpoint.playbackSpeedUsed,
            screenOffListenedMs = checkpoint.screenOffListenedMs,
            hasScreenOffMeasurement = checkpoint.hasScreenOffMeasurement,
            trackingSchemaVersion = checkpoint.trackingSchemaVersion
        )
        val inserted = listeningDao.commitSessionAndClearCheckpoint(checkpoint.checkpointId, recoveredSession)
        if (inserted) {
            recomputeDailySummaryForDate(dayKey)
        }
        return inserted
    }

    suspend fun recomputeDailySummaryForDate(dateKey: String) {
        val range = dateRangeForKey(dateKey) ?: (0L to 0L)
        val daySessions = listeningDao.getSessionsForLocalDayOrRange(dateKey, range.first, range.second)
        val totalMs = daySessions.sumOf { it.actualListenedMs }
        val qualifiedCount = daySessions.count {
            it.completionStatus == ListeningSessionEntity.STATUS_COMPLETED ||
                it.completionStatus == ListeningSessionEntity.STATUS_PARTIAL
        }
        val uniqueSongs = daySessions.map { it.songId ?: it.songTitleSnapshot }.toSet().size
        val songsById = songDao.getAllSongsWithRelationsOnce().associateBy { it.song.id }
        val aliasMap = if (artistDao != null) {
            ArtistCreditResolver.buildAliasMap(artistDao.getAllArtistsOnce(), artistDao.getAllAliasesOnce())
        } else emptyMap()
        val protections = artistDao?.getAllExceptionsOnce()?.map { it.normalizedCredit }?.toSet().orEmpty()
        val uniqueArtists = daySessions
            .flatMap { s ->
                ArtistCreditResolver.resolveSessionArtists(s, songsById, aliasMap, protections)
                    .map { it.first }
            }
            .toSet()
            .size
        listeningDao.upsertDailySummary(
            DailyListeningSummaryEntity(
                date = dateKey,
                totalListenedMs = totalMs,
                qualifiedPlayCount = qualifiedCount,
                uniqueSongsCount = uniqueSongs,
                uniqueArtistsCount = uniqueArtists
            )
        )
    }

    suspend fun previewLegacySeekSplitRepair(
        qualifiedPlayMinSeconds: Int
    ): com.example.analytics.LegacyHistoryRepairPreview {
        val sessions = listeningDao.getAllSessionsOnce()
        val durations = songDao.getAllSongsOnce().associate { it.id to it.durationMs }
        return com.example.analytics.LegacyHistoryRepairEngine.planRepair(
            sessions = sessions,
            songDurationsById = durations,
            qualifiedPlayMinSeconds = qualifiedPlayMinSeconds
        ).preview
    }

    suspend fun repairLegacySeekSplitHistory(
        qualifiedPlayMinSeconds: Int,
        createSafetyBackup: suspend () -> java.io.File
    ): com.example.analytics.LegacyHistoryRepairResult {
        val sessions = listeningDao.getAllSessionsOnce()
        val durations = songDao.getAllSongsOnce().associate { it.id to it.durationMs }
        val plan = com.example.analytics.LegacyHistoryRepairEngine.planRepair(
            sessions = sessions,
            songDurationsById = durations,
            qualifiedPlayMinSeconds = qualifiedPlayMinSeconds
        )
        if (plan.preview.splitChainsFound == 0) {
            return com.example.analytics.LegacyHistoryRepairResult(
                chainsMerged = 0,
                sessionsDeleted = 0,
                totalSessionsBefore = plan.preview.totalSessionsBefore,
                totalSessionsAfter = plan.preview.totalSessionsAfter,
                backupFilePath = null
            )
        }
        val backupFile = createSafetyBackup()
        check(backupFile.exists() && backupFile.length() > 0L) {
            "Pre-repair safety backup verification failed."
        }
        listeningDao.applyMergedSessionChains(
            updatedSessions = plan.updatedHeads,
            idsToDelete = plan.deleteIds
        )
        recomputeAllDailySummaries()
        return com.example.analytics.LegacyHistoryRepairResult(
            chainsMerged = plan.preview.splitChainsFound,
            sessionsDeleted = plan.deleteIds.size,
            totalSessionsBefore = plan.preview.totalSessionsBefore,
            totalSessionsAfter = plan.preview.totalSessionsAfter,
            backupFilePath = backupFile.absolutePath
        )
    }

    suspend fun recomputeAllDailySummaries() {
        val all = listeningDao.getAllSessionsOnce()
        listeningDao.clearAllDailySummaries()
        val dates = all.map { com.example.analytics.AnalyticsTimeUtils.resolvedLocalDayKey(it) }.toSet()
        dates.forEach { recomputeDailySummaryForDate(it) }
    }

    companion object {
        fun calculateStreak(activeDateKeys: Set<String>): Int {
            return com.example.analytics.AnalyticsTimeUtils.computeCurrentStreakDays(
                activeDateKeys = activeDateKeys,
                todayKey = FormatUtils.dateKeyDaysAgo(0)
            )
        }
    }

    private fun dateRangeForKey(dateKey: String): Pair<Long, Long>? {
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val parsed: Date = parser.parse(dateKey) ?: return null
            val cal = Calendar.getInstance().apply {
                time = parsed
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val start = cal.timeInMillis
            cal.add(Calendar.DAY_OF_YEAR, 1)
            val end = cal.timeInMillis
            start to end
        } catch (_: Exception) {
            null
        }
    }
}

class SavedQueueRepository(
    private val savedQueueDao: SavedQueueDao,
    private val songDao: SongDao
) {
    fun observeAllSavedQueues(): Flow<List<SavedQueueEntity>> =
        savedQueueDao.observeAllQueues()

    suspend fun getAllSavedQueuesOnce(): List<SavedQueueEntity> =
        savedQueueDao.getAllQueuesOnce()

    suspend fun saveQueue(
        name: String,
        songs: List<Song>,
        currentIndex: Int,
        sourceLabel: String
    ): Long {
        val cleanName = name.trim().ifEmpty { "Queue ${System.currentTimeMillis() % 10000}" }
        val ids = songs.map { it.id }
        val csv = ids.joinToString(",")
        val now = System.currentTimeMillis()
        return savedQueueDao.insertQueue(
            SavedQueueEntity(
                name = cleanName,
                songIdsCsv = csv,
                currentIndex = currentIndex.coerceIn(0, (ids.size - 1).coerceAtLeast(0)),
                sourceLabel = sourceLabel.ifBlank { "SAVED_QUEUE" },
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun resolveSongsForSavedQueue(entity: SavedQueueEntity): Pair<List<Song>, Int> {
        val allSongsById = songDao.getAllSongsWithRelationsOnce()
            .associate { rel -> rel.song.id to rel.song.toDomain(rel.tags, rel.genres) }
        val ids = entity.songIdsCsv.split(',')
            .mapNotNull { it.trim().toLongOrNull() }
        val resolved = ids.mapNotNull { id -> allSongsById[id]?.takeIf { it.isAvailable } }
        val safeIdx = entity.currentIndex.coerceIn(0, (resolved.size - 1).coerceAtLeast(0))
        return resolved to safeIdx
    }

    suspend fun renameSavedQueue(id: Long, newName: String) {
        val existing = savedQueueDao.getAllQueuesOnce().firstOrNull { it.id == id } ?: return
        val clean = newName.trim()
        if (clean.isEmpty()) return
        savedQueueDao.updateQueue(existing.copy(name = clean, updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteSavedQueue(id: Long) {
        savedQueueDao.deleteQueueById(id)
    }
}
