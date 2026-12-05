package com.example.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.database.entity.SongTagEntity
import com.example.data.database.entity.TagEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TagDao {
    @Query("SELECT * FROM tags ORDER BY name COLLATE NOCASE ASC")
    fun observeAllTags(): Flow<List<TagEntity>>

    @Query("SELECT * FROM tags")
    suspend fun getAllTagsOnce(): List<TagEntity>

    @Query("SELECT * FROM song_tags")
    fun observeAllSongTags(): Flow<List<SongTagEntity>>

    @Query("SELECT * FROM song_tags")
    suspend fun getAllSongTagsOnce(): List<SongTagEntity>

    @Query("SELECT * FROM tags WHERE name = :normalizedName LIMIT 1")
    suspend fun getTagByName(normalizedName: String): TagEntity?

    @Query(
        """
        SELECT t.* FROM tags t
        INNER JOIN song_tags st ON t.id = st.tagId
        WHERE st.songId = :songId
        ORDER BY t.name COLLATE NOCASE ASC
        """
    )
    fun observeTagsForSong(songId: Long): Flow<List<TagEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTag(tag: TagEntity): Long

    @Update
    suspend fun updateTag(tag: TagEntity)

    @Query("DELETE FROM tags WHERE id = :tagId")
    suspend fun deleteTagById(tagId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun attachTagToSong(songTag: SongTagEntity)

    @Query("DELETE FROM song_tags WHERE songId = :songId AND tagId = :tagId")
    suspend fun detachTagFromSong(songId: Long, tagId: Long)
}
