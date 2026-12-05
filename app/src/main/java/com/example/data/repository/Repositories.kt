package com.example.data.repository

import com.example.analytics.GenreAnalyticsCalculator
import com.example.core.FormatUtils
import com.example.data.database.dao.GenreDao
import com.example.data.database.dao.ListeningDao
import com.example.data.database.dao.PlaylistDao
import com.example.data.database.dao.SongDao
import com.example.data.database.dao.TagDao
import com.example.data.database.entity.DailyListeningSummaryEntity
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.PlaylistEntity
import com.example.data.database.entity.PlaylistSongEntity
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MusicRepository(private val songDao: SongDao) {
    fun observeAllSongs(): Flow<List<Song>> =
        songDao.observeAllSongsWithRelations().map { list ->
            list.map { rel -> rel.song.toDomain(rel.tags, rel.genres) }
        }

    fun observeAvailableSongs(): Flow<List<Song>> =
        songDao.observeAvailableSongsWithRelations().map { list ->
            list.map { rel -> rel.song.toDomain(rel.tags, rel.genres) }
        }

    suspend fun getSongById(id: Long): SongEntity? = songDao.getSongById(id)

    suspend fun getSongWithRelationsById(id: Long): Song? =
        songDao.getSongWithRelationsById(id)?.let { it.song.toDomain(it.tags, it.genres) }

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
        songDao.updateSong(
            current.copy(
                title = title.trim().ifEmpty { current.title },
                artist = artist.trim().ifEmpty { "Unknown Artist" },
                albumArtist = albumArtist.trim().ifEmpty { artist.trim().ifEmpty { "Unknown Artist" } },
                album = album.trim().ifEmpty { "Unknown Album" },
                year = year.coerceAtLeast(0),
                metadataEditedByUser = true
            )
        )
    }

    suspend fun deleteSongFromLibrary(id: Long) {
        songDao.deleteSongById(id)
    }

    suspend fun markSongAvailability(id: Long, isAvailable: Boolean) {
        songDao.setAvailability(id, isAvailable)
    }

    suspend fun setSongRating(id: Long, rating: Int) {
        songDao.setRating(id, rating.coerceIn(0, 5))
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
}

