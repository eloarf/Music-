package com.example.ui.settings

import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.analytics.LegacyHistoryRepairPreview
import com.example.artists.ArtistOperationResult
import com.example.artists.ArtistRebuildPreview
import com.example.artists.ArtistRole
import com.example.backup.BackupPreview
import com.example.backup.CatalogueExportFormat
import com.example.backup.CatalogueExportSummary
import com.example.backup.CatalogueTxtSortOrder
import com.example.backup.LibraryMaintenanceWorker
import com.example.backup.RestoreMode
import com.example.core.AppContainer
import com.example.data.database.entity.ArtistAliasEntity
import com.example.data.database.entity.ArtistEntity
import com.example.data.database.entity.ArtistExceptionEntity
import com.example.data.database.entity.GenreEntity
import com.example.data.database.entity.SongArtistCrossRef
import com.example.data.database.entity.TagEntity
import com.example.data.model.Song
import com.example.data.model.UserSettings
import com.example.data.repository.GenreOperationResult
import com.example.themes.AppThemeConfig
import com.example.themes.ThemePresets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class SettingsUiState(
    val settings: UserSettings = UserSettings(),
    val activeTheme: AppThemeConfig = ThemePresets.MinimalObsidian,
    val customThemes: List<AppThemeConfig> = emptyList(),
    val allTags: List<TagEntity> = emptyList(),
    val allGenres: List<GenreEntity> = emptyList(),
    val genreUsageCounts: Map<Long, Int> = emptyMap(),
    val pendingBackupPreview: BackupPreview? = null,
    val pendingHistoryRepairPreview: LegacyHistoryRepairPreview? = null,
    val pendingArtistRebuildPreview: ArtistRebuildPreview? = null,
    val allArtists: List<ArtistEntity> = emptyList(),
    val artistCrossRefs: List<SongArtistCrossRef> = emptyList(),
    val artistAliases: List<ArtistAliasEntity> = emptyList(),
    val artistExceptions: List<ArtistExceptionEntity> = emptyList(),
    val ambiguousSongs: List<Song> = emptyList(),
    val canUndoArtistEdit: Boolean = false,
    val undoArtistEditLabel: String? = null,
    val isExportingCatalogue: Boolean = false,
    val lastCatalogueExportSummary: CatalogueExportSummary? = null,
    val catalogueExportError: String? = null,
    val statusMessage: String? = null
)

class SettingsViewModel(private val container: AppContainer) : ViewModel() {

    private val statusMessage = MutableStateFlow<String?>(null)
    private val pendingBackupPreview = MutableStateFlow<BackupPreview?>(null)
    private val pendingHistoryRepairPreview = MutableStateFlow<LegacyHistoryRepairPreview?>(null)
    private val pendingArtistRebuildPreview = MutableStateFlow<ArtistRebuildPreview?>(null)
    private val catalogueExportState = MutableStateFlow(CatalogueExportUiStatus())
    private var pendingBackupUri: Uri? = null

    private data class CatalogueExportUiStatus(
        val isExporting: Boolean = false,
        val lastSummary: CatalogueExportSummary? = null,
        val errorMessage: String? = null
    )

