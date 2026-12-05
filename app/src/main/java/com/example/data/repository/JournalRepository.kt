package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.data.database.dao.JournalDao
import com.example.data.database.entity.JournalEntryEntity
import com.example.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class JournalRepository(
    private val context: Context,
    private val journalDao: JournalDao
) {
    private val exportJson = Json { prettyPrint = true; encodeDefaults = true }

    val allEntries: Flow<List<JournalEntryEntity>> = journalDao.observeAllEntries()

    fun observeEntriesForSong(songId: Long): Flow<List<JournalEntryEntity>> =
        journalDao.observeEntriesForSong(songId)

    fun observeEntriesForAlbum(albumName: String): Flow<List<JournalEntryEntity>> =
        journalDao.observeEntriesForAlbum(GenreRepository.albumKey(albumName))

    suspend fun getAllEntriesOnce(): List<JournalEntryEntity> =
        journalDao.getAllEntriesOnce()

    suspend fun createEntry(
        title: String,
        content: String,
        mood: String?,
        tags: List<String>,
        rating: Int,
        linkedSong: Song?,
        customArtist: String? = null,
        customAlbum: String? = null,
        createdAtOverride: Long? = null
    ): Long {
        val now = createdAtOverride ?: System.currentTimeMillis()
        val normalizedTags = tags
            .map { it.trim().removePrefix("#").lowercase() }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(",")
        val resolvedAlbum = linkedSong?.album ?: customAlbum?.trim()?.takeIf { it.isNotEmpty() }
        val resolvedArtist = linkedSong?.artist ?: customArtist?.trim()?.takeIf { it.isNotEmpty() }
        val entry = JournalEntryEntity(
            title = title.trim(),
            content = content.trim(),
            createdAt = now,
            updatedAt = now,
            mood = mood?.trim()?.takeIf { it.isNotEmpty() },
            tagsCsv = normalizedTags,
            rating = rating.coerceIn(0, 5),
            songId = linkedSong?.id,
            songTitleSnapshot = linkedSong?.title,
            artistSnapshot = resolvedArtist,
            albumSnapshot = resolvedAlbum,
            albumKey = resolvedAlbum?.let { GenreRepository.albumKey(it) }
        )
        return journalDao.insertEntry(entry)
    }

    suspend fun updateEntry(
        existing: JournalEntryEntity,
        title: String,
        content: String,
        mood: String?,
        tags: List<String>,
        rating: Int,
        linkedSong: Song?,
        clearSongAssociation: Boolean = false,
        customArtist: String? = null,
        customAlbum: String? = null
    ) {
        val now = System.currentTimeMillis()
        val normalizedTags = tags
            .map { it.trim().removePrefix("#").lowercase() }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(",")

        val finalSongId = if (clearSongAssociation) null else linkedSong?.id ?: existing.songId
        val finalSongTitle = if (clearSongAssociation) null else linkedSong?.title ?: existing.songTitleSnapshot
        val finalAlbum = if (linkedSong != null) {
            linkedSong.album
        } else {
            customAlbum?.trim()?.takeIf { it.isNotEmpty() } ?: if (clearSongAssociation) null else existing.albumSnapshot
        }
        val finalArtist = if (linkedSong != null) {
            linkedSong.artist
        } else {
            customArtist?.trim()?.takeIf { it.isNotEmpty() } ?: if (clearSongAssociation) null else existing.artistSnapshot
        }

        journalDao.updateEntry(
            existing.copy(
                title = title.trim(),
                content = content.trim(),
                updatedAt = now,
                mood = mood?.trim()?.takeIf { it.isNotEmpty() },
                tagsCsv = normalizedTags,
                rating = rating.coerceIn(0, 5),
                songId = finalSongId,
                songTitleSnapshot = finalSongTitle,
                artistSnapshot = finalArtist,
                albumSnapshot = finalAlbum,
                albumKey = finalAlbum?.let { GenreRepository.albumKey(it) }
            )
        )
    }

    suspend fun deleteEntry(entryId: Long) {
        journalDao.deleteEntryById(entryId)
    }

    suspend fun exportJournalMarkdown(uri: Uri, entries: List<JournalEntryEntity>) = withContext(Dispatchers.IO) {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val md = buildString {
            appendLine("# Personal Music — Listening Journal")
            appendLine()
            entries.forEach { e ->
                val dateStr = fmt.format(Date(e.createdAt))
                appendLine("## ${e.title.ifBlank { dateStr }}")
                appendLine("*Date:* $dateStr")
                if (!e.songTitleSnapshot.isNullOrBlank()) {
                    appendLine("*Track:* ${e.songTitleSnapshot} — ${e.artistSnapshot ?: ""}")
                } else if (!e.albumSnapshot.isNullOrBlank() || !e.artistSnapshot.isNullOrBlank()) {
                    appendLine("*Subject:* ${listOfNotNull(e.artistSnapshot, e.albumSnapshot).joinToString(" · ")}")
                }
                if (!e.mood.isNullOrBlank()) appendLine("*Mood:* ${e.mood}")
                if (e.rating > 0) appendLine("*Rating:* ${"★".repeat(e.rating)}")
                if (e.tagsCsv.isNotBlank()) appendLine("*Tags:* ${e.tagsCsv.split(",").joinToString(" ") { "#$it" }}")
                appendLine()
                appendLine(e.content)
                appendLine()
                appendLine("---")
                appendLine()
            }
        }
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(md.toByteArray(Charsets.UTF_8))
        } ?: throw IllegalStateException("Could not open destination file for journal export.")
    }

    suspend fun exportJournalJson(uri: Uri, entries: List<JournalEntryEntity>) = withContext(Dispatchers.IO) {
        val encoded = exportJson.encodeToString(entries)
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(encoded.toByteArray(Charsets.UTF_8))
        } ?: throw IllegalStateException("Could not open destination file for journal JSON export.")
    }
}
