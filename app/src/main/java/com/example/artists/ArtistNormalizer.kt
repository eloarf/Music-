package com.example.artists

import java.text.Normalizer

object ArtistNormalizer {
    private val MULTI_SPACE_REGEX = Regex("\\s+")
    private val DIACRITIC_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val EDGE_PUNCT_REGEX = Regex("^[,;/]+|[,;/]+$")
    private val NON_ALNUM_REGEX = Regex("[^a-z0-9]")

    fun cleanDisplayName(raw: String): String {
        val collapsed = raw
            .replace('\u00A0', ' ')
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
        return collapsed.replace(EDGE_PUNCT_REGEX, "").trim()
    }

    fun normalizeKey(raw: String): String {
        val cleaned = cleanDisplayName(raw)
        if (cleaned.isEmpty()) return ""
        val folded = Normalizer.normalize(cleaned, Normalizer.Form.NFD)
            .replace(DIACRITIC_REGEX, "")
            .replace('’', '\'')
            .replace('‘', '\'')
            .replace('“', '"')
            .replace('”', '"')
            .replace('–', '-')
            .replace('—', '-')
            .lowercase()
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
        return folded
    }

    /**
     * Compact punctuation/whitespace signature used solely for suggesting
     * potential duplicates (never used for automatic aggressive merging).
     */
    fun looseDuplicateSignature(raw: String): String {
        val normalized = normalizeKey(raw)
        if (normalized.isEmpty()) return ""
        return normalized
            .removePrefix("the ")
            .replace(NON_ALNUM_REGEX, "")
    }

    fun isPlaceholderArtist(raw: String): Boolean {
        val key = normalizeKey(raw)
        return key.isEmpty() ||
            key == "unknown" ||
            key == "<unknown>" ||
            key == "unknown artist" ||
            key == "n/a" ||
            key == "none"
    }

    fun isPlaceholderOrVarious(raw: String): Boolean {
        val key = normalizeKey(raw)
        return isPlaceholderArtist(raw) || key == "various artists" || key == "various"
    }
}
