package com.example.data.lyrics

import android.content.Context
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.Charset

data class EmbeddedLyricsResult(
    val text: String,
    val isSynchronized: Boolean
)

/**
 * Pure-Kotlin offline embedded lyrics extractor supporting:
 * - ID3v2.3 / ID3v2.4 SYLT (synchronized) and USLT (unsynchronized / embedded LRC)
 * - FLAC / OGG VorbisComment LYRICS / UNSYNCEDLYRICS / SYNCEDLYRICS
 * - MP4 / M4A ©lyr atom
 */
object EmbeddedLyricsReader {

    private const val MAX_HEADER_BYTES = 16 * 1024 * 1024 // 16 MB safety cap

    fun readEmbeddedLyrics(context: Context, uri: Uri): EmbeddedLyricsResult? {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                readFromStream(stream)
            }
        }.getOrNull()
    }

    fun readFromStream(stream: InputStream): EmbeddedLyricsResult? {
        val header = ByteArray(16)
        val headerRead = readFullyUpTo(stream, header, 16)
        if (headerRead < 4) return null

        // 1. Check ID3v2 ("ID3")
        if (header[0] == 'I'.code.toByte() && header[1] == 'D'.code.toByte() && header[2] == '3'.code.toByte()) {
            return readId3v2Lyrics(header, headerRead, stream)
        }

        // 2. Check FLAC ("fLaC")
        if (header[0] == 'f'.code.toByte() && header[1] == 'L'.code.toByte() && header[2] == 'a'.code.toByte() && header[3] == 'C'.code.toByte()) {
            return readFlacVorbisLyrics(header, headerRead, stream)
        }

        // 3. Check Ogg ("OggS")
        if (header[0] == 'O'.code.toByte() && header[1] == 'g'.code.toByte() && header[2] == 'g'.code.toByte() && header[3] == 'S'.code.toByte()) {
            return readOggVorbisLyrics(header, headerRead, stream)
        }

        // 4. Check MP4 / M4A ("ftyp" at offset 4)
        if (headerRead >= 8 &&
            header[4] == 'f'.code.toByte() && header[5] == 't'.code.toByte() &&
            header[6] == 'y'.code.toByte() && header[7] == 'p'.code.toByte()
        ) {
            return readMp4Lyrics(header, headerRead, stream)
        }

        return null
    }

    fun parseId3v2TagBytes(tagBytes: ByteArray): EmbeddedLyricsResult? {
        if (tagBytes.size < 10) return null
        val majorVersion = tagBytes[3].toInt() and 0xFF
        val flags = tagBytes[5].toInt() and 0xFF
        val tagSize = synchsafeToInt(tagBytes, 6).coerceAtMost(tagBytes.size - 10)
        var offset = 10

        // Skip extended header if present (bit 6 = 0x40)
        if ((flags and 0x40) != 0 && offset + 4 <= 10 + tagSize) {
            val extSize = if (majorVersion >= 4) synchsafeToInt(tagBytes, offset) else bigEndianToInt(tagBytes, offset)
            offset += extSize.coerceAtLeast(4)
        }

        var foundSynced: EmbeddedLyricsResult? = null
        var foundPlain: EmbeddedLyricsResult? = null

        val limit = 10 + tagSize
        if (majorVersion == 2) {
            // ID3v2.2 6-byte frame headers (3 char ID + 3 byte size)
            while (offset + 6 <= limit) {
                val frameId = String(tagBytes, offset, 3, Charsets.ISO_8859_1)
                if (frameId.all { it == '\u0000' }) break
                val frameSize = ((tagBytes[offset + 3].toInt() and 0xFF) shl 16) or
                    ((tagBytes[offset + 4].toInt() and 0xFF) shl 8) or
                    (tagBytes[offset + 5].toInt() and 0xFF)
                offset += 6
                if (frameSize <= 0 || offset + frameSize > limit) break
                val payload = tagBytes.copyOfRange(offset, offset + frameSize)
                if (frameId == "SLT" && foundSynced == null) {
                    parseSyltPayload(payload)?.let { foundSynced = it }
                } else if (frameId == "ULT" && foundPlain == null) {
                    parseUsltPayload(payload)?.let { res ->
                        if (res.isSynchronized && foundSynced == null) foundSynced = res else foundPlain = res
                    }
                }
                offset += frameSize
            }
        } else {
            // ID3v2.3 or ID3v2.4 10-byte frame headers
            while (offset + 10 <= limit) {
                val frameId = String(tagBytes, offset, 4, Charsets.ISO_8859_1)
                if (frameId.all { it == '\u0000' }) break
                val frameSize = if (majorVersion >= 4) {
                    synchsafeToInt(tagBytes, offset + 4)
                } else {
                    bigEndianToInt(tagBytes, offset + 4)
                }
                val frameFlags = ((tagBytes[offset + 8].toInt() and 0xFF) shl 8) or
                    (tagBytes[offset + 9].toInt() and 0xFF)
                offset += 10
                if (frameSize <= 0 || offset + frameSize > limit) break
                var payload = tagBytes.copyOfRange(offset, offset + frameSize)
                // Handle ID3v2.4 unsynchronisation flag (0x0002) if present
                if (majorVersion >= 4 && (frameFlags and 0x0002) != 0) {
                    payload = removeUnsynchronisation(payload)
                }
                when (frameId) {
                    "SYLT" -> if (foundSynced == null) parseSyltPayload(payload)?.let { foundSynced = it }
                    "USLT" -> {
                        parseUsltPayload(payload)?.let { res ->
                            if (res.isSynchronized && foundSynced == null) {
                                foundSynced = res
                            } else if (foundPlain == null) {
                                foundPlain = res
                            }
                        }
                    }
                }
                offset += frameSize
            }
        }

        return foundSynced ?: foundPlain
    }

    private fun readId3v2Lyrics(header: ByteArray, headerRead: Int, stream: InputStream): EmbeddedLyricsResult? {
        if (headerRead < 10) return null
        val tagSize = synchsafeToInt(header, 6).coerceIn(0, MAX_HEADER_BYTES)
        val fullTag = ByteArray(10 + tagSize)
        val initialCopy = headerRead.coerceAtMost(fullTag.size)
        System.arraycopy(header, 0, fullTag, 0, initialCopy)
        val remaining = fullTag.size - initialCopy
        if (remaining > 0) {
            val readExtra = readFully(stream, fullTag, initialCopy, remaining)
            if (readExtra <= 0 && initialCopy < 10) return null
        }
        return parseId3v2TagBytes(fullTag)
    }

    private fun parseUsltPayload(payload: ByteArray): EmbeddedLyricsResult? {
        if (payload.size < 5) return null
        val encodingByte = payload[0].toInt() and 0xFF
        val charset = id3Charset(encodingByte)
        val isTwoByte = encodingByte == 1 || encodingByte == 2
        // bytes 1..3 = language, byte 4+ = content descriptor + null terminator + lyrics text
        val descriptorEnd = findNullTerminator(payload, 4, isTwoByte) ?: return null
        val textStart = descriptorEnd + if (isTwoByte) 2 else 1
        if (textStart >= payload.size) return null
        val text = decodeId3String(payload, textStart, payload.size - textStart, charset, encodingByte).trim()
        if (text.isEmpty()) return null
        val parsed = LyricsParser.parse(text)
        return EmbeddedLyricsResult(text = text, isSynchronized = parsed.isSynchronized)
    }

    private fun parseSyltPayload(payload: ByteArray): EmbeddedLyricsResult? {
        // encoding (1) + lang (3) + timestampFormat (1) + contentType (1) + descriptor (terminated) + entries
        if (payload.size < 8) return null
        val encodingByte = payload[0].toInt() and 0xFF
        val timestampFormat = payload[4].toInt() and 0xFF
        // ID3 SYLT timestampFormat: 2 = milliseconds. (1 = MPEG frames, skip if non-ms)
        if (timestampFormat != 2) return null
        val charset = id3Charset(encodingByte)
        val isTwoByte = encodingByte == 1 || encodingByte == 2

        val descriptorEnd = findNullTerminator(payload, 6, isTwoByte) ?: return null
        var cursor = descriptorEnd + if (isTwoByte) 2 else 1

        val lines = mutableListOf<LyricLine>()
        while (cursor < payload.size) {
            val textEnd = findNullTerminator(payload, cursor, isTwoByte) ?: break
            val lineText = decodeId3String(payload, cursor, textEnd - cursor, charset, encodingByte)
                .replace("\r", "")
                .replace("\n", " ")
                .trim()
            val tsStart = textEnd + if (isTwoByte) 2 else 1
            if (tsStart + 4 > payload.size) break
            val timeMs = bigEndianToUnsignedInt(payload, tsStart)
            lines.add(LyricLine(timeMs = timeMs, text = lineText))
            cursor = tsStart + 4
        }

        if (lines.isEmpty()) return null
        val lrc = LyricsParser.toLrcString(lines.sortedBy { it.timeMs ?: 0L })
        return EmbeddedLyricsResult(text = lrc, isSynchronized = true)
    }

    private fun readFlacVorbisLyrics(header: ByteArray, headerRead: Int, stream: InputStream): EmbeddedLyricsResult? {
        val rest = readAllUpTo(header, headerRead, stream, 4 * 1024 * 1024)
        var pos = 4
        while (pos + 4 <= rest.size) {
            val blockHeader = rest[pos].toInt() and 0xFF
            val isLast = (blockHeader and 0x80) != 0
            val blockType = blockHeader and 0x7F
            val length = ((rest[pos + 1].toInt() and 0xFF) shl 16) or
                ((rest[pos + 2].toInt() and 0xFF) shl 8) or
                (rest[pos + 3].toInt() and 0xFF)
            pos += 4
            if (pos + length > rest.size) break
            if (blockType == 4) { // VORBIS_COMMENT
                return parseVorbisCommentBlock(rest, pos, length)
            }
            pos += length
            if (isLast) break
        }
        return null
    }

    private fun readOggVorbisLyrics(header: ByteArray, headerRead: Int, stream: InputStream): EmbeddedLyricsResult? {
        val bytes = readAllUpTo(header, headerRead, stream, 2 * 1024 * 1024)
        val rawStr = String(bytes, Charsets.ISO_8859_1)
        val candidates = listOf("LYRICS=", "SYNCEDLYRICS=", "UNSYNCEDLYRICS=")
        for (key in candidates) {
            val idx = rawStr.indexOf(key, ignoreCase = true)
            if (idx >= 4) {
                val lenOffset = idx - 4
                val fieldLen = littleEndianToInt(bytes, lenOffset)
                if (fieldLen > key.length && idx + (fieldLen - key.length) <= bytes.size) {
                    val valueBytes = bytes.copyOfRange(idx + key.length, lenOffset + 4 + fieldLen)
                    val text = String(valueBytes, Charsets.UTF_8).trim()
                    if (text.isNotEmpty()) {
                        val parsed = LyricsParser.parse(text)
                        return EmbeddedLyricsResult(text = text, isSynchronized = parsed.isSynchronized)
                    }
                }
            }
        }
        return null
    }

    private fun parseVorbisCommentBlock(data: ByteArray, start: Int, length: Int): EmbeddedLyricsResult? {
        var cursor = start
        val end = start + length
        if (cursor + 4 > end) return null
        val vendorLen = littleEndianToInt(data, cursor)
        cursor += 4 + vendorLen.coerceAtLeast(0)
        if (cursor + 4 > end) return null
        val commentCount = littleEndianToInt(data, cursor)
        cursor += 4

        var synced: EmbeddedLyricsResult? = null
        var plain: EmbeddedLyricsResult? = null

        for (i in 0 until commentCount.coerceIn(0, 512)) {
            if (cursor + 4 > end) break
            val itemLen = littleEndianToInt(data, cursor)
            cursor += 4
            if (itemLen <= 0 || cursor + itemLen > end) break
            val comment = String(data, cursor, itemLen, Charsets.UTF_8)
            cursor += itemLen
            val eqIdx = comment.indexOf('=')
            if (eqIdx > 0) {
                val key = comment.substring(0, eqIdx).uppercase()
                val value = comment.substring(eqIdx + 1).trim()
                if (value.isNotEmpty() && (key == "LYRICS" || key == "UNSYNCEDLYRICS" || key == "SYNCEDLYRICS")) {
                    val parsed = LyricsParser.parse(value)
                    if (parsed.isSynchronized) {
                        synced = EmbeddedLyricsResult(value, true)
                    } else if (plain == null) {
                        plain = EmbeddedLyricsResult(value, false)
                    }
                }
            }
        }
        return synced ?: plain
    }

    private fun readMp4Lyrics(header: ByteArray, headerRead: Int, stream: InputStream): EmbeddedLyricsResult? {
        val bytes = readAllUpTo(header, headerRead, stream, 4 * 1024 * 1024)
        // Look for ©lyr (0xA9 'l' 'y' 'r') atom followed by 'data' atom
        val target = byteArrayOf(0xA9.toByte(), 'l'.code.toByte(), 'y'.code.toByte(), 'r'.code.toByte())
        val idx = indexOfBytes(bytes, target)
        if (idx < 4 || idx + 16 > bytes.size) return null
        val dataMarkerIdx = indexOfBytes(bytes, "data".toByteArray(Charsets.ISO_8859_1), idx + 4)
        if (dataMarkerIdx < 4 || dataMarkerIdx + 12 > bytes.size) return null
        val dataSize = bigEndianToInt(bytes, dataMarkerIdx - 4)
        val payloadStart = dataMarkerIdx + 12 // skip 'data' + 4B flags + 4B locale
        val payloadEnd = (dataMarkerIdx - 4 + dataSize).coerceAtMost(bytes.size)
        if (payloadStart >= payloadEnd) return null
        val text = String(bytes, payloadStart, payloadEnd - payloadStart, Charsets.UTF_8).trim()
        if (text.isEmpty()) return null
        val parsed = LyricsParser.parse(text)
        return EmbeddedLyricsResult(text = text, isSynchronized = parsed.isSynchronized)
    }

    private fun id3Charset(encoding: Int): Charset = when (encoding) {
        0 -> Charsets.ISO_8859_1
        1 -> Charsets.UTF_16
        2 -> Charsets.UTF_16BE
        3 -> Charsets.UTF_8
        else -> Charsets.UTF_8
    }

    private fun decodeId3String(
        bytes: ByteArray,
        offset: Int,
        length: Int,
        charset: Charset,
        encodingByte: Int
    ): String {
        if (length <= 0) return ""
        val raw = String(bytes, offset, length, charset)
        return if (encodingByte == 1) raw.removePrefix("\uFEFF") else raw
    }

    private fun findNullTerminator(bytes: ByteArray, start: Int, isTwoByte: Boolean): Int? {
        if (start >= bytes.size) return null
        return if (isTwoByte) {
            var i = start
            while (i + 1 < bytes.size) {
                if (bytes[i] == 0.toByte() && bytes[i + 1] == 0.toByte()) return i
                i += 2
            }
            null
        } else {
            var i = start
            while (i < bytes.size) {
                if (bytes[i] == 0.toByte()) return i
                i++
            }
            null
        }
    }

    private fun removeUnsynchronisation(data: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(data.size)
        var i = 0
        while (i < data.size) {
            out.write(data[i].toInt())
            if (data[i] == 0xFF.toByte() && i + 1 < data.size && data[i + 1] == 0x00.toByte()) {
                i += 2
            } else {
                i++
            }
        }
        return out.toByteArray()
    }

    private fun synchsafeToInt(b: ByteArray, offset: Int): Int {
        return ((b[offset].toInt() and 0x7F) shl 21) or
            ((b[offset + 1].toInt() and 0x7F) shl 14) or
            ((b[offset + 2].toInt() and 0x7F) shl 7) or
            (b[offset + 3].toInt() and 0x7F)
    }

    private fun bigEndianToInt(b: ByteArray, offset: Int): Int {
        return ((b[offset].toInt() and 0xFF) shl 24) or
            ((b[offset + 1].toInt() and 0xFF) shl 16) or
            ((b[offset + 2].toInt() and 0xFF) shl 8) or
            (b[offset + 3].toInt() and 0xFF)
    }

    private fun bigEndianToUnsignedInt(b: ByteArray, offset: Int): Long {
        return (((b[offset].toLong() and 0xFF) shl 24) or
            ((b[offset + 1].toLong() and 0xFF) shl 16) or
            ((b[offset + 2].toLong() and 0xFF) shl 8) or
            (b[offset + 3].toLong() and 0xFF))
    }

    private fun littleEndianToInt(b: ByteArray, offset: Int): Int {
        return (b[offset].toInt() and 0xFF) or
            ((b[offset + 1].toInt() and 0xFF) shl 8) or
            ((b[offset + 2].toInt() and 0xFF) shl 16) or
            ((b[offset + 3].toInt() and 0xFF) shl 24)
    }

    private fun readFullyUpTo(stream: InputStream, buffer: ByteArray, count: Int): Int {
        var total = 0
        while (total < count) {
            val read = stream.read(buffer, total, count - total)
            if (read <= 0) break
            total += read
        }
        return total
    }

    private fun readFully(stream: InputStream, buffer: ByteArray, offset: Int, count: Int): Int {
        var total = 0
        while (total < count) {
            val read = stream.read(buffer, offset + total, count - total)
            if (read <= 0) break
            total += read
        }
        return total
    }

    private fun readAllUpTo(header: ByteArray, headerRead: Int, stream: InputStream, capBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(header, 0, headerRead)
        val chunk = ByteArray(8192)
        var total = headerRead
        while (total < capBytes) {
            val n = stream.read(chunk, 0, minOf(chunk.size, capBytes - total))
            if (n <= 0) break
            out.write(chunk, 0, n)
            total += n
        }
        return out.toByteArray()
    }

    private fun indexOfBytes(haystack: ByteArray, needle: ByteArray, fromIndex: Int = 0): Int {
        if (needle.isEmpty() || fromIndex < 0) return -1
        outer@ for (i in fromIndex..(haystack.size - needle.size)) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }
}