    val uiState: StateFlow<SettingsUiState> = combine(
        container.settingsRepository.userSettings,
        container.settingsRepository.activeTheme,
        container.settingsRepository.customThemes,
        container.tagRepository.allTags,
        container.genreRepository.allGenres,
        container.genreRepository.allSongGenres,
        pendingBackupPreview,
        pendingHistoryRepairPreview,
        pendingArtistRebuildPreview,
        container.artistRepository.allArtists,
        container.artistRepository.allSongArtistCrossRefs,
        container.artistRepository.allAliases,
        container.artistRepository.allExceptions,
        container.musicRepository.observeAllSongs(),
        container.artistRepository.canUndo,
        container.artistRepository.lastUndoDescription,
        catalogueExportState,
        statusMessage
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val settings = values[0] as UserSettings
        val activeTheme = values[1] as AppThemeConfig
        @Suppress("UNCHECKED_CAST")
        val customThemes = values[2] as List<AppThemeConfig>
        @Suppress("UNCHECKED_CAST")
        val tags = values[3] as List<TagEntity>
        @Suppress("UNCHECKED_CAST")
        val genres = values[4] as List<GenreEntity>
        @Suppress("UNCHECKED_CAST")
        val songGenres = values[5] as List<com.example.data.database.entity.SongGenreCrossRef>
        val preview = values[6] as BackupPreview?
        val repairPreview = values[7] as LegacyHistoryRepairPreview?
        val artistRebuildPreview = values[8] as ArtistRebuildPreview?
        @Suppress("UNCHECKED_CAST")
        val artists = values[9] as List<ArtistEntity>
        @Suppress("UNCHECKED_CAST")
        val crossRefs = values[10] as List<SongArtistCrossRef>
        @Suppress("UNCHECKED_CAST")
        val aliases = values[11] as List<ArtistAliasEntity>
        @Suppress("UNCHECKED_CAST")
        val exceptions = values[12] as List<ArtistExceptionEntity>
        @Suppress("UNCHECKED_CAST")
        val songs = values[13] as List<Song>
        val canUndo = values[14] as Boolean
        val undoLabel = values[15] as String?
        val exportStatus = values[16] as CatalogueExportUiStatus
        val msg = values[17] as String?

        val counts = songGenres.groupingBy { it.genreId }.eachCount()
        val flaggedSongs = songs.filter {
            it.isArtistCreditAmbiguous || it.artistCredits.any { c -> c.isUnresolved }
        }

        SettingsUiState(
            settings = settings,
            activeTheme = activeTheme,
            customThemes = customThemes,
            allTags = tags,
            allGenres = genres,
            genreUsageCounts = counts,
            pendingBackupPreview = preview,
            pendingHistoryRepairPreview = repairPreview,
            pendingArtistRebuildPreview = artistRebuildPreview,
            allArtists = artists,
            artistCrossRefs = crossRefs,
            artistAliases = aliases,
            artistExceptions = exceptions,
            ambiguousSongs = flaggedSongs,
            canUndoArtistEdit = canUndo,
            undoArtistEditLabel = undoLabel,
            isExportingCatalogue = exportStatus.isExporting,
            lastCatalogueExportSummary = exportStatus.lastSummary,
            catalogueExportError = exportStatus.errorMessage,
            statusMessage = msg
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SettingsUiState()
    )

    fun selectTheme(themeId: String) {
        viewModelScope.launch {
            container.settingsRepository.selectTheme(themeId)
        }
    }

    fun saveCustomTheme(theme: AppThemeConfig, selectImmediately: Boolean = true) {
        viewModelScope.launch {
            container.settingsRepository.saveCustomTheme(theme, selectImmediately)
            statusMessage.value = "Saved theme '${theme.name}'."
        }
    }

    fun deleteCustomTheme(themeId: String) {
        viewModelScope.launch {
            container.settingsRepository.deleteCustomTheme(themeId)
            statusMessage.value = "Custom theme deleted."
        }
    }

    fun exportThemePreset(context: android.content.Context, uri: Uri, theme: AppThemeConfig) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val raw = com.example.themes.SkinCatalog.exportThemeJson(theme)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(raw.toByteArray(Charsets.UTF_8))
                } ?: error("Unable to open destination file.")
            }.onSuccess {
                statusMessage.value = "Exported '${theme.name}' preset JSON."
            }.onFailure { err ->
                statusMessage.value = "Theme export failed: ${err.message}"
            }
        }
    }

    fun importThemePreset(context: android.content.Context, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Unable to read selected file.")
                val imported = com.example.themes.SkinCatalog.importThemeJson(raw).getOrThrow()
                val uniqueId = "custom_${java.util.UUID.randomUUID().toString().take(8)}"
                val ready = imported.copy(id = uniqueId, isBuiltIn = false)
                container.settingsRepository.saveCustomTheme(ready, selectImmediately = true)
                ready
            }.onSuccess { saved ->
                statusMessage.value = "Imported & applied theme '${saved.name}'."
            }.onFailure { err ->
                statusMessage.value = "Could not import theme preset: ${err.message}"
            }
        }
    }

    fun updateSettings(transform: (UserSettings) -> UserSettings) {
        viewModelScope.launch {
            container.settingsRepository.updateSettings(transform)
        }
    }

    fun createTag(name: String, colorHex: Long) {
        if (name.isBlank()) return
        viewModelScope.launch {
            container.tagRepository.createOrGetTag(name, colorHex)
        }
    }

    fun deleteTag(tagId: Long) {
        viewModelScope.launch {
            container.tagRepository.deleteTag(tagId)
        }
    }

    fun createCustomGenre(name: String, colorHex: Long) {
        viewModelScope.launch {
            when (val res = container.genreRepository.createCustomGenre(name, colorHex)) {
                is GenreOperationResult.Success -> statusMessage.value = "Added genre '${res.genre.name}'."
                is GenreOperationResult.Error -> statusMessage.value = res.message
            }
        }
    }

    fun addPredefinedGenreToLibrary(name: String) {
        viewModelScope.launch {
            val genre = container.genreRepository.createOrGetGenre(name)
            if (genre != null) {
                statusMessage.value = "Genre '${genre.name}' ready in your collection."
            }
        }
    }

    fun renameGenre(genreId: Long, newName: String, colorHex: Long? = null) {
        viewModelScope.launch {
            when (val res = container.genreRepository.renameGenre(genreId, newName, colorHex)) {
                is GenreOperationResult.Success -> statusMessage.value = "Updated genre '${res.genre.name}'."
                is GenreOperationResult.Error -> statusMessage.value = res.message
            }
        }
    }

    fun deleteGenre(genreId: Long) {
        viewModelScope.launch {
            container.genreRepository.deleteGenre(genreId)
            statusMessage.value = "Genre deleted. Songs and listening history were preserved."
        }
    }

    fun mergeGenres(sourceGenreId: Long, targetGenreId: Long) {
        viewModelScope.launch {
            when (val res = container.genreRepository.mergeGenres(sourceGenreId, targetGenreId)) {
                is GenreOperationResult.Success -> {
                    statusMessage.value = "Merged genre into '${res.genre.name}'."
                }
                is GenreOperationResult.Error -> {
                    statusMessage.value = res.message
                }
            }
        }
    }

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            try {
                val count = container.backupManager.exportBackupToUri(uri)
                statusMessage.value = "Backup v3 exported ($count records saved)."
            } catch (e: Exception) {
                statusMessage.value = "Export failed: ${e.message}"
            }
        }
    }

    fun inspectBackupForRestore(uri: Uri) {
        viewModelScope.launch {
            try {
                val preview = container.backupManager.previewBackupFromUri(uri)
                pendingBackupUri = uri
                pendingBackupPreview.value = preview
            } catch (e: Exception) {
                pendingBackupUri = null
                pendingBackupPreview.value = null
                statusMessage.value = "Could not read backup file: ${e.message}"
            }
        }
    }

    fun confirmBackupRestore(mode: RestoreMode) {
        val uri = pendingBackupUri ?: return
        pendingBackupPreview.value = null
        pendingBackupUri = null
        viewModelScope.launch {
            try {
                val res = container.backupManager.importBackupFromUri(uri, mode)
                statusMessage.value =
                    "Restored ${res.playlistsRestored} playlists, ${res.genresRestored} genres, ${res.tagsRestored} tags, ${res.lyricsRestored} lyrics, ${res.journalsRestored} journal entries, ${res.sessionsRestored} sessions, ${res.overridesRestored} track ratings/edits, ${res.themesRestored} themes."
            } catch (e: Exception) {
                statusMessage.value = "Restore failed: ${e.message}"
            }
        }
    }

    fun cancelBackupRestore() {
        pendingBackupUri = null
        pendingBackupPreview.value = null
    }

    fun importBackup(uri: Uri, mode: RestoreMode = RestoreMode.MERGE) {
        viewModelScope.launch {
            try {
                val res = container.backupManager.importBackupFromUri(uri, mode)
                statusMessage.value =
                    "Restored ${res.playlistsRestored} playlists, ${res.genresRestored} genres, ${res.tagsRestored} tags, ${res.lyricsRestored} lyrics, ${res.journalsRestored} journals, ${res.sessionsRestored} sessions, ${res.themesRestored} themes."
            } catch (e: Exception) {
                statusMessage.value = "Restore failed: ${e.message}"
            }
        }
    }

    fun runMaintenanceNow(context: android.content.Context) {
        LibraryMaintenanceWorker.runOnceNow(context)
        statusMessage.value = "Background library & summary maintenance scheduled."
    }

    fun inspectLegacyHistoryRepair() {
        viewModelScope.launch {
            runCatching {
                val settings = container.settingsRepository.getSettingsOnce()
                container.analyticsRepository.previewLegacySeekSplitRepair(settings.qualifiedPlayMinSeconds)
            }.onSuccess { preview ->
                if (preview.splitChainsFound == 0) {
                    statusMessage.value = "Listening history is already clean — no scrub-split sessions found."
                } else {
                    pendingHistoryRepairPreview.value = preview
                }
            }.onFailure { err ->
                statusMessage.value = "Could not inspect listening history: ${err.message}"
            }
        }
    }

    fun confirmLegacyHistoryRepair() {
        pendingHistoryRepairPreview.value = null
        viewModelScope.launch {
            runCatching {
                val settings = container.settingsRepository.getSettingsOnce()
                container.analyticsRepository.repairLegacySeekSplitHistory(
                    qualifiedPlayMinSeconds = settings.qualifiedPlayMinSeconds,
                    createSafetyBackup = { container.backupManager.createPreRepairSafetyBackup() }
                )
            }.onSuccess { res ->
                if (res.chainsMerged == 0) {
                    statusMessage.value = "Listening history is already clean — no changes needed."
                } else {
                    val backupName = res.backupFilePath?.substringAfterLast('/') ?: "local safety backup"
                    statusMessage.value =
                        "Merged ${res.chainsMerged} split plays (${res.totalSessionsBefore} → ${res.totalSessionsAfter} sessions). Safety backup saved: $backupName."
                }
            }.onFailure { err ->
                statusMessage.value = "History repair aborted (safety backup required): ${err.message}"
            }
        }
    }

    fun cancelLegacyHistoryRepair() {
        pendingHistoryRepairPreview.value = null
    }

    fun addExcludedFolderPath(path: String) {
        val clean = com.example.data.scanner.FolderPathResolver.normalizeFolderPath(path)
        if (clean.isBlank()) {
            statusMessage.value = "Enter a valid relative folder path (e.g. Recordings/Voice)."
            return
        }
        viewModelScope.launch {
            container.settingsRepository.addExcludedFolderPath(clean)
            statusMessage.value = "Added excluded folder '$clean'. Tap Rescan Library to apply."
        }
    }

    fun removeExcludedFolderPath(path: String) {
        viewModelScope.launch {
            container.settingsRepository.removeExcludedFolderPath(path)
            statusMessage.value = "Removed '$path' from exclusions. Tap Rescan Library to include its tracks."
        }
    }

    fun rescanLibraryNow() {
        viewModelScope.launch {
            runCatching {
                val minSec = container.settingsRepository.getSettingsOnce().minScanDurationSec
                container.scanner.scanMediaStore(minSec)
            }.onSuccess { res ->
                statusMessage.value = "Rescan complete: ${res.totalAvailableCount} available tracks (${res.addedCount} added)."
            }.onFailure { err ->
                statusMessage.value = "Rescan failed: ${err.message}"
            }
        }
    }

    fun inspectArtistRebuild(includeUserEdited: Boolean = false) {
        viewModelScope.launch {
            runCatching {
                container.artistRepository.previewRebuildArtistIndex(includeUserEdited)
            }.onSuccess { preview ->
                pendingArtistRebuildPreview.value = preview
            }.onFailure { err ->
                statusMessage.value = "Could not inspect artist index: ${err.message}"
            }
        }
    }

    fun confirmArtistRebuild(forceOverwrite: Boolean = false) {
        pendingArtistRebuildPreview.value = null
        viewModelScope.launch {
            runCatching {
                container.artistRepository.rebuildArtistIndex(forceOverwrite)
            }.onSuccess { res ->
                statusMessage.value =
                    "Artist index rebuilt: ${res.songsProcessed} tracks processed, ${res.relationshipsCreated} links, ${res.skippedUserEdited} user-edited preserved, ${res.ambiguousCreditsCount} flagged for review."
            }.onFailure { err ->
                statusMessage.value = "Artist rebuild failed: ${err.message}"
            }
        }
    }

    fun cancelArtistRebuild() {
        pendingArtistRebuildPreview.value = null
    }

    fun renameArtist(artistId: Long, newName: String) {
        viewModelScope.launch {
            when (val res = container.artistRepository.renameArtist(artistId, newName)) {
                is ArtistOperationResult.Success -> statusMessage.value = res.message
                is ArtistOperationResult.Error -> statusMessage.value = res.message
            }
        }
    }

    fun mergeArtists(sourceArtistId: Long, targetArtistId: Long, registerSourceAsAlias: Boolean = true) {
        viewModelScope.launch {
            when (val res = container.artistRepository.mergeArtists(sourceArtistId, targetArtistId, registerSourceAsAlias)) {
                is ArtistOperationResult.Success -> statusMessage.value = res.message
                is ArtistOperationResult.Error -> statusMessage.value = res.message
            }
        }
    }

    fun addArtistAlias(artistId: Long, aliasName: String) {
        viewModelScope.launch {
            when (val res = container.artistRepository.addAlias(artistId, aliasName)) {
                is ArtistOperationResult.Success -> statusMessage.value = res.message
                is ArtistOperationResult.Error -> statusMessage.value = res.message
            }
        }
    }

    fun removeArtistAlias(aliasId: Long) {
        viewModelScope.launch {
            when (val res = container.artistRepository.removeAlias(aliasId)) {
                is ArtistOperationResult.Success -> statusMessage.value = res.message
                is ArtistOperationResult.Error -> statusMessage.value = res.message
            }
        }
    }

    fun addProtectedArtistException(rawCredit: String) {
        viewModelScope.launch {
            when (val res = container.artistRepository.addProtectedException(rawCredit)) {
                is ArtistOperationResult.Success -> statusMessage.value = res.message
                is ArtistOperationResult.Error -> statusMessage.value = res.message
            }
        }
    }

    fun removeProtectedArtistException(exceptionId: Long) {
        viewModelScope.launch {
            when (val res = container.artistRepository.removeProtectedException(exceptionId)) {
                is ArtistOperationResult.Success -> statusMessage.value = res.message
                is ArtistOperationResult.Error -> statusMessage.value = res.message
            }
        }
    }

    fun setSongArtistsManual(
        songId: Long,
        artistSpecs: List<Pair<String, ArtistRole>>,
        protectRawCredit: Boolean = false,
        markUnresolved: Boolean = false
    ) {
        viewModelScope.launch {
            when (
                val res = container.artistRepository.setSongArtistsManual(
                    songId = songId,
                    artistSpecs = artistSpecs,
                    protectRawCreditAsException = protectRawCredit,
                    markUnresolved = markUnresolved
                )
            ) {
                is ArtistOperationResult.Success -> statusMessage.value = res.message
                is ArtistOperationResult.Error -> statusMessage.value = res.message
            }
        }
    }

    fun removeArtistFromSong(songId: Long, artistId: Long) {
        viewModelScope.launch {
            when (val res = container.artistRepository.removeArtistFromSong(songId, artistId)) {
                is ArtistOperationResult.Success -> statusMessage.value = res.message
                is ArtistOperationResult.Error -> statusBannerOrMessage(res.message)
            }
        }
    }

    private fun statusBannerOrMessage(message: String) {
        statusMessage.value = message
    }

    fun markSongCreditUnresolved(songId: Long, unresolved: Boolean) {
        viewModelScope.launch {
            when (val res = container.artistRepository.markSongCreditUnresolved(songId, unresolved)) {
                is ArtistOperationResult.Success -> statusMessage.value = res.message
                is ArtistOperationResult.Error -> statusMessage.value = res.message
            }
        }
    }

    fun unlockAndReparseSongArtists(songId: Long) {
        viewModelScope.launch {
            when (val res = container.artistRepository.unlockAndReparseSong(songId)) {
                is ArtistOperationResult.Success -> statusMessage.value = res.message
                is ArtistOperationResult.Error -> statusMessage.value = res.message
            }
        }
    }

    fun undoLastArtistAction() {
        viewModelScope.launch {
            when (val res = container.artistRepository.undoLastAction()) {
                is ArtistOperationResult.Success -> statusMessage.value = res.message
                is ArtistOperationResult.Error -> statusMessage.value = res.message
            }
        }
    }

    fun exportCatalogueToUri(
        uri: Uri,
        format: CatalogueExportFormat,
        txtSortOrder: CatalogueTxtSortOrder,
        destinationLabel: String = "Saved via file picker"
    ) {
        if (catalogueExportState.value.isExporting) return
        catalogueExportState.value = CatalogueExportUiStatus(isExporting = true)
        viewModelScope.launch {
            runCatching {
                container.catalogueExporter.exportToUri(
                    uri = uri,
                    format = format,
                    txtSortOrder = txtSortOrder,
                    destinationLabel = destinationLabel
                )
            }.onSuccess { summary ->
                catalogueExportState.value = CatalogueExportUiStatus(
                    isExporting = false,
                    lastSummary = summary,
                    errorMessage = null
                )
                statusMessage.value = "Exported ${summary.totalSongs} songs as ${summary.format.shortLabel}."
            }.onFailure { err ->
                catalogueExportState.value = CatalogueExportUiStatus(
                    isExporting = false,
                    lastSummary = null,
                    errorMessage = err.message ?: "Unable to export music catalogue."
                )
            }
        }
    }

    fun exportCatalogueForShare(
        format: CatalogueExportFormat,
        txtSortOrder: CatalogueTxtSortOrder,
        onReady: (java.io.File, CatalogueExportSummary) -> Unit
    ) {
        if (catalogueExportState.value.isExporting) return
        catalogueExportState.value = CatalogueExportUiStatus(isExporting = true)
        viewModelScope.launch {
            runCatching {
                container.catalogueExporter.exportToShareCacheFile(
                    format = format,
                    txtSortOrder = txtSortOrder
                )
            }.onSuccess { (file, summary) ->
                catalogueExportState.value = CatalogueExportUiStatus(
                    isExporting = false,
                    lastSummary = summary,
                    errorMessage = null
                )
                onReady(file, summary)
            }.onFailure { err ->
                catalogueExportState.value = CatalogueExportUiStatus(
                    isExporting = false,
                    lastSummary = null,
                    errorMessage = err.message ?: "Unable to prepare catalogue file for sharing."
                )
            }
        }
    }

    fun clearCatalogueExportSummary() {
        catalogueExportState.value = catalogueExportState.value.copy(lastSummary = null)
    }

    fun clearCatalogueExportError() {
        catalogueExportState.value = catalogueExportState.value.copy(errorMessage = null)
    }

    fun clearStatusMessage() { statusMessage.value = null }
}
