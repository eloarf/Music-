package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
object HomeRoute

@Serializable
object LibraryRoute

@Serializable
object PlaylistsRoute

@Serializable
object StatsRoute

@Serializable
object SettingsRoute

@Serializable
object NowPlayingRoute

@Serializable
object ThemeStudioRoute

@Serializable
object WrappedReportRoute

@Serializable
data class PlaylistDetailRoute(val playlistId: Long)

@Serializable
object TagManagerRoute
