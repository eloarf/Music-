package com.example.data.repository

import com.example.data.database.dao.GenreDao
import com.example.data.database.dao.SongDao
import com.example.data.database.entity.GenreEntity
import com.example.data.database.entity.SongGenreCrossRef
import com.example.genres.GenreCatalogue
import com.example.genres.GenreCategory
import com.example.genres.GenreNormalizer
import kotlinx.coroutines.flow.Flow

sealed class GenreOperationResult {
    data class Success(val genre: GenreEntity) : GenreOperationResult()
    data class Error(val message: String) : GenreOperationResult()
}

class GenreRepository(
    private val genreDao: GenreDao,
    private val songDao: SongDao
) {
    val allGenres: Flow<List<GenreEntity>> = genreDao.observeAllGenres()
    val allSongGenres: Flow<List<SongGenreCrossRef>> = genreDao.observeAllSongGenres()

    fun observeGenresForSong(songId: Long): Flow<List<GenreEntity>> =
        genreDao.observeGenresForSong(songId)

    fun observeAlbumDefaultGenres(albumName: String): Flow<List<GenreEntity>> =
        genreDao.observeAlbumDefaultGenres(albumKey(albumName))

    suspend fun getAllGenresOnce(): List<GenreEntity> = genreDao.getAllGenresOnce()

    suspend fun createOrGetGenre(
        rawName: String,
        colorHex: Long? = null,
        categoryOverride: GenreCategory? = null
    ): GenreEntity? {
        val cleaned = GenreNormalizer.cleanDisplayName(rawName)
        if (cleaned.isEmpty() || GenreNormalizer.isPlaceholderGenre(cleaned)) return null

        val normalized = GenreNormalizer.normalizeKey(cleaned)
        val existing = genreDao.getGenreByNormalizedName(normalized)
        if (existing != null) return existing

        val predefined = GenreCatalogue.findByNormalized(normalized)
        val entity = GenreEntity(
            name = predefined?.name ?: cleaned,
            normalizedName = normalized,
            category = (categoryOverride ?: predefined?.primaryCategory ?: GenreCategory.CUSTOM).name,
            colorHex = colorHex ?: predefined?.colorHex ?: GenreCatalogue.defaultColorFor(cleaned),
            isCustom = predefined == null
        )
        val insertedId = genreDao.insertGenre(entity)
        return genreDao.getGenreByNormalizedName(normalized)
            ?: if (insertedId > 0L) entity.copy(id = insertedId) else null
    }

    suspend fun createCustomGenre(rawName: String, colorHex: Long): GenreOperationResult {
        val cleaned = GenreNormalizer.cleanDisplayName(rawName)
        if (cleaned.isEmpty()) {
            return GenreOperationResult.Error("Genre name cannot be blank.")
        }
        if (GenreNormalizer.isPlaceholderGenre(cleaned)) {
            return GenreOperationResult.Error("'$cleaned' is a placeholder and cannot be created as a genre.")
        }
        val normalized = GenreNormalizer.normalizeKey(cleaned)
        val existing = genreDao.getGenreByNormalizedName(normalized)
        if (existing != null) {
            return GenreOperationResult.Error("Genre '${existing.name}' already exists.")
        }
        val entity = GenreEntity(
            name = cleaned,
            normalizedName = normalized,
            category = GenreCategory.CUSTOM.name,
            colorHex = colorHex,
            isCustom = true
        )
        val id = genreDao.insertGenre(entity)
        val created = genreDao.getGenreByNormalizedName(normalized) ?: entity.copy(id = id)
        return GenreOperationResult.Success(created)
    }

    suspend fun renameGenre(genreId: Long, rawNewName: String, newColorHex: Long? = null): GenreOperationResult {
        val current = genreDao.getGenreById(genreId)
            ?: return GenreOperationResult.Error("Genre not found.")
        val cleaned = GenreNormalizer.cleanDisplayName(rawNewName)
        if (cleaned.isEmpty()) {
            return GenreOperationResult.Error("Genre name cannot be blank.")
        }
        if (GenreNormalizer.isPlaceholderGenre(cleaned)) {
            return GenreOperationResult.Error("'$cleaned' is not a valid genre name.")
        }
        val normalized = GenreNormalizer.normalizeKey(cleaned)
        val conflict = genreDao.getGenreByNormalizedName(normalized)
        if (conflict != null && conflict.id != genreId) {
            return GenreOperationResult.Error("Another genre named '${conflict.name}' already exists.")
        }
        val updated = current.copy(
            name = cleaned,
            normalizedName = normalized,
            colorHex = newColorHex ?: current.colorHex
        )
        genreDao.updateGenre(updated)
        return GenreOperationResult.Success(updated)
    }

    suspend fun updateGenreColor(genreId: Long, colorHex: Long) {
        val current = genreDao.getGenreById(genreId) ?: return
        genreDao.updateGenre(current.copy(colorHex = colorHex))
    }

    suspend fun deleteGenre(genreId: Long) {
        // Cascade deletes only song_genres and album_default_genres associations.
        // Songs and listening sessions remain completely untouched.
        genreDao.deleteGenreById(genreId)
    }

    suspend fun mergeGenres(sourceGenreId: Long, targetGenreId: Long): GenreOperationResult {
        if (sourceGenreId == targetGenreId) {
            return GenreOperationResult.Error("Select a different target genre to merge into.")
        }
        val source = genreDao.getGenreById(sourceGenreId)
            ?: return GenreOperationResult.Error("Source genre not found.")
        val target = genreDao.getGenreById(targetGenreId)
            ?: return GenreOperationResult.Error("Target genre not found.")
        genreDao.mergeGenres(sourceGenreId, targetGenreId)
        return GenreOperationResult.Success(target)
    }

    suspend fun setSongGenresByNames(
        songId: Long,
        genreNames: List<String>,
        markAsUserEdited: Boolean = true
    ) {
        val genreIds = genreNames
            .mapNotNull { createOrGetGenre(it)?.id }
            .distinct()
        genreDao.replaceGenresForSong(songId, genreIds)
        if (markAsUserEdited) {
            songDao.markGenresEditedByUser(songId, true)
        }
    }

    suspend fun removeGenreFromSong(songId: Long, genreId: Long) {
        genreDao.detachGenreFromSong(songId, genreId)
        songDao.markGenresEditedByUser(songId, true)
    }

    suspend fun applyGenresToSongsBulk(
        songIds: List<Long>,
        genreNamesToAdd: List<String>,
        replaceExisting: Boolean
    ) {
        if (songIds.isEmpty()) return
        val genreIds = genreNamesToAdd.mapNotNull { createOrGetGenre(it)?.id }.distinct()
        if (replaceExisting) {
            songIds.forEach { songId ->
                genreDao.replaceGenresForSong(songId, genreIds)
            }
        } else {
            val now = System.currentTimeMillis()
            val refs = mutableListOf<SongGenreCrossRef>()
            songIds.forEach { songId ->
                genreIds.forEach { genreId ->
                    refs.add(SongGenreCrossRef(songId = songId, genreId = genreId, addedAt = now))
                }
            }
            if (refs.isNotEmpty()) {
                genreDao.attachGenresToSongs(refs)
            }
        }
        songIds.chunked(500).forEach { chunk ->
            songDao.markGenresEditedByUserBulk(chunk, true)
        }
    }

    suspend fun attachEmbeddedGenresIfUnedited(songId: Long, extractedGenreNames: List<String>) {
        if (extractedGenreNames.isEmpty()) return
        val song = songDao.getSongById(songId) ?: return
        if (song.genresEditedByUser) return
        val existingGenres = genreDao.getGenresForSongOnce(songId)
        if (existingGenres.isNotEmpty()) return

        val ids = extractedGenreNames.mapNotNull { createOrGetGenre(it)?.id }.distinct()
        if (ids.isNotEmpty()) {
            val now = System.currentTimeMillis()
            genreDao.attachGenresToSongs(
                ids.map { SongGenreCrossRef(songId = songId, genreId = it, addedAt = now) }
            )
        }
    }

    suspend fun setAlbumDefaultGenres(
        albumName: String,
        genreNames: List<String>,
        applyToTracksWithoutManualOverride: Boolean
    ) {
        val key = albumKey(albumName)
        val genreIds = genreNames.mapNotNull { createOrGetGenre(it)?.id }.distinct()
        genreDao.replaceAlbumDefaultGenres(key, genreIds)

        if (applyToTracksWithoutManualOverride) {
            val albumSongs = songDao.getAllSongsOnce().filter {
                it.album.equals(albumName, ignoreCase = true)
            }
            albumSongs.filter { !it.genresEditedByUser }.forEach { song ->
                genreDao.replaceGenresForSong(song.id, genreIds)
            }
        }
    }

    suspend fun applyAlbumDefaultsToAllAlbumTracks(albumName: String, overwriteManualOverrides: Boolean) {
        val key = albumKey(albumName)
        val defaultGenres = genreDao.getAlbumDefaultGenresOnce(key)
        val genreIds = defaultGenres.map { it.id }
        val albumSongs = songDao.getAllSongsOnce().filter {
            it.album.equals(albumName, ignoreCase = true)
        }
        albumSongs.forEach { song ->
            if (overwriteManualOverrides || !song.genresEditedByUser) {
                genreDao.replaceGenresForSong(song.id, genreIds)
                if (overwriteManualOverrides) {
                    songDao.markGenresEditedByUser(song.id, false)
                }
            }
        }
    }

    suspend fun applyAlbumDefaultsToSongIfUnset(songId: Long, albumName: String) {
        val song = songDao.getSongById(songId) ?: return
        if (song.genresEditedByUser) return
        val current = genreDao.getGenresForSongOnce(songId)
        if (current.isNotEmpty()) return
        val defaults = genreDao.getAlbumDefaultGenresOnce(albumKey(albumName))
        if (defaults.isNotEmpty()) {
            val now = System.currentTimeMillis()
            genreDao.attachGenresToSongs(
                defaults.map { SongGenreCrossRef(songId = songId, genreId = it.id, addedAt = now) }
            )
        }
    }

    companion object {
        fun albumKey(albumName: String): String =
            "album:${albumName.trim().lowercase()}"
    }
}
