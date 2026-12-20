package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.backup.CatalogueExportFormat
import com.example.backup.CatalogueTxtSortOrder
import com.example.backup.MusicCatalogueExporter
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.core.AppViewModelFactory
import com.example.data.model.Song
import com.example.data.scanner.PhysicalDeleteOutcome
import com.example.data.scanner.PhysicalFileDeleter
import com.example.themes.ThemePresets
import com.example.ui.analytics.AnalyticsViewModel
import com.example.ui.analytics.StatisticsScreen
import com.example.ui.analytics.WrappedReportScreen
import com.example.ui.components.AddGenresDialog
import com.example.ui.components.JournalEntryEditorDialog
import com.example.ui.components.PersistentMiniPlayer
import com.example.ui.components.PlaylistPickerDialog
import com.example.ui.components.SongActionBottomSheet
import com.example.ui.components.SongDetailsDialog
import com.example.ui.components.SongListeningHistoryDialog
import com.example.ui.components.TagPickerDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.ui.artists.ArtistCreditEditorDialog
import com.example.ui.artists.ArtistManagerScreen
import com.example.ui.home.HomeScreen
import com.example.ui.home.HomeViewModel
import com.example.ui.journal.JournalScreen
import com.example.ui.journal.JournalViewModel
import com.example.ui.library.AlbumDetailScreen
import com.example.ui.library.ArtistDetailScreen
import com.example.ui.library.DiscoveryScreen
import com.example.ui.library.DuplicatesScreen
import com.example.ui.library.GenreDetailScreen
import com.example.ui.library.LibraryScreen
import com.example.ui.library.LibraryViewModel
import com.example.ui.library.TagDetailScreen
import com.example.ui.navigation.AlbumDetailRoute
import com.example.ui.navigation.ArtistDetailRoute
import com.example.ui.navigation.ArtistManagerRoute
import com.example.ui.navigation.DiscoveryRoute
import com.example.ui.navigation.DuplicatesRoute
import com.example.ui.navigation.EqualizerRoute
import com.example.ui.navigation.GenreDetailRoute
import com.example.ui.navigation.GenreManagerRoute
import com.example.ui.navigation.HomeRoute
import com.example.ui.navigation.JournalRoute
import com.example.ui.navigation.LibraryRoute
import com.example.ui.navigation.LyricsRoute
import com.example.ui.navigation.NowPlayingRoute
import com.example.ui.navigation.PlaylistDetailRoute
import com.example.ui.navigation.PlaylistsRoute
import com.example.ui.navigation.SearchRoute
import com.example.ui.navigation.SettingsRoute
import com.example.ui.navigation.StatsRoute
import com.example.ui.navigation.TagDetailRoute
import com.example.ui.navigation.TagManagerRoute
import com.example.ui.navigation.ThemeStudioRoute
import com.example.ui.navigation.WrappedReportRoute
import com.example.ui.player.EqualizerScreen
import com.example.ui.player.LyricsScreen
import com.example.ui.player.LyricsViewModel
import com.example.ui.player.NowPlayingScreen
import com.example.ui.playlists.PlaylistDetailScreen
import com.example.ui.playlists.PlaylistsScreen
import com.example.ui.playlists.PlaylistsViewModel
import com.example.ui.search.SearchScreen
import com.example.ui.search.SearchViewModel
import com.example.ui.settings.GenreManagerScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.SettingsViewModel
import com.example.ui.settings.TagManagerScreen
import com.example.ui.settings.ThemeStudioScreen
import com.example.ui.theme.LocalPersonalThemeTokens
import com.example.ui.theme.PersonalMusicTheme

private data class TopNavItem(
    val route: Any,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
)

class MainActivity : ComponentActivity() {
    private val openNowPlayingSignal = mutableIntStateOf(0)
    private val shortcutActionSignal = mutableStateOf<Pair<Int, String>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        com.example.backup.LibraryMaintenanceWorker.schedulePeriodic(applicationContext)
        processLaunchIntent(intent)
        val appContainer = (application as PersonalMusicApp).container
        val vmFactory = AppViewModelFactory(appContainer)

        setContent {
            val activeTheme by appContainer.settingsRepository.activeTheme
                .collectAsStateWithLifecycle(initialValue = ThemePresets.MinimalObsidian)

            PersonalMusicTheme(themeConfig = activeTheme) {
                PersonalMusicRoot(
                    appContainer = appContainer,
                    vmFactory = vmFactory,
                    openNowPlayingTrigger = openNowPlayingSignal.intValue,
                    shortcutActionEvent = shortcutActionSignal.value
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        processLaunchIntent(intent)
    }

    private fun processLaunchIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(EXTRA_OPEN_NOW_PLAYING, false)) {
            openNowPlayingSignal.intValue++
        }
        val action = intent.action
        if (action == ACTION_SHORTCUT_SEARCH ||
            action == ACTION_SHORTCUT_LIBRARY ||
            action == ACTION_SHORTCUT_SHUFFLE_ALL ||
            action == ACTION_SHORTCUT_NOW_PLAYING
        ) {
            val nextSeq = (shortcutActionSignal.value?.first ?: 0) + 1
            shortcutActionSignal.value = nextSeq to action
        }
    }

    companion object {
        const val EXTRA_OPEN_NOW_PLAYING = "com.example.extra.OPEN_NOW_PLAYING"
        const val ACTION_SHORTCUT_SEARCH = "com.example.action.SHORTCUT_SEARCH"
        const val ACTION_SHORTCUT_LIBRARY = "com.example.action.SHORTCUT_LIBRARY"
        const val ACTION_SHORTCUT_SHUFFLE_ALL = "com.example.action.SHORTCUT_SHUFFLE_ALL"
        const val ACTION_SHORTCUT_NOW_PLAYING = "com.example.action.SHORTCUT_NOW_PLAYING"
    }
}

