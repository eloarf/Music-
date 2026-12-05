package com.example.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.database.entity.DailyListeningSummaryEntity
import com.example.data.database.entity.ListeningSessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ListeningDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: ListeningSessionEntity): Long

    @Query("SELECT * FROM listening_sessions ORDER BY sessionStart DESC")
    fun observeAllSessions(): Flow<List<ListeningSessionEntity>>

    @Query("SELECT * FROM listening_sessions ORDER BY sessionStart DESC LIMIT :limit")
    fun observeRecentSessions(limit: Int): Flow<List<ListeningSessionEntity>>

    @Query("SELECT * FROM listening_sessions WHERE sessionStart >= :sinceMillis ORDER BY sessionStart DESC")
    fun observeSessionsSince(sinceMillis: Long): Flow<List<ListeningSessionEntity>>

    @Query("SELECT * FROM listening_sessions WHERE sessionStart >= :startMillis AND sessionStart < :endMillis")
    suspend fun getSessionsInRange(startMillis: Long, endMillis: Long): List<ListeningSessionEntity>

    @Query("SELECT * FROM listening_sessions")
    suspend fun getAllSessionsOnce(): List<ListeningSessionEntity>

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
