package com.example.artists

/**
 * Deterministic, 100% offline parser that extracts individual artist credits from
 * combined metadata strings while preserving protected band names and flagging
 * genuinely ambiguous credits instead of destructively guessing.
 */
object ArtistCreditParser {

    val BUILT_IN_PROTECTED_CREDITS: Set<String> = setOf(
        "ac/dc",
        "m/a/r/r/s",
        "k/da",
        "d/r/u/g/s",
        "n.e.r.d",
        "n.e.r.d.",
        "simon & garfunkel",
        "simon and garfunkel",
        "hall & oates",
        "daryl hall & john oates",
        "earth, wind & fire",
        "earth, wind and fire",
        "crosby, stills & nash",
        "crosby, stills, nash & young",
        "emerson, lake & palmer",
        "blood, sweat & tears",
        "peter, paul & mary",
        "peter, paul and mary",
        "mumford & sons",
        "tegan & sara",
        "tegan and sara",
        "of monsters and men",
        "brooks & dunn",
        "kool & the gang",
        "florence & the machine",
        "florence + the machine",
        "belle & sebastian",
        "she & him",
        "sly & the family stone",
        "huey lewis & the news",
        "martha & the vandellas",
        "gladys knight & the pips",
        "joan jett & the blackhearts",
        "tom petty & the heartbreakers",
        "nick cave & the bad seeds",
        "bob marley & the wailers",
        "echo & the bunnymen",
        "siouxsie & the banshees",
        "bruce springsteen & the e street band",
        "sonny & cher",
        "ike & tina turner",
        "coheed & cambria",
        "me first & the gimme gimmes",
        "angus & julia stone",
        "above & beyond",
        "chase & status",
        "tyler, the creator",
        "captain & tennille",
        "sam & dave",
        "me & that man"
    )

    private val BRACKETED_FEATURE_REGEX = Regex(
        """(?i)\s*[\(\[]\s*(?:feat\.?|ft\.?|featuring|with)\s+([^\)\]]+)[\)\]]"""
    )

    private val INLINE_FEATURE_REGEX = Regex(
        """(?i)\s+(?:feat\.?|ft\.?|featuring|with)\s+"""
    )

    private val SEMICOLON_REGEX = Regex("""\s*;\s*""")
    private val SLASH_REGEX = Regex("""\s*/\s*""")
    private val AMPERSAND_SPACED_REGEX = Regex("""\s+(?:&|\+)\s+""")
    private val CONTEXTUAL_X_REGEX = Regex("""(?i)\s+[x×]\s+""")

    // Avoid splitting ", The ", ", Jr", ", Sr", Roman numerals, corporate suffixes
    private val SAFE_COMMA_REGEX = Regex(
        """(?i),\s+(?!(?:the\s|jr\.?\b|sr\.?\b|ii\b|iii\b|iv\b|inc\.?\b|ltd\.?\b|llc\b|ph\.?d\.?\b))"""
    )

