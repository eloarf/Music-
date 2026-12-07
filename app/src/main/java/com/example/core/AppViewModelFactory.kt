package com.example.core

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.ui.analytics.AnalyticsViewModel
import com.example.ui.home.HomeViewModel
import com.example.ui.journal.JournalViewModel
import com.example.ui.library.LibraryViewModel
import com.example.ui.player.LyricsViewModel
import com.example.ui.playlists.PlaylistsViewModel
import com.example.ui.search.SearchViewModel
import com.example.ui.settings.SettingsViewModel

class AppViewModelFactory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(HomeViewModel::class.java) -> HomeViewModel(container) as T
            modelClass.isAssignableFrom(LibraryViewModel::class.java) -> LibraryViewModel(container) as T
            modelClass.isAssignableFrom(PlaylistsViewModel::class.java) -> PlaylistsViewModel(container) as T
            modelClass.isAssignableFrom(AnalyticsViewModel::class.java) -> AnalyticsViewModel(container) as T
            modelClass.isAssignableFrom(SettingsViewModel::class.java) -> SettingsViewModel(container) as T
            modelClass.isAssignableFrom(LyricsViewModel::class.java) -> LyricsViewModel(container) as T
            modelClass.isAssignableFrom(JournalViewModel::class.java) -> JournalViewModel(container) as T
            modelClass.isAssignableFrom(SearchViewModel::class.java) -> SearchViewModel(container) as T
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
