package com.example.data.metadata

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import com.example.genres.GenreNormalizer
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlin.math.roundToInt

data class ExtractedAudioMetadata(
    val fileName: String,
    val title: String,
    val artist: String,
    val albumArtist: String,
    val album: String,
    val trackNumber: Int,
    val durationMs: Long,
    val genres: List<String>,
    val year: Int,
    val artworkPath: String?,
    val fileSizeBytes: Long,
    val audioFormat: String,
    val contentHash: String? = null
)

class AudioMetadataReader(private val context: Context) {

    private val artworkCacheDir: File by lazy {
        File(context.filesDir, "artwork_cache").apply { if (!exists()) mkdirs() }
    }

    fun extractMetadata(
        uri: Uri,
        fallbackTitle: String? = null,
        fallbackArtist: String? = null,
        fallbackAlbum: String? = null,
        fallbackDurationMs: Long = 0L,
        fallbackSizeBytes: Long = 0L,
        fallbackMimeType: String? = null,
        computeHash: Boolean = true
    ): ExtractedAudioMetadata {
        var displayName = fallbackTitle ?: "Unknown Track"
        var sizeBytes = fallbackSizeBytes

        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                    if (sizeIdx >= 0 && sizeBytes <= 0L) sizeBytes = cursor.getLong(sizeIdx)
                }
            }
        }

        val retriever = MediaMetadataRetriever()
        var title: String? = null
        var artist: String? = null
        var albumArtist: String? = null
        var album: String? = null
        var trackStr: String? = null
        var durationStr: String? = null
        var genre: String? = null
        var yearStr: String? = null
        var mimeType: String? = fallbackMimeType
        var embeddedArt: ByteArray? = null

        try {
            retriever.setDataSource(context, uri)
            title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
            albumArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
            album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
            trackStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)
            durationStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            genre = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)
            yearStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR)
            if (mimeType.isNullOrBlank()) {
                mimeType = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
            }
            embeddedArt = retriever.embeddedPicture
        } catch (_: Exception) {
            // Gracefully handle unreadable or partial metadata
        } finally {
            runCatching { retriever.release() }
        }

        val cleanFileName = displayName
        val baseTitle = cleanFileName.substringBeforeLast('.').ifBlank { "Unknown Track" }
        val resolvedTitle = title?.trim()?.takeIf { it.isNotEmpty() }
            ?: fallbackTitle?.trim()?.takeIf { it.isNotEmpty() }
            ?: baseTitle
        val resolvedArtist = artist?.trim()?.takeIf { it.isNotEmpty() && it != "<unknown>" }
            ?: fallbackArtist?.trim()?.takeIf { it.isNotEmpty() && it != "<unknown>" }
            ?: "Unknown Artist"
        val resolvedAlbumArtist = albumArtist?.trim()?.takeIf { it.isNotEmpty() && it != "<unknown>" }
            ?: resolvedArtist
        val resolvedAlbum = album?.trim()?.takeIf { it.isNotEmpty() && it != "<unknown>" }
            ?: fallbackAlbum?.trim()?.takeIf { it.isNotEmpty() && it != "<unknown>" }
            ?: "Unknown Album"
        val resolvedTrack = trackStr?.substringBefore("/")?.trim()?.toIntOrNull() ?: 0
        val resolvedDuration = durationStr?.toLongOrNull()?.coerceAtLeast(0L) ?: fallbackDurationMs
        // Zero genres by default — parse multi-value genre metadata cleanly without guessing or placeholders
        val resolvedGenres = GenreNormalizer.parseEmbeddedGenres(genre)
        val resolvedYear = yearStr?.trim()?.take(4)?.toIntOrNull() ?: 0
        val resolvedFormat = inferFormat(cleanFileName, mimeType)

        val cachedArtworkPath = embeddedArt?.let { bytes ->
            cacheArtworkBytes(uri.toString(), bytes)
        }
        val hash = if (computeHash) computeContentHash(uri) else null

        return ExtractedAudioMetadata(
            fileName = cleanFileName,
            title = resolvedTitle,
            artist = resolvedArtist,
            albumArtist = resolvedAlbumArtist,
            album = resolvedAlbum,
            trackNumber = resolvedTrack,
            durationMs = resolvedDuration,
            genres = resolvedGenres,
            year = resolvedYear,
            artworkPath = cachedArtworkPath,
            fileSizeBytes = sizeBytes,
            audioFormat = resolvedFormat,
            contentHash = hash
        )
    }

    fun computeContentHash(uri: Uri): String? {
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            context.contentResolver.openInputStream(uri)?.use { raw ->
                BufferedInputStream(raw, 65536).use { input ->
                    val buffer = ByteArray(65536)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        digest.update(buffer, 0, read)
                    }
                }
            } ?: return null
            digest.digest().joinToString("") { "%02x".format(it) }
        } catch (_: Exception) {
            null
        }
    }

    private fun cacheArtworkBytes(uriKey: String, bytes: ByteArray): String? {
        return try {
            val hash = MessageDigest.getInstance("SHA-256")
                .digest(uriKey.toByteArray())
                .joinToString("") { "%02x".format(it) }
                .take(24)
            val file = File(artworkCacheDir, "art_$hash.jpg")
            if (!file.exists() || file.length() == 0L) {
                val optimizedBytes = downscaleArtworkBytes(bytes, maxDimensionPx = MAX_ARTWORK_DIM_PX)
                FileOutputStream(file).use { out ->
                    out.write(optimizedBytes)
                }
            }
            file.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        const val MAX_ARTWORK_DIM_PX = 720
        private const val MAX_DIRECT_PASS_BYTES = 240 * 1024

        fun downscaleArtworkBytes(
            bytes: ByteArray,
            maxDimensionPx: Int = MAX_ARTWORK_DIM_PX,
            jpegQuality: Int = 86
        ): ByteArray {
            if (bytes.isEmpty()) return bytes
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val srcW = bounds.outWidth
            val srcH = bounds.outHeight
            if (srcW <= 0 || srcH <= 0) return bytes

            if (srcW <= maxDimensionPx && srcH <= maxDimensionPx && bytes.size <= MAX_DIRECT_PASS_BYTES) {
                return bytes
            }

            var inSampleSize = 1
            while ((srcW / (inSampleSize * 2)) >= maxDimensionPx &&
                (srcH / (inSampleSize * 2)) >= maxDimensionPx
            ) {
                inSampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return bytes
            var finalBitmap = decoded
            return try {
                val maxSide = maxOf(decoded.width, decoded.height)
                if (maxSide > maxDimensionPx) {
                    val scale = maxDimensionPx.toFloat() / maxSide.toFloat()
                    val targetW = (decoded.width * scale).roundToInt().coerceAtLeast(1)
                    val targetH = (decoded.height * scale).roundToInt().coerceAtLeast(1)
                    finalBitmap = Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
                }
                val output = ByteArrayOutputStream()
                finalBitmap.compress(Bitmap.CompressFormat.JPEG, jpegQuality, output)
                output.toByteArray().takeIf { it.isNotEmpty() } ?: bytes
            } finally {
                if (finalBitmap !== decoded && !finalBitmap.isRecycled) {
                    finalBitmap.recycle()
                }
                if (!decoded.isRecycled) {
                    decoded.recycle()
                }
            }
        }
    }

    private fun inferFormat(fileName: String, mimeType: String?): String {
        val ext = fileName.substringAfterLast('.', "").uppercase()
        if (ext.isNotBlank() && ext.length <= 5) return ext
        return when {
            mimeType?.contains("mpeg", true) == true -> "MP3"
            mimeType?.contains("flac", true) == true -> "FLAC"
            mimeType?.contains("mp4", true) == true || mimeType?.contains("aac", true) == true -> "M4A"
            mimeType?.contains("ogg", true) == true -> "OGG"
            mimeType?.contains("wav", true) == true -> "WAV"
            mimeType?.contains("opus", true) == true -> "OPUS"
            else -> "AUDIO"
        }
    }
}
