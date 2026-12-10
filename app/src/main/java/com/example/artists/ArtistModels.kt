package com.example.artists

import androidx.compose.runtime.Immutable

enum class ArtistRole(val label: String) {
    PRIMARY("Primary"),
    FEATURED("Featured"),
    COLLABORATOR("Collaborator");

    companion object {
        fun fromStored(raw: String?): ArtistRole =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PRIMARY
    }
}

@Immutable
data class SongArtistCredit(
    val artistId: Long = 0L,
    val name: String,
    val normalizedKey: String,
    val position: Int = 0,
    val isPrimary: Boolean = true,
    val role: ArtistRole = ArtistRole.PRIMARY,
    val isUnresolved: Boolean = false
)

data class ParsedArtistToken(
    val name: String,
    val normalizedKey: String,
    val position: Int,
    val isPrimary: Boolean,
    val role: ArtistRole
)

data class ArtistParseResult(
    val rawCredit: String,
    val tokens: List<ParsedArtistToken>,
    val isCollaboration: Boolean,
    val isAmbiguous: Boolean,
    val ambiguityReason: String? = null,
    val matchedProtectedException: Boolean = false
)

data class CanonicalArtistMapping(
    val artistId: Long,
    val displayName: String,
    val normalizedKey: String
)

data class AmbiguousCreditCandidate(
    val songId: Long,
    val songTitle: String,
    val rawCredit: String,
    val reason: String
)

data class ArtistRebuildPreview(
    val totalSongs: Int,
    val userLockedSongs: Int,
    val songsToProcess: Int,
    val estimatedRelationships: Int,
    val safeConsolidations: Int,
    val ambiguousCredits: List<AmbiguousCreditCandidate>
)

data class ArtistRebuildResult(
    val songsProcessed: Int,
    val skippedUserEdited: Int,
    val artistsCreatedOrUpdated: Int,
    val relationshipsCreated: Int,
    val safeConsolidations: Int,
    val ambiguousCreditsCount: Int
)

sealed class ArtistOperationResult {
    data class Success(val message: String, val artistId: Long? = null) : ArtistOperationResult()
    data class Error(val message: String) : ArtistOperationResult()
}
