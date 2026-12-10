package com.example.data.database.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Junction
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.database.entity.ArtistEntity
import com.example.data.database.entity.GenreEntity
import com.example.data.database.entity.SongArtistCrossRef
import com.example.data.database.entity.SongEntity
import com.example.data.database.entity.SongGenreCrossRef
import com.example.data.database.entity.SongTagEntity
import com.example.data.database.entity.TagEntity
import kotlinx.coroutines.flow.Flow

data class SongWithRelations(
    @Embedded val song: SongEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = SongTagEntity::class,
            parentColumn = "songId",
            entityColumn = "tagId"
        )
    )
    val tags: List<TagEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = SongGenreCrossRef::class,
            parentColumn = "songId",
            entityColumn = "genreId"
        )
    )
    val genres: List<GenreEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(
            value = SongArtistCrossRef::class,
            parentColumn = "songId",
            entityColumn = "artistId"
        )
    )
    val artists: List<ArtistEntity> = emptyList()
)

@Dao
interface SongDao {
    @Transaction
    @Query("SELECT * FROM songs ORDER BY title COLLATE NOCASE ASC")
    fun observeAllSongsWithRelations(): Flow<List<SongWithRelations>>

    @Transaction
    @Query("SELECT * FROM songs WHERE isAvailable = 1 ORDER BY title COLLATE NOCASE ASC")
    fun observeAvailableSongsWithRelations(): Flow<List<SongWithRelations>>

    @Transaction
    @Query("SELECT * FROM songs WHERE id = :id LIMIT 1")
    suspend fun getSongWithRelationsById(id: Long): SongWithRelations?

    @Query("SELECT * FROM songs ORDER BY dateAdded DESC")
    fun observeAllSongs(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE id = :id")
    suspend fun getSongById(id: Long): SongEntity?

    @Query("SELECT isFavorite FROM songs WHERE id = :id LIMIT 1")
    fun observeIsFavorite(id: Long): Flow<Boolean?>

    @Query("SELECT * FROM songs WHERE audioUri = :uri LIMIT 1")
    suspend fun getSongByUri(uri: String): SongEntity?

    @Query("SELECT * FROM songs")
    suspend fun getAllSongsOnce(): List<SongEntity>

    @Transaction
    @Query("SELECT * FROM songs")
    suspend fun getAllSongsWithRelationsOnce(): List<SongWithRelations>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSong(song: SongEntity): Long

    @Update
    suspend fun updateSong(song: SongEntity)

    @Query("UPDATE songs SET genresEditedByUser = :edited WHERE id = :songId")
    suspend fun markGenresEditedByUser(songId: Long, edited: Boolean = true)

    @Query("UPDATE songs SET genresEditedByUser = :edited WHERE id IN (:songIds)")
    suspend fun markGenresEditedByUserBulk(songIds: List<Long>, edited: Boolean = true)

    @Query("UPDATE songs SET artistsEditedByUser = :edited WHERE id = :songId")
    suspend fun markArtistsEditedByUser(songId: Long, edited: Boolean = true)

    @Query("UPDATE songs SET isArtistCreditAmbiguous = :ambiguous WHERE id = :songId")
    suspend fun setArtistCreditAmbiguous(songId: Long, ambiguous: Boolean)

    @Query("UPDATE songs SET artistsEditedByUser = :edited, isArtistCreditAmbiguous = :ambiguous WHERE id = :songId")
    suspend fun updateArtistFlags(songId: Long, edited: Boolean, ambiguous: Boolean)

    @Query("UPDATE songs SET isAvailable = :isAvailable WHERE id = :id")
    suspend fun setAvailability(id: Long, isAvailable: Boolean)

    @Query("UPDATE songs SET rating = :rating WHERE id = :id")
    suspend fun setRating(id: Long, rating: Int)

    @Query("UPDATE songs SET isFavorite = :isFavorite WHERE id = :id")
    suspend fun setFavorite(id: Long, isFavorite: Boolean)

    @Query("UPDATE songs SET isAvailable = 0 WHERE sourceType = 'MEDIASTORE' AND audioUri NOT IN (:presentUris)")
    suspend fun markMissingMediaStoreSongsUnavailable(presentUris: List<String>)

    @Query("UPDATE songs SET isAvailable = 0 WHERE sourceType = 'MEDIASTORE'")
    suspend fun markAllMediaStoreSongsUnavailable()

    @Query("DELETE FROM songs WHERE id = :id")
    suspend fun deleteSongById(id: Long)
}
