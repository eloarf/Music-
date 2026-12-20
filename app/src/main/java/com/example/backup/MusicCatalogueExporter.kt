package com.example.backup

import android.content.Context
import android.net.Uri
import com.example.artists.ArtistCreditResolver
import com.example.data.database.AppDatabase
import com.example.data.database.dao.SongWithRelations
import com.example.data.database.entity.ArtistAliasEntity
import com.example.data.database.entity.ArtistEntity
import com.example.data.database.entity.ArtistExceptionEntity
import com.example.core.FormatUtils
import com.example.data.database.entity.SongArtistCrossRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class CatalogueExportFormat(
    val extension: String,
    val mimeType: String,
    val label: String,
    val shortLabel: String
) {
    CSV(
        extension = "csv",
        mimeType = "text/csv",
        label = "CSV (Spreadsheet)",
        shortLabel = "CSV"
    ),
    JSON(
        extension = "json",
        mimeType = "application/json",
        label = "JSON (Structured)",
        shortLabel = "JSON"
    ),
    TXT(
        extension = "txt",
        mimeType = "text/plain",
        label = "TXT (Readable List)",
        shortLabel = "TXT"
    )
}

enum class CatalogueTxtSortOrder(val label: String) {
    ARTIST("By Artist (A–Z)"),
    TITLE("By Song Title (A–Z)")
}

@Serializable
data class CatalogueArtistCredit(
    val name: String,
    val role: String,
    val isPrimary: Boolean
)

@Serializable
data class CatalogueTrackRecord(
    val songId: Long,
    val title: String,
    val originalArtistCredit: String,
    val normalizedArtists: List<String>,
    val artistCredits: List<CatalogueArtistCredit>,
    val albumArtist: String?,
    val album: String?,
    val genres: List<String>,
    val tags: List<String>,
    val durationMs: Long,
    val durationFormatted: String,
    val releaseYear: Int?,
    val trackNumber: Int?,
    /** Not stored in the local Room SongEntity schema; kept null rather than fabricated. */
    val discNumber: Int? = null,
    /** 1–10 when rated by the user; null when unrated. */
    val ratingOutOf10: Int?,
    val isFavorite: Boolean,
    val dateAddedEpochMs: Long,
    val dateAddedIso: String,
    val fileFormat: String?,
    /** Not stored in the local Room SongEntity schema; kept null rather than fabricated. */
    val bitrateBps: Int? = null,
    /** Not stored in the local Room SongEntity schema; kept null rather than fabricated. */
    val sampleRateHz: Int? = null,
    val fileSizeBytes: Long,
    val fileName: String,
    val folderPath: String?,
    val sourceType: String,
    val localIdentifier: String,
    val isAvailable: Boolean,
    val metadataEditedByUser: Boolean,
    val genresEditedByUser: Boolean,
    val artistsEditedByUser: Boolean,
    val isArtistCreditAmbiguous: Boolean,
    val metadataStatus: String,
    val hasIncompleteMetadata: Boolean,
    val missingMetadataFields: List<String>
)

@Serializable
data class CatalogueLibrarySummary(
    val totalSongs: Int,
    val availableSongs: Int,
    val unavailableSongs: Int,
    val uniqueArtists: Int,
    val uniqueAlbums: Int,
    val uniqueGenres: Int,
    val uniqueTags: Int,
    val ratedSongs: Int,
    val favoriteSongs: Int,
    val incompleteMetadataCount: Int,
    val totalDurationMs: Long,
    val totalDurationFormatted: String
)

@Serializable
data class CatalogueDocumentPayload(
    val schemaVersion: Int = MusicCatalogueExporter.CATALOGUE_SCHEMA_VERSION,
    val exportType: String = "PERSONAL_MUSIC_LIBRARY_CATALOGUE",
    val appName: String = "Personal Music",
    val exportedAtEpochMs: Long,
    val exportedAtIso: String,
    val unavailableTechnicalFields: List<String> = listOf("discNumber", "bitrateBps", "sampleRateHz"),
    val summary: CatalogueLibrarySummary,
    val songs: List<CatalogueTrackRecord>
)