    fun parse(
        rawCredit: String,
        protectedExceptions: Set<String> = emptySet(),
        aliasMap: Map<String, CanonicalArtistMapping> = emptyMap()
    ): ArtistParseResult {
        val cleanedInput = ArtistNormalizer.cleanDisplayName(rawCredit)
        if (cleanedInput.isEmpty()) {
            return ArtistParseResult(
                rawCredit = rawCredit,
                tokens = emptyList(),
                isCollaboration = false,
                isAmbiguous = false
            )
        }

        val normalizedProtectionSet = buildSet {
            addAll(BUILT_IN_PROTECTED_CREDITS)
            protectedExceptions.forEach { entry ->
                val key = ArtistNormalizer.normalizeKey(entry)
                if (key.isNotEmpty()) add(key)
            }
        }

        val fullKey = ArtistNormalizer.normalizeKey(cleanedInput)
        if (fullKey in normalizedProtectionSet) {
            val mapped = resolveWithAlias(cleanedInput, aliasMap)
            return ArtistParseResult(
                rawCredit = rawCredit,
                tokens = listOf(
                    ParsedArtistToken(
                        name = mapped.displayName,
                        normalizedKey = mapped.normalizedKey,
                        position = 0,
                        isPrimary = true,
                        role = ArtistRole.PRIMARY
                    )
                ),
                isCollaboration = false,
                isAmbiguous = false,
                matchedProtectedException = true
            )
        }

        var isAmbiguous = false
        val ambiguityReasons = mutableListOf<String>()

        // Detect malformed trailing/leading/repeated delimiters in the raw input
        val trimmedRaw = rawCredit.trim()
        if (trimmedRaw.startsWith("/") || trimmedRaw.startsWith(";") ||
            trimmedRaw.endsWith("/") || trimmedRaw.endsWith(";") ||
            trimmedRaw.endsWith("&") ||
            Regex("""(?i)(?:/\s*/|;\s*;|&\s*&|feat\.?\s*$|ft\.?\s*$|featuring\s*$)""").containsMatchIn(trimmedRaw)
        ) {
            isAmbiguous = true
            ambiguityReasons += "Contains empty segment or trailing separator"
        }

        val primaryRawSegments = mutableListOf<String>()
        val featuredRawSegments = mutableListOf<String>()

        // Step 1: Extract parenthesized or bracketed feature lists first
        var remainingWithoutBracketed = cleanedInput
        val bracketMatches = BRACKETED_FEATURE_REGEX.findAll(cleanedInput).toList()
        if (bracketMatches.isNotEmpty()) {
            bracketMatches.forEach { match ->
                val featuredInner = match.groupValues.getOrNull(1)?.trim().orEmpty()
                if (featuredInner.isNotEmpty()) {
                    featuredRawSegments += featuredInner
                } else {
                    isAmbiguous = true
                    ambiguityReasons += "Empty featured artist clause"
                }
            }
            remainingWithoutBracketed = BRACKETED_FEATURE_REGEX.replace(cleanedInput, " ").trim()
        }

        // Step 2: Split top-level inline feature keywords ("feat.", "ft.", "featuring", "with")
        val featureSplitParts = INLINE_FEATURE_REGEX.split(remainingWithoutBracketed)
        if (featureSplitParts.isNotEmpty()) {
            val lead = featureSplitParts.first().trim()
            if (lead.isNotEmpty()) {
                primaryRawSegments += lead
            }
            if (featureSplitParts.size > 1) {
                featureSplitParts.drop(1).forEach { seg ->
                    val trimmedSeg = seg.trim()
                    if (trimmedSeg.isNotEmpty()) {
                        featuredRawSegments += trimmedSeg
                    } else {
                        isAmbiguous = true
                        ambiguityReasons += "Trailing feature keyword without artist name"
                    }
                }
            }
        }

        val collected = mutableListOf<Pair<String, ArtistRole>>()

        fun processSegment(segment: String, role: ArtistRole) {
            val state = SplitContext(normalizedProtectionSet)
            val leafNames = splitSegmentRecursively(segment, state)
            if (state.isAmbiguous) {
                isAmbiguous = true
                ambiguityReasons.addAll(state.reasons)
            }
            leafNames.forEach { name ->
                collected += name to role
            }
        }

        primaryRawSegments.forEach { seg -> processSegment(seg, ArtistRole.PRIMARY) }
        featuredRawSegments.forEach { seg -> processSegment(seg, ArtistRole.FEATURED) }

        // Step 3: Deduplicate case/whitespace/alias duplicates while preserving order and primary rank
        val deduped = linkedMapOf<String, ParsedArtistToken>()
        collected.forEach { (candidateName, role) ->
            val cleaned = ArtistNormalizer.cleanDisplayName(candidateName)
            if (cleaned.isEmpty()) return@forEach
            val mapped = resolveWithAlias(cleaned, aliasMap)
            if (mapped.normalizedKey.isEmpty()) return@forEach

            val existing = deduped[mapped.normalizedKey]
            if (existing == null) {
                deduped[mapped.normalizedKey] = ParsedArtistToken(
                    name = mapped.displayName,
                    normalizedKey = mapped.normalizedKey,
                    position = deduped.size,
                    isPrimary = role == ArtistRole.PRIMARY,
                    role = role
                )
            } else if (!existing.isPrimary && role == ArtistRole.PRIMARY) {
                deduped[mapped.normalizedKey] = existing.copy(
                    isPrimary = true,
                    role = ArtistRole.PRIMARY
                )
            }
        }

        val finalTokens = deduped.values.toList().mapIndexed { idx, token ->
            token.copy(position = idx)
        }

        return ArtistParseResult(
            rawCredit = rawCredit,
            tokens = finalTokens,
            isCollaboration = finalTokens.size > 1,
            isAmbiguous = isAmbiguous,
            ambiguityReason = ambiguityReasons.distinct().takeIf { it.isNotEmpty() }?.joinToString("; ")
        )
    }

    private data class SplitContext(
        val protectedKeys: Set<String>,
        var isAmbiguous: Boolean = false,
        val reasons: MutableList<String> = mutableListOf()
    )

