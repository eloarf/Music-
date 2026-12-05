package com.example.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.database.entity.SongEntity
import com.example.data.database.entity.TagEntity
import kotlinx.coroutines.flow.Flow

data class SongWithTagsRelation(
    @androidx.room.Embedded val song: SongEntity,
    @androidx.room.Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = androidx.room.Junction(
            value = com.example.data.database.entity.SongTagEntity::class,
            parentColumn = "songId",
            entityColumn = "tagId"
        )
    )
    val tags: List<TagEntity>
)

@Dao
interface SongDao {
    @Transaction
    @Query("SELECT * FROM songs ORDER BY title COLLATE NOCASE ASC")
    fun observeAllSongsWithTags(): Flow<List<SongWithTagsRelation>>

    @Transaction
    @Query("SELECT * FROM songs WHERE isAvailable = 1 ORDER BY title COLLATE NOCASE ASC")
    fun observeAvailableSongsWithTags(): Flow<List<SongWithTagsRelation>>

    @Query("SELECT * FROM songs ORDER BY dateAdded DESC")
    fun observeAllSongs(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE id = :id")
    suspend fun getSongById(id: Long): SongEntity?

    @Query("SELECT * FROM songs WHERE audioUri = :uri LIMIT 1")
    suspend fun getSongByUri(uri: String): SongEntity?

    @Query("SELECT * FROM songs")
    suspend fun getAllSongsOnce(): List<SongEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSong(song: SongEntity): Long

    @Update
    suspend fun updateSong(song: SongEntity)

    @Query("UPDATE songs SET isAvailable = :isAvailable WHERE id = :id")
    suspend fun setAvailability(id: Long, isAvailable: Boolean)

    @Query("UPDATE songs SET isAvailable = 0 WHERE sourceType = 'MEDIASTORE' AND audioUri NOT IN (:presentUris)")
    suspend fun markMissingMediaStoreSongsUnavailable(presentUris: List<String>)

    @Query("UPDATE songs SET isAvailable = 0 WHERE sourceType = 'MEDIASTORE'")
    suspend fun markAllMediaStoreSongsUnavailable()

    @Query("DELETE FROM songs WHERE id = :id")
    suspend fun deleteSongById(id: Long)
}