data class CatalogueExportSummary(
    val format: CatalogueExportFormat,
    val txtSortOrder: CatalogueTxtSortOrder,
    val destinationLabel: String,
    val exportedAtEpochMs: Long,
    val totalSongs: Int,
    val availableSongs: Int,
    val unavailableSongs: Int,
    val uniqueArtists: Int,
    val uniqueAlbums: Int,
    val uniqueGenres: Int,
    val incompleteMetadataCount: Int,
    val bytesWritten: Long,
    val isShared: Boolean = false
)

class MusicCatalogueExporter(
    private val context: Context,
    private val database: AppDatabase
) {
    suspend fun loadCatalogueSnapshot(
        sortOrder: CatalogueTxtSortOrder = CatalogueTxtSortOrder.ARTIST
    ): Pair<List<CatalogueTrackRecord>, CatalogueLibrarySummary> = withContext(Dispatchers.IO) {
        val relations = database.songDao().getAllSongsWithRelationsOnce()
        val crossRefs = database.artistDao().getAllSongArtistCrossRefsOnce()
        val exceptions = database.artistDao().getAllExceptionsOnce()
        val aliases = database.artistDao().getAllAliasesOnce()
        val artists = database.artistDao().getAllArtistsOnce()
        buildCatalogueSnapshot(
            relations = relations,
            crossRefs = crossRefs,
            exceptions = exceptions,
            aliases = aliases,
            allArtists = artists,
            sortOrder = sortOrder
        )
    }

    suspend fun exportToUri(
        uri: Uri,
        format: CatalogueExportFormat,
        txtSortOrder: CatalogueTxtSortOrder = CatalogueTxtSortOrder.ARTIST,
        destinationLabel: String = "Saved to device"
    ): CatalogueExportSummary = withContext(Dispatchers.IO) {
        val (records, librarySummary) = loadCatalogueSnapshot(txtSortOrder)
        val nowMs = System.currentTimeMillis()
        val bytes = renderBytes(
            records = records,
            summary = librarySummary,
            format = format,
            txtSortOrder = txtSortOrder,
            exportedAtMs = nowMs
        )
        val stream = context.contentResolver.openOutputStream(uri, "wt")
            ?: throw IOException("Unable to open destination file for writing.")
        writeAndFlush(stream, bytes)
        CatalogueExportSummary(
            format = format,
            txtSortOrder = txtSortOrder,
            destinationLabel = destinationLabel,
            exportedAtEpochMs = nowMs,
            totalSongs = librarySummary.totalSongs,
            availableSongs = librarySummary.availableSongs,
            unavailableSongs = librarySummary.unavailableSongs,
            uniqueArtists = librarySummary.uniqueArtists,
            uniqueAlbums = librarySummary.uniqueAlbums,
            uniqueGenres = librarySummary.uniqueGenres,
            incompleteMetadataCount = librarySummary.incompleteMetadataCount,
            bytesWritten = bytes.size.toLong(),
            isShared = false
        )
    }

    suspend fun exportToShareCacheFile(
        format: CatalogueExportFormat,
        txtSortOrder: CatalogueTxtSortOrder = CatalogueTxtSortOrder.ARTIST
    ): Pair<File, CatalogueExportSummary> = withContext(Dispatchers.IO) {
        val (records, librarySummary) = loadCatalogueSnapshot(txtSortOrder)
        val nowMs = System.currentTimeMillis()
        val bytes = renderBytes(
            records = records,
            summary = librarySummary,
            format = format,
            txtSortOrder = txtSortOrder,
            exportedAtMs = nowMs
        )
        val exportDir = File(context.cacheDir, SHARE_EXPORT_DIR).apply {
            if (!exists() && !mkdirs()) {
                throw IOException("Unable to create temporary export folder.")
            }
        }
        pruneOldShareFiles(exportDir, nowMs)
        val targetFile = File(exportDir, defaultFileName(format, nowMs))
        try {
            FileOutputStream(targetFile).use { fos ->
                fos.write(bytes)
                fos.flush()
                runCatching { fos.fd.sync() }
            }
            if (!targetFile.exists() || targetFile.length() != bytes.size.toLong()) {
                throw IOException("Export file verification failed after writing.")
            }
        } catch (t: Throwable) {
            runCatching { targetFile.delete() }
            throw t
        }
        val summary = CatalogueExportSummary(
            format = format,
            txtSortOrder = txtSortOrder,
            destinationLabel = targetFile.name,
            exportedAtEpochMs = nowMs,
            totalSongs = librarySummary.totalSongs,
            availableSongs = librarySummary.availableSongs,
            unavailableSongs = librarySummary.unavailableSongs,
            uniqueArtists = librarySummary.uniqueArtists,
            uniqueAlbums = librarySummary.uniqueAlbums,
            uniqueGenres = librarySummary.uniqueGenres,
            incompleteMetadataCount = librarySummary.incompleteMetadataCount,
            bytesWritten = bytes.size.toLong(),
            isShared = true
        )
        targetFile to summary
    }

    private fun pruneOldShareFiles(exportDir: File, nowMs: Long) {
        val maxAgeMs = 24L * 60L * 60L * 1000L
        exportDir.listFiles()?.forEach { file ->
            if (file.isFile && nowMs - file.lastModified() > maxAgeMs) {
                runCatching { file.delete() }
            }
        }
    }

    companion object {
        const val CATALOGUE_SCHEMA_VERSION = 1
        const val SHARE_EXPORT_DIR = "exports"
        private const val UTF8_BOM = "\uFEFF"

        @OptIn(ExperimentalSerializationApi::class)
        private val prettyJson = Json {
            prettyPrint = true
            encodeDefaults = true
            explicitNulls = true
        }

        private val PLACEHOLDER_VALUES = setOf(
            "", "unknown", "unknown artist", "unknown album", "<unknown>", "n/a", "none"
        )

        private val CSV_HEADERS = listOf(
            "song_id",
            "title",
            "original_artist_credit",
            "normalized_artists",
            "album_artist",
            "album",
            "genres",
            "tags",
            "duration_ms",
            "duration_formatted",
            "release_year",
            "track_number",
            "disc_number",
            "rating_out_of_10",
            "is_favorite",
            "date_added_iso",
            "date_added_epoch_ms",
            "file_format",
            "bitrate_bps",
            "sample_rate_hz",
            "file_size_bytes",
            "file_name",
            "folder_path",
            "source_type",
            "local_identifier",
            "is_available",
            "metadata_status",
            "metadata_edited_by_user",
            "genres_edited_by_user",
            "artists_edited_by_user",
            "artist_credit_ambiguous",
            "incomplete_metadata",
            "missing_metadata_fields"
        )

        fun defaultFileName(format: CatalogueExportFormat, nowMs: Long = System.currentTimeMillis()): String {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            return "PersonalMusic_Catalogue_${sdf.format(Date(nowMs))}.${format.extension}"
        }

        fun writeAndFlush(outputStream: OutputStream, bytes: ByteArray) {
            outputStream.use { stream ->
                stream.write(bytes)
                stream.flush()
            }
        }

        fun renderBytes(
            records: List<CatalogueTrackRecord>,
            summary: CatalogueLibrarySummary,
            format: CatalogueExportFormat,
            txtSortOrder: CatalogueTxtSortOrder = CatalogueTxtSortOrder.ARTIST,
            exportedAtMs: Long = System.currentTimeMillis()
        ): ByteArray {
            val content = when (format) {
                CatalogueExportFormat.CSV -> formatCsv(records)
                CatalogueExportFormat.JSON -> formatJson(records, summary, exportedAtMs)
                CatalogueExportFormat.TXT -> formatTxt(records, summary, txtSortOrder, exportedAtMs)
            }
            return content.toByteArray(Charsets.UTF_8)
        }

        fun buildCatalogueSnapshot(
            relations: List<SongWithRelations>,
            crossRefs: List<SongArtistCrossRef>,
            exceptions: List<ArtistExceptionEntity>,
            aliases: List<ArtistAliasEntity> = emptyList(),
            allArtists: List<ArtistEntity> = emptyList(),
            sortOrder: CatalogueTxtSortOrder = CatalogueTxtSortOrder.ARTIST
        ): Pair<List<CatalogueTrackRecord>, CatalogueLibrarySummary> {
            val refsBySong = crossRefs.groupBy { it.songId }
            val protectedSet = exceptions.map { it.normalizedCredit }.toSet()
            val aliasMap = ArtistCreditResolver.buildAliasMap(allArtists, aliases)

            val uniqueArtistKeys = linkedSetOf<String>()
            val uniqueAlbumKeys = linkedSetOf<String>()
            val uniqueGenreKeys = linkedSetOf<String>()
            val uniqueTagKeys = linkedSetOf<String>()

            val records = relations.map { rel ->
                val song = rel.song
                val credits = ArtistCreditResolver.buildOrderedCredits(
                    song = song,
                    artists = rel.artists,
                    crossRefsForSong = refsBySong[song.id].orEmpty(),
                    protectedExceptions = protectedSet,
                    aliasMap = aliasMap
                )
                val normalizedArtistNames = credits
                    .map { it.name.trim() }
                    .filter { it.isNotEmpty() }
                    .distinctBy { sortableKey(it) }

                credits.forEach { credit ->
                    val key = credit.normalizedKey.ifBlank { sortableKey(credit.name) }
                    if (key.isNotBlank() && key !in PLACEHOLDER_VALUES) {
                        uniqueArtistKeys.add(key)
                    }
                }

                val cleanAlbum = song.album.trim().takeIf { it.isNotEmpty() }
                if (cleanAlbum != null && sortableKey(cleanAlbum) !in PLACEHOLDER_VALUES) {
                    uniqueAlbumKeys.add(sortableKey(cleanAlbum))
                }

                val genreNames = rel.genres
                    .map { it.name.trim() }
                    .filter { it.isNotEmpty() }
                    .distinctBy { sortableKey(it) }
                    .sortedBy { sortableKey(it) }
                genreNames.forEach { g ->
                    if (sortableKey(g) !in PLACEHOLDER_VALUES) {
                        uniqueGenreKeys.add(sortableKey(g))
                    }
                }

                val tagNames = rel.tags
                    .map { it.name.trim() }
                    .filter { it.isNotEmpty() }
                    .distinctBy { sortableKey(it) }
                    .sortedBy { sortableKey(it) }
                tagNames.forEach { t -> uniqueTagKeys.add(sortableKey(t)) }

                val cleanAlbumArtist = song.albumArtist.trim().takeIf { it.isNotEmpty() }
                val cleanFormat = song.audioFormat.trim().takeIf { it.isNotEmpty() }
                val cleanFolder = song.folderPath.trim().takeIf { it.isNotEmpty() }
                val releaseYear = song.year.takeIf { it > 0 }
                val trackNumber = song.trackNumber.takeIf { it > 0 }
                val rating = song.rating.takeIf { it in 1..10 }

                val missingFields = buildList {
                    if (song.title.isBlank()) add("title")
                    val rawArtistKey = sortableKey(song.artist)
                    if (normalizedArtistNames.isEmpty() ||
                        (normalizedArtistNames.size == 1 && sortableKey(normalizedArtistNames.first()) in PLACEHOLDER_VALUES) ||
                        (normalizedArtistNames.isEmpty() && rawArtistKey in PLACEHOLDER_VALUES)
                    ) {
                        add("artist")
                    }
                    if (cleanAlbum == null || sortableKey(cleanAlbum) in PLACEHOLDER_VALUES) {
                        add("album")
                    }
                    if (genreNames.isEmpty()) add("genre")
                    if (releaseYear == null) add("releaseYear")
                }

                val hasIncomplete = missingFields.isNotEmpty()
                val statusLabel = buildList {
                    if (song.metadataEditedByUser || song.genresEditedByUser || song.artistsEditedByUser) {
                        add("User-edited")
                    } else {
                        add("Indexed")
                    }
                    if (hasIncomplete) add("Incomplete")
                    if (!song.isAvailable) add("Unavailable")
                }.joinToString(" · ")

                CatalogueTrackRecord(
                    songId = song.id,
                    title = song.title,
                    originalArtistCredit = song.artist,
                    normalizedArtists = normalizedArtistNames,
                    artistCredits = credits.map {
                        CatalogueArtistCredit(
                            name = it.name,
                            role = it.role.name,
                            isPrimary = it.isPrimary
                        )
                    },
                    albumArtist = cleanAlbumArtist,
                    album = cleanAlbum,
                    genres = genreNames,
                    tags = tagNames,
                    durationMs = song.durationMs.coerceAtLeast(0L),
                    durationFormatted = FormatUtils.formatDuration(song.durationMs.coerceAtLeast(0L)),
                    releaseYear = releaseYear,
                    trackNumber = trackNumber,
                    discNumber = null,
                    ratingOutOf10 = rating,
                    isFavorite = song.isFavorite,
                    dateAddedEpochMs = song.dateAdded,
                    dateAddedIso = formatIsoUtc(song.dateAdded),
                    fileFormat = cleanFormat,
                    bitrateBps = null,
                    sampleRateHz = null,
                    fileSizeBytes = song.fileSizeBytes.coerceAtLeast(0L),
                    fileName = song.fileName,
                    folderPath = cleanFolder,
                    sourceType = song.sourceType,
                    localIdentifier = song.audioUri,
                    isAvailable = song.isAvailable,
                    metadataEditedByUser = song.metadataEditedByUser,
                    genresEditedByUser = song.genresEditedByUser,
                    artistsEditedByUser = song.artistsEditedByUser,
                    isArtistCreditAmbiguous = song.isArtistCreditAmbiguous,
                    metadataStatus = statusLabel,
                    hasIncompleteMetadata = hasIncomplete,
                    missingMetadataFields = missingFields
                )
            }

            val sortedRecords = when (sortOrder) {
                CatalogueTxtSortOrder.ARTIST -> records.sortedWith(
                    compareBy<CatalogueTrackRecord>(
                        { sortableKey(primarySortArtist(it)) },
                        { sortableKey(it.album.orEmpty()) },
                        { it.trackNumber ?: Int.MAX_VALUE },
                        { sortableKey(it.title) },
                        { it.songId }
                    )
                )
                CatalogueTxtSortOrder.TITLE -> records.sortedWith(
                    compareBy<CatalogueTrackRecord>(
                        { sortableKey(it.title) },
                        { sortableKey(primarySortArtist(it)) },
                        { it.songId }
                    )
                )
            }

            val totalDurationMs = sortedRecords.sumOf { it.durationMs }
            val availableCount = sortedRecords.count { it.isAvailable }
            val summary = CatalogueLibrarySummary(
                totalSongs = sortedRecords.size,
                availableSongs = availableCount,
                unavailableSongs = sortedRecords.size - availableCount,
                uniqueArtists = uniqueArtistKeys.size,
                uniqueAlbums = uniqueAlbumKeys.size,
                uniqueGenres = uniqueGenreKeys.size,
                uniqueTags = uniqueTagKeys.size,
                ratedSongs = sortedRecords.count { it.ratingOutOf10 != null },
                favoriteSongs = sortedRecords.count { it.isFavorite },
                incompleteMetadataCount = sortedRecords.count { it.hasIncompleteMetadata },
                totalDurationMs = totalDurationMs,
                totalDurationFormatted = FormatUtils.formatListeningTime(totalDurationMs)
            )
            return sortedRecords to summary
        }

        fun formatCsv(records: List<CatalogueTrackRecord>): String {
            val sb = StringBuilder(records.size * 180 + 512)
            sb.append(UTF8_BOM)
            sb.append(CSV_HEADERS.joinToString(",") { escapeCsvField(it) })
            sb.append("\r\n")
            records.forEach { rec ->
                val fields = listOf(
                    rec.songId.toString(),
                    rec.title,
                    rec.originalArtistCredit,
                    rec.normalizedArtists.joinToString("; "),
                    rec.albumArtist.orEmpty(),
                    rec.album.orEmpty(),
                    rec.genres.joinToString("; "),
                    rec.tags.joinToString("; "),
                    rec.durationMs.toString(),
                    rec.durationFormatted,
                    rec.releaseYear?.toString().orEmpty(),
                    rec.trackNumber?.toString().orEmpty(),
                    rec.discNumber?.toString().orEmpty(),
                    rec.ratingOutOf10?.toString().orEmpty(),
                    rec.isFavorite.toString(),
                    rec.dateAddedIso,
                    rec.dateAddedEpochMs.toString(),
                    rec.fileFormat.orEmpty(),
                    rec.bitrateBps?.toString().orEmpty(),
                    rec.sampleRateHz?.toString().orEmpty(),
                    rec.fileSizeBytes.toString(),
                    rec.fileName,
                    rec.folderPath.orEmpty(),
                    rec.sourceType,
                    rec.localIdentifier,
                    rec.isAvailable.toString(),
                    rec.metadataStatus,
                    rec.metadataEditedByUser.toString(),
                    rec.genresEditedByUser.toString(),
                    rec.artistsEditedByUser.toString(),
                    rec.isArtistCreditAmbiguous.toString(),
                    rec.hasIncompleteMetadata.toString(),
                    rec.missingMetadataFields.joinToString("; ")
                )
                sb.append(fields.joinToString(",") { escapeCsvField(it) })
                sb.append("\r\n")
            }
            return sb.toString()
        }

        fun escapeCsvField(value: String): String {
            val needsQuotes = value.any { ch ->
                ch == ',' || ch == '"' || ch == '\n' || ch == '\r'
            }
            if (!needsQuotes) return value
            return "\"" + value.replace("\"", "\"\"") + "\""
        }

        fun formatJson(
            records: List<CatalogueTrackRecord>,
            summary: CatalogueLibrarySummary,
            exportedAtMs: Long = System.currentTimeMillis()
        ): String {
            val payload = CatalogueDocumentPayload(
                schemaVersion = CATALOGUE_SCHEMA_VERSION,
                exportedAtEpochMs = exportedAtMs,
                exportedAtIso = formatIsoUtc(exportedAtMs),
                summary = summary,
                songs = records
            )
            return prettyJson.encodeToString(payload)
        }

        fun formatTxt(
            records: List<CatalogueTrackRecord>,
            summary: CatalogueLibrarySummary,
            sortOrder: CatalogueTxtSortOrder = CatalogueTxtSortOrder.ARTIST,
            exportedAtMs: Long = System.currentTimeMillis()
        ): String {
            val sb = StringBuilder(records.size * 120 + 512)
            sb.appendLine("PERSONAL MUSIC — LIBRARY CATALOGUE")
            sb.appendLine("Exported: ${formatIsoUtc(exportedAtMs)}")
            sb.appendLine("Order: ${sortOrder.label}")
            sb.appendLine(
                "Summary: ${summary.totalSongs} songs " +
                    "(${summary.availableSongs} available, ${summary.unavailableSongs} unavailable) · " +
                    "${summary.uniqueArtists} artists · ${summary.uniqueAlbums} albums · " +
                    "${summary.uniqueGenres} genres · ${summary.incompleteMetadataCount} incomplete · " +
                    "Total length ${summary.totalDurationFormatted}"
            )
            sb.appendLine("Note: Disc number, bitrate, and sample rate are not indexed locally.")
            sb.appendLine("=".repeat(64))

            if (records.isEmpty()) {
                sb.appendLine()
                sb.appendLine("No songs are currently indexed in the local library.")
                return sb.toString()
            }

            when (sortOrder) {
                CatalogueTxtSortOrder.ARTIST -> {
                    val ordered = records.sortedWith(
                        compareBy<CatalogueTrackRecord>(
                            { sortableKey(primarySortArtist(it)) },
                            { sortableKey(it.album.orEmpty()) },
                            { it.trackNumber ?: Int.MAX_VALUE },
                            { sortableKey(it.title) },
                            { it.songId }
                        )
                    )
                    val grouped = ordered.groupBy { displayArtistHeading(it) }
                    grouped.forEach { (artistHeading, tracks) ->
                        sb.appendLine()
                        sb.appendLine("## $artistHeading (${tracks.size})")
                        tracks.forEach { rec ->
                            sb.appendLine(formatTxtTrackLine(rec))
                        }
                    }
                }
                CatalogueTxtSortOrder.TITLE -> {
                    val ordered = records.sortedWith(
                        compareBy<CatalogueTrackRecord>(
                            { sortableKey(it.title) },
                            { sortableKey(primarySortArtist(it)) },
                            { it.songId }
                        )
                    )
                    sb.appendLine()
                    ordered.forEach { rec ->
                        sb.appendLine(formatTxtTrackLine(rec))
                    }
                }
            }
            return sb.toString()
        }

        private fun formatTxtTrackLine(rec: CatalogueTrackRecord): String {
            val titleText = rec.title.ifBlank { "(Untitled)" }
            val artistDisplay = when {
                rec.normalizedArtists.size > 1 ->
                    "${rec.normalizedArtists.joinToString(", ")} [credit: ${rec.originalArtistCredit}]"
                rec.normalizedArtists.size == 1 -> rec.normalizedArtists.first()
                rec.originalArtistCredit.isNotBlank() -> rec.originalArtistCredit
                else -> "(Missing artist)"
            }
            val details = buildList {
                rec.album?.let { add("Album: $it") }
                if (rec.genres.isNotEmpty()) add("Genre: ${rec.genres.joinToString(", ")}")
                rec.releaseYear?.let { add("Year: $it") }
                add("Duration: ${rec.durationFormatted}")
                rec.ratingOutOf10?.let { add("Rating: $it/10") }
                if (rec.isFavorite) add("Favorite")
                if (rec.tags.isNotEmpty()) add("Tags: ${rec.tags.joinToString(" ") { "#$it" }}")
                if (!rec.isAvailable) add("Unavailable")
            }
            return "- $titleText — $artistDisplay | ${details.joinToString(" | ")}"
        }

        private fun primarySortArtist(rec: CatalogueTrackRecord): String {
            return rec.normalizedArtists.firstOrNull()?.takeIf { it.isNotBlank() }
                ?: rec.originalArtistCredit.trim()
        }

        private fun displayArtistHeading(rec: CatalogueTrackRecord): String {
            val primary = primarySortArtist(rec)
            return if (primary.isBlank()) "(Missing Artist)" else primary
        }

        private fun sortableKey(value: String): String {
            if (value.isBlank()) return ""
            val normalized = Normalizer.normalize(value.trim(), Normalizer.Form.NFKD)
            return normalized
                .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
                .lowercase(Locale.ROOT)
        }

        private fun formatIsoUtc(epochMs: Long): String {
            if (epochMs <= 0L) return ""
            val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
            sdf.timeZone = TimeZone.getTimeZone("UTC")
            return sdf.format(Date(epochMs))
        }
    }
}
