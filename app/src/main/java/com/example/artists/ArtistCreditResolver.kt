package com.example.artists

import com.example.data.database.dao.SongWithRelations
import com.example.data.database.entity.ArtistAliasEntity
import com.example.data.database.entity.ArtistEntity
import com.example.data.database.entity.ListeningSessionEntity
import com.example.data.database.entity.SongArtistCrossRef
import com.example.data.database.entity.SongEntity
import com.example.data.model.Song

object ArtistCreditResolver {

    fun buildAliasMap(
        artists: List<ArtistEntity>,
        aliases: List<ArtistAliasEntity>
    ): Map<String, CanonicalArtistMapping> {
        if (aliases.isEmpty() || artists.isEmpty()) return emptyMap()
        val byId = artists.associateBy { it.id }
        val map = mutableMapOf<String, CanonicalArtistMapping>()
        aliases.forEach { alias ->
            val target = byId[alias.artistId] ?: return@forEach
            map[alias.normalizedAlias] = CanonicalArtistMapping(
                artistId = target.id,
                displayName = target.name,
                normalizedKey = target.normalizedKey
            )
        }
        return map
    }

    fun buildOrderedCredits(
        song: SongEntity,
        artists: List<ArtistEntity>,
        crossRefsForSong: List<SongArtistCrossRef>,
        protectedExceptions: Set<String> = emptySet(),
        aliasMap: Map<String, CanonicalArtistMapping> = emptyMap()
    ): List<SongArtistCredit> {
        if (crossRefsForSong.isNotEmpty() && artists.isNotEmpty()) {
            val byId = artists.associateBy { it.id }
            val ordered = crossRefsForSong
                .sortedBy { it.position }
                .mapNotNull { ref ->
                    val artist = byId[ref.artistId] ?: return@mapNotNull null
                    SongArtistCredit(
                        artistId = artist.id,
                        name = artist.name,
                        normalizedKey = artist.normalizedKey,
                        position = ref.position,
                        isPrimary = ref.isPrimary,
                        role = ArtistRole.fromStored(ref.role),
                        isUnresolved = artist.isUnresolved
                    )
                }
            if (ordered.isNotEmpty()) return ordered
        }
        if (artists.isNotEmpty()) {
            return artists.mapIndexed { idx, artist ->
                SongArtistCredit(
                    artistId = artist.id,
                    name = artist.name,
                    normalizedKey = artist.normalizedKey,
                    position = idx,
                    isPrimary = idx == 0,
                    role = ArtistRole.PRIMARY,
                    isUnresolved = artist.isUnresolved
                )
            }
        }
        val parsed = ArtistCreditParser.parse(song.artist, protectedExceptions, aliasMap)
        return parsed.tokens.map { token ->
            SongArtistCredit(
                artistId = 0L,
                name = token.name,
                normalizedKey = token.normalizedKey,
                position = token.position,
                isPrimary = token.isPrimary,
                role = token.role,
                isUnresolved = false
            )
        }
    }

    fun creditsForSong(
        song: Song,
        aliasMap: Map<String, CanonicalArtistMapping> = emptyMap()
    ): List<SongArtistCredit> {
        val base = when {
            song.artistCredits.isNotEmpty() -> song.artistCredits
            song.artists.isNotEmpty() -> song.artists.mapIndexed { idx, artist ->
                SongArtistCredit(
                    artistId = artist.id,
                    name = artist.name,
                    normalizedKey = artist.normalizedKey,
                    position = idx,
                    isPrimary = idx == 0,
                    role = ArtistRole.PRIMARY,
                    isUnresolved = artist.isUnresolved
                )
            }
            else -> ArtistCreditParser.parse(song.artist, aliasMap = aliasMap).tokens.map { token ->
                SongArtistCredit(
                    artistId = 0L,
                    name = token.name,
                    normalizedKey = token.normalizedKey,
                    position = token.position,
                    isPrimary = token.isPrimary,
                    role = token.role
                )
            }
        }
        if (aliasMap.isEmpty()) return base
        return base.map { credit ->
            val mapped = aliasMap[credit.normalizedKey]
            if (mapped != null) {
                credit.copy(
                    artistId = mapped.artistId,
                    name = mapped.displayName,
                    normalizedKey = mapped.normalizedKey
                )
            } else {
                credit
            }
        }.distinctBy { it.normalizedKey }
    }

    fun matchesArtist(
        song: Song,
        artistName: String,
        aliasMap: Map<String, CanonicalArtistMapping> = emptyMap()
    ): Boolean {
        val rawKey = ArtistNormalizer.normalizeKey(artistName)
        if (rawKey.isEmpty()) return false
        val targetKey = aliasMap[rawKey]?.normalizedKey ?: rawKey
        val credits = creditsForSong(song, aliasMap)
        return credits.any { it.normalizedKey == targetKey }
    }

    fun matchesArtist(rel: SongWithRelations, artistName: String): Boolean {
        val targetKey = ArtistNormalizer.normalizeKey(artistName)
        if (targetKey.isEmpty()) return false
        if (rel.artists.isNotEmpty()) {
            return rel.artists.any { it.normalizedKey == targetKey }
        }
        return ArtistCreditParser.parse(rel.song.artist).tokens.any { it.normalizedKey == targetKey }
    }

    /**
     * Resolves distinct credited individual artists for a listening session.
     * Supports 100%-per-credited-artist attribution while callers keep global
     * listening totals single-counted.
     */
    fun resolveSessionArtists(
        session: ListeningSessionEntity,
        songsById: Map<Long, SongWithRelations>,
        aliasMap: Map<String, CanonicalArtistMapping> = emptyMap(),
        protectedExceptions: Set<String> = emptySet()
    ): List<Pair<String, String>> {
        val rel = session.songId?.let { songsById[it] }
        if (rel != null && rel.artists.isNotEmpty()) {
            return rel.artists
                .filter { !ArtistNormalizer.isPlaceholderArtist(it.name) }
                .map { it.normalizedKey to it.name }
                .distinctBy { it.first }
        }
        val raw = (rel?.song?.artist ?: session.artistSnapshot).trim()
        if (ArtistNormalizer.isPlaceholderArtist(raw)) return emptyList()
        return ArtistCreditParser.parse(raw, protectedExceptions, aliasMap)
            .tokens
            .filter { !ArtistNormalizer.isPlaceholderArtist(it.name) }
            .map { it.normalizedKey to it.name }
            .distinctBy { it.first }
    }
}
