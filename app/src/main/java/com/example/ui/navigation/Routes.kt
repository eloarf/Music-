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
data class AlbumDetailRoute(val albumName: String, val artistName: String)

@Serializable
data class ArtistDetailRoute(val artistName: String)

@Serializable
object TagManagerRoute

@Serializable
data class TagDetailRoute(val tagName: String)

@Serializable
object GenreManagerRoute

@Serializable
data class GenreDetailRoute(val genreId: Long)

@Serializable
data class LyricsRoute(val songId: Long = -1L)

@Serializable
object JournalRoute

@Serializable
object DiscoveryRoute

@Serializable
object DuplicatesRoute

@Serializable
object SearchRoute

@Serializable
object EqualizerRoute

@Serializable
object ArtistManagerRoute
