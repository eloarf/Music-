package com.example.ui.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Immutable
data class ArtworkPaletteColors(
    val topScrim: Color,
    val bottomScrim: Color,
    val accentColor: Color
)

object ArtworkPaletteHelper {
    private val cache = LruCache<String, ArtworkPaletteColors>(64)

    suspend fun extractPalette(context: Context, artworkPath: String?): ArtworkPaletteColors? {
        val path = artworkPath?.takeIf { it.isNotBlank() } ?: return null
        cache.get(path)?.let { return it }

        val computed = withContext(Dispatchers.IO) {
            val tinyBitmap = decodeTinyBitmap(context, path) ?: return@withContext null
            try {
                analyzeBitmap(tinyBitmap)
            } finally {
                if (!tinyBitmap.isRecycled) {
                    tinyBitmap.recycle()
                }
            }
        }
        if (computed != null) {
            cache.put(path, computed)
        }
        return computed
    }

    private fun decodeTinyBitmap(context: Context, path: String): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            if (path.startsWith("content://")) {
                val uri = Uri.parse(path)
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                }
            } else {
                val file = File(path)
                if (!file.exists()) return null
                BitmapFactory.decodeFile(file.absolutePath, bounds)
            }

            val maxDim = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
            var sampleSize = 1
            while ((maxDim / (sampleSize * 2)) >= 32) {
                sampleSize *= 2
            }

            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = if (path.startsWith("content://")) {
                val uri = Uri.parse(path)
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, opts)
                }
            } else {
                BitmapFactory.decodeFile(path, opts)
            } ?: return null

            if (decoded.width <= 24 && decoded.height <= 24) {
                decoded
            } else {
                val scaled = Bitmap.createScaledBitmap(decoded, 24, 24, true)
                if (scaled !== decoded && !decoded.isRecycled) {
                    decoded.recycle()
                }
                scaled
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun analyzeBitmap(bitmap: Bitmap): ArtworkPaletteColors {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var weightedCount = 0L

        var bestVibrant = pixels.firstOrNull() ?: 0xFF334155.toInt()
        var bestScore = -1f

        for (px in pixels) {
            val a = (px ushr 24) and 0xFF
            if (a < 128) continue
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF

            val maxC = maxOf(r, maxOf(g, b))
            val minC = minOf(r, minOf(g, b))
            val sat = if (maxC == 0) 0f else (maxC - minC).toFloat() / maxC.toFloat()
            val lum = (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f

            val weight = if (lum in 0.08f..0.90f) (1 + (sat * 3f).toInt()) else 1
            rSum += r.toLong() * weight
            gSum += g.toLong() * weight
            bSum += b.toLong() * weight
            weightedCount += weight

            val vibrancyScore = sat * 2.2f + (1f - kotlin.math.abs(lum - 0.52f))
            if (vibrancyScore > bestScore && lum in 0.14f..0.85f) {
                bestScore = vibrancyScore
                bestVibrant = px
            }
        }

        val avgColor = if (weightedCount > 0L) {
            Color(
                red = (rSum / weightedCount).toInt().coerceIn(0, 255),
                green = (gSum / weightedCount).toInt().coerceIn(0, 255),
                blue = (bSum / weightedCount).toInt().coerceIn(0, 255)
            )
        } else {
            Color(0xFF181C26)
        }

        val deepAnchor = Color(0xFF0A0C12)
        // Clamp brightness strongly into a dark WCAG-safe backdrop range so light controls stay >=4.5:1 legible
        val avgLum = avgColor.luminance()
        val topFraction = if (avgLum > 0.45f) 0.74f else 0.58f
        val topScrim = lerp(avgColor, deepAnchor, topFraction).copy(alpha = 0.72f)
        val bottomScrim = lerp(avgColor, deepAnchor, 0.84f).copy(alpha = 0.90f)

        val rawAccent = Color(bestVibrant)
        val brightAccent = if (rawAccent.luminance() < 0.35f) {
            lerp(rawAccent, Color(0xFFE2E8F0), 0.48f)
        } else {
            rawAccent
        }

        return ArtworkPaletteColors(
            topScrim = topScrim,
            bottomScrim = bottomScrim,
            accentColor = brightAccent
        )
    }
}