class PlaylistRepository(
    private val playlistDao: PlaylistDao,
    private val songDao: SongDao,
    private val listeningDao: ListeningDao? = null
) {
    private val sessionsFlow: Flow<List<ListeningSessionEntity>> =
        listeningDao?.observeAllSessions() ?: flowOf(emptyList())

    fun observePlaylists(): Flow<List<PlaylistModel>> = combine(
        playlistDao.observeAllPlaylists(),
        songDao.observeAllSongsWithRelations(),
        sessionsFlow
    ) { playlists, allSongs, sessions ->
        val songs = allSongs.map { it.song.toDomain(it.tags, it.genres) }
        val playStats = SmartPlaylistEngine.buildPlayStatsMap(sessions)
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
    }

    fun observePlaylistsWithCounts(): Flow<List<PlaylistModel>> = combine(
        playlistDao.observeAllPlaylists(),
        songDao.observeAllSongsWithRelations(),
        observeAllManualEntriesFlow(),
        sessionsFlow
    ) { playlists, allSongs, manualMap, sessions ->
        val songs = allSongs.map { it.song.toDomain(it.tags, it.genres) }
        val songsById = songs.associateBy { it.id }
        val playStats = SmartPlaylistEngine.buildPlayStatsMap(sessions)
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
    }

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
        sessionsFlow
    ) { playlist, manualSongs, allSongs, sessions ->
        if (playlist == null) return@combine emptyList()
        val domainById = allSongs.associate { it.song.id to it.song.toDomain(it.tags, it.genres) }
        val playStats = SmartPlaylistEngine.buildPlayStatsMap(sessions)
        val baseSongs = if (playlist.playlistType == PlaylistEntity.TYPE_SMART_TAG ||
            playlist.playlistType == PlaylistEntity.TYPE_SMART_RULES
        ) {
            matchSmartSongs(playlist, domainById.values.toList(), playStats)
        } else {
            manualSongs.mapNotNull { domainById[it.id] }
        }
        applySort(baseSongs, playlist.sortPreference)
    }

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
    private val genreDao: GenreDao
) {
    fun observeStats(daysWindow: Int? = null): Flow<ListeningStatsSummary> {
        val windowCutoff = daysWindow?.let { FormatUtils.startOfDaysAgoMillis(it - 1) }
        return combine(
            listeningDao.observeAllSessions(),
            listeningDao.observeAllDailySummaries(),
            songDao.observeAllSongsWithRelations(),
            genreDao.observeAllGenres()
        ) { allSessions, dailySummaries, songsWithRelations, allGenres ->
            val sessions = if (windowCutoff != null) {
                allSessions.filter { it.sessionStart >= windowCutoff }
            } else {
                allSessions
            }
            val songsById = songsWithRelations.associateBy { it.song.id }
            val genreColorMap = allGenres.associate { it.normalizedName to it.colorHex }

            val totalMs = sessions.sumOf { it.actualListenedMs }
            val qualified = sessions.count {
                it.completionStatus == ListeningSessionEntity.STATUS_COMPLETED ||
                    it.completionStatus == ListeningSessionEntity.STATUS_PARTIAL
            }
            val completed = sessions.count { it.completionStatus == ListeningSessionEntity.STATUS_COMPLETED }
            val skipped = sessions.count { it.completionStatus == ListeningSessionEntity.STATUS_SKIPPED }
            val uniqueSongs = sessions.map { it.songId ?: it.songTitleSnapshot }.toSet().size
            val uniqueArtists = sessions.map { it.artistSnapshot }.filter { it.isNotBlank() }.toSet().size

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

            val topArtists = sessions
                .filter { it.artistSnapshot.isNotBlank() && it.artistSnapshot != "Unknown Artist" }
                .groupBy { it.artistSnapshot }
                .map { (artist, group) ->
                    val art = group.firstNotNullOfOrNull { s -> s.songId?.let { songsById[it]?.song?.artworkPath } }
                    TopEntityStat(
                        name = artist,
                        subtitle = "${group.map { it.songTitleSnapshot }.toSet().size} tracks",
                        playCount = group.size,
                        totalMs = group.sumOf { it.actualListenedMs },
                        artworkPath = art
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
                sessions = allSessions,
                songsById = songsById,
                genreColorsByNormalized = genreColorMap
            )
            val monthlyDist = GenreAnalyticsCalculator.computeMonthlyDistributions(
                sessions = allSessions,
                songsById = songsById,
                genreColorsByNormalized = genreColorMap
            )
            val yearlyDist = GenreAnalyticsCalculator.computeYearlyDistributions(
                sessions = allSessions,
                songsById = songsById,
                genreColorsByNormalized = genreColorMap
            )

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
                recentSessions = sessions.take(30)
            )
        }
    }

    suspend fun recordSession(session: ListeningSessionEntity) {
        listeningDao.insertSession(session)
        val dateKey = FormatUtils.todayDateKey(session.sessionStart)
        recomputeDailySummaryForDate(dateKey)
    }

    suspend fun recomputeDailySummaryForDate(dateKey: String) {
        val (startMillis, endMillis) = dateRangeForKey(dateKey) ?: return
        val daySessions = listeningDao.getSessionsInRange(startMillis, endMillis)
        val totalMs = daySessions.sumOf { it.actualListenedMs }
        val qualifiedCount = daySessions.count {
            it.completionStatus == ListeningSessionEntity.STATUS_COMPLETED ||
                it.completionStatus == ListeningSessionEntity.STATUS_PARTIAL
        }
        val uniqueSongs = daySessions.map { it.songId ?: it.songTitleSnapshot }.toSet().size
        val uniqueArtists = daySessions.map { it.artistSnapshot }.filter { it.isNotBlank() }.toSet().size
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

    suspend fun recomputeAllDailySummaries() {
        val all = listeningDao.getAllSessionsOnce()
        val dates = all.map { FormatUtils.todayDateKey(it.sessionStart) }.toSet()
        dates.forEach { recomputeDailySummaryForDate(it) }
    }

    private fun calculateStreak(activeDateKeys: Set<String>): Int {
        if (activeDateKeys.isEmpty()) return 0
        var streak = 0
        var offset = 0
        if (!activeDateKeys.contains(FormatUtils.dateKeyDaysAgo(0))) {
            offset = 1
        }
        while (activeDateKeys.contains(FormatUtils.dateKeyDaysAgo(offset))) {
            streak++
            offset++
        }
        return streak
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