    private fun splitSegmentRecursively(rawSegment: String, ctx: SplitContext): List<String> {
        val cleaned = ArtistNormalizer.cleanDisplayName(rawSegment)
        if (cleaned.isEmpty()) return emptyList()

        val key = ArtistNormalizer.normalizeKey(cleaned)
        if (key in ctx.protectedKeys) {
            return listOf(cleaned)
        }

        // 1. Explicit semicolon delimiter
        if (cleaned.contains(';')) {
            val parts = SEMICOLON_REGEX.split(cleaned).map { it.trim() }
            if (parts.any { it.isEmpty() }) {
                ctx.isAmbiguous = true
                ctx.reasons += "Empty segment around ';'"
            }
            return parts.filter { it.isNotEmpty() }.flatMap { splitSegmentRecursively(it, ctx) }
        }

        // 2. Explicit slash delimiter (only after protected checks like AC/DC)
        if (cleaned.contains('/')) {
            val parts = SLASH_REGEX.split(cleaned).map { it.trim() }
            val numericPair = parts.size == 2 &&
                parts.all { it.length <= 2 && it.all(Char::isDigit) }
            if (!numericPair) {
                if (parts.any { it.isEmpty() }) {
                    ctx.isAmbiguous = true
                    ctx.reasons += "Empty segment around '/'"
                }
                return parts.filter { it.isNotEmpty() }.flatMap { splitSegmentRecursively(it, ctx) }
            }
        }

        // 3. Explicit ampersand or plus with spaces ("Artist A & Artist B")
        if (AMPERSAND_SPACED_REGEX.containsMatchIn(cleaned)) {
            val parts = AMPERSAND_SPACED_REGEX.split(cleaned).map { it.trim() }
            if (parts.any { it.isEmpty() }) {
                ctx.isAmbiguous = true
                ctx.reasons += "Empty segment around '&'"
            }
            // If format looks like "Lead & The BackingBand" and was not built-in protected,
            // split cautiously OR mark ambiguous when single unknown backing band pattern.
            if (parts.size == 2 &&
                parts[1].startsWith("the ", ignoreCase = true) &&
                parts[1].endsWith("s", ignoreCase = true)
            ) {
                ctx.isAmbiguous = true
                ctx.reasons += "Possible duo/backing band using '& The ...'"
            }
            return parts.filter { it.isNotEmpty() }.flatMap { splitSegmentRecursively(it, ctx) }
        }

        // Unspaced ampersand inside longer names (e.g. "Drake&Future", avoid 1-2 char tokens like "R&B")
        if (cleaned.contains('&')) {
            val rawParts = cleaned.split('&').map { it.trim() }
            if (rawParts.size >= 2 && rawParts.all { it.length >= 3 }) {
                ctx.isAmbiguous = true
                ctx.reasons += "Unspaced '&' split cautiously"
                return rawParts.flatMap { splitSegmentRecursively(it, ctx) }
            }
        }

        // 4. Contextual " x " collaboration ("Artist A x Artist B")
        if (CONTEXTUAL_X_REGEX.containsMatchIn(cleaned)) {
            val parts = CONTEXTUAL_X_REGEX.split(cleaned).map { it.trim() }
            val allPlausible = parts.size >= 2 &&
                parts.all { part ->
                    part.length >= 2 &&
                        part.any(Char::isLetter) &&
                        !isRomanNumeralOrSingleX(part)
                }
            if (allPlausible) {
                if (parts.any { it.length <= 2 }) {
                    ctx.isAmbiguous = true
                    ctx.reasons += "Short token around 'x' separator"
                }
                return parts.flatMap { splitSegmentRecursively(it, ctx) }
            } else {
                ctx.isAmbiguous = true
                ctx.reasons += "Uncertain 'x' token kept intact"
                return listOf(cleaned)
            }
        }

        // 5. Cautious comma splitting (respects "Tyler, The Creator", "Jr.", "Sr.", etc.)
        if (SAFE_COMMA_REGEX.containsMatchIn(cleaned)) {
            val parts = SAFE_COMMA_REGEX.split(cleaned).map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.size >= 2 && parts.all { it.length >= 2 }) {
                if (parts.size == 2) {
                    ctx.isAmbiguous = true
                    ctx.reasons += "Comma separator may represent two artists or a stylized single name"
                }
                return parts.flatMap { splitSegmentRecursively(it, ctx) }
            }
        }

        return listOf(cleaned)
    }

    private fun isRomanNumeralOrSingleX(token: String): Boolean {
        val lower = token.lowercase()
        return lower == "x" || lower == "i" || lower == "ii" || lower == "iii" || lower == "iv" || lower == "v"
    }

    private fun resolveWithAlias(
        cleanedName: String,
        aliasMap: Map<String, CanonicalArtistMapping>
    ): CanonicalArtistMapping {
        val rawKey = ArtistNormalizer.normalizeKey(cleanedName)
        val aliased = aliasMap[rawKey]
        return aliased ?: CanonicalArtistMapping(
            artistId = 0L,
            displayName = cleanedName,
            normalizedKey = rawKey
        )
    }
}
