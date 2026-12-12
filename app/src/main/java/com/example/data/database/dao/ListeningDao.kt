package com.example.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.database.entity.ActiveSessionCheckpointEntity
import com.example.data.database.entity.DailyListeningSummaryEntity
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.PlaybackBehaviorEventEntity
import kotlinx.coroutines.flow.Flow

data class SongListeningAggregate(
    val songId: Long,
    val totalSessions: Int,
    val qualifiedPlayCount: Int,
    val firstPlayedMs: Long,
    val lastPlayedMs: Long
)

data class SongFirstPlayTuple(
    val songId: Long,
    val firstPlayedMs: Long
)

data class SongLastPlayTuple(
    val songId: Long,
    val lastPlayedMs: Long
)

data class PlaylistListeningAggregate(
    val playlistId: Long,
    val totalListenedMs: Long,
    val qualifiedPlays: Int,
    val totalSessions: Int,
    val lastPlayedMs: Long
)

@Dao
interface ListeningDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: ListeningSessionEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSessionIfAbsent(session: ListeningSessionEntity): Long

    @Query("SELECT * FROM listening_sessions ORDER BY sessionStart DESC")
    fun observeAllSessions(): Flow<List<ListeningSessionEntity>>

    @Query("SELECT * FROM listening_sessions ORDER BY sessionStart DESC LIMIT :limit")
    fun observeRecentSessions(limit: Int): Flow<List<ListeningSessionEntity>>

    @Query("SELECT * FROM listening_sessions WHERE sessionStart >= :sinceMillis ORDER BY sessionStart DESC")
    fun observeSessionsSince(sinceMillis: Long): Flow<List<ListeningSessionEntity>>

    @Query("SELECT * FROM listening_sessions WHERE sessionStart >= :startMillis AND sessionStart < :endMillis ORDER BY sessionStart DESC")
    fun observeSessionsInRange(startMillis: Long, endMillis: Long): Flow<List<ListeningSessionEntity>>

    @Query("SELECT * FROM listening_sessions WHERE sessionStart >= :startMillis AND sessionStart < :endMillis")
    suspend fun getSessionsInRange(startMillis: Long, endMillis: Long): List<ListeningSessionEntity>

    @Query(
        """
        SELECT * FROM listening_sessions
        WHERE (LENGTH(localDayKey) = 10 AND localDayKey >= :yearStartKey AND localDayKey < :nextYearStartKey)
           OR (LENGTH(localDayKey) = 0 AND sessionStart >= :startMillis AND sessionStart < :endMillis)
        """
    )
    suspend fun getSessionsForYear(
        yearStartKey: String,
        nextYearStartKey: String,
        startMillis: Long,
        endMillis: Long
    ): List<ListeningSessionEntity>

    @Query(
        """
        SELECT * FROM listening_sessions
        WHERE (LENGTH(localDayKey) = 10 AND localDayKey >= :startDayKey AND localDayKey <= :endDayKey)
           OR (LENGTH(localDayKey) = 0 AND sessionStart >= :startMillis AND sessionStart < :endMillis)
        """
    )
    suspend fun getSessionsForDayKeyRange(
        startDayKey: String,
        endDayKey: String,
        startMillis: Long,
        endMillis: Long
    ): List<ListeningSessionEntity>

    @Query(
        """
        SELECT * FROM listening_sessions
        WHERE (LENGTH(localDayKey) = 10 AND localDayKey = :dateKey)
           OR (LENGTH(localDayKey) = 0 AND sessionStart >= :startMillis AND sessionStart < :endMillis)
        """
    )
    suspend fun getSessionsForLocalDayOrRange(
        dateKey: String,
        startMillis: Long,
        endMillis: Long
    ): List<ListeningSessionEntity>

    @Query(
        """
        SELECT DISTINCT CAST(SUBSTR(localDayKey, 1, 4) AS INTEGER) AS yr
        FROM listening_sessions
        WHERE LENGTH(localDayKey) = 10
        ORDER BY yr DESC
        """
    )
    fun observeAvailableSessionYears(): Flow<List<Int>>

    @Query(
        """
        SELECT DISTINCT CAST(SUBSTR(localDayKey, 1, 4) AS INTEGER) AS yr
        FROM listening_sessions
        WHERE LENGTH(localDayKey) = 10
        ORDER BY yr DESC
        """
    )
    suspend fun getAvailableSessionYearsOnce(): List<Int>

    @Query(
        """
        SELECT DISTINCT SUBSTR(localDayKey, 1, 7) AS ym
        FROM listening_sessions
        WHERE LENGTH(localDayKey) = 10
        ORDER BY ym DESC
        """
    )
    fun observeAvailableSessionYearMonths(): Flow<List<String>>

    @Query(
        """
        SELECT DISTINCT SUBSTR(localDayKey, 1, 7) AS ym
        FROM listening_sessions
        WHERE LENGTH(localDayKey) = 10
        ORDER BY ym DESC
        """
    )
    suspend fun getAvailableSessionYearMonthsOnce(): List<String>

    @Query(
        """
        SELECT songId,
               COUNT(*) AS totalSessions,
               SUM(CASE WHEN completionStatus != 'SKIPPED' THEN 1 ELSE 0 END) AS qualifiedPlayCount,
               MIN(sessionStart) AS firstPlayedMs,
               MAX(sessionStart) AS lastPlayedMs
        FROM listening_sessions
        WHERE songId IS NOT NULL
        GROUP BY songId
        """
    )
    fun observeSongListeningAggregates(): Flow<List<SongListeningAggregate>>

    @Query(
        """
        SELECT songId,
               MIN(sessionStart) AS firstPlayedMs
        FROM listening_sessions
        WHERE songId IS NOT NULL
        GROUP BY songId
        """
    )
    suspend fun getFirstPlayPerSongOnce(): List<SongFirstPlayTuple>

    @Query(
        """
        SELECT songId,
               MAX(sessionStart) AS lastPlayedMs
        FROM listening_sessions
        WHERE songId IS NOT NULL AND sessionStart < :beforeMs
        GROUP BY songId
        """
    )
    suspend fun getLastPlayBeforePerSong(beforeMs: Long): List<SongLastPlayTuple>

    @Query(
        """
        SELECT sourcePlaylistId AS playlistId,
               SUM(actualListenedMs) AS totalListenedMs,
               SUM(CASE WHEN isQualifiedPlay = 1 OR completionStatus != 'SKIPPED' THEN 1 ELSE 0 END) AS qualifiedPlays,
               COUNT(*) AS totalSessions,
               MAX(sessionStart) AS lastPlayedMs
        FROM listening_sessions
        WHERE sourceType = 'PLAYLIST' AND sourcePlaylistId IS NOT NULL
        GROUP BY sourcePlaylistId
        ORDER BY totalListenedMs DESC
        """
    )
    fun observePlaylistListeningAggregates(): Flow<List<PlaylistListeningAggregate>>

    @Query("SELECT * FROM listening_sessions WHERE songId = :songId ORDER BY sessionStart DESC")
    fun observeSessionsForSong(songId: Long): Flow<List<ListeningSessionEntity>>

    @Query("SELECT * FROM listening_sessions WHERE songId = :songId ORDER BY sessionStart DESC")
    suspend fun getSessionsForSongOnce(songId: Long): List<ListeningSessionEntity>

    @Query("SELECT * FROM listening_sessions WHERE sourceType = 'PLAYLIST' AND sourcePlaylistId = :playlistId ORDER BY sessionStart DESC")
    fun observeSessionsForPlaylist(playlistId: Long): Flow<List<ListeningSessionEntity>>

    @Query("SELECT * FROM listening_sessions WHERE sourceType = 'PLAYLIST' AND sourcePlaylistId = :playlistId ORDER BY sessionStart DESC")
    suspend fun getSessionsForPlaylistOnce(playlistId: Long): List<ListeningSessionEntity>

    @Query("SELECT * FROM listening_sessions")
    suspend fun getAllSessionsOnce(): List<ListeningSessionEntity>

    @Query("SELECT * FROM active_session_checkpoint WHERE id = 1 LIMIT 1")
    suspend fun getActiveCheckpoint(): ActiveSessionCheckpointEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertActiveCheckpoint(checkpoint: ActiveSessionCheckpointEntity)

    @Query("DELETE FROM active_session_checkpoint WHERE id = :id AND checkpointId = :checkpointId")
    suspend fun deleteActiveCheckpointIfMatches(id: Int, checkpointId: String): Int

    @Query("DELETE FROM active_session_checkpoint")
    suspend fun clearActiveCheckpoint()

    @Transaction
    suspend fun commitSessionAndClearCheckpoint(
        checkpointId: String,
        session: ListeningSessionEntity?
    ): Boolean {
        var inserted = false
        if (session != null) {
            val rowId = insertSessionIfAbsent(session)
            inserted = rowId != -1L
        }
        deleteActiveCheckpointIfMatches(ActiveSessionCheckpointEntity.SINGLETON_ID, checkpointId)
        return inserted
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDailySummary(summary: DailyListeningSummaryEntity)

    @Query("SELECT * FROM daily_listening_summaries ORDER BY date DESC")
    fun observeAllDailySummaries(): Flow<List<DailyListeningSummaryEntity>>

    @Query("SELECT * FROM daily_listening_summaries WHERE date >= :sinceDate ORDER BY date ASC")
    fun observeDailySummariesSince(sinceDate: String): Flow<List<DailyListeningSummaryEntity>>

    @Query("SELECT * FROM daily_listening_summaries")
    suspend fun getAllDailySummariesOnce(): List<DailyListeningSummaryEntity>

    @Update
    suspend fun updateSession(session: ListeningSessionEntity)

    @Query("DELETE FROM listening_sessions WHERE id IN (:ids)")
    suspend fun deleteSessionsByIds(ids: List<Long>)

    @Transaction
    suspend fun applyMergedSessionChains(
        updatedSessions: List<ListeningSessionEntity>,
        idsToDelete: List<Long>
    ) {
        updatedSessions.forEach { updateSession(it) }
        idsToDelete.chunked(500).forEach { chunk ->
            deleteSessionsByIds(chunk)
        }
    }

    @Query("DELETE FROM listening_sessions")
    suspend fun clearAllSessions()

    @Query("DELETE FROM daily_listening_summaries")
    suspend fun clearAllDailySummaries()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBehaviorEvent(event: PlaybackBehaviorEventEntity): Long

    @Query("SELECT * FROM playback_behavior_events WHERE timestampMs >= :startMillis AND timestampMs < :endMillis ORDER BY timestampMs ASC")
    suspend fun getBehaviorEventsInRange(startMillis: Long, endMillis: Long): List<PlaybackBehaviorEventEntity>

    @Query("SELECT * FROM playback_behavior_events ORDER BY timestampMs ASC")
    suspend fun getAllBehaviorEventsOnce(): List<PlaybackBehaviorEventEntity>

    @Query("DELETE FROM playback_behavior_events")
    suspend fun clearAllBehaviorEvents()
}
