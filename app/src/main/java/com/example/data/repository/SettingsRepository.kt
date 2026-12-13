package com.example.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.HomeSections
import com.example.data.model.PlaybackResumeSnapshot
import com.example.data.model.RepeatModePref
import com.example.data.model.UserSettings
import com.example.playback.SmartShuffleMode
import com.example.themes.AppThemeConfig
import com.example.themes.NowPlayingStyle
import com.example.themes.ThemePresets
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "personal_music_prefs")

class SettingsRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val settingsMutex = Mutex()

    private object Keys {
        val ACTIVE_THEME_ID = stringPreferencesKey("active_theme_id")
        val CUSTOM_THEMES_JSON = stringPreferencesKey("custom_themes_json")
        val SHUFFLE_ENABLED = booleanPreferencesKey("shuffle_enabled")
        val REPEAT_MODE = stringPreferencesKey("repeat_mode")
        val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
        val PAUSE_ON_FOCUS_LOSS = booleanPreferencesKey("pause_on_focus_loss")
        val GAPLESS_PLAYBACK = booleanPreferencesKey("gapless_playback")
        val MIN_SCAN_DURATION_SEC = intPreferencesKey("min_scan_duration_sec")
        val AUTO_SCAN_ON_LAUNCH = booleanPreferencesKey("auto_scan_on_launch")
        val SHOW_UNAVAILABLE_TRACKS = booleanPreferencesKey("show_unavailable_tracks")
        val QUALIFIED_PLAY_MIN_SEC = intPreferencesKey("qualified_play_min_sec")
        val TRACK_HISTORY = booleanPreferencesKey("track_history")
        val SAF_FOLDER_URIS = stringSetPreferencesKey("saf_folder_uris")
        val NOW_PLAYING_STYLE_OVERRIDE = stringPreferencesKey("now_playing_style_override")
        val NOW_PLAYING_ARTWORK_BACKGROUND = booleanPreferencesKey("now_playing_artwork_background")
        val HOME_SECTIONS_ORDER = stringPreferencesKey("home_sections_order")
        val HIDDEN_HOME_SECTIONS = stringSetPreferencesKey("hidden_home_sections")
        val HOME_LAYOUT_DENSITY = stringPreferencesKey("home_layout_density")
        val HOME_PLAYLIST_CARD_COUNT = intPreferencesKey("home_playlist_card_count")
        val HOME_GLANCE_METRICS = stringSetPreferencesKey("home_glance_metrics")
        val HAS_SEEN_QUEUE_GESTURE_HINT = booleanPreferencesKey("has_seen_queue_gesture_hint")
        val PLAYBACK_RESUME_SNAPSHOT_JSON = stringPreferencesKey("playback_resume_snapshot_json")
        val EXCLUDED_FOLDER_PATHS = stringSetPreferencesKey("excluded_folder_paths")
        val IGNORE_NOMEDIA_FOLDERS = booleanPreferencesKey("ignore_nomedia_folders")
        val RECENT_SEARCH_QUERIES_JSON = stringPreferencesKey("recent_search_queries_json")
        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_PRESET_NAME = stringPreferencesKey("eq_preset_name")
        val EQ_BAND_LEVELS_JSON = stringPreferencesKey("eq_band_levels_json")
        val BASS_BOOST_STRENGTH = intPreferencesKey("bass_boost_strength")
        val LOUDNESS_GAIN_MB = intPreferencesKey("loudness_gain_mb")
        val SLEEP_TIMER_FADE_OUT = booleanPreferencesKey("sleep_timer_fade_out")
        val SMART_SHUFFLE_MODE = stringPreferencesKey("smart_shuffle_mode")
    }

    val userSettings: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        val rawOrder = prefs[Keys.HOME_SECTIONS_ORDER].orEmpty()
        val parsedOrder = if (rawOrder.isBlank()) {
            HomeSections.DEFAULT_ORDER
        } else {
            val saved = rawOrder.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            val merged = (saved + HomeSections.DEFAULT_ORDER).distinct()
            merged.filter { it in HomeSections.DEFAULT_ORDER }
        }
        val overrideStyle = prefs[Keys.NOW_PLAYING_STYLE_OVERRIDE]?.let { raw ->
            runCatching { NowPlayingStyle.valueOf(raw) }.getOrNull()
        }
        val density = prefs[Keys.HOME_LAYOUT_DENSITY]?.let { raw ->
            runCatching { com.example.data.model.HomeLayoutDensity.valueOf(raw) }.getOrNull()
        } ?: com.example.data.model.HomeLayoutDensity.SPACIOUS
        val glanceMetrics = prefs[Keys.HOME_GLANCE_METRICS]
            ?: com.example.data.model.GlanceStatMetric.DEFAULT_NAMES
        UserSettings(
            activeThemeId = prefs[Keys.ACTIVE_THEME_ID] ?: ThemePresets.MinimalObsidian.id,
            shuffleEnabled = prefs[Keys.SHUFFLE_ENABLED] ?: false,
            repeatMode = prefs[Keys.REPEAT_MODE]?.let {
                runCatching { RepeatModePref.valueOf(it) }.getOrNull()
            } ?: RepeatModePref.OFF,
            playbackSpeed = prefs[Keys.PLAYBACK_SPEED] ?: 1.0f,
            pauseOnAudioFocusLoss = prefs[Keys.PAUSE_ON_FOCUS_LOSS] ?: true,
            gaplessPlayback = prefs[Keys.GAPLESS_PLAYBACK] ?: true,
            minScanDurationSec = prefs[Keys.MIN_SCAN_DURATION_SEC] ?: 5,
            autoScanOnLaunch = prefs[Keys.AUTO_SCAN_ON_LAUNCH] ?: true,
            showUnavailableTracks = prefs[Keys.SHOW_UNAVAILABLE_TRACKS] ?: true,
            qualifiedPlayMinSeconds = prefs[Keys.QUALIFIED_PLAY_MIN_SEC] ?: 30,
            trackListeningHistory = prefs[Keys.TRACK_HISTORY] ?: true,
            safFolderUris = prefs[Keys.SAF_FOLDER_URIS] ?: emptySet(),
            nowPlayingStyleOverride = overrideStyle,
            nowPlayingArtworkBackground = prefs[Keys.NOW_PLAYING_ARTWORK_BACKGROUND] ?: false,
            homeSectionsOrder = parsedOrder,
            hiddenHomeSections = prefs[Keys.HIDDEN_HOME_SECTIONS] ?: emptySet(),
            homeLayoutDensity = density,
            homePlaylistCardCount = (prefs[Keys.HOME_PLAYLIST_CARD_COUNT] ?: 8).coerceIn(3, 20),
            homeGlanceMetrics = glanceMetrics,
            hasSeenQueueGestureHint = prefs[Keys.HAS_SEEN_QUEUE_GESTURE_HINT] ?: false,
            excludedFolderPaths = prefs[Keys.EXCLUDED_FOLDER_PATHS] ?: emptySet(),
            ignoreNomediaFolders = prefs[Keys.IGNORE_NOMEDIA_FOLDERS] ?: true,
            recentSearchQueries = prefs[Keys.RECENT_SEARCH_QUERIES_JSON]?.let { raw ->
                runCatching { json.decodeFromString<List<String>>(raw) }.getOrNull()
            } ?: emptyList(),
            eqEnabled = prefs[Keys.EQ_ENABLED] ?: false,
            eqPresetName = prefs[Keys.EQ_PRESET_NAME] ?: "Flat",
            eqBandLevelsMb = prefs[Keys.EQ_BAND_LEVELS_JSON]?.let { raw ->
                runCatching { json.decodeFromString<List<Int>>(raw) }.getOrNull()
            } ?: emptyList(),
            bassBoostStrength = (prefs[Keys.BASS_BOOST_STRENGTH] ?: 0).coerceIn(0, 1000),
            loudnessGainMb = (prefs[Keys.LOUDNESS_GAIN_MB] ?: 0).coerceIn(0, 1500),
            sleepTimerFadeOutEnabled = prefs[Keys.SLEEP_TIMER_FADE_OUT] ?: true,
            smartShuffleMode = prefs[Keys.SMART_SHUFFLE_MODE]?.let { raw ->
                runCatching { SmartShuffleMode.valueOf(raw) }.getOrNull()
            } ?: SmartShuffleMode.BALANCED
        )
    }

    val customThemes: Flow<List<AppThemeConfig>> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.CUSTOM_THEMES_JSON].orEmpty()
        if (raw.isBlank()) {
            emptyList()
        } else {
            runCatching { json.decodeFromString<List<AppThemeConfig>>(raw) }.getOrDefault(emptyList())
        }
    }

    val activeTheme: Flow<AppThemeConfig> = combine(userSettings, customThemes) { settings, custom ->
        custom.firstOrNull { it.id == settings.activeThemeId }
            ?: ThemePresets.findBuiltIn(settings.activeThemeId)
            ?: ThemePresets.MinimalObsidian
    }

    suspend fun getSettingsOnce(): UserSettings = userSettings.first()

    suspend fun getCustomThemesOnce(): List<AppThemeConfig> = customThemes.first()

    suspend fun selectTheme(themeId: String) {
        context.dataStore.edit { it[Keys.ACTIVE_THEME_ID] = themeId }
    }

    suspend fun addSafFolderUri(treeUri: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.SAF_FOLDER_URIS] ?: emptySet()
            prefs[Keys.SAF_FOLDER_URIS] = current + treeUri
        }
    }

    suspend fun addExcludedFolderPath(folderPath: String) {
        val normalized = com.example.data.scanner.FolderPathResolver.normalizeFolderPath(folderPath)
        if (normalized.isBlank()) return
        updateSettings { it.copy(excludedFolderPaths = it.excludedFolderPaths + normalized) }
    }

    suspend fun removeExcludedFolderPath(folderPath: String) {
        val normalized = com.example.data.scanner.FolderPathResolver.normalizeFolderPath(folderPath)
        updateSettings {
            it.copy(
                excludedFolderPaths = it.excludedFolderPaths.filterNot { existing ->
                    existing.equals(normalized, ignoreCase = true)
                }.toSet()
            )
        }
    }

    suspend fun recordRecentSearchQuery(rawQuery: String) {
        val trimmed = rawQuery.trim()
        if (trimmed.length < 2) return
        updateSettings { settings ->
            val updated = (listOf(trimmed) + settings.recentSearchQueries.filterNot {
                it.equals(trimmed, ignoreCase = true)
            }).take(10)
            settings.copy(recentSearchQueries = updated)
        }
    }

    suspend fun clearRecentSearchQueries() {
        updateSettings { it.copy(recentSearchQueries = emptyList()) }
    }

    suspend fun saveCustomTheme(theme: AppThemeConfig, selectImmediately: Boolean = true) {
        val current = getCustomThemesOnce().toMutableList()
        val normalized = theme.copy(isBuiltIn = false)
        val idx = current.indexOfFirst { it.id == normalized.id }
        if (idx >= 0) {
            current[idx] = normalized
        } else {
            current.add(normalized)
        }
        context.dataStore.edit { prefs ->
            prefs[Keys.CUSTOM_THEMES_JSON] = json.encodeToString(current)
            if (selectImmediately) {
                prefs[Keys.ACTIVE_THEME_ID] = normalized.id
            }
        }
    }

    suspend fun deleteCustomTheme(themeId: String) {
        val current = getCustomThemesOnce().filterNot { it.id == themeId }
        context.dataStore.edit { prefs ->
            prefs[Keys.CUSTOM_THEMES_JSON] = json.encodeToString(current)
            if (prefs[Keys.ACTIVE_THEME_ID] == themeId) {
                prefs[Keys.ACTIVE_THEME_ID] = ThemePresets.MinimalObsidian.id
            }
        }
    }

    suspend fun replaceCustomThemes(themes: List<AppThemeConfig>) {
        context.dataStore.edit { prefs ->
            prefs[Keys.CUSTOM_THEMES_JSON] = json.encodeToString(themes)
        }
    }

    suspend fun updateSettings(transform: (UserSettings) -> UserSettings) {
        settingsMutex.withLock {
            val current = getSettingsOnce()
            val next = transform(current)
            context.dataStore.edit { prefs ->
                prefs[Keys.ACTIVE_THEME_ID] = next.activeThemeId
                prefs[Keys.SHUFFLE_ENABLED] = next.shuffleEnabled
                prefs[Keys.REPEAT_MODE] = next.repeatMode.name
                prefs[Keys.PLAYBACK_SPEED] = next.playbackSpeed
                prefs[Keys.PAUSE_ON_FOCUS_LOSS] = next.pauseOnAudioFocusLoss
                prefs[Keys.GAPLESS_PLAYBACK] = next.gaplessPlayback
                prefs[Keys.MIN_SCAN_DURATION_SEC] = next.minScanDurationSec
                prefs[Keys.AUTO_SCAN_ON_LAUNCH] = next.autoScanOnLaunch
                prefs[Keys.SHOW_UNAVAILABLE_TRACKS] = next.showUnavailableTracks
                prefs[Keys.QUALIFIED_PLAY_MIN_SEC] = next.qualifiedPlayMinSeconds
                prefs[Keys.TRACK_HISTORY] = next.trackListeningHistory
                prefs[Keys.SAF_FOLDER_URIS] = next.safFolderUris
                if (next.nowPlayingStyleOverride == null) {
                    prefs.remove(Keys.NOW_PLAYING_STYLE_OVERRIDE)
                } else {
                    prefs[Keys.NOW_PLAYING_STYLE_OVERRIDE] = next.nowPlayingStyleOverride.name
                }
                prefs[Keys.NOW_PLAYING_ARTWORK_BACKGROUND] = next.nowPlayingArtworkBackground
                prefs[Keys.HOME_SECTIONS_ORDER] = next.homeSectionsOrder.joinToString(",")
                prefs[Keys.HIDDEN_HOME_SECTIONS] = next.hiddenHomeSections
                prefs[Keys.HOME_LAYOUT_DENSITY] = next.homeLayoutDensity.name
                prefs[Keys.HOME_PLAYLIST_CARD_COUNT] = next.homePlaylistCardCount.coerceIn(3, 20)
                prefs[Keys.HOME_GLANCE_METRICS] = next.homeGlanceMetrics
                prefs[Keys.HAS_SEEN_QUEUE_GESTURE_HINT] = next.hasSeenQueueGestureHint
                prefs[Keys.EXCLUDED_FOLDER_PATHS] = next.excludedFolderPaths
                prefs[Keys.IGNORE_NOMEDIA_FOLDERS] = next.ignoreNomediaFolders
                prefs[Keys.RECENT_SEARCH_QUERIES_JSON] = json.encodeToString(next.recentSearchQueries.take(10))
                prefs[Keys.EQ_ENABLED] = next.eqEnabled
                prefs[Keys.EQ_PRESET_NAME] = next.eqPresetName
                prefs[Keys.EQ_BAND_LEVELS_JSON] = json.encodeToString(next.eqBandLevelsMb)
                prefs[Keys.BASS_BOOST_STRENGTH] = next.bassBoostStrength.coerceIn(0, 1000)
                prefs[Keys.LOUDNESS_GAIN_MB] = next.loudnessGainMb.coerceIn(0, 1500)
                prefs[Keys.SLEEP_TIMER_FADE_OUT] = next.sleepTimerFadeOutEnabled
                prefs[Keys.SMART_SHUFFLE_MODE] = next.smartShuffleMode.name
            }
        }
    }

    suspend fun savePlaybackResumeSnapshot(snapshot: PlaybackResumeSnapshot) {
        if (snapshot.songIds.isEmpty()) {
            clearPlaybackResumeSnapshot()
            return
        }
        context.dataStore.edit { prefs ->
            prefs[Keys.PLAYBACK_RESUME_SNAPSHOT_JSON] = json.encodeToString(snapshot)
        }
    }

    val playbackResumeSnapshot: Flow<PlaybackResumeSnapshot?> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.PLAYBACK_RESUME_SNAPSHOT_JSON].orEmpty()
        if (raw.isBlank()) null else runCatching { json.decodeFromString<PlaybackResumeSnapshot>(raw) }.getOrNull()
    }

    suspend fun getPlaybackResumeSnapshotOnce(): PlaybackResumeSnapshot? {
        val raw = context.dataStore.data.first()[Keys.PLAYBACK_RESUME_SNAPSHOT_JSON].orEmpty()
        if (raw.isBlank()) return null
        return runCatching { json.decodeFromString<PlaybackResumeSnapshot>(raw) }.getOrNull()
    }

    suspend fun clearPlaybackResumeSnapshot() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.PLAYBACK_RESUME_SNAPSHOT_JSON)
        }
    }
}
