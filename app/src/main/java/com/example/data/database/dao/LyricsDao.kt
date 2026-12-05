package com.example.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.database.entity.SongLyricsEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface LyricsDao {
    @Query("SELECT * FROM song_lyrics WHERE songId = :songId LIMIT 1")
    fun observeLyricsForSong(songId: Long): Flow<SongLyricsEntity?>

    @Query("SELECT * FROM song_lyrics WHERE songId = :songId LIMIT 1")
    suspend fun getLyricsForSongOnce(songId: Long): SongLyricsEntity?

    @Query("SELECT * FROM song_lyrics")
    fun observeAllLyrics(): Flow<List<SongLyricsEntity>>

    @Query("SELECT * FROM song_lyrics")
    suspend fun getAllLyricsOnce(): List<SongLyricsEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLyrics(entry: SongLyricsEntity)

    @Query("DELETE FROM song_lyrics WHERE songId = :songId")
    suspend fun deleteLyricsForSong(songId: Long)
}
