package com.example.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.database.entity.AlbumDefaultGenreEntity
import com.example.data.database.entity.GenreEntity
import com.example.data.database.entity.SongGenreCrossRef
import kotlinx.coroutines.flow.Flow

@Dao
interface GenreDao {
    @Query("SELECT * FROM genres ORDER BY name COLLATE NOCASE ASC")
    fun observeAllGenres(): Flow<List<GenreEntity>>

    @Query("SELECT * FROM genres ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAllGenresOnce(): List<GenreEntity>

    @Query("SELECT * FROM genres WHERE id = :genreId LIMIT 1")
    suspend fun getGenreById(genreId: Long): GenreEntity?

    @Query("SELECT * FROM genres WHERE normalizedName = :normalizedName LIMIT 1")
    suspend fun getGenreByNormalizedName(normalizedName: String): GenreEntity?

    @Query("SELECT * FROM song_genres")
    fun observeAllSongGenres(): Flow<List<SongGenreCrossRef>>

    @Query("SELECT * FROM song_genres")
    suspend fun getAllSongGenresOnce(): List<SongGenreCrossRef>

    @Query(
        """
        SELECT g.* FROM genres g
        INNER JOIN song_genres sg ON g.id = sg.genreId
        WHERE sg.songId = :songId
        ORDER BY g.name COLLATE NOCASE ASC
        """
    )
    fun observeGenresForSong(songId: Long): Flow<List<GenreEntity>>

    @Query(
        """
        SELECT g.* FROM genres g
        INNER JOIN song_genres sg ON g.id = sg.genreId
        WHERE sg.songId = :songId
        ORDER BY g.name COLLATE NOCASE ASC
        """
    )
    suspend fun getGenresForSongOnce(songId: Long): List<GenreEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertGenre(genre: GenreEntity): Long

    @Update
    suspend fun updateGenre(genre: GenreEntity)

    @Query("DELETE FROM genres WHERE id = :genreId")
    suspend fun deleteGenreById(genreId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun attachGenreToSong(crossRef: SongGenreCrossRef)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun attachGenresToSongs(crossRefs: List<SongGenreCrossRef>)

    @Query("DELETE FROM song_genres WHERE songId = :songId AND genreId = :genreId")
    suspend fun detachGenreFromSong(songId: Long, genreId: Long)

    @Query("DELETE FROM song_genres WHERE songId = :songId")
    suspend fun clearGenresForSong(songId: Long)

    @Query("DELETE FROM song_genres WHERE genreId = :genreId")
    suspend fun clearAssignmentsForGenre(genreId: Long)

    @Transaction
    suspend fun replaceGenresForSong(songId: Long, genreIds: List<Long>) {
        clearGenresForSong(songId)
        val now = System.currentTimeMillis()
        val refs = genreIds.distinct().map { gId ->
            SongGenreCrossRef(songId = songId, genreId = gId, addedAt = now)
        }
        if (refs.isNotEmpty()) {
            attachGenresToSongs(refs)
        }
    }

    // Album-level default genres
    @Query(
        """
        SELECT g.* FROM genres g
        INNER JOIN album_default_genres adg ON g.id = adg.genreId
        WHERE adg.albumKey = :albumKey
        ORDER BY g.name COLLATE NOCASE ASC
        """
    )
    fun observeAlbumDefaultGenres(albumKey: String): Flow<List<GenreEntity>>

    @Query(
        """
        SELECT g.* FROM genres g
        INNER JOIN album_default_genres adg ON g.id = adg.genreId
        WHERE adg.albumKey = :albumKey
        ORDER BY g.name COLLATE NOCASE ASC
        """
    )
    suspend fun getAlbumDefaultGenresOnce(albumKey: String): List<GenreEntity>

    @Query("SELECT * FROM album_default_genres")
    suspend fun getAllAlbumDefaultGenresOnce(): List<AlbumDefaultGenreEntity>

    @Query("DELETE FROM album_default_genres WHERE albumKey = :albumKey")
    suspend fun clearAlbumDefaultGenres(albumKey: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAlbumDefaultGenres(entries: List<AlbumDefaultGenreEntity>)

    @Transaction
    suspend fun replaceAlbumDefaultGenres(albumKey: String, genreIds: List<Long>) {
        clearAlbumDefaultGenres(albumKey)
        val entries = genreIds.distinct().map { gId ->
            AlbumDefaultGenreEntity(albumKey = albumKey, genreId = gId)
        }
        if (entries.isNotEmpty()) {
            insertAlbumDefaultGenres(entries)
        }
    }

    @Query("SELECT * FROM song_genres WHERE genreId = :genreId")
    suspend fun getSongRefsForGenreOnce(genreId: Long): List<SongGenreCrossRef>

    @Query("SELECT * FROM album_default_genres WHERE genreId = :genreId")
    suspend fun getAlbumDefaultsForGenreOnce(genreId: Long): List<AlbumDefaultGenreEntity>

    @Transaction
    suspend fun mergeGenres(sourceGenreId: Long, targetGenreId: Long) {
        if (sourceGenreId == targetGenreId) return
        val sourceRefs = getSongRefsForGenreOnce(sourceGenreId)
        if (sourceRefs.isNotEmpty()) {
            attachGenresToSongs(
                sourceRefs.map { ref ->
                    SongGenreCrossRef(
                        songId = ref.songId,
                        genreId = targetGenreId,
                        addedAt = ref.addedAt
                    )
                }
            )
        }
        val sourceAlbumDefaults = getAlbumDefaultsForGenreOnce(sourceGenreId)
        if (sourceAlbumDefaults.isNotEmpty()) {
            insertAlbumDefaultGenres(
                sourceAlbumDefaults.map { entry ->
                    AlbumDefaultGenreEntity(albumKey = entry.albumKey, genreId = targetGenreId)
                }
            )
        }
        deleteGenreById(sourceGenreId)
    }
}
