package com.example.data.lyrics

import java.util.Locale

data class LyricLine(
    val timeMs: Long?,
    val text: String
)

data class ParsedLyrics(
    val lines: List<LyricLine>,
    val isSynchronized: Boolean,
    val lrcOffsetMs: Long = 0L,
    val rawText: String = ""
)

object LyricsParser {

    private val timestampRegex = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val offsetRegex = Regex("""^\[offset:([+-]?\d+)]$""", RegexOption.IGNORE_CASE)
    private val metaTagRegex = Regex("""^\[(ar|ti|al|au|by|re|ve|length|la):.*]$""", RegexOption.IGNORE_CASE)

    fun parse(rawContent: String, forcePlain: Boolean = false): ParsedLyrics {
        val normalized = rawContent.replace("\r\n", "\n").replace("\r", "\n").trim()
        if (normalized.isEmpty()) {
            return ParsedLyrics(lines = emptyList(), isSynchronized = false, rawText = "")
        }

        if (forcePlain) {
            val plainLines = normalized.lines().map { LyricLine(timeMs = null, text = it) }
            return ParsedLyrics(lines = plainLines, isSynchronized = false, rawText = normalized)
        }

        var lrcOffsetMs = 0L
        val timedEntries = mutableListOf<LyricLine>()
        val plainBuffer = mutableListOf<LyricLine>()

        normalized.lines().forEach { rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) {
                plainBuffer.add(LyricLine(timeMs = null, text = ""))
                return@forEach
            }

            offsetRegex.matchEntire(trimmed)?.let { match ->
                lrcOffsetMs = match.groupValues[1].toLongOrNull() ?: 0L
                return@forEach
            }
            if (metaTagRegex.matches(trimmed)) {
                return@forEach
            }

            val matches = timestampRegex.findAll(trimmed).toList()
            if (matches.isNotEmpty()) {
                val lyricBody = timestampRegex.replace(trimmed, "").trim()
                matches.forEach { m ->
                    val minutes = m.groupValues[1].toLongOrNull() ?: 0L
                    val seconds = m.groupValues[2].toLongOrNull() ?: 0L
                    val fracStr = m.groupValues[3]
                    val millis = when (fracStr.length) {
                        0 -> 0L
                        1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                        2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                        else -> (fracStr.take(3).toLongOrNull() ?: 0L)
                    }
                    val totalMs = (minutes * 60_000L) + (seconds * 1_000L) + millis
                    timedEntries.add(LyricLine(timeMs = totalMs, text = lyricBody))
                }
            } else {
                plainBuffer.add(LyricLine(timeMs = null, text = trimmed))
            }
        }

        return if (timedEntries.isNotEmpty()) {
            val sorted = timedEntries.sortedBy { it.timeMs ?: 0L }
            ParsedLyrics(
                lines = sorted,
                isSynchronized = true,
                lrcOffsetMs = lrcOffsetMs,
                rawText = normalized
            )
        } else {
            ParsedLyrics(
                lines = plainBuffer,
                isSynchronized = false,
                lrcOffsetMs = 0L,
                rawText = normalized
            )
        }
    }

    fun findActiveLineIndex(
        lines: List<LyricLine>,
        positionMs: Long,
        offsetMs: Long = 0L
    ): Int {
        if (lines.isEmpty()) return -1
        var active = -1
        for (i in lines.indices) {
            val t = lines[i].timeMs ?: continue
            if (t + offsetMs <= positionMs) {
                active = i
            } else {
                break
            }
        }
        return active
    }

    fun formatTimestamp(timeMs: Long): String {
        val safe = timeMs.coerceAtLeast(0L)
        val minutes = safe / 60_000L
        val seconds = (safe % 60_000L) / 1_000L
        val centis = (safe % 1_000L) / 10L
        return String.format(Locale.US, "[%02d:%02d.%02d]", minutes, seconds, centis)
    }

    fun toLrcString(lines: List<LyricLine>): String {
        return lines.joinToString("\n") { line ->
            val t = line.timeMs
            if (t != null) "${formatTimestamp(t)} ${line.text}".trimEnd()
            else line.text
        }
    }

    fun toPlainText(lines: List<LyricLine>): String =
        lines.joinToString("\n") { it.text }

    fun shiftAllTimestamps(lines: List<LyricLine>, deltaMs: Long): List<LyricLine> {
        return lines.map { line ->
            val t = line.timeMs
            if (t != null) line.copy(timeMs = (t + deltaMs).coerceAtLeast(0L)) else line
        }
    }
}