@Composable
private fun PersonalMusicRoot(
    appContainer: com.example.core.AppContainer,
    vmFactory: AppViewModelFactory,
    openNowPlayingTrigger: Int,
    shortcutActionEvent: Pair<Int, String>?
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val uiScope = rememberCoroutineScope()

    val homeViewModel: HomeViewModel = viewModel(factory = vmFactory)
    val libraryViewModel: LibraryViewModel = viewModel(factory = vmFactory)
    val playlistsViewModel: PlaylistsViewModel = viewModel(factory = vmFactory)
    val analyticsViewModel: AnalyticsViewModel = viewModel(factory = vmFactory)
    val settingsViewModel: SettingsViewModel = viewModel(factory = vmFactory)
    val lyricsViewModel: LyricsViewModel = viewModel(factory = vmFactory)
    val journalViewModel: JournalViewModel = viewModel(factory = vmFactory)
    val searchViewModel: SearchViewModel = viewModel(factory = vmFactory)

    val playbackState by appContainer.playbackController.uiState.collectAsStateWithLifecycle()
    val libraryState by libraryViewModel.uiState.collectAsStateWithLifecycle()
    val settingsState by settingsViewModel.uiState.collectAsStateWithLifecycle()
    val journalState by journalViewModel.uiState.collectAsStateWithLifecycle()

    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
        )
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = {}
    )

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            hasAudioPermission = granted
            if (granted) {
                libraryViewModel.scanDevice()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
    )

    val safFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
        onResult = { uris ->
            if (uris.isNotEmpty()) {
                libraryViewModel.importFiles(uris)
            }
        }
    )

    val safFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
        onResult = { treeUri ->
            if (treeUri != null) {
                libraryViewModel.importFolder(treeUri)
            }
        }
    )

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
        onResult = { uri ->
            if (uri != null) settingsViewModel.exportBackup(uri)
        }
    )

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            if (uri != null) settingsViewModel.inspectBackupForRestore(uri)
        }
    )

    var pendingCatalogueFormat by remember { mutableStateOf(CatalogueExportFormat.CSV) }
    var pendingCatalogueSortOrder by remember { mutableStateOf(CatalogueTxtSortOrder.ARTIST) }
    var pendingCatalogueFileName by remember { mutableStateOf("") }

    val exportCatalogueCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(CatalogueExportFormat.CSV.mimeType),
        onResult = { uri ->
            if (uri != null) {
                settingsViewModel.exportCatalogueToUri(
                    uri = uri,
                    format = CatalogueExportFormat.CSV,
                    txtSortOrder = pendingCatalogueSortOrder,
                    destinationLabel = pendingCatalogueFileName.ifBlank { "Saved CSV file" }
                )
            }
        }
    )
    val exportCatalogueJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(CatalogueExportFormat.JSON.mimeType),
        onResult = { uri ->
            if (uri != null) {
                settingsViewModel.exportCatalogueToUri(
                    uri = uri,
                    format = CatalogueExportFormat.JSON,
                    txtSortOrder = pendingCatalogueSortOrder,
                    destinationLabel = pendingCatalogueFileName.ifBlank { "Saved JSON file" }
                )
            }
        }
    )
    val exportCatalogueTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(CatalogueExportFormat.TXT.mimeType),
        onResult = { uri ->
            if (uri != null) {
                settingsViewModel.exportCatalogueToUri(
                    uri = uri,
                    format = CatalogueExportFormat.TXT,
                    txtSortOrder = pendingCatalogueSortOrder,
                    destinationLabel = pendingCatalogueFileName.ifBlank { "Saved TXT file" }
                )
            }
        }
    )

    // Auto-scan on launch if enabled & permission already granted
    LaunchedEffect(hasAudioPermission, settingsState.settings.autoScanOnLaunch) {
        if (hasAudioPermission && settingsState.settings.autoScanOnLaunch) {
            homeViewModel.scanMediaStore()
        }
    }

    var pendingPermanentDeleteSong by remember { mutableStateOf<Song?>(null) }
    val permanentDeleteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
        onResult = { result ->
            val target = pendingPermanentDeleteSong
            pendingPermanentDeleteSong = null
            if (result.resultCode == Activity.RESULT_OK && target != null) {
                libraryViewModel.deleteSongFromLibrary(target.id)
                uiScope.launch {
                    snackbarHostState.showSnackbar("Deleted '${target.title}' from device storage")
                }
            }
        }
    )

    val handlePermanentDelete: (Song) -> Unit = { song ->
        when (val outcome = PhysicalFileDeleter.deleteSongFile(context, song.audioUri, song.sourceType)) {
            PhysicalDeleteOutcome.Deleted -> {
                libraryViewModel.deleteSongFromLibrary(song.id)
                uiScope.launch {
                    snackbarHostState.showSnackbar("Deleted '${song.title}' from device storage")
                }
            }
            is PhysicalDeleteOutcome.RequiresConfirmation -> {
                pendingPermanentDeleteSong = song
                permanentDeleteLauncher.launch(IntentSenderRequest.Builder(outcome.intentSender).build())
            }
            is PhysicalDeleteOutcome.Failed -> {
                uiScope.launch {
                    snackbarHostState.showSnackbar(outcome.reason)
                }
            }
        }
    }

    // Surface playback errors cleanly
    LaunchedEffect(playbackState.errorMessage) {
        playbackState.errorMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            appContainer.playbackController.clearError()
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = navBackStackEntry?.destination

    var lastConsumedNowPlayingTrigger by remember { mutableIntStateOf(0) }
    LaunchedEffect(openNowPlayingTrigger, playbackState.currentSong?.id) {
        if (openNowPlayingTrigger > lastConsumedNowPlayingTrigger && playbackState.currentSong != null) {
            lastConsumedNowPlayingTrigger = openNowPlayingTrigger
            if (currentDest?.hasRoute<NowPlayingRoute>() != true) {
                navController.navigate(NowPlayingRoute) {
                    launchSingleTop = true
                }
            }
        }
    }

    var lastConsumedShortcutSeq by remember { mutableIntStateOf(0) }
    LaunchedEffect(shortcutActionEvent) {
        val event = shortcutActionEvent ?: return@LaunchedEffect
        if (event.first <= lastConsumedShortcutSeq) return@LaunchedEffect
        lastConsumedShortcutSeq = event.first
        when (event.second) {
            MainActivity.ACTION_SHORTCUT_SEARCH -> {
                navController.navigate(SearchRoute) { launchSingleTop = true }
            }
            MainActivity.ACTION_SHORTCUT_LIBRARY -> {
                navController.navigate(LibraryRoute) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
            MainActivity.ACTION_SHORTCUT_SHUFFLE_ALL -> {
                val available = withContext(Dispatchers.IO) {
                    appContainer.musicRepository.observeAllSongs().first().filter { it.isAvailable }
                }
                if (available.isNotEmpty()) {
                    appContainer.playbackController.playShuffled(available, "HOME_SHUFFLE")
                    navController.navigate(NowPlayingRoute) { launchSingleTop = true }
                }
            }
            MainActivity.ACTION_SHORTCUT_NOW_PLAYING -> {
                if (playbackState.currentSong != null) {
                    navController.navigate(NowPlayingRoute) { launchSingleTop = true }
                } else {
                    val snap = withContext(Dispatchers.IO) {
                        appContainer.settingsRepository.getPlaybackResumeSnapshotOnce()
                    }
                    if (snap != null && snap.songIds.isNotEmpty()) {
                        appContainer.playbackController.resumeFromSnapshot(snap)
                        navController.navigate(NowPlayingRoute) { launchSingleTop = true }
                    }
                }
            }
        }
    }

    val topNavItems = remember {
        listOf(
            TopNavItem(HomeRoute, R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
            TopNavItem(LibraryRoute, R.string.nav_library, Icons.Filled.LibraryMusic, Icons.Outlined.LibraryMusic, "nav_library"),
            TopNavItem(PlaylistsRoute, R.string.nav_playlists, Icons.AutoMirrored.Filled.QueueMusic, Icons.AutoMirrored.Outlined.QueueMusic, "nav_playlists"),
            TopNavItem(StatsRoute, R.string.nav_stats, Icons.Filled.BarChart, Icons.Outlined.BarChart, "nav_stats"),
            TopNavItem(SettingsRoute, R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
        )
    }

    val isTopLevelScreen = currentDest?.let { dest ->
        dest.hasRoute<HomeRoute>() ||
            dest.hasRoute<LibraryRoute>() ||
            dest.hasRoute<PlaylistsRoute>() ||
            dest.hasRoute<StatsRoute>() ||
            dest.hasRoute<SettingsRoute>()
    } ?: true

    val showMiniPlayer = playbackState.currentSong != null &&
        currentDest?.hasRoute<NowPlayingRoute>() != true &&
        currentDest?.hasRoute<LyricsRoute>() != true &&
        currentDest?.hasRoute<ThemeStudioRoute>() != true &&
        currentDest?.hasRoute<WrappedReportRoute>() != true &&
        currentDest?.hasRoute<EqualizerRoute>() != true

    var homeMoreSong by remember { mutableStateOf<Song?>(null) }
    var homeGenreSong by remember { mutableStateOf<Song?>(null) }
    var homeTagSong by remember { mutableStateOf<Song?>(null) }
    var homePlaylistSong by remember { mutableStateOf<Song?>(null) }
    var homeDetailsSong by remember { mutableStateOf<Song?>(null) }
    var homeArtistEditorSong by remember { mutableStateOf<Song?>(null) }
    var homeHistorySong by remember { mutableStateOf<Song?>(null) }
    var homeDeleteSong by remember { mutableStateOf<Song?>(null) }
    var quickJournalSong by remember { mutableStateOf<Song?>(null) }

    val playNextWithUndo: (Song) -> Unit = { song ->
        val token = appContainer.playbackController.playNextWithToken(song)
        if (token != null) {
            uiScope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                val res = snackbarHostState.showSnackbar(
                    message = "Playing \"${song.title}\" next",
                    actionLabel = "Undo",
                    duration = SnackbarDuration.Short
                )
                if (res == SnackbarResult.ActionPerformed) {
                    appContainer.playbackController.removeQueueItemAtToken(token, song.id)
                }
            }
        }
    }

    val addToQueueWithUndo: (Song) -> Unit = { song ->
        val token = appContainer.playbackController.addToQueueWithToken(song)
        if (token != null) {
            uiScope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                val res = snackbarHostState.showSnackbar(
                    message = "Added \"${song.title}\" to queue",
                    actionLabel = "Undo",
                    duration = SnackbarDuration.Short
                )
                if (res == SnackbarResult.ActionPerformed) {
                    appContainer.playbackController.removeQueueItemAtToken(token, song.id)
                }
            }
        }
    }

    val tokens = LocalPersonalThemeTokens.current

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = tokens.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (isTopLevelScreen || showMiniPlayer) {
                Column {
                    if (showMiniPlayer) {
                        PersistentMiniPlayer(
                            playbackState = playbackState,
                            progressFlow = appContainer.playbackController.progressFlow,
                            onOpenNowPlaying = { navController.navigate(NowPlayingRoute) },
                            onTogglePlayPause = { appContainer.playbackController.togglePlayPause() },
                            onSkipNext = { appContainer.playbackController.skipNext() },
                            onSkipPrevious = { appContainer.playbackController.skipPrevious() },
                            onToggleFavorite = { songId -> libraryViewModel.toggleFavorite(songId) }
                        )
                    }
                    if (isTopLevelScreen) {
                        val navStyle = tokens.componentStyle.navBarStyle
                        val navBg = when (navStyle) {
                            com.example.themes.NavBarStyle.HARDWARE_DECK -> tokens.surfaceVariant
                            com.example.themes.NavBarStyle.BRUTAL_STRIP -> tokens.background
                            com.example.themes.NavBarStyle.SYMMETRICAL_TABS -> tokens.surface
                            else -> tokens.surface
                        }
                        val navModifier = when (navStyle) {
                            com.example.themes.NavBarStyle.FLOATING_DOCK -> Modifier
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                .clip(tokens.cardShape)
                                .border(
                                    1.25.dp,
                                    tokens.primary.copy(alpha = 0.45f),
                                    tokens.cardShape
                                )
                            com.example.themes.NavBarStyle.BRUTAL_STRIP -> Modifier
                                .border(2.dp, tokens.primary)
                            com.example.themes.NavBarStyle.HARDWARE_DECK,
                            com.example.themes.NavBarStyle.SYMMETRICAL_TABS -> Modifier
                                .border(1.dp, tokens.cardBorderColor)
                            com.example.themes.NavBarStyle.MINIMAL_LINE -> Modifier
                        }
                        NavigationBar(
                            modifier = navModifier,
                            containerColor = navBg,
                            contentColor = tokens.onSurface
                        ) {
                            topNavItems.forEach { item ->
                                val selected = when (item.route) {
                                    is HomeRoute -> currentDest?.hasRoute<HomeRoute>() == true
                                    is LibraryRoute -> currentDest?.hasRoute<LibraryRoute>() == true
                                    is PlaylistsRoute -> currentDest?.hasRoute<PlaylistsRoute>() == true
                                    is StatsRoute -> currentDest?.hasRoute<StatsRoute>() == true
                                    is SettingsRoute -> currentDest?.hasRoute<SettingsRoute>() == true
                                    else -> false
                                }
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(item.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = stringResource(item.labelRes)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(item.labelRes),
                                            style = tokens.metadataTextStyle,
                                            maxLines = 1
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = tokens.primary,
                                        selectedTextColor = tokens.primary,
                                        indicatorColor = tokens.primary.copy(alpha = 0.16f),
                                        unselectedIconColor = tokens.mutedText,
                                        unselectedTextColor = tokens.mutedText
                                    ),
                                    modifier = Modifier.testTag(item.tag)
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            NavHost(
                navController = navController,
                startDestination = HomeRoute,
                enterTransition = { fadeIn(animationSpec = tween(160, easing = FastOutSlowInEasing)) },
                exitTransition = { fadeOut(animationSpec = tween(120)) },
                popEnterTransition = { fadeIn(animationSpec = tween(160, easing = FastOutSlowInEasing)) },
                popExitTransition = { fadeOut(animationSpec = tween(120)) }
            ) {
                composable<HomeRoute> {
                    HomeScreen(
                        viewModel = homeViewModel,
                        playbackState = playbackState,
                        hasAudioPermission = hasAudioPermission,
                        onRequestPermission = { audioPermissionLauncher.launch(audioPermission) },
                        onImportFiles = { safFilesLauncher.launch(arrayOf("audio/*")) },
                        onImportFolder = { safFolderLauncher.launch(null) },
                        onPlaySongs = { songs, idx, src ->
                            appContainer.playbackController.playSongs(songs, idx, src)
                        },
                        onTogglePlayPause = { appContainer.playbackController.togglePlayPause() },
                        onOpenPlaylist = { playlistId ->
                            navController.navigate(PlaylistDetailRoute(playlistId))
                        },
                        onOpenAlbum = { albumName, artistName ->
                            navController.navigate(AlbumDetailRoute(albumName, artistName))
                        },
                        onOpenGenre = { genreId ->
                            navController.navigate(GenreDetailRoute(genreId))
                        },
                        onOpenArtist = { artistName ->
                            navController.navigate(ArtistDetailRoute(artistName))
                        },
                        onOpenWrapped = { navController.navigate(WrappedReportRoute) },
                        onOpenThemeStudio = { navController.navigate(ThemeStudioRoute) },
                        onOpenSettings = {
                            navController.navigate(SettingsRoute) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onOpenLibrary = {
                            navController.navigate(LibraryRoute) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onOpenSearch = {
                            navController.navigate(SearchRoute) {
                                launchSingleTop = true
                            }
                        },
                        onOpenDiscovery = { navController.navigate(DiscoveryRoute) },
                        onOpenJournal = { navController.navigate(JournalRoute) },
                        onOpenDuplicates = { navController.navigate(DuplicatesRoute) },
                        onOpenSongMore = { song -> homeMoreSong = song },
                        onPlayNext = playNextWithUndo,
                        onAddToQueue = addToQueueWithUndo
                    )
                }

                composable<LibraryRoute> {
                    LibraryScreen(
                        viewModel = libraryViewModel,
                        playbackState = playbackState,
                        hasAudioPermission = hasAudioPermission,
                        onRequestPermission = { audioPermissionLauncher.launch(audioPermission) },
                        onImportFiles = { safFilesLauncher.launch(arrayOf("audio/*")) },
                        onImportFolder = { safFolderLauncher.launch(null) },
                        onPlaySongs = { songs, idx, src ->
                            appContainer.playbackController.playSongs(songs, idx, src)
                        },
                        onPlayNext = playNextWithUndo,
                        onAddToQueue = addToQueueWithUndo,
                        onOpenAlbum = { albumName, artistName ->
                            navController.navigate(AlbumDetailRoute(albumName, artistName))
                        },
                        onOpenGenre = { genreId ->
                            navController.navigate(GenreDetailRoute(genreId))
                        },
                        onOpenGenreManager = { navController.navigate(GenreManagerRoute) },
                        onOpenDiscovery = { navController.navigate(DiscoveryRoute) },
                        onOpenDuplicates = { navController.navigate(DuplicatesRoute) },
                        onOpenLyrics = { songId -> navController.navigate(LyricsRoute(songId)) },
                        onOpenJournalForSong = { song -> quickJournalSong = song },
                        onOpenArtist = { artistName ->
                            navController.navigate(ArtistDetailRoute(artistName))
                        },
                        onOpenArtistManager = {
                            navController.navigate(ArtistManagerRoute)
                        },
                        onOpenGlobalSearch = {
                            navController.navigate(SearchRoute) {
                                launchSingleTop = true
                            }
                        },
                        onAddMultipleToQueue = { songs ->
                            appContainer.playbackController.addSongsToQueue(songs)
                            uiScope.launch {
                                snackbarHostState.showSnackbar("Added ${songs.size} track(s) to queue")
                            }
                        },
                        onDeleteFilePermanently = handlePermanentDelete
                    )
                }

                composable<SearchRoute> {
                    SearchScreen(
                        viewModel = searchViewModel,
                        playbackState = playbackState,
                        onBack = { navController.popBackStack() },
                        onPlaySongs = { songs, idx, src ->
                            appContainer.playbackController.playSongs(songs, idx, src)
                        },
                        onOpenAlbum = { albumName, artistName ->
                            navController.navigate(AlbumDetailRoute(albumName, artistName))
                        },
                        onOpenArtist = { artistName ->
                            navController.navigate(ArtistDetailRoute(artistName))
                        },
                        onOpenPlaylist = { playlistId ->
                            navController.navigate(PlaylistDetailRoute(playlistId))
                        },
                        onOpenGenre = { genreId ->
                            navController.navigate(GenreDetailRoute(genreId))
                        },
                        onOpenLyrics = { songId ->
                            navController.navigate(LyricsRoute(songId))
                        },
                        onOpenJournal = {
                            navController.navigate(JournalRoute)
                        },
                        onOpenSongMore = { song ->
                            homeMoreSong = song
                        }
                    )
                }

                composable<EqualizerRoute> {
                    EqualizerScreen(
                        effectsManager = appContainer.audioEffectsManager,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<DiscoveryRoute> {
                    DiscoveryScreen(
                        viewModel = libraryViewModel,
                        playbackState = playbackState,
                        onBack = { navController.popBackStack() },
                        onPlaySongs = { songs, idx, src ->
                            appContainer.playbackController.playSongs(songs, idx, src)
                        },
                        onShuffleSongs = { songs, src ->
                            appContainer.playbackController.playShuffled(songs, src)
                        },
                        onOpenLyrics = { songId -> navController.navigate(LyricsRoute(songId)) }
                    )
                }

                composable<DuplicatesRoute> {
                    DuplicatesScreen(
                        viewModel = libraryViewModel,
                        onBack = { navController.popBackStack() },
                        onPlaySong = { song ->
                            appContainer.playbackController.playSongs(listOf(song), 0, "DUPLICATES")
                        }
                    )
                }

                composable<AlbumDetailRoute> { backStackEntry ->
                    val route: AlbumDetailRoute = backStackEntry.toRoute()
                    AlbumDetailScreen(
                        albumName = route.albumName,
                        artistName = route.artistName,
                        viewModel = libraryViewModel,
                        playbackState = playbackState,
                        onBack = { navController.popBackStack() },
                        onPlaySongs = { songs, idx, src ->
                            appContainer.playbackController.playSongs(songs, idx, src)
                        },
                        onShuffleSongs = { songs, src ->
                            appContainer.playbackController.playShuffled(songs, src)
                        },
                        onPlayNext = playNextWithUndo,
                        onAddToQueue = addToQueueWithUndo,
                        onOpenLyrics = { songId -> navController.navigate(LyricsRoute(songId)) },
                        onOpenJournalForSong = { song -> quickJournalSong = song },
                        onOpenArtist = { artist -> navController.navigate(ArtistDetailRoute(artist)) }
                    )
                }

                composable<ArtistDetailRoute> { backStackEntry ->
                    val route: ArtistDetailRoute = backStackEntry.toRoute()
                    ArtistDetailScreen(
                        artistName = route.artistName,
                        viewModel = libraryViewModel,
                        playbackState = playbackState,
                        journalEntries = journalState.entries,
                        onBack = { navController.popBackStack() },
                        onPlaySongs = { songs, idx, src ->
                            appContainer.playbackController.playSongs(songs, idx, src)
                        },
                        onShuffleSongs = { songs, src ->
                            appContainer.playbackController.playShuffled(songs, src)
                        },
                        onPlayNext = playNextWithUndo,
                        onAddToQueue = addToQueueWithUndo,
                        onOpenAlbum = { album, artist ->
                            navController.navigate(AlbumDetailRoute(album, artist))
                        },
                        onOpenLyrics = { songId -> navController.navigate(LyricsRoute(songId)) },
                        onOpenJournalForSong = { song -> quickJournalSong = song }
                    )
                }

                composable<GenreDetailRoute> { backStackEntry ->
                    val route: GenreDetailRoute = backStackEntry.toRoute()
                    GenreDetailScreen(
                        genreId = route.genreId,
                        viewModel = libraryViewModel,
                        playbackState = playbackState,
                        onBack = { navController.popBackStack() },
                        onPlaySongs = { songs, idx, src ->
                            appContainer.playbackController.playSongs(songs, idx, src)
                        },
                        onShuffleSongs = { songs, src ->
                            appContainer.playbackController.playShuffled(songs, src)
                        },
                        onPlayNext = playNextWithUndo,
                        onAddToQueue = addToQueueWithUndo,
                        onOpenLyrics = { songId -> navController.navigate(LyricsRoute(songId)) },
                        onOpenJournalForSong = { song -> quickJournalSong = song }
                    )
                }

                composable<TagDetailRoute> { backStackEntry ->
                    val route: TagDetailRoute = backStackEntry.toRoute()
                    TagDetailScreen(
                        tagName = route.tagName,
                        viewModel = libraryViewModel,
                        playbackState = playbackState,
                        onBack = { navController.popBackStack() },
                        onPlaySongs = { songs, idx, src ->
                            appContainer.playbackController.playSongs(songs, idx, src)
                        },
                        onShuffleSongs = { songs, src ->
                            appContainer.playbackController.playShuffled(songs, src)
                        },
                        onPlayNext = playNextWithUndo,
                        onAddToQueue = addToQueueWithUndo,
                        onOpenLyrics = { songId -> navController.navigate(LyricsRoute(songId)) },
                        onOpenJournalForSong = { song -> quickJournalSong = song }
                    )
                }

                composable<PlaylistsRoute> {
                    PlaylistsScreen(
                        viewModel = playlistsViewModel,
                        smartShuffleMode = playbackState.smartShuffleMode,
                        onSetSmartShuffleMode = { mode ->
                            appContainer.playbackController.setSmartShuffleMode(mode)
                        },
                        onPlaySongs = { songs, idx, src ->
                            appContainer.playbackController.playSongs(songs, idx, src)
                        },
                        onShuffleSongs = { songs, src ->
                            appContainer.playbackController.playShuffled(songs, src)
                        },
                        onOpenPlaylist = { playlistId ->
                            navController.navigate(PlaylistDetailRoute(playlistId))
                        }
                    )
                }

                composable<PlaylistDetailRoute> { backStackEntry ->
                    val route: PlaylistDetailRoute = backStackEntry.toRoute()
                    PlaylistDetailScreen(
                        playlistId = route.playlistId,
                        viewModel = playlistsViewModel,
                        playbackState = playbackState,
                        allTags = libraryState.allTags,
                        allGenres = libraryState.allGenres,
                        manualPlaylists = libraryState.manualPlaylists,
                        onBack = { navController.popBackStack() },
                        onPlaySongs = { songs, idx, src ->
                            appContainer.playbackController.playSongs(songs, idx, src)
                        },
                        onPlayPlaylist = { songs, idx, plId, plName ->
                            appContainer.playbackController.playPlaylist(songs, idx, plId, plName)
                        },
                        onShufflePlaylist = { songs, plId, plName ->
                            appContainer.playbackController.playPlaylistShuffled(songs, plId, plName)
                        },
                        onPlayNext = playNextWithUndo,
                        onAddToQueue = addToQueueWithUndo,
                        onAddToPlaylist = { plId, songId -> libraryViewModel.addSongToPlaylist(plId, songId) },
                        onCreatePlaylistAndAdd = { name, songId ->
                            libraryViewModel.createPlaylistAndAddSong(name, songId)
                        },
                        onSaveSongGenres = { songId, names -> libraryViewModel.setSongGenres(songId, names) },
                        onCreateCustomGenre = { name, color -> libraryViewModel.createCustomGenre(name, color) },
                        onToggleTag = { songId, tagName -> libraryViewModel.toggleTagForSong(songId, tagName) },
                        onSaveSongMetadata = { id, title, artist, albumArtist, album, year ->
                            libraryViewModel.updateSongMetadata(id, title, artist, albumArtist, album, year)
                        },
                        onDeleteSongFromLibrary = { songId -> libraryViewModel.deleteSongFromLibrary(songId) },
                        onToggleFavorite = { songId -> libraryViewModel.toggleFavorite(songId) },
                        onOpenLyrics = { songId -> navController.navigate(LyricsRoute(songId)) },
                        onOpenJournalForSong = { song -> quickJournalSong = song },
                        onSetSongRating = { songId, rating -> libraryViewModel.setSongRating(songId, rating) },
                        observeSongHistory = { songId -> libraryViewModel.observeSongHistory(songId) },
                        playlistNamesById = libraryState.playlistNamesById
                    )
                }

                composable<StatsRoute> {
                    StatisticsScreen(
                        viewModel = analyticsViewModel,
                        onOpenWrapped = { navController.navigate(WrappedReportRoute) },
                        onOpenArtist = { artistName -> navController.navigate(ArtistDetailRoute(artistName)) },
                        onOpenAlbum = { albumName, artistName ->
                            navController.navigate(AlbumDetailRoute(albumName, artistName))
                        }
                    )
                }

                composable<WrappedReportRoute> {
                    WrappedReportScreen(
                        viewModel = analyticsViewModel,
                        onBack = { navController.popBackStack() },
                        onOpenArtist = { artistName ->
                            navController.navigate(ArtistDetailRoute(artistName))
                        },
                        onOpenAlbum = { albumName, artistName ->
                            navController.navigate(AlbumDetailRoute(albumName, artistName))
                        },
                        onOpenGenre = { genreId ->
                            navController.navigate(GenreDetailRoute(genreId))
                        }
                    )
                }

                composable<SettingsRoute> {
                    SettingsScreen(
                        viewModel = settingsViewModel,
                        hasAudioPermission = hasAudioPermission,
                        onRequestPermission = { audioPermissionLauncher.launch(audioPermission) },
                        onOpenThemeStudio = { navController.navigate(ThemeStudioRoute) },
                        onOpenGenreManager = { navController.navigate(GenreManagerRoute) },
                        onOpenTagManager = { navController.navigate(TagManagerRoute) },
                        onOpenArtistManager = { navController.navigate(ArtistManagerRoute) },
                        onOpenJournal = { navController.navigate(JournalRoute) },
                        onOpenDiscovery = { navController.navigate(DiscoveryRoute) },
                        onOpenDuplicates = { navController.navigate(DuplicatesRoute) },
                        onOpenEqualizer = { navController.navigate(EqualizerRoute) },
                        onExportBackup = {
                            exportBackupLauncher.launch("personal_music_backup.json")
                        },
                        onImportBackup = {
                            importBackupLauncher.launch(arrayOf("application/json", "*/*"))
                        },
                        onExportCatalogue = { format, sortOrder ->
                            pendingCatalogueFormat = format
                            pendingCatalogueSortOrder = sortOrder
                            val fileName = MusicCatalogueExporter.defaultFileName(format)
                            pendingCatalogueFileName = fileName
                            when (format) {
                                CatalogueExportFormat.CSV -> exportCatalogueCsvLauncher.launch(fileName)
                                CatalogueExportFormat.JSON -> exportCatalogueJsonLauncher.launch(fileName)
                                CatalogueExportFormat.TXT -> exportCatalogueTxtLauncher.launch(fileName)
                            }
                        },
                        onShareCatalogue = { format, sortOrder ->
                            settingsViewModel.exportCatalogueForShare(format, sortOrder) { file, _ ->
                                val launched = shareCatalogueFile(context, file, format)
                                if (!launched) {
                                    uiScope.launch {
                                        snackbarHostState.showSnackbar("No app available to share this file.")
                                    }
                                }
                            }
                        }
                    )
                }

                composable<ArtistManagerRoute> {
                    ArtistManagerScreen(
                        viewModel = settingsViewModel,
                        onBack = { navController.popBackStack() },
                        onOpenArtist = { artistName ->
                            navController.navigate(ArtistDetailRoute(artistName))
                        }
                    )
                }

                composable<JournalRoute> {
                    JournalScreen(
                        viewModel = journalViewModel,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<ThemeStudioRoute> {
                    ThemeStudioScreen(
                        viewModel = settingsViewModel,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable<GenreManagerRoute> {
                    GenreManagerScreen(
                        viewModel = settingsViewModel,
                        onBack = { navController.popBackStack() },
                        onOpenGenre = { genreId ->
                            navController.navigate(GenreDetailRoute(genreId))
                        }
                    )
                }

                composable<TagManagerRoute> {
                    TagManagerScreen(
                        viewModel = settingsViewModel,
                        onBack = { navController.popBackStack() },
                        onOpenTag = { tagName ->
                            navController.navigate(TagDetailRoute(tagName)) { launchSingleTop = true }
                        }
                    )
                }

                composable<NowPlayingRoute>(
                    enterTransition = {
                        slideInVertically(animationSpec = tween(220, easing = FastOutSlowInEasing)) { it / 4 } +
                            fadeIn(animationSpec = tween(180))
                    },
                    exitTransition = { fadeOut(animationSpec = tween(140)) },
                    popEnterTransition = { fadeIn(animationSpec = tween(160)) },
                    popExitTransition = {
                        slideOutVertically(animationSpec = tween(200, easing = FastOutSlowInEasing)) { it / 3 } +
                            fadeOut(animationSpec = tween(150))
                    }
                ) {
                    val savedQueues by appContainer.savedQueueRepository
                        .observeAllSavedQueues()
                        .collectAsStateWithLifecycle(initialValue = emptyList())
                    NowPlayingScreen(
                        playbackState = playbackState,
                        progressFlow = appContainer.playbackController.progressFlow,
                        allTags = libraryState.allTags,
                        allGenres = libraryState.allGenres,
                        manualPlaylists = libraryState.manualPlaylists,
                        onBack = { navController.popBackStack() },
                        onTogglePlayPause = { appContainer.playbackController.togglePlayPause() },
                        onSeekTo = { pos -> appContainer.playbackController.seekTo(pos) },
                        onSkipNext = { appContainer.playbackController.skipNext() },
                        onSkipPrevious = { appContainer.playbackController.skipPrevious() },
                        onToggleShuffle = { appContainer.playbackController.toggleShuffle() },
                        onCycleRepeat = { appContainer.playbackController.cycleRepeatMode() },
                        onSetSpeed = { speed -> appContainer.playbackController.setPlaybackSpeed(speed) },
                        onStartSleepTimer = { mins -> appContainer.playbackController.startSleepTimer(mins) },
                        onCancelSleepTimer = { appContainer.playbackController.cancelSleepTimer() },
                        onJumpToQueueIndex = { idx -> appContainer.playbackController.jumpToQueueIndex(idx) },
                        onRemoveFromQueue = { idx -> appContainer.playbackController.removeFromQueue(idx) },
                        onToggleTag = { songId, tagName -> libraryViewModel.toggleTagForSong(songId, tagName) },
                        onSaveSongGenres = { songId, names -> libraryViewModel.setSongGenres(songId, names) },
                        onRemoveSongGenre = { songId, genreId -> libraryViewModel.removeGenreFromSong(songId, genreId) },
                        onCreateCustomGenre = { name, color -> libraryViewModel.createCustomGenre(name, color) },
                        onAddToPlaylist = { plId, songId -> libraryViewModel.addSongToPlaylist(plId, songId) },
                        onCreatePlaylistAndAdd = { name, songId ->
                            libraryViewModel.createPlaylistAndAddSong(name, songId)
                        },
                        onOpenLyrics = { songId ->
                            navController.navigate(LyricsRoute(songId))
                        },
                        onQuickJournal = { song ->
                            quickJournalSong = song
                        },
                        styleOverride = settingsState.settings.nowPlayingStyleOverride,
                        onChangeStyleOverride = { override ->
                            settingsViewModel.updateSettings { it.copy(nowPlayingStyleOverride = override) }
                        },
                        artworkBackgroundEnabled = settingsState.settings.nowPlayingArtworkBackground,
                        onToggleArtworkBackground = { enabled ->
                            settingsViewModel.updateSettings { it.copy(nowPlayingArtworkBackground = enabled) }
                        },
                        onToggleFavorite = { songId -> libraryViewModel.toggleFavorite(songId) },
                        onSetRating = { songId, rating -> libraryViewModel.setSongRating(songId, rating) },
                        allAvailableSongs = libraryState.songs,
                        onOpenGenre = { genreId ->
                            navController.navigate(GenreDetailRoute(genreId)) { launchSingleTop = true }
                        },
                        onOpenTag = { tagName ->
                            navController.navigate(TagDetailRoute(tagName)) { launchSingleTop = true }
                        },
                        onOpenArtist = { artistName ->
                            navController.navigate(ArtistDetailRoute(artistName)) { launchSingleTop = true }
                        },
                        onOpenAlbum = { albumName, albumArtist ->
                            navController.navigate(AlbumDetailRoute(albumName, albumArtist)) { launchSingleTop = true }
                        },
                        onMoveQueueItem = { from, to ->
                            appContainer.playbackController.moveQueueItem(from, to)
                        },
                        onClearUpcomingQueue = {
                            appContainer.playbackController.clearQueueKeepingCurrent()
                        },
                        onUndoClearQueue = {
                            appContainer.playbackController.undoClearQueue()
                        },
                        onAddSongsToQueue = { songsToAdd ->
                            appContainer.playbackController.addSongsToQueue(songsToAdd)
                        },
                        savedQueues = savedQueues,
                        onSaveCurrentQueue = { name ->
                            uiScope.launch {
                                appContainer.savedQueueRepository.saveQueue(
                                    name = name,
                                    songs = playbackState.queue,
                                    currentIndex = playbackState.currentIndex,
                                    sourceLabel = playbackState.playbackSource
                                )
                                snackbarHostState.showSnackbar("Saved queue \"$name\"")
                            }
                        },
                        onLoadSavedQueue = { savedQueue ->
                            uiScope.launch {
                                val (resolved, idx) = withContext(Dispatchers.IO) {
                                    appContainer.savedQueueRepository.resolveSongsForSavedQueue(savedQueue)
                                }
                                if (resolved.isNotEmpty()) {
                                    appContainer.playbackController.loadSavedQueue(resolved, idx, savedQueue.name)
                                } else {
                                    snackbarHostState.showSnackbar("Saved queue has no available tracks.")
                                }
                            }
                        },
                        onAppendSavedQueue = { savedQueue ->
                            uiScope.launch {
                                val (resolved, _) = withContext(Dispatchers.IO) {
                                    appContainer.savedQueueRepository.resolveSongsForSavedQueue(savedQueue)
                                }
                                if (resolved.isNotEmpty()) {
                                    appContainer.playbackController.addSongsToQueue(resolved)
                                    snackbarHostState.showSnackbar("Appended ${resolved.size} tracks from \"${savedQueue.name}\"")
                                }
                            }
                        },
                        onDeleteSavedQueue = { queueId ->
                            uiScope.launch {
                                appContainer.savedQueueRepository.deleteSavedQueue(queueId)
                            }
                        },
                        onOpenEqualizer = {
                            navController.navigate(EqualizerRoute) { launchSingleTop = true }
                        },
                        onSetSmartShuffleMode = { mode ->
                            appContainer.playbackController.setSmartShuffleMode(mode)
                        }
                    )
                }

                composable<LyricsRoute> { backStackEntry ->
                    val route: LyricsRoute = backStackEntry.toRoute()
                    LyricsScreen(
                        songId = route.songId,
                        viewModel = lyricsViewModel,
                        playbackState = playbackState,
                        progressFlow = appContainer.playbackController.progressFlow,
                        onBack = { navController.popBackStack() },
                        onTogglePlayPause = { appContainer.playbackController.togglePlayPause() },
                        onSeekTo = { pos -> appContainer.playbackController.seekTo(pos) }
                    )
                }
            }
        }
    }

    homeMoreSong?.let { target ->
        val song = libraryState.songs.firstOrNull { it.id == target.id } ?: target
        SongActionBottomSheet(
            song = song,
            onDismiss = { homeMoreSong = null },
            onPlayNext = { playNextWithUndo(song) },
            onAddToQueue = { addToQueueWithUndo(song) },
            onAddToPlaylist = { homePlaylistSong = song },
            onManageGenres = { homeGenreSong = song },
            onManageTags = { homeTagSong = song },
            onShowDetails = { homeDetailsSong = song },
            onDeleteFromLibrary = { homeDeleteSong = song },
            onOpenLyrics = { navController.navigate(LyricsRoute(song.id)) },
            onPlayNow = { appContainer.playbackController.playSongs(listOf(song), 0, "HOME") },
            onToggleFavorite = { libraryViewModel.toggleFavorite(song.id) },
            onViewHistory = { homeHistorySong = song },
            onOpenJournal = { quickJournalSong = song }
        )
    }

    homeHistorySong?.let { target ->
        val sessions by libraryViewModel.observeSongHistory(target.id).collectAsStateWithLifecycle(initialValue = emptyList())
        SongListeningHistoryDialog(
            song = target,
            sessions = sessions,
            playlistNamesById = libraryState.playlistNamesById,
            onDismiss = { homeHistorySong = null }
        )
    }

    homeGenreSong?.let { target ->
        val freshSong = libraryState.songs.firstOrNull { it.id == target.id } ?: target
        AddGenresDialog(
            title = "Add Genres",
            subtitle = "${freshSong.title} · ${freshSong.artist}",
            initialSelectedGenres = freshSong.genres,
            allExistingGenres = libraryState.allGenres,
            onCreateCustomGenre = { name, color -> libraryViewModel.createCustomGenre(name, color) },
            onSave = { names, _ -> libraryViewModel.setSongGenres(freshSong.id, names) },
            onDismiss = { homeGenreSong = null }
        )
    }

    homeTagSong?.let { target ->
        val freshSong = libraryState.songs.firstOrNull { it.id == target.id } ?: target
        TagPickerDialog(
            song = freshSong,
            allTags = libraryState.allTags,
            onToggleTag = { tagName -> libraryViewModel.toggleTagForSong(freshSong.id, tagName) },
            onDismiss = { homeTagSong = null }
        )
    }

    homePlaylistSong?.let { song ->
        PlaylistPickerDialog(
            song = song,
            manualPlaylists = libraryState.manualPlaylists,
            onSelectPlaylist = { plId -> libraryViewModel.addSongToPlaylist(plId, song.id) },
            onCreateNewPlaylist = { name -> libraryViewModel.createPlaylistAndAddSong(name, song.id) },
            onDismiss = { homePlaylistSong = null }
        )
    }

    homeDetailsSong?.let { target ->
        val freshSong = libraryState.songs.firstOrNull { it.id == target.id } ?: target
        val songJournalEntries = remember(journalState.entries, freshSong.id) {
            journalState.entries.filter { it.songId == freshSong.id }
        }
        SongDetailsDialog(
            song = freshSong,
            onEditGenres = { homeGenreSong = freshSong },
            onEditArtistCredits = { homeArtistEditorSong = freshSong },
            onSaveMetadata = { title, artist, albumArtist, album, year ->
                libraryViewModel.updateSongMetadata(freshSong.id, title, artist, albumArtist, album, year)
            },
            onSetRating = { rating -> libraryViewModel.setSongRating(freshSong.id, rating) },
            journalEntries = songJournalEntries,
            onWriteJournal = { quickJournalSong = freshSong },
            onDismiss = { homeDetailsSong = null }
        )
    }

    homeArtistEditorSong?.let { target ->
        val freshSong = libraryState.songs.firstOrNull { it.id == target.id } ?: target
        ArtistCreditEditorDialog(
            song = freshSong,
            allArtists = libraryState.allArtists,
            onSave = { specs, protectRaw, markUnresolved ->
                libraryViewModel.setSongArtistsManual(freshSong.id, specs, protectRaw, markUnresolved)
            },
            onResetToAutoParse = { libraryViewModel.unlockAndReparseSongArtists(freshSong.id) },
            onDismiss = { homeArtistEditorSong = null }
        )
    }

    quickJournalSong?.let { song ->
        JournalEntryEditorDialog(
            preselectedSong = song,
            allSongs = libraryState.songs,
            onSave = { title, content, mood, tags, rating, linkedSong, _, customArtist, customAlbum ->
                journalViewModel.createEntry(
                    title = title,
                    content = content,
                    mood = mood,
                    tags = tags,
                    rating = rating,
                    linkedSong = linkedSong,
                    customArtist = customArtist,
                    customAlbum = customAlbum
                )
            },
            onDismiss = { quickJournalSong = null }
        )
    }

    homeDeleteSong?.let { song ->
        AlertDialog(
            onDismissRequest = { homeDeleteSong = null },
            title = { Text("Remove Track?") },
            text = {
                Column {
                    Text(
                        "Choose whether to hide '${song.title}' from your library or permanently delete the audio file from device storage. Listening history stays preserved either way."
                    )
                }
            },
            confirmButton = {
                Column {
                    OutlinedButton(
                        onClick = {
                            libraryViewModel.deleteSongFromLibrary(song.id)
                            homeDeleteSong = null
                        },
                        modifier = Modifier.testTag("home_remove_library_only_btn")
                    ) { Text("Remove from Library Only") }
                    Button(
                        onClick = {
                            homeDeleteSong = null
                            handlePermanentDelete(song)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.testTag("home_delete_file_permanently_btn")
                    ) { Text("Delete Audio File Permanently") }
                }
            },
            dismissButton = {
                TextButton(onClick = { homeDeleteSong = null }) { Text("Cancel") }
            }
        )
    }
}

private fun shareCatalogueFile(
    context: android.content.Context,
    file: java.io.File,
    format: CatalogueExportFormat
): Boolean {
    return runCatching {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = format.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Personal Music Library Catalogue (${format.shortLabel})")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Share Music Catalogue").apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(chooser)
        true
    }.getOrDefault(false)
}
