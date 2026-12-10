package com.example.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.database.entity.ArtistAliasEntity
import com.example.data.database.entity.ArtistEntity
import com.example.data.database.entity.ArtistExceptionEntity
import com.example.data.database.entity.SongArtistCrossRef
import kotlinx.coroutines.flow.Flow

@Dao
interface ArtistDao {
    @Query("SELECT * FROM artists ORDER BY name COLLATE NOCASE ASC")
    fun observeAllArtists(): Flow<List<ArtistEntity>>

    @Query("SELECT * FROM artists ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAllArtistsOnce(): List<ArtistEntity>

    @Query("SELECT * FROM artists WHERE id = :artistId LIMIT 1")
    suspend fun getArtistById(artistId: Long): ArtistEntity?

    @Query("SELECT * FROM artists WHERE normalizedKey = :normalizedKey LIMIT 1")
    suspend fun getArtistByNormalizedKey(normalizedKey: String): ArtistEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertArtist(artist: ArtistEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertArtist(artist: ArtistEntity): Long

    @Update
    suspend fun updateArtist(artist: ArtistEntity)

    @Query("DELETE FROM artists WHERE id = :artistId")
    suspend fun deleteArtistById(artistId: Long)

    @Query("DELETE FROM artists")
    suspend fun clearAllArtists()

    // Song-artist cross refs
    @Query("SELECT * FROM song_artists ORDER BY songId ASC, position ASC")
    fun observeAllSongArtistCrossRefs(): Flow<List<SongArtistCrossRef>>

    @Query("SELECT * FROM song_artists ORDER BY songId ASC, position ASC")
    suspend fun getAllSongArtistCrossRefsOnce(): List<SongArtistCrossRef>

    @Query(
        """
        SELECT a.* FROM artists a
        INNER JOIN song_artists sa ON a.id = sa.artistId
        WHERE sa.songId = :songId
        ORDER BY sa.position ASC, a.name COLLATE NOCASE ASC
        """
    )
    fun observeArtistsForSong(songId: Long): Flow<List<ArtistEntity>>

    @Query(
        """
        SELECT a.* FROM artists a
        INNER JOIN song_artists sa ON a.id = sa.artistId
        WHERE sa.songId = :songId
        ORDER BY sa.position ASC, a.name COLLATE NOCASE ASC
        """
    )
    suspend fun getArtistsForSongOnce(songId: Long): List<ArtistEntity>

    @Query("SELECT * FROM song_artists WHERE songId = :songId ORDER BY position ASC")
    suspend fun getCrossRefsForSongOnce(songId: Long): List<SongArtistCrossRef>

    @Query("SELECT * FROM song_artists WHERE artistId = :artistId")
    suspend fun getCrossRefsForArtistOnce(artistId: Long): List<SongArtistCrossRef>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSongArtistCrossRef(crossRef: SongArtistCrossRef)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSongArtistCrossRefs(crossRefs: List<SongArtistCrossRef>)

    @Query("DELETE FROM song_artists WHERE songId = :songId AND artistId = :artistId")
    suspend fun detachArtistFromSong(songId: Long, artistId: Long)

    @Query("DELETE FROM song_artists WHERE songId = :songId")
    suspend fun clearArtistsForSong(songId: Long)

    @Query("DELETE FROM song_artists")
    suspend fun clearAllSongArtistCrossRefs()

    @Transaction
    suspend fun replaceArtistsForSong(songId: Long, refs: List<SongArtistCrossRef>) {
        clearArtistsForSong(songId)
        if (refs.isNotEmpty()) {
            insertSongArtistCrossRefs(refs)
        }
    }

    // Aliases
    @Query("SELECT * FROM artist_aliases ORDER BY aliasName COLLATE NOCASE ASC")
    fun observeAllAliases(): Flow<List<ArtistAliasEntity>>

    @Query("SELECT * FROM artist_aliases ORDER BY aliasName COLLATE NOCASE ASC")
    suspend fun getAllAliasesOnce(): List<ArtistAliasEntity>

    @Query("SELECT * FROM artist_aliases WHERE normalizedAlias = :normalizedAlias LIMIT 1")
    suspend fun getAliasByNormalized(normalizedAlias: String): ArtistAliasEntity?

    @Query("SELECT * FROM artist_aliases WHERE artistId = :artistId")
    suspend fun getAliasesForArtistOnce(artistId: Long): List<ArtistAliasEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlias(alias: ArtistAliasEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAliases(aliases: List<ArtistAliasEntity>)

    @Query("DELETE FROM artist_aliases WHERE id = :aliasId")
    suspend fun deleteAliasById(aliasId: Long)

    @Query("DELETE FROM artist_aliases")
    suspend fun clearAllAliases()

    // Protected no-split exceptions
    @Query("SELECT * FROM artist_exceptions ORDER BY rawCredit COLLATE NOCASE ASC")
    fun observeAllExceptions(): Flow<List<ArtistExceptionEntity>>

    @Query("SELECT * FROM artist_exceptions ORDER BY rawCredit COLLATE NOCASE ASC")
    suspend fun getAllExceptionsOnce(): List<ArtistExceptionEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertException(exception: ArtistExceptionEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertExceptions(exceptions: List<ArtistExceptionEntity>)

    @Query("DELETE FROM artist_exceptions WHERE id = :id")
    suspend fun deleteExceptionById(id: Long)

    @Query("DELETE FROM artist_exceptions")
    suspend fun clearAllExceptions()

    @Transaction
    suspend fun mergeArtists(
        sourceArtistId: Long,
        targetArtistId: Long,
        registerSourceAsAlias: Boolean,
        sourceDisplayName: String,
        sourceNormalizedKey: String
    ) {
        if (sourceArtistId == targetArtistId) return
        val sourceRefs = getCrossRefsForArtistOnce(sourceArtistId)
        sourceRefs.forEach { srcRef ->
            val existingTarget = getCrossRefsForSongOnce(srcRef.songId)
                .firstOrNull { it.artistId == targetArtistId }
            if (existingTarget == null) {
                insertSongArtistCrossRef(
                    SongArtistCrossRef(
                        songId = srcRef.songId,
                        artistId = targetArtistId,
                        position = srcRef.position,
                        isPrimary = srcRef.isPrimary,
                        role = srcRef.role
                    )
                )
            } else if (!existingTarget.isPrimary && srcRef.isPrimary) {
                insertSongArtistCrossRef(
                    existingTarget.copy(isPrimary = true, role = srcRef.role)
                )
            }
            detachArtistFromSong(srcRef.songId, sourceArtistId)
        }

        // Re-point aliases from source to target
        val sourceAliases = getAliasesForArtistOnce(sourceArtistId)
        sourceAliases.forEach { alias ->
            insertAlias(alias.copy(artistId = targetArtistId))
        }

        // Delete source artist before registering alias if needed, though normalizedAlias differs from artistId FK
        deleteArtistById(sourceArtistId)

        if (registerSourceAsAlias && sourceNormalizedKey.isNotEmpty()) {
            insertAlias(
                ArtistAliasEntity(
                    artistId = targetArtistId,
                    aliasName = sourceDisplayName,
                    normalizedAlias = sourceNormalizedKey
                )
            )
        }
    }
}
