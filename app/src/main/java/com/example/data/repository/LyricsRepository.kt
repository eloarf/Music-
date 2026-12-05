package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.example.data.database.dao.LyricsDao
import com.example.data.database.entity.SongLyricsEntity
import com.example.data.lyrics.EmbeddedLyricsReader
import com.example.data.lyrics.LyricsParser
import com.example.data.lyrics.ParsedLyrics
import com.example.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

data class ResolvedLyrics(
    val songId: Long,
    val parsed: ParsedLyrics,
    val sourceType: String,
    val associatedFileName: String? = null,
    val associatedFileUri: String? = null,
    val offsetMs: Long = 0L
) {
    val hasLyrics: Boolean get() = parsed.lines.isNotEmpty()
    val isSynchronized: Boolean get() = parsed.isSynchronized
    val isUserControlled: Boolean
        get() = sourceType == SongLyricsEntity.SOURCE_USER_FILE ||
            sourceType == SongLyricsEntity.SOURCE_USER_EDITED
}

class LyricsRepository(
    private val context: Context,
    private val lyricsDao: LyricsDao
) {
    fun observeAllStoredLyrics(): Flow<List<SongLyricsEntity>> =
        lyricsDao.observeAllLyrics()

    fun observeResolvedLyrics(song: Song): Flow<ResolvedLyrics> {
        return lyricsDao.observeLyricsForSong(song.id)
            .map { stored -> resolveForSong(song, stored) }
            .flowOn(Dispatchers.IO)
    }

    suspend fun resolveForSongOnce(song: Song): ResolvedLyrics = withContext(Dispatchers.IO) {
        resolveForSong(song, lyricsDao.getLyricsForSongOnce(song.id))
    }

    /**
     * Strict offline priority:
     * 1. User-associated external lyric file or user-edited local lyrics (never silently overwritten)
     * 2. Auto-detected sibling .lrc or .txt in the same folder
     * 3. Synchronized embedded lyrics (ID3 SYLT / embedded LRC)
     * 4. Plain embedded lyrics (ID3 USLT / Vorbis LYRICS / MP4 ©lyr)
     * 5. None
     */
    suspend fun resolveForSong(song: Song, stored: SongLyricsEntity?): ResolvedLyrics {
        // Priority 1: Explicit user-associated external file or user edits
        if (stored != null) {
            if (stored.sourceType == SongLyricsEntity.SOURCE_USER_FILE && !stored.associatedFileUri.isNullOrBlank()) {
                val freshFromFile = readExternalLyricUri(Uri.parse(stored.associatedFileUri))
                val effectiveRaw = freshFromFile ?: stored.lyricsText.orEmpty()
                if (freshFromFile != null && freshFromFile != stored.lyricsText) {
                    val parsedFresh = LyricsParser.parse(
                        freshFromFile,
                        forcePlain = stored.associatedFileName?.endsWith(".txt", ignoreCase = true) == true
                    )
                    lyricsDao.upsertLyrics(
                        stored.copy(
                            lyricsText = freshFromFile,
                            isSynchronized = parsedFresh.isSynchronized,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
                val isPlainExt = stored.associatedFileName?.endsWith(".txt", ignoreCase = true) == true
                val parsed = LyricsParser.parse(effectiveRaw, forcePlain = isPlainExt)
                return ResolvedLyrics(
                    songId = song.id,
                    parsed = parsed,
                    sourceType = SongLyricsEntity.SOURCE_USER_FILE,
                    associatedFileName = stored.associatedFileName,
                    associatedFileUri = stored.associatedFileUri,
                    offsetMs = stored.offsetMs
                )
            }

            if (stored.sourceType == SongLyricsEntity.SOURCE_USER_EDITED) {
                val raw = stored.lyricsText.orEmpty()
                val parsed = LyricsParser.parse(raw, forcePlain = !stored.isSynchronized)
                return ResolvedLyrics(
                    songId = song.id,
                    parsed = parsed,
                    sourceType = SongLyricsEntity.SOURCE_USER_EDITED,
                    associatedFileName = stored.associatedFileName,
                    associatedFileUri = stored.associatedFileUri,
                    offsetMs = stored.offsetMs
                )
            }
        }

        // Priority 2: Auto-detect matching .lrc or .txt in the same folder
        val sibling = findMatchingSiblingLyricFile(song)
        if (sibling != null) {
            val isPlainExt = sibling.fileName.endsWith(".txt", ignoreCase = true)
            val parsed = LyricsParser.parse(sibling.content, forcePlain = isPlainExt)
            if (parsed.lines.isNotEmpty()) {
                val entity = SongLyricsEntity(
                    songId = song.id,
                    associatedFileUri = sibling.uriString,
                    associatedFileName = sibling.fileName,
                    lyricsText = sibling.content,
                    isSynchronized = parsed.isSynchronized,
                    sourceType = SongLyricsEntity.SOURCE_AUTO_EXTERNAL,
                    offsetMs = stored?.offsetMs ?: 0L,
                    updatedAt = System.currentTimeMillis()
                )
                lyricsDao.upsertLyrics(entity)
                return ResolvedLyrics(
                    songId = song.id,
                    parsed = parsed,
                    sourceType = SongLyricsEntity.SOURCE_AUTO_EXTERNAL,
                    associatedFileName = sibling.fileName,
                    associatedFileUri = sibling.uriString,
                    offsetMs = entity.offsetMs
                )
            }
        }

        // Priority 3 & 4: Embedded lyrics inside audio file (SYLT / USLT / Vorbis / MP4)
        val embedded = runCatching {
            EmbeddedLyricsReader.readEmbeddedLyrics(context, Uri.parse(song.audioUri))
        }.getOrNull()

        if (embedded != null && embedded.text.isNotBlank()) {
            val parsed = LyricsParser.parse(embedded.text, forcePlain = !embedded.isSynchronized)
            val source = if (parsed.isSynchronized) {
                SongLyricsEntity.SOURCE_EMBEDDED_SYNCED
            } else {
                SongLyricsEntity.SOURCE_EMBEDDED_PLAIN
            }
            val entity = SongLyricsEntity(
                songId = song.id,
                lyricsText = embedded.text,
                isSynchronized = parsed.isSynchronized,
                sourceType = source,
                offsetMs = stored?.offsetMs ?: 0L,
                updatedAt = System.currentTimeMillis()
            )
            lyricsDao.upsertLyrics(entity)
            return ResolvedLyrics(
                songId = song.id,
                parsed = parsed,
                sourceType = source,
                offsetMs = entity.offsetMs
            )
        }

        // Cached fallback if previously parsed
        if (stored != null && !stored.lyricsText.isNullOrBlank()) {
            val parsed = LyricsParser.parse(stored.lyricsText, forcePlain = !stored.isSynchronized)
            return ResolvedLyrics(
                songId = song.id,
                parsed = parsed,
                sourceType = stored.sourceType,
                associatedFileName = stored.associatedFileName,
                associatedFileUri = stored.associatedFileUri,
                offsetMs = stored.offsetMs
            )
        }

        return ResolvedLyrics(
            songId = song.id,
            parsed = ParsedLyrics(emptyList(), isSynchronized = false),
            sourceType = SongLyricsEntity.SOURCE_NONE
        )
    }

    suspend fun associateExternalFile(songId: Long, fileUri: Uri): ResolvedLyrics? = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                fileUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        val fileName = resolveDisplayName(fileUri)
        val raw = readExternalLyricUri(fileUri) ?: return@withContext null
        val forcePlain = fileName?.endsWith(".txt", ignoreCase = true) == true
        val parsed = LyricsParser.parse(raw, forcePlain = forcePlain)
        val existingOffset = lyricsDao.getLyricsForSongOnce(songId)?.offsetMs ?: 0L
        val entity = SongLyricsEntity(
            songId = songId,
            associatedFileUri = fileUri.toString(),
            associatedFileName = fileName ?: "lyrics",
            lyricsText = raw,
            isSynchronized = parsed.isSynchronized,
            sourceType = SongLyricsEntity.SOURCE_USER_FILE,
            offsetMs = existingOffset,
            updatedAt = System.currentTimeMillis()
        )
        lyricsDao.upsertLyrics(entity)
        ResolvedLyrics(
            songId = songId,
            parsed = parsed,
            sourceType = SongLyricsEntity.SOURCE_USER_FILE,
            associatedFileName = entity.associatedFileName,
            associatedFileUri = entity.associatedFileUri,
            offsetMs = existingOffset
        )
    }

    suspend fun unlinkExternalOrUserLyrics(songId: Long) = withContext(Dispatchers.IO) {
        lyricsDao.deleteLyricsForSong(songId)
    }

    suspend fun saveManualLyrics(
        songId: Long,
        rawText: String,
        isSynchronized: Boolean,
        offsetMs: Long = 0L
    ) = withContext(Dispatchers.IO) {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) {
            lyricsDao.deleteLyricsForSong(songId)
            return@withContext
        }
        val parsed = LyricsParser.parse(trimmed, forcePlain = !isSynchronized)
        val existing = lyricsDao.getLyricsForSongOnce(songId)
        lyricsDao.upsertLyrics(
            SongLyricsEntity(
                songId = songId,
                associatedFileUri = existing?.associatedFileUri,
                associatedFileName = existing?.associatedFileName,
                lyricsText = trimmed,
                isSynchronized = parsed.isSynchronized,
                sourceType = SongLyricsEntity.SOURCE_USER_EDITED,
                offsetMs = offsetMs,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun updateOffset(songId: Long, offsetMs: Long) = withContext(Dispatchers.IO) {
        val current = lyricsDao.getLyricsForSongOnce(songId) ?: return@withContext
        lyricsDao.upsertLyrics(
            current.copy(
                offsetMs = offsetMs,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun exportLyricsToUri(uri: Uri, content: String) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(content.toByteArray(Charsets.UTF_8))
        } ?: throw IllegalStateException("Could not open file to export lyrics.")
    }

    private fun readExternalLyricUri(uri: Uri): String? {
        return runCatching {
            if (uri.scheme == "file") {
                File(uri.path ?: return null).takeIf { it.exists() && it.canRead() }
                    ?.readText(Charsets.UTF_8)
            } else {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                    it.readText()
                }
            }
        }.getOrNull()
    }

    private fun resolveDisplayName(uri: Uri): String? {
        if (uri.scheme == "file") return File(uri.path ?: "").name
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        }.getOrNull()
    }

    private data class SiblingLyricMatch(
        val fileName: String,
        val uriString: String,
        val content: String
    )

    private fun findMatchingSiblingLyricFile(song: Song): SiblingLyricMatch? {
        val baseName = song.fileName.substringBeforeLast('.').ifBlank { return null }
        val audioUri = Uri.parse(song.audioUri)

        // 1. Direct file:// URI check
        if (audioUri.scheme == "file" && !audioUri.path.isNullOrBlank()) {
            val parent = File(audioUri.path!!).parentFile ?: return null
            for (ext in listOf("lrc", "txt")) {
                val candidate = File(parent, "$baseName.$ext")
                if (candidate.exists() && candidate.isFile && candidate.canRead()) {
                    val text = runCatching { candidate.readText(Charsets.UTF_8) }.getOrNull()
                    if (!text.isNullOrBlank()) {
                        return SiblingLyricMatch(candidate.name, Uri.fromFile(candidate).toString(), text)
                    }
                }
            }
        }

        // 2. MediaStore DATA path check (when accessible on device)
        if (audioUri.scheme == "content") {
            val audioFilePath = runCatching {
                @Suppress("DEPRECATION")
                val proj = arrayOf(MediaStore.Audio.Media.DATA)
                context.contentResolver.query(audioUri, proj, null, null, null)?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }.getOrNull()

            if (!audioFilePath.isNullOrBlank()) {
                val parent = File(audioFilePath).parentFile
                if (parent != null && parent.exists()) {
                    for (ext in listOf("lrc", "txt")) {
                        val candidate = File(parent, "$baseName.$ext")
                        if (candidate.exists() && candidate.isFile && candidate.canRead()) {
                            val text = runCatching { candidate.readText(Charsets.UTF_8) }.getOrNull()
                            if (!text.isNullOrBlank()) {
                                return SiblingLyricMatch(candidate.name, Uri.fromFile(candidate).toString(), text)
                            }
                        }
                    }
                }
            }
        }

        return null
    }
}
