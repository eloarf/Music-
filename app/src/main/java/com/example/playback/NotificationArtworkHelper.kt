package com.example.playback

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.roundToInt

/**
 * Bounded, off-main-thread artwork byte loader & scaler for Media3 MediaMetadata.artworkData.
 * Keeps Binder IPC payloads compact (<= 512px, <= 140 KB JPEG) for Samsung One UI 9 Now Bar,
 * lock screen media widgets, and notification shade rendering without ever altering audio files.
 */
object NotificationArtworkHelper {

    const val MAX_NOTIFICATION_ARTWORK_PX = 512
    const val MAX_NOTIFICATION_ARTWORK_BYTES = 140 * 1024

    private val memoryCache = object : LruCache<String, ByteArray>(24) {}

    fun getCached(artworkPath: String?): ByteArray? {
        if (artworkPath.isNullOrBlank()) return null
        return synchronized(memoryCache) { memoryCache.get(artworkPath) }
    }

    suspend fun loadNotificationArtworkBytes(
        context: Context,
        artworkPath: String?
    ): ByteArray? {
        if (artworkPath.isNullOrBlank()) return null
        getCached(artworkPath)?.let { return it }

        return withContext(Dispatchers.IO) {
            getCached(artworkPath)?.let { return@withContext it }
            val rawBytes = readRawBytes(context, artworkPath) ?: return@withContext null
            val scaled = scaleToNotificationBytes(rawBytes) ?: return@withContext null
            synchronized(memoryCache) {
                memoryCache.put(artworkPath, scaled)
            }
            scaled
        }
    }

    fun clearCache() {
        synchronized(memoryCache) {
            memoryCache.evictAll()
        }
    }

    private fun readRawBytes(context: Context, artworkPath: String): ByteArray? {
        return runCatching {
            if (artworkPath.startsWith("content://")) {
                context.contentResolver.openInputStream(Uri.parse(artworkPath))?.use { it.readBytes() }
            } else {
                val file = File(artworkPath)
                if (file.exists() && file.canRead() && file.length() > 0L) file.readBytes() else null
            }
        }.getOrNull()
    }

    fun scaleToNotificationBytes(
        bytes: ByteArray,
        maxDimensionPx: Int = MAX_NOTIFICATION_ARTWORK_PX,
        maxBytes: Int = MAX_NOTIFICATION_ARTWORK_BYTES
    ): ByteArray? {
        if (bytes.isEmpty()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val srcW = bounds.outWidth
        val srcH = bounds.outHeight
        if (srcW <= 0 || srcH <= 0) return null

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
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return null

        var scaled = decoded
        var downsized: Bitmap? = null
        return try {
            val maxSide = maxOf(decoded.width, decoded.height)
            if (maxSide > maxDimensionPx) {
                val ratio = maxDimensionPx.toFloat() / maxSide.toFloat()
                val targetW = (decoded.width * ratio).roundToInt().coerceAtLeast(1)
                val targetH = (decoded.height * ratio).roundToInt().coerceAtLeast(1)
                scaled = Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
            }

            var encoded = compressJpeg(scaled, 82)
            if (encoded.size > maxBytes) {
                encoded = compressJpeg(scaled, 68)
            }
            if (encoded.size > maxBytes) {
                val fallbackMax = (maxDimensionPx * 3) / 4
                val ratio = fallbackMax.toFloat() / maxOf(scaled.width, scaled.height).coerceAtLeast(1)
                val targetW = (scaled.width * ratio).roundToInt().coerceAtLeast(1)
                val targetH = (scaled.height * ratio).roundToInt().coerceAtLeast(1)
                downsized = Bitmap.createScaledBitmap(scaled, targetW, targetH, true)
                encoded = compressJpeg(downsized, 70)
            }
            encoded.takeIf { it.isNotEmpty() }
        } finally {
            if (downsized != null && downsized !== scaled && !downsized.isRecycled) {
                downsized.recycle()
            }
            if (scaled !== decoded && !scaled.isRecycled) {
                scaled.recycle()
            }
            if (!decoded.isRecycled) {
                decoded.recycle()
            }
        }
    }

    private fun compressJpeg(bitmap: Bitmap, quality: Int): ByteArray {
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
        return out.toByteArray()
    }
}
