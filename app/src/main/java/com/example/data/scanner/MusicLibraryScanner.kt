package com.example.data.scanner

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.example.data.database.dao.SongDao
import com.example.data.database.entity.SongEntity
import com.example.data.metadata.AudioMetadataReader
import com.example.data.repository.ArtistRepository
import com.example.data.repository.GenreRepository
import com.example.data.repository.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ScanSummary(
    val addedCount: Int,
    val updatedCount: Int,
    val unavailableCount: Int,
    val totalAvailableCount: Int
)

class MusicLibraryScanner(
    private val context: Context,
    private val songDao: SongDao,
    private val metadataReader: AudioMetadataReader,
    private val genreRepository: GenreRepository,
    private val settingsRepository: SettingsRepository,
    private val artistRepository: ArtistRepository? = null
) {
    suspend fun scanMediaStore(minDurationSec: Int): ScanSummary = withContext(Dispatchers.IO) {
        val settings = settingsRepository.getSettingsOnce()
        val excludedFolders = settings.excludedFolderPaths

        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projectionList = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.DATE_MODIFIED,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.IS_MUSIC
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projectionList.add(MediaStore.Audio.Media.RELATIVE_PATH)
        }
        @Suppress("DEPRECATION")
        projectionList.add(MediaStore.Audio.Media.DATA)
        val projection = projectionList.toTypedArray()

        val minDurationMs = minDurationSec.coerceAtLeast(0) * 1000L
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= ?"
        val selectionArgs = arrayOf(minDurationMs.toString())

        val presentUris = mutableListOf<String>()
        var added = 0
        var updated = 0

        context.contentResolver.query(
            collection,
            projection,
            selection,
            selectionArgs,
            "${MediaStore.Audio.Media.DATE_ADDED} DESC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val nameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
            val titleCol = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
            val albumIdCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)
            val trackCol = cursor.getColumnIndex(MediaStore.Audio.Media.TRACK)
            val durCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
            val sizeCol = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
            val addedCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
            val modCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_MODIFIED)
            val mimeCol = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
            val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
            } else -1
            @Suppress("DEPRECATION")
            val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)

            while (cursor.moveToNext()) {
                val mediaId = cursor.getLong(idCol)
                val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, mediaId)
                val uriStr = contentUri.toString()

                val rawRelPath = if (relPathCol >= 0) cursor.getString(relPathCol) else null
                val rawDataPath = if (dataCol >= 0) cursor.getString(dataCol) else null
                val folderPath = FolderPathResolver.fromMediaStore(rawRelPath, rawDataPath)

                val existing = songDao.getSongByUri(uriStr)
                if (FolderPathResolver.isFolderExcluded(folderPath, excludedFolders)) {
                    if (existing != null) {
                        if (existing.folderPath != folderPath || existing.isAvailable) {
                            songDao.updateSong(existing.copy(folderPath = folderPath, isAvailable = false))
                        }
                    }
                    continue
                }

                presentUris.add(uriStr)

                val fileName = if (nameCol >= 0) cursor.getString(nameCol) ?: "track_$mediaId" else "track_$mediaId"
                val rawTitle = if (titleCol >= 0) cursor.getString(titleCol) else null
                val rawArtist = if (artistCol >= 0) cursor.getString(artistCol) else null
                val rawAlbum = if (albumCol >= 0) cursor.getString(albumCol) else null
                val albumId = if (albumIdCol >= 0) cursor.getLong(albumIdCol) else -1L
                val rawTrack = if (trackCol >= 0) cursor.getInt(trackCol) else 0
                val rawDur = if (durCol >= 0) cursor.getLong(durCol) else 0L
                val rawSize = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                val dateAdded = if (addedCol >= 0) cursor.getLong(addedCol) * 1000L else System.currentTimeMillis()
                val lastMod = if (modCol >= 0) cursor.getLong(modCol) * 1000L else dateAdded
                val mimeType = if (mimeCol >= 0) cursor.getString(mimeCol) else null

                if (existing != null && existing.lastModified == lastMod && existing.isAvailable && !existing.contentHash.isNullOrBlank()) {
                    if (existing.folderPath != folderPath && folderPath.isNotBlank()) {
                        songDao.updateSong(existing.copy(folderPath = folderPath))
                    }
                    continue
                }

                val extracted = metadataReader.extractMetadata(
                    uri = contentUri,
                    fallbackTitle = rawTitle ?: fileName.substringBeforeLast('.'),
                    fallbackArtist = rawArtist,
                    fallbackAlbum = rawAlbum,
                    fallbackDurationMs = rawDur,
                    fallbackSizeBytes = rawSize,
                    fallbackMimeType = mimeType
                )

                val albumArtFallback = if (extracted.artworkPath == null && albumId > 0L) {
                    ContentUris.withAppendedId(
                        Uri.parse("content://media/external/audio/albumart"),
                        albumId
                    ).toString()
                } else {
                    extracted.artworkPath
                }

                if (existing == null) {
                    val insertedId = songDao.insertSong(
                        SongEntity(
                            audioUri = uriStr,
                            fileName = extracted.fileName,
                            title = extracted.title,
                            artist = extracted.artist,
                            albumArtist = extracted.albumArtist,
                            album = extracted.album,
                            trackNumber = if (extracted.trackNumber > 0) extracted.trackNumber else rawTrack % 1000,
                            durationMs = extracted.durationMs.coerceAtLeast(rawDur),
                            year = extracted.year,
                            artworkPath = albumArtFallback,
                            fileSizeBytes = extracted.fileSizeBytes,
                            dateAdded = dateAdded,
                            lastModified = lastMod,
                            audioFormat = extracted.audioFormat,
                            contentHash = extracted.contentHash,
                            isAvailable = true,
                            sourceType = "MEDIASTORE",
                            genresEditedByUser = false,
                            metadataEditedByUser = false,
                            folderPath = folderPath
                        )
                    )
                    if (insertedId > 0L) {
                        genreRepository.attachEmbeddedGenresIfUnedited(insertedId, extracted.genres)
                        genreRepository.applyAlbumDefaultsToSongIfUnset(insertedId, extracted.album)
                        artistRepository?.syncArtistsForSong(insertedId, extracted.artist, respectUserOverride = true)
                    }
                    added++
                } else {
                    // Never overwrite user-edited metadata or user-assigned genres during rescans
                    songDao.updateSong(
                        existing.copy(
                            fileName = extracted.fileName,
                            title = if (existing.metadataEditedByUser) existing.title else extracted.title,
                            artist = if (existing.metadataEditedByUser) existing.artist else extracted.artist,
                            albumArtist = if (existing.metadataEditedByUser) existing.albumArtist else extracted.albumArtist,
                            album = if (existing.metadataEditedByUser) existing.album else extracted.album,
                            trackNumber = if (existing.metadataEditedByUser) {
                                existing.trackNumber
                            } else if (extracted.trackNumber > 0) {
                                extracted.trackNumber
                            } else {
                                existing.trackNumber
                            },
                            durationMs = extracted.durationMs.coerceAtLeast(rawDur),
                            year = if (existing.metadataEditedByUser) {
                                existing.year
                            } else if (extracted.year > 0) {
                                extracted.year
                            } else {
                                existing.year
                            },
                            artworkPath = albumArtFallback ?: existing.artworkPath,
                            fileSizeBytes = extracted.fileSizeBytes,
                            lastModified = lastMod,
                            audioFormat = extracted.audioFormat,
                            contentHash = extracted.contentHash ?: existing.contentHash,
                            isAvailable = true,
                            folderPath = folderPath.ifBlank { existing.folderPath }
                        )
                    )
                    if (!existing.genresEditedByUser) {
                        genreRepository.attachEmbeddedGenresIfUnedited(existing.id, extracted.genres)
                    }
                    if (!existing.artistsEditedByUser) {
                        val effectiveArtist = if (existing.metadataEditedByUser) existing.artist else extracted.artist
                        artistRepository?.syncArtistsForSong(existing.id, effectiveArtist, respectUserOverride = true)
                    }
                    updated++
                }
            }
        }

        // Preserve history & mark missing files unavailable instead of deleting
        if (presentUris.isEmpty()) {
            songDao.markAllMediaStoreSongsUnavailable()
        } else {
            val existingMediaStore = songDao.getAllSongsOnce().filter { it.sourceType == "MEDIASTORE" }
            val presentSet = presentUris.toHashSet()
            existingMediaStore.forEach { song ->
                if ((song.audioUri !in presentSet || FolderPathResolver.isFolderExcluded(song.folderPath, excludedFolders)) && song.isAvailable) {
                    songDao.setAvailability(song.id, false)
                }
            }
        }

        // Rescan persisted SAF folders & verify SAF-imported files availability
        rescanPersistedSafFolders()
        reconcileSafSongs()

        val allSongs = songDao.getAllSongsOnce()
        ScanSummary(
            addedCount = added,
            updatedCount = updated,
            unavailableCount = allSongs.count { !it.isAvailable },
            totalAvailableCount = allSongs.count { it.isAvailable }
        )
    }

    suspend fun importSafFiles(uris: List<Uri>): ScanSummary = withContext(Dispatchers.IO) {
        var added = 0
        var updated = 0
        for (uri in uris) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val result = upsertSafUri(uri)
            if (result == UpsertResult.ADDED) added++ else if (result == UpsertResult.UPDATED) updated++
        }
        val allSongs = songDao.getAllSongsOnce()
        ScanSummary(
            addedCount = added,
            updatedCount = updated,
            unavailableCount = allSongs.count { !it.isAvailable },
            totalAvailableCount = allSongs.count { it.isAvailable }
        )
    }

    suspend fun importSafFolder(treeUri: Uri): ScanSummary = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        settingsRepository.addSafFolderUri(treeUri.toString())

        val (added, updated) = scanSafTree(treeUri)
        val allSongs = songDao.getAllSongsOnce()
        ScanSummary(
            addedCount = added,
            updatedCount = updated,
            unavailableCount = allSongs.count { !it.isAvailable },
            totalAvailableCount = allSongs.count { it.isAvailable }
        )
    }

    private suspend fun rescanPersistedSafFolders() {
        val persistedUris = settingsRepository.getSettingsOnce().safFolderUris
        persistedUris.forEach { raw ->
            runCatching { scanSafTree(Uri.parse(raw)) }
        }
    }

    private suspend fun scanSafTree(treeUri: Uri): Pair<Int, Int> {
        val settings = settingsRepository.getSettingsOnce()
        val docId = DocumentsContract.getTreeDocumentId(treeUri)
        val audioUris = mutableListOf<Uri>()
        collectAudioUrisFromTree(
            treeUri = treeUri,
            parentDocId = docId,
            out = audioUris,
            ignoreNomedia = settings.ignoreNomediaFolders,
            excludedFolders = settings.excludedFolderPaths
        )

        var added = 0
        var updated = 0
        for (uri in audioUris) {
            val folderPath = FolderPathResolver.fromSafUri(uri)
            if (FolderPathResolver.isFolderExcluded(folderPath, settings.excludedFolderPaths)) {
                continue
            }
            val result = upsertSafUri(uri)
            if (result == UpsertResult.ADDED) added++ else if (result == UpsertResult.UPDATED) updated++
        }
        return added to updated
    }

    suspend fun reconcileSafSongs(): Int = withContext(Dispatchers.IO) {
        val settings = settingsRepository.getSettingsOnce()
        var markedUnavailable = 0
        val safSongs = songDao.getAllSongsOnce().filter { it.sourceType == "SAF" }
        for (song in safSongs) {
            val excluded = FolderPathResolver.isFolderExcluded(song.folderPath, settings.excludedFolderPaths)
            val accessible = !excluded && isUriAccessible(Uri.parse(song.audioUri))
            if (song.isAvailable != accessible) {
                songDao.setAvailability(song.id, accessible)
                if (!accessible) markedUnavailable++
            }
        }
        markedUnavailable
    }

    private fun isUriAccessible(uri: Uri): Boolean {
        return try {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
        } catch (_: Exception) {
            false
        }
    }

    private fun collectAudioUrisFromTree(
        treeUri: Uri,
        parentDocId: String,
        out: MutableList<Uri>,
        ignoreNomedia: Boolean,
        excludedFolders: Set<String>
    ) {
        val dirFolderPath = FolderPathResolver.fromSafDocumentId(
            if (parentDocId.endsWith("/")) parentDocId else "$parentDocId/placeholder"
        )
        if (dirFolderPath.isNotBlank() && FolderPathResolver.isFolderExcluded(dirFolderPath, excludedFolders)) {
            return
        }
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME
        )
        val subDirs = mutableListOf<String>()
        val audioDocs = mutableListOf<Uri>()
        var hasNomedia = false

        runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                while (cursor.moveToNext()) {
                    if (idCol < 0 || mimeCol < 0) continue
                    val childId = cursor.getString(idCol)
                    val mime = cursor.getString(mimeCol) ?: ""
                    val displayName = if (nameCol >= 0) cursor.getString(nameCol) ?: "" else ""
                    if (ignoreNomedia && displayName.equals(".nomedia", ignoreCase = true)) {
                        hasNomedia = true
                        break
                    }
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        subDirs.add(childId)
                    } else if (mime.startsWith("audio/") || mime == "application/ogg") {
                        audioDocs.add(DocumentsContract.buildDocumentUriUsingTree(treeUri, childId))
                    }
                }
            }
        }
        if (hasNomedia) return
        out.addAll(audioDocs)
        subDirs.forEach { childDirId ->
            collectAudioUrisFromTree(
                treeUri = treeUri,
                parentDocId = childDirId,
                out = out,
                ignoreNomedia = ignoreNomedia,
                excludedFolders = excludedFolders
            )
        }
    }

    private enum class UpsertResult { ADDED, UPDATED, UNCHANGED }

    private suspend fun upsertSafUri(uri: Uri): UpsertResult {
        val uriStr = uri.toString()
        val folderPath = FolderPathResolver.fromSafUri(uri)
        val existing = songDao.getSongByUri(uriStr)
        val extracted = metadataReader.extractMetadata(uri)
        val now = System.currentTimeMillis()
        return if (existing == null) {
            val insertedId = songDao.insertSong(
                SongEntity(
                    audioUri = uriStr,
                    fileName = extracted.fileName,
                    title = extracted.title,
                    artist = extracted.artist,
                    albumArtist = extracted.albumArtist,
                    album = extracted.album,
                    trackNumber = extracted.trackNumber,
                    durationMs = extracted.durationMs,
                    year = extracted.year,
                    artworkPath = extracted.artworkPath,
                    fileSizeBytes = extracted.fileSizeBytes,
                    dateAdded = now,
                    lastModified = now,
                    audioFormat = extracted.audioFormat,
                    contentHash = extracted.contentHash,
                    isAvailable = true,
                    sourceType = "SAF",
                    genresEditedByUser = false,
                    metadataEditedByUser = false,
                    folderPath = folderPath
                )
            )
            if (insertedId > 0L) {
                genreRepository.attachEmbeddedGenresIfUnedited(insertedId, extracted.genres)
                genreRepository.applyAlbumDefaultsToSongIfUnset(insertedId, extracted.album)
                artistRepository?.syncArtistsForSong(insertedId, extracted.artist, respectUserOverride = true)
            }
            UpsertResult.ADDED
        } else {
            // Preserve user-edited metadata and genres on SAF rescan
            songDao.updateSong(
                existing.copy(
                    fileName = extracted.fileName,
                    title = if (existing.metadataEditedByUser) existing.title else extracted.title,
                    artist = if (existing.metadataEditedByUser) existing.artist else extracted.artist,
                    albumArtist = if (existing.metadataEditedByUser) existing.albumArtist else extracted.albumArtist,
                    album = if (existing.metadataEditedByUser) existing.album else extracted.album,
                    trackNumber = if (existing.metadataEditedByUser) existing.trackNumber else extracted.trackNumber,
                    durationMs = extracted.durationMs.coerceAtLeast(existing.durationMs),
                    year = if (existing.metadataEditedByUser) {
                        existing.year
                    } else if (extracted.year > 0) {
                        extracted.year
                    } else {
                        existing.year
                    },
                    artworkPath = extracted.artworkPath ?: existing.artworkPath,
                    fileSizeBytes = extracted.fileSizeBytes,
                    lastModified = now,
                    audioFormat = extracted.audioFormat,
                    contentHash = extracted.contentHash ?: existing.contentHash,
                    isAvailable = true,
                    folderPath = folderPath.ifBlank { existing.folderPath }
                )
            )
            if (!existing.genresEditedByUser) {
                genreRepository.attachEmbeddedGenresIfUnedited(existing.id, extracted.genres)
            }
            if (!existing.artistsEditedByUser) {
                val effectiveArtist = if (existing.metadataEditedByUser) existing.artist else extracted.artist
                artistRepository?.syncArtistsForSong(existing.id, effectiveArtist, respectUserOverride = true)
            }
            UpsertResult.UPDATED
        }
    }
}
