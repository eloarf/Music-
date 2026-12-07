package com.example.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.database.entity.SavedQueueEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedQueueDao {
    @Query("SELECT * FROM saved_queues ORDER BY updatedAt DESC, id DESC")
    fun observeAllQueues(): Flow<List<SavedQueueEntity>>

    @Query("SELECT * FROM saved_queues ORDER BY updatedAt DESC, id DESC")
    suspend fun getAllQueuesOnce(): List<SavedQueueEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQueue(queue: SavedQueueEntity): Long

    @Update
    suspend fun updateQueue(queue: SavedQueueEntity)

    @Query("DELETE FROM saved_queues WHERE id = :queueId")
    suspend fun deleteQueueById(queueId: Long)

    @Query("DELETE FROM saved_queues")
    suspend fun clearAllQueues()
}
