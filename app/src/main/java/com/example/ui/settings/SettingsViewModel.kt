package com.example.ui.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.backup.LibraryMaintenanceWorker
import com.example.core.AppContainer
import com.example.data.database.entity.TagEntity
import com.example.data.model.UserSettings
import com.example.themes.AppThemeConfig
import com.example.themes.ThemePresets
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val settings: UserSettings = UserSettings(),
    val activeTheme: AppThemeConfig = ThemePresets.MinimalObsidian,
    val customThemes: List<AppThemeConfig> = emptyList(),
    val allTags: List<TagEntity> = emptyList(),
    val statusMessage: String? = null
)

class SettingsViewModel(private val container: AppContainer) : ViewModel() {

    private val statusMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<SettingsUiState> = combine(
        container.settingsRepository.userSettings,
        container.settingsRepository.activeTheme,
        container.settingsRepository.customThemes,
        container.tagRepository.allTags,
        statusMessage
    ) { settings, activeTheme, customThemes, tags, msg ->
        SettingsUiState(
            settings = settings,
            activeTheme = activeTheme,
            customThemes = customThemes,
            allTags = tags,
            statusMessage = msg
        )
    }.stateIn(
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

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            try {
                val count = container.backupManager.exportBackupToUri(uri)
                statusMessage.value = "Backup exported ($count records saved)."
            } catch (e: Exception) {
                statusMessage.value = "Export failed: ${e.message}"
            }
        }
    }

    fun importBackup(uri: Uri) {
        viewModelScope.launch {
            try {
                val res = container.backupManager.importBackupFromUri(uri)
                statusMessage.value =
                    "Restored ${res.playlistsRestored} playlists, ${res.tagsRestored} tags, ${res.sessionsRestored} sessions, ${res.themesRestored} themes."
            } catch (e: Exception) {
                statusMessage.value = "Restore failed: ${e.message}"
            }
        }
    }

    fun runMaintenanceNow(context: android.content.Context) {
        LibraryMaintenanceWorker.runOnceNow(context)
        statusMessage.value = "Background library & summary maintenance scheduled."
    }

    fun clearStatusMessage() { statusMessage.value = null }
}
