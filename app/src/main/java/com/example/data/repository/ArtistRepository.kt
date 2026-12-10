package com.example.data.repository

import com.example.artists.AmbiguousCreditCandidate
import com.example.artists.ArtistCreditParser
import com.example.artists.ArtistNormalizer
import com.example.artists.ArtistOperationResult
import com.example.artists.ArtistRebuildPreview
import com.example.artists.ArtistRebuildResult
import com.example.artists.ArtistRole
import com.example.artists.CanonicalArtistMapping
import com.example.data.database.dao.ArtistDao
import com.example.data.database.dao.SongDao
import com.example.data.database.entity.ArtistAliasEntity
import com.example.data.database.entity.ArtistEntity
import com.example.data.database.entity.ArtistExceptionEntity
import com.example.data.database.entity.SongArtistCrossRef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

class ArtistRepository(
    private val artistDao: ArtistDao,
    private val songDao: SongDao
) {
    val allArtists: Flow<List<ArtistEntity>> = artistDao.observeAllArtists()
    val allSongArtistCrossRefs: Flow<List<SongArtistCrossRef>> = artistDao.observeAllSongArtistCrossRefs()
    val allAliases: Flow<List<ArtistAliasEntity>> = artistDao.observeAllAliases()
    val allExceptions: Flow<List<ArtistExceptionEntity>> = artistDao.observeAllExceptions()

    private data class SongArtistStateSnapshot(
        val songId: Long,
        val artistsEditedByUser: Boolean,
        val isAmbiguous: Boolean,
        val crossRefs: List<SongArtistCrossRef>
    )

    private data class ArtistUndoSnapshot(
        val description: String,
        val capturedArtists: List<ArtistEntity>,
        val songSnapshots: List<SongArtistStateSnapshot>,
        val capturedAliases: List<ArtistAliasEntity>,
        val capturedExceptions: List<ArtistExceptionEntity>
    )

    private val undoStack = ArrayDeque<ArtistUndoSnapshot>()
    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    private val _lastUndoDescription = MutableStateFlow<String?>(null)
    val lastUndoDescription: StateFlow<String?> = _lastUndoDescription.asStateFlow()

    suspend fun getAllArtistsOnce(): List<ArtistEntity> = artistDao.getAllArtistsOnce()
    suspend fun getAllCrossRefsOnce(): List<SongArtistCrossRef> = artistDao.getAllSongArtistCrossRefsOnce()
    suspend fun getAllAliasesOnce(): List<ArtistAliasEntity> = artistDao.getAllAliasesOnce()
    suspend fun getAllExceptionsOnce(): List<ArtistExceptionEntity> = artistDao.getAllExceptionsOnce()

    private suspend fun buildAliasLookup(): Map<String, CanonicalArtistMapping> {
        val artistsById = artistDao.getAllArtistsOnce().associateBy { it.id }
        val aliases = artistDao.getAllAliasesOnce()
        val map = mutableMapOf<String, CanonicalArtistMapping>()
        aliases.forEach { alias ->
            val target = artistsById[alias.artistId] ?: return@forEach
            map[alias.normalizedAlias] = CanonicalArtistMapping(
                artistId = target.id,
                displayName = target.name,
                normalizedKey = target.normalizedKey
            )
        }
        return map
    }

    private suspend fun buildProtectionSet(): Set<String> =
        artistDao.getAllExceptionsOnce().map { it.normalizedCredit }.toSet()

    suspend fun getOrCreateArtist(
        rawName: String,
        isUnresolved: Boolean = false
    ): ArtistEntity? = withContext(Dispatchers.IO) {
        val cleaned = ArtistNormalizer.cleanDisplayName(rawName)
        if (cleaned.isEmpty()) return@withContext null
        val key = ArtistNormalizer.normalizeKey(cleaned)
        if (key.isEmpty()) return@withContext null

        val alias = artistDao.getAliasByNormalized(key)
        if (alias != null) {
            artistDao.getArtistById(alias.artistId)?.let { return@withContext it }
        }

        val existing = artistDao.getArtistByNormalizedKey(key)
        if (existing != null) return@withContext existing

        val entity = ArtistEntity(
            name = cleaned,
            normalizedKey = key,
            isUnresolved = isUnresolved,
            createdAt = System.currentTimeMillis()
        )
        val insertedId = artistDao.insertArtist(entity)
        artistDao.getArtistByNormalizedKey(key)
            ?: if (insertedId > 0L) entity.copy(id = insertedId) else null
    }

    suspend fun syncArtistsForSong(
        songId: Long,
        rawArtistCredit: String,
        respectUserOverride: Boolean = true
    ) = withContext(Dispatchers.IO) {
        val song = songDao.getSongById(songId) ?: return@withContext
        if (respectUserOverride && song.artistsEditedByUser) return@withContext

        val protections = buildProtectionSet()
        val aliasMap = buildAliasLookup()
        val parsed = ArtistCreditParser.parse(
            rawCredit = rawArtistCredit,
            protectedExceptions = protections,
            aliasMap = aliasMap
        )

        val refs = mutableListOf<SongArtistCrossRef>()
        parsed.tokens.forEach { token ->
            val artist = if (token.normalizedKey.isNotEmpty()) {
                val existing = artistDao.getArtistByNormalizedKey(token.normalizedKey)
                existing ?: getOrCreateArtist(token.name)
            } else null
            if (artist != null) {
                refs += SongArtistCrossRef(
                    songId = songId,
                    artistId = artist.id,
                    position = token.position,
                    isPrimary = token.isPrimary,
                    role = token.role.name
                )
            }
        }
        artistDao.replaceArtistsForSong(songId, refs)
        songDao.setArtistCreditAmbiguous(songId, parsed.isAmbiguous)
    }

    suspend fun setSongArtistsManual(
        songId: Long,
        artistSpecs: List<Pair<String, ArtistRole>>,
        protectRawCreditAsException: Boolean = false,
        markUnresolved: Boolean = false
    ): ArtistOperationResult = withContext(Dispatchers.IO) {
        val song = songDao.getSongById(songId)
            ?: return@withContext ArtistOperationResult.Error("Song not found.")

        val cleanedSpecs = artistSpecs
            .mapNotNull { (rawName, role) ->
                val cleaned = ArtistNormalizer.cleanDisplayName(rawName)
                val key = ArtistNormalizer.normalizeKey(cleaned)
                if (cleaned.isEmpty() || key.isEmpty()) null else Triple(cleaned, key, role)
            }
            .distinctBy { it.second }

        if (cleanedSpecs.isEmpty()) {
            return@withContext ArtistOperationResult.Error("Provide at least one valid artist name.")
        }

        pushUndoSnapshot(
            description = "Edit artists for \"${song.title}\"",
            songIds = listOf(songId)
        )

        if (protectRawCreditAsException && cleanedSpecs.size == 1) {
            val rawKey = ArtistNormalizer.normalizeKey(song.artist)
            if (rawKey.isNotEmpty()) {
                artistDao.insertException(
                    ArtistExceptionEntity(
                        rawCredit = ArtistNormalizer.cleanDisplayName(song.artist),
                        normalizedCredit = rawKey,
                        createdAt = System.currentTimeMillis()
                    )
                )
            }
        }

        val refs = mutableListOf<SongArtistCrossRef>()
        cleanedSpecs.forEachIndexed { idx, (cleanedName, _, role) ->
            val artist = getOrCreateArtist(cleanedName, isUnresolved = markUnresolved)
            if (artist != null) {
                if (artist.isUnresolved != markUnresolved) {
                    artistDao.updateArtist(artist.copy(isUnresolved = markUnresolved))
                }
                refs += SongArtistCrossRef(
                    songId = songId,
                    artistId = artist.id,
                    position = idx,
                    isPrimary = role == ArtistRole.PRIMARY,
                    role = role.name
                )
            }
        }
        artistDao.replaceArtistsForSong(songId, refs)
        songDao.updateArtistFlags(songId, edited = true, ambiguous = markUnresolved)

        ArtistOperationResult.Success(
            message = "Updated artist credits for \"${song.title}\""
        )
    }

    suspend fun removeArtistFromSong(songId: Long, artistId: Long): ArtistOperationResult =
        withContext(Dispatchers.IO) {
            val song = songDao.getSongById(songId)
                ?: return@withContext ArtistOperationResult.Error("Song not found.")
            val currentRefs = artistDao.getCrossRefsForSongOnce(songId)
            if (currentRefs.none { it.artistId == artistId }) {
                return@withContext ArtistOperationResult.Error("Artist association not found on this track.")
            }
            if (currentRefs.size <= 1) {
                return@withContext ArtistOperationResult.Error("A track must retain at least one artist credit.")
            }

            pushUndoSnapshot(
                description = "Remove artist from \"${song.title}\"",
                songIds = listOf(songId)
            )

            artistDao.detachArtistFromSong(songId, artistId)
            val remaining = artistDao.getCrossRefsForSongOnce(songId)
                .mapIndexed { idx, ref -> ref.copy(position = idx) }
            artistDao.replaceArtistsForSong(songId, remaining)
            songDao.updateArtistFlags(songId, edited = true, ambiguous = false)

            ArtistOperationResult.Success("Removed artist association from \"${song.title}\"")
        }

    suspend fun markSongCreditUnresolved(songId: Long, unresolved: Boolean): ArtistOperationResult =
        withContext(Dispatchers.IO) {
            val song = songDao.getSongById(songId)
                ?: return@withContext ArtistOperationResult.Error("Song not found.")
            pushUndoSnapshot(
                description = if (unresolved) "Flag \"${song.title}\" as unresolved" else "Clear review flag on \"${song.title}\"",
                songIds = listOf(songId)
            )
            songDao.setArtistCreditAmbiguous(songId, unresolved)
            ArtistOperationResult.Success(
                if (unresolved) "Marked artist credit for review." else "Cleared review flag."
            )
        }

    suspend fun renameArtist(
        artistId: Long,
        rawNewName: String,
        registerOldAsAlias: Boolean = true
    ): ArtistOperationResult = withContext(Dispatchers.IO) {
        val current = artistDao.getArtistById(artistId)
            ?: return@withContext ArtistOperationResult.Error("Artist not found.")
        val cleaned = ArtistNormalizer.cleanDisplayName(rawNewName)
        if (cleaned.isEmpty()) {
            return@withContext ArtistOperationResult.Error("Artist name cannot be blank.")
        }
        val newKey = ArtistNormalizer.normalizeKey(cleaned)
        if (newKey.isEmpty()) {
            return@withContext ArtistOperationResult.Error("Enter a valid artist name.")
        }
        val conflict = artistDao.getArtistByNormalizedKey(newKey)
        if (conflict != null && conflict.id != artistId) {
            return@withContext ArtistOperationResult.Error(
                "Another artist named '${conflict.name}' already exists. Use Merge to combine them."
            )
        }

        val linkedSongIds = artistDao.getCrossRefsForArtistOnce(artistId).map { it.songId }
        pushUndoSnapshot(
            description = "Rename '${current.name}' to '$cleaned'",
            songIds = linkedSongIds
        )

        artistDao.updateArtist(
            current.copy(
                name = cleaned,
                normalizedKey = newKey,
                isUnresolved = false
            )
        )
        if (registerOldAsAlias && current.normalizedKey != newKey && current.normalizedKey.isNotEmpty()) {
            artistDao.insertAlias(
                ArtistAliasEntity(
                    artistId = artistId,
                    aliasName = current.name,
                    normalizedAlias = current.normalizedKey,
                    createdAt = System.currentTimeMillis()
                )
            )
        }
        ArtistOperationResult.Success("Renamed '${current.name}' to '$cleaned'", artistId = artistId)
    }

    suspend fun mergeArtists(
        sourceArtistId: Long,
        targetArtistId: Long,
        registerSourceAsAlias: Boolean = true
    ): ArtistOperationResult = withContext(Dispatchers.IO) {
        if (sourceArtistId == targetArtistId) {
            return@withContext ArtistOperationResult.Error("Choose two different artists to merge.")
        }
        val source = artistDao.getArtistById(sourceArtistId)
            ?: return@withContext ArtistOperationResult.Error("Source artist not found.")
        val target = artistDao.getArtistById(targetArtistId)
            ?: return@withContext ArtistOperationResult.Error("Target artist not found.")

        val affectedSongIds = (
            artistDao.getCrossRefsForArtistOnce(sourceArtistId).map { it.songId } +
                artistDao.getCrossRefsForArtistOnce(targetArtistId).map { it.songId }
            ).distinct()

        pushUndoSnapshot(
            description = "Merge '${source.name}' into '${target.name}'",
            songIds = affectedSongIds
        )

        artistDao.mergeArtists(
            sourceArtistId = sourceArtistId,
            targetArtistId = targetArtistId,
            registerSourceAsAlias = registerSourceAsAlias,
            sourceDisplayName = source.name,
            sourceNormalizedKey = source.normalizedKey
        )
        affectedSongIds.forEach { songId ->
            songDao.setArtistCreditAmbiguous(songId, false)
        }

        ArtistOperationResult.Success(
            message = "Merged '${source.name}' into '${target.name}'",
            artistId = targetArtistId
        )
    }

    suspend fun addAlias(artistId: Long, rawAliasName: String): ArtistOperationResult =
        withContext(Dispatchers.IO) {
            val target = artistDao.getArtistById(artistId)
                ?: return@withContext ArtistOperationResult.Error("Target artist not found.")
            val cleaned = ArtistNormalizer.cleanDisplayName(rawAliasName)
            val key = ArtistNormalizer.normalizeKey(cleaned)
            if (cleaned.isEmpty() || key.isEmpty()) {
                return@withContext ArtistOperationResult.Error("Alias cannot be blank.")
            }
            if (key == target.normalizedKey) {
                return@withContext ArtistOperationResult.Error("Alias matches the canonical artist name.")
            }
            val existingArtist = artistDao.getArtistByNormalizedKey(key)
            if (existingArtist != null && existingArtist.id != artistId) {
                return@withContext ArtistOperationResult.Error(
                    "'${existingArtist.name}' already exists as its own artist. Merge them instead."
                )
            }
            pushUndoSnapshot(
                description = "Add alias '$cleaned' for '${target.name}'",
                songIds = emptyList()
            )
            artistDao.insertAlias(
                ArtistAliasEntity(
                    artistId = artistId,
                    aliasName = cleaned,
                    normalizedAlias = key,
                    createdAt = System.currentTimeMillis()
                )
            )
            ArtistOperationResult.Success("Added alias '$cleaned' -> '${target.name}'", artistId = artistId)
        }

    suspend fun removeAlias(aliasId: Long): ArtistOperationResult = withContext(Dispatchers.IO) {
        pushUndoSnapshot("Remove artist alias", emptyList())
        artistDao.deleteAliasById(aliasId)
        ArtistOperationResult.Success("Removed artist alias.")
    }

    suspend fun addProtectedException(rawCredit: String): ArtistOperationResult =
        withContext(Dispatchers.IO) {
            val cleaned = ArtistNormalizer.cleanDisplayName(rawCredit)
            val key = ArtistNormalizer.normalizeKey(cleaned)
            if (cleaned.isEmpty() || key.isEmpty()) {
                return@withContext ArtistOperationResult.Error("Protected credit name cannot be blank.")
            }
            val matchingSongIds = songDao.getAllSongsOnce()
                .filter { ArtistNormalizer.normalizeKey(it.artist) == key }
                .map { it.id }

            pushUndoSnapshot(
                description = "Protect '$cleaned' from splitting",
                songIds = matchingSongIds
            )
            artistDao.insertException(
                ArtistExceptionEntity(
                    rawCredit = cleaned,
                    normalizedCredit = key,
                    createdAt = System.currentTimeMillis()
                )
            )
            // Re-sync any un-locked songs matching this protected credit immediately
            val protections = buildProtectionSet()
            val aliasMap = buildAliasLookup()
            songDao.getAllSongsOnce()
                .filter { !it.artistsEditedByUser && ArtistNormalizer.normalizeKey(it.artist) == key }
                .forEach { song ->
                    syncSingleSongInternal(song.id, song.artist, protections, aliasMap)
                }
            ArtistOperationResult.Success("Protected '$cleaned' from automatic splitting.")
        }

    suspend fun removeProtectedException(exceptionId: Long): ArtistOperationResult =
        withContext(Dispatchers.IO) {
            pushUndoSnapshot("Remove protected artist exception", emptyList())
            artistDao.deleteExceptionById(exceptionId)
            ArtistOperationResult.Success("Removed protected exception.")
        }

    suspend fun unlockAndReparseSong(songId: Long): ArtistOperationResult =
        withContext(Dispatchers.IO) {
            val song = songDao.getSongById(songId)
                ?: return@withContext ArtistOperationResult.Error("Song not found.")
            pushUndoSnapshot("Reset manual artists for \"${song.title}\"", listOf(songId))
            songDao.markArtistsEditedByUser(songId, false)
            syncArtistsForSong(songId, song.artist, respectUserOverride = false)
            ArtistOperationResult.Success("Re-parsed artist credits for \"${song.title}\".")
        }

    suspend fun previewRebuildArtistIndex(includeUserEdited: Boolean = false): ArtistRebuildPreview =
        withContext(Dispatchers.IO) {
            val songs = songDao.getAllSongsOnce()
            val existingArtists = artistDao.getAllArtistsOnce()
            val existingByKey = existingArtists.associateBy { it.normalizedKey }
            val protections = buildProtectionSet()
            val aliasMap = buildAliasLookup()

            var userLocked = 0
            var toProcess = 0
            var estLinks = 0
            val discoveredKeys = mutableMapOf<String, MutableSet<String>>()
            val ambiguousList = mutableListOf<AmbiguousCreditCandidate>()

            songs.forEach { song ->
                if (!includeUserEdited && song.artistsEditedByUser) {
                    userLocked++
                    if (song.isArtistCreditAmbiguous) {
                        ambiguousList += AmbiguousCreditCandidate(
                            songId = song.id,
                            songTitle = song.title,
                            rawCredit = song.artist,
                            reason = "Flagged for manual review"
                        )
                    }
                    return@forEach
                }
                toProcess++
                val parse = ArtistCreditParser.parse(song.artist, protections, aliasMap)
                estLinks += parse.tokens.size
                parse.tokens.forEach { token ->
                    discoveredKeys.getOrPut(token.normalizedKey) { mutableSetOf() }.add(token.name)
                }
                if (parse.isAmbiguous) {
                    ambiguousList += AmbiguousCreditCandidate(
                        songId = song.id,
                        songTitle = song.title,
                        rawCredit = song.artist,
                        reason = parse.ambiguityReason ?: "Uncertain separator"
                    )
                }
            }

            // Count safe duplicate consolidations (variant spellings / case / alias hits)
            val aliasHits = discoveredKeys.keys.count { it in aliasMap }
            val safeVariantConsolidations = discoveredKeys.values.count { it.size > 1 } +
                aliasHits +
                existingArtists.count { it.normalizedKey !in existingByKey }

            ArtistRebuildPreview(
                totalSongs = songs.size,
                userLockedSongs = userLocked,
                songsToProcess = toProcess,
                estimatedRelationships = estLinks,
                safeConsolidations = safeVariantConsolidations,
                ambiguousCredits = ambiguousList
            )
        }

    suspend fun rebuildArtistIndex(forceOverwriteUserOverrides: Boolean = false): ArtistRebuildResult =
        withContext(Dispatchers.IO) {
            val songs = songDao.getAllSongsOnce()
            val protections = buildProtectionSet()
            val aliasMap = buildAliasLookup()
            val existingArtists = artistDao.getAllArtistsOnce()

            // Push snapshot of all songs before rebuild if small enough / safe rollback support
            pushUndoSnapshot(
                description = "Rebuild Artist Index",
                songIds = songs.map { it.id }
            )

            // Ensure safe case/whitespace consolidation across existing duplicate normalized keys
            val byKey = existingArtists.groupBy { ArtistNormalizer.normalizeKey(it.name) }
            var safeConsolidations = 0
            byKey.forEach { (normKey, group) ->
                if (normKey.isNotEmpty() && group.size > 1) {
                    val canonical = group.minByOrNull { it.id } ?: return@forEach
                    group.filter { it.id != canonical.id }.forEach { dup ->
                        artistDao.mergeArtists(
                            sourceArtistId = dup.id,
                            targetArtistId = canonical.id,
                            registerSourceAsAlias = false,
                            sourceDisplayName = dup.name,
                            sourceNormalizedKey = dup.normalizedKey
                        )
                        safeConsolidations++
                    }
                }
            }

            var processed = 0
            var skippedUserEdited = 0
            var relationshipsCreated = 0
            var ambiguousCount = 0
            val touchedArtists = mutableSetOf<Long>()

            songs.forEach { song ->
                if (!forceOverwriteUserOverrides && song.artistsEditedByUser) {
                    skippedUserEdited++
                    if (song.isArtistCreditAmbiguous) ambiguousCount++
                    return@forEach
                }
                if (forceOverwriteUserOverrides && song.artistsEditedByUser) {
                    songDao.markArtistsEditedByUser(song.id, false)
                }
                val (linkedIds, isAmbiguous) = syncSingleSongInternal(
                    songId = song.id,
                    rawCredit = song.artist,
                    protections = protections,
                    aliasMap = aliasMap
                )
                processed++
                relationshipsCreated += linkedIds.size
                touchedArtists += linkedIds
                if (isAmbiguous) ambiguousCount++
            }

            // Prune orphaned artists (0 cross-refs & 0 aliases & not marked unresolved)
            val activeCrossRefs = artistDao.getAllSongArtistCrossRefsOnce().map { it.artistId }.toHashSet()
            val aliasedArtistIds = artistDao.getAllAliasesOnce().map { it.artistId }.toHashSet()
            artistDao.getAllArtistsOnce().forEach { artist ->
                if (artist.id !in activeCrossRefs &&
                    artist.id !in aliasedArtistIds &&
                    !artist.isUnresolved
                ) {
                    artistDao.deleteArtistById(artist.id)
                }
            }

            ArtistRebuildResult(
                songsProcessed = processed,
                skippedUserEdited = skippedUserEdited,
                artistsCreatedOrUpdated = touchedArtists.size,
                relationshipsCreated = relationshipsCreated,
                safeConsolidations = safeConsolidations,
                ambiguousCreditsCount = ambiguousCount
            )
        }

    suspend fun undoLastAction(): ArtistOperationResult = withContext(Dispatchers.IO) {
        val snapshot = undoStack.removeLastOrNull()
        updateUndoFlags()
        if (snapshot == null) {
            return@withContext ArtistOperationResult.Error("Nothing to undo.")
        }

        // Restore artists first
        snapshot.capturedArtists.forEach { artist ->
            artistDao.upsertArtist(artist)
        }
        // Remove any newly created artists not present in snapshot if no other songs reference them
        val snapshotArtistIds = snapshot.capturedArtists.map { it.id }.toHashSet()

        // Restore song cross-refs and user flags
        snapshot.songSnapshots.forEach { s ->
            artistDao.replaceArtistsForSong(s.songId, s.crossRefs)
            songDao.updateArtistFlags(s.songId, edited = s.artistsEditedByUser, ambiguous = s.isAmbiguous)
        }

        // Restore aliases & exceptions
        artistDao.clearAllAliases()
        if (snapshot.capturedAliases.isNotEmpty()) {
            artistDao.insertAliases(snapshot.capturedAliases)
        }
        artistDao.clearAllExceptions()
        if (snapshot.capturedExceptions.isNotEmpty()) {
            artistDao.insertExceptions(snapshot.capturedExceptions)
        }

        // Clean up any leftover unreferenced artists introduced after snapshot
        val usedIds = artistDao.getAllSongArtistCrossRefsOnce().map { it.artistId }.toHashSet()
        artistDao.getAllArtistsOnce().forEach { artist ->
            if (artist.id !in snapshotArtistIds && artist.id !in usedIds) {
                artistDao.deleteArtistById(artist.id)
            }
        }

        ArtistOperationResult.Success("Undid: ${snapshot.description}")
    }

    private suspend fun syncSingleSongInternal(
        songId: Long,
        rawCredit: String,
        protections: Set<String>,
        aliasMap: Map<String, CanonicalArtistMapping>
    ): Pair<List<Long>, Boolean> {
        val parsed = ArtistCreditParser.parse(rawCredit, protections, aliasMap)
        val refs = mutableListOf<SongArtistCrossRef>()
        val linkedIds = mutableListOf<Long>()
        parsed.tokens.forEach { token ->
            val artist = getOrCreateArtist(token.name)
            if (artist != null) {
                linkedIds += artist.id
                refs += SongArtistCrossRef(
                    songId = songId,
                    artistId = artist.id,
                    position = token.position,
                    isPrimary = token.isPrimary,
                    role = token.role.name
                )
            }
        }
        artistDao.replaceArtistsForSong(songId, refs)
        songDao.setArtistCreditAmbiguous(songId, parsed.isAmbiguous)
        return linkedIds to parsed.isAmbiguous
    }

    private suspend fun pushUndoSnapshot(description: String, songIds: List<Long>) {
        val artists = artistDao.getAllArtistsOnce()
        val aliases = artistDao.getAllAliasesOnce()
        val exceptions = artistDao.getAllExceptionsOnce()
        val songSnapshots = songIds.distinct().mapNotNull { id ->
            val song = songDao.getSongById(id) ?: return@mapNotNull null
            SongArtistStateSnapshot(
                songId = id,
                artistsEditedByUser = song.artistsEditedByUser,
                isAmbiguous = song.isArtistCreditAmbiguous,
                crossRefs = artistDao.getCrossRefsForSongOnce(id)
            )
        }
        undoStack.addLast(
            ArtistUndoSnapshot(
                description = description,
                capturedArtists = artists,
                songSnapshots = songSnapshots,
                capturedAliases = aliases,
                capturedExceptions = exceptions
            )
        )
        while (undoStack.size > 15) {
            undoStack.removeFirst()
        }
        updateUndoFlags()
    }

    private fun updateUndoFlags() {
        val top = undoStack.lastOrNull()
        _canUndo.value = top != null
        _lastUndoDescription.value = top?.description
    }
}
