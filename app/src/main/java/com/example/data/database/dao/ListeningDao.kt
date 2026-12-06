package com.example.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.data.database.entity.ActiveSessionCheckpointEntity
import com.example.data.database.entity.DailyListeningSummaryEntity
import com.example.data.database.entity.ListeningSessionEntity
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

    @Query("DELETE FROM listening_sessions")
    suspend fun clearAllSessions()

    @Query("DELETE FROM daily_listening_summaries")
    suspend fun clearAllDailySummaries()
}
