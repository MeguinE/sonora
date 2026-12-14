package com.example.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.R
import com.example.data.local.TrackEntity
import com.example.ui.components.AddToPlaylistDialog
import com.example.ui.components.CreateOrEditPlaylistDialog
import com.example.ui.components.MiniPlayerBar
import com.example.ui.navigation.LibraryRoute
import com.example.ui.navigation.NowPlayingRoute
import com.example.ui.navigation.PlaylistDetailRoute
import com.example.ui.navigation.PlaylistsRoute
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.LockScreenPlayerActivity
import com.example.ui.screens.NowPlayingScreen
import com.example.ui.screens.PlaylistDetailScreen
import com.example.ui.screens.PlaylistsScreen

@Composable
fun SonoraApp(
    viewModel: MusicViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val libraryState by viewModel.libraryUiState.collectAsStateWithLifecycle()
    val playlistsState by viewModel.playlistsUiState.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val isDarkTheme by viewModel.darkTheme.collectAsStateWithLifecycle()
    val hasAudioPermission by viewModel.hasAudioPermission.collectAsStateWithLifecycle()
    val lockScreenModeEnabled by viewModel.lockScreenModeEnabled.collectAsStateWithLifecycle()

    var trackPendingPlaylist by remember { mutableStateOf<TrackEntity?>(null) }
    var showCreatePlaylistFromPicker by remember { mutableStateOf(false) }
    var notificationPrompted by remember { mutableStateOf(false) }

    val audioMimeTypes = remember {
        arrayOf("audio/*", "application/ogg", "application/x-flac")
    }

    val audioPermissionName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            viewModel.onAudioPermissionResult(granted)
        }
    )

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
        onResult = { uris ->
            if (uris.isNotEmpty()) {
                viewModel.importAudioFiles(uris)
            }
        }
    )

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.playbackController.onUiStarted()
                Lifecycle.Event.ON_STOP -> viewModel.playbackController.onUiStopped()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(Unit) {
        if (!hasAudioPermission) {
            audioPermissionLauncher.launch(audioPermissionName)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { /* Playback proceeds regardless of notification permission */ }
    )

    fun maybeRequestNotificationPermission() {
        if (notificationPrompted) return
        notificationPrompted = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val isNowPlayingScreen = currentDestination?.hasRoute<NowPlayingRoute>() == true
    val isLibrarySelected = currentDestination?.hasRoute<LibraryRoute>() == true
    val isPlaylistsSelected = currentDestination?.hasRoute<PlaylistsRoute>() == true ||
        currentDestination?.hasRoute<PlaylistDetailRoute>() == true

    fun navigateTopLevel(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (!useRail && !isNowPlayingScreen) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        AnimatedVisibility(
                            visible = playbackState.currentTrack != null,
                            enter = slideInVertically { it } + fadeIn(),
                            exit = slideOutVertically { it } + fadeOut()
                        ) {
                            MiniPlayerBar(
                                playbackState = playbackState,
                                progressStateFlow = viewModel.progressState,
                                onOpenNowPlaying = { navController.navigate(NowPlayingRoute) },
                                onTogglePlayPause = {
                                    maybeRequestNotificationPermission()
                                    viewModel.playbackController.togglePlayPause()
                                },
                                onSkipNext = { viewModel.playbackController.skipNext() }
                            )
                        }

                        HorizontalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        )
                        val navColors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        NavigationBar(
                            windowInsets = WindowInsets.navigationBars,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ) {
                            NavigationBarItem(
                                selected = isLibrarySelected,
                                onClick = { navigateTopLevel(LibraryRoute) },
                                colors = navColors,
                                icon = {
                                    Icon(
                                        imageVector = if (isLibrarySelected) Icons.Filled.LibraryMusic else Icons.Outlined.LibraryMusic,
                                        contentDescription = stringResource(R.string.nav_library)
                                    )
                                },
                                label = { Text(stringResource(R.string.nav_library)) },
                                modifier = Modifier.testTag("nav_library_item")
                            )
                            NavigationBarItem(
                                selected = isPlaylistsSelected,
                                onClick = { navigateTopLevel(PlaylistsRoute) },
                                colors = navColors,
                                icon = {
                                    Icon(
                                        imageVector = if (isPlaylistsSelected) Icons.AutoMirrored.Filled.QueueMusic else Icons.AutoMirrored.Outlined.QueueMusic,
                                        contentDescription = stringResource(R.string.nav_playlists)
                                    )
                                },
                                label = { Text(stringResource(R.string.nav_playlists)) },
                                modifier = Modifier.testTag("nav_playlists_item")
                            )
                            NavigationBarItem(
                                selected = isNowPlayingScreen,
                                onClick = { navController.navigate(NowPlayingRoute) },
                                colors = navColors,
                                icon = {
                                    Icon(
                                        imageVector = if (isNowPlayingScreen) Icons.Filled.GraphicEq else Icons.Outlined.GraphicEq,
                                        contentDescription = stringResource(R.string.nav_player)
                                    )
                                },
                                label = { Text(stringResource(R.string.nav_player)) },
                                modifier = Modifier.testTag("nav_player_item")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(modifier = Modifier.fillMaxSize()) {
                if (useRail && !isNowPlayingScreen) {
                    val railColors = NavigationRailItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxHeight()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                    ) {
                        Spacer(modifier = Modifier.weight(0.2f))
                        NavigationRailItem(
                            selected = isLibrarySelected,
                            onClick = { navigateTopLevel(LibraryRoute) },
                            colors = railColors,
                            icon = {
                                Icon(
                                    imageVector = if (isLibrarySelected) Icons.Filled.LibraryMusic else Icons.Outlined.LibraryMusic,
                                    contentDescription = stringResource(R.string.nav_library)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_library)) },
                            modifier = Modifier.testTag("rail_library_item")
                        )
                        NavigationRailItem(
                            selected = isPlaylistsSelected,
                            onClick = { navigateTopLevel(PlaylistsRoute) },
                            colors = railColors,
                            icon = {
                                Icon(
                                    imageVector = if (isPlaylistsSelected) Icons.AutoMirrored.Filled.QueueMusic else Icons.AutoMirrored.Outlined.QueueMusic,
                                    contentDescription = stringResource(R.string.nav_playlists)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_playlists)) },
                            modifier = Modifier.testTag("rail_playlists_item")
                        )
                        NavigationRailItem(
                            selected = isNowPlayingScreen,
                            onClick = { navController.navigate(NowPlayingRoute) },
                            colors = railColors,
                            icon = {
                                Icon(
                                    imageVector = if (isNowPlayingScreen) Icons.Filled.GraphicEq else Icons.Outlined.GraphicEq,
                                    contentDescription = stringResource(R.string.nav_player)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_player)) },
                            modifier = Modifier.testTag("rail_player_item")
                        )
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    val contentModifier = if (isNowPlayingScreen) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                    }

                    val bottomOverlayPadding = if (useRail && playbackState.currentTrack != null && !isNowPlayingScreen) {
                        92.dp
                    } else if (!useRail) {
                        innerPadding.calculateBottomPadding()
                    } else {
                        0.dp
                    }

                    NavHost(
                        navController = navController,
                        startDestination = LibraryRoute,
                        modifier = contentModifier
                    ) {
                        composable<LibraryRoute> {
                            LibraryScreen(
                                uiState = libraryState,
                                playbackState = playbackState,
                                hasAudioPermission = hasAudioPermission,
                                isDarkTheme = isDarkTheme,
                                onToggleTheme = { viewModel.toggleTheme() },
                                onSearchQueryChange = { viewModel.setSearchQuery(it) },
                                onSelectFilter = { viewModel.setFilter(it) },
                                onSelectSort = { viewModel.setSort(it) },
                                onRequestScanDeviceMusic = {
                                    if (hasAudioPermission) {
                                        viewModel.scanDeviceMusic(showEmptyToast = true)
                                    } else {
                                        audioPermissionLauncher.launch(audioPermissionName)
                                    }
                                },
                                onImportAudioClick = { audioPickerLauncher.launch(audioMimeTypes) },
                                onPlayTrack = { tracks, index ->
                                    maybeRequestNotificationPermission()
                                    viewModel.playTracks(tracks, index)
                                },
                                onShufflePlay = { tracks ->
                                    maybeRequestNotificationPermission()
                                    viewModel.playShuffled(tracks)
                                },
                                onToggleFavorite = { viewModel.toggleFavorite(it) },
                                onPlayNext = { viewModel.playNext(it) },
                                onAddToQueue = { viewModel.addToQueue(it) },
                                onAddToPlaylist = { trackPendingPlaylist = it },
                                onDeleteTrack = { viewModel.deleteTrack(it) },
                                bottomContentPadding = bottomOverlayPadding
                            )
                        }

                        composable<PlaylistsRoute> {
                            PlaylistsScreen(
                                uiState = playlistsState,
                                onOpenSmartPlaylist = { smartType ->
                                    navController.navigate(PlaylistDetailRoute(playlistId = -1L, smartType = smartType))
                                },
                                onOpenPlaylist = { playlistId ->
                                    navController.navigate(PlaylistDetailRoute(playlistId = playlistId, smartType = null))
                                },
                                onCreatePlaylist = { name, desc ->
                                    viewModel.createPlaylist(name, desc)
                                },
                                bottomContentPadding = bottomOverlayPadding
                            )
                        }

                        composable<PlaylistDetailRoute> { backStackEntry ->
                            val route = backStackEntry.toRoute<PlaylistDetailRoute>()
                            val isSmart = route.smartType != null
                            if (isSmart) {
                                val smartType = route.smartType ?: "favorites"
                                val tracks by viewModel.getSmartPlaylistTracks(smartType)
                                    .collectAsStateWithLifecycle(initialValue = emptyList())
                                val title = if (smartType == "favorites") {
                                    stringResource(R.string.playlist_favorites_name)
                                } else {
                                    stringResource(R.string.playlist_most_played_name)
                                }
                                val desc = if (smartType == "favorites") {
                                    stringResource(R.string.playlist_favorites_desc)
                                } else {
                                    stringResource(R.string.playlist_most_played_desc)
                                }
                                PlaylistDetailScreen(
                                    title = title,
                                    description = desc,
                                    isSmartPlaylist = true,
                                    tracks = tracks,
                                    allLibraryTracks = libraryState.allTracks,
                                    playbackState = playbackState,
                                    onBack = { navController.popBackStack() },
                                    onPlayTracks = { list, idx ->
                                        maybeRequestNotificationPermission()
                                        viewModel.playTracks(list, idx)
                                    },
                                    onShufflePlay = { list ->
                                        maybeRequestNotificationPermission()
                                        viewModel.playShuffled(list)
                                    },
                                    onToggleFavorite = { viewModel.toggleFavorite(it) },
                                    onPlayNext = { viewModel.playNext(it) },
                                    onAddToQueue = { viewModel.addToQueue(it) },
                                    onAddTrackToAnotherPlaylist = { trackPendingPlaylist = it },
                                    onAddTrackToThisPlaylist = {},
                                    onRemoveTrackFromThisPlaylist = {},
                                    onRenamePlaylist = { _, _ -> },
                                    onDeletePlaylist = {},
                                    bottomContentPadding = bottomOverlayPadding
                                )
                            } else {
                                val playlist by viewModel.getPlaylist(route.playlistId)
                                    .collectAsStateWithLifecycle(initialValue = null)
                                val tracks by viewModel.getPlaylistTracks(route.playlistId)
                                    .collectAsStateWithLifecycle(initialValue = emptyList())
                                PlaylistDetailScreen(
                                    title = playlist?.name ?: stringResource(R.string.nav_playlists),
                                    description = playlist?.description.orEmpty(),
                                    isSmartPlaylist = false,
                                    tracks = tracks,
                                    allLibraryTracks = libraryState.allTracks,
                                    playbackState = playbackState,
                                    onBack = { navController.popBackStack() },
                                    onPlayTracks = { list, idx ->
                                        maybeRequestNotificationPermission()
                                        viewModel.playTracks(list, idx)
                                    },
                                    onShufflePlay = { list ->
                                        maybeRequestNotificationPermission()
                                        viewModel.playShuffled(list)
                                    },
                                    onToggleFavorite = { viewModel.toggleFavorite(it) },
                                    onPlayNext = { viewModel.playNext(it) },
                                    onAddToQueue = { viewModel.addToQueue(it) },
                                    onAddTrackToAnotherPlaylist = { trackPendingPlaylist = it },
                                    onAddTrackToThisPlaylist = { track ->
                                        viewModel.addTrackToPlaylist(
                                            route.playlistId,
                                            playlist?.name.orEmpty(),
                                            track
                                        )
                                    },
                                    onRemoveTrackFromThisPlaylist = { track ->
                                        viewModel.removeTrackFromPlaylist(route.playlistId, track.id)
                                    },
                                    onRenamePlaylist = { name, desc ->
                                        viewModel.renamePlaylist(route.playlistId, name, desc)
                                    },
                                    onDeletePlaylist = {
                                        viewModel.deletePlaylist(route.playlistId)
                                        navController.popBackStack()
                                    },
                                    bottomContentPadding = bottomOverlayPadding
                                )
                            }
                        }

                        composable<NowPlayingRoute> {
                            NowPlayingScreen(
                                playbackState = playbackState,
                                progressStateFlow = viewModel.progressState,
                                lockScreenModeEnabled = lockScreenModeEnabled,
                                onToggleLockScreenMode = { viewModel.setLockScreenMode(it) },
                                onOpenLockScreenPlayer = {
                                    context.startActivity(
                                        Intent(context, LockScreenPlayerActivity::class.java).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                        }
                                    )
                                },
                                onCollapse = { navController.popBackStack() },
                                onTogglePlayPause = {
                                    maybeRequestNotificationPermission()
                                    viewModel.playbackController.togglePlayPause()
                                },
                                onSkipNext = { viewModel.playbackController.skipNext() },
                                onSkipPrevious = { viewModel.playbackController.skipPrevious() },
                                onSeekTo = { viewModel.playbackController.seekTo(it) },
                                onToggleShuffle = { viewModel.toggleShuffle() },
                                onCycleRepeat = { viewModel.cycleRepeatMode() },
                                onToggleFavorite = { viewModel.toggleFavorite(it) },
                                onAddToPlaylist = { trackPendingPlaylist = it },
                                onSelectSpeed = { viewModel.setPlaybackSpeed(it) },
                                onSelectSleepTimer = { viewModel.setSleepTimer(it) },
                                onJumpToQueueIndex = { viewModel.playbackController.jumpToQueueIndex(it) },
                                onRemoveFromQueue = { viewModel.playbackController.removeFromQueue(it) },
                                onClearUpcomingQueue = { viewModel.playbackController.clearUpcomingQueue() }
                            )
                        }
                    }

                    if (useRail && !isNowPlayingScreen) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = playbackState.currentTrack != null,
                            enter = slideInVertically { it } + fadeIn(),
                            exit = slideOutVertically { it } + fadeOut(),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .navigationBarsPadding()
                                .padding(bottom = 8.dp)
                        ) {
                            MiniPlayerBar(
                                playbackState = playbackState,
                                progressStateFlow = viewModel.progressState,
                                onOpenNowPlaying = { navController.navigate(NowPlayingRoute) },
                                onTogglePlayPause = {
                                    maybeRequestNotificationPermission()
                                    viewModel.playbackController.togglePlayPause()
                                },
                                onSkipNext = { viewModel.playbackController.skipNext() }
                            )
                        }
                    }
                }
            }
        }
    }

    val pendingTrack = trackPendingPlaylist
    if (pendingTrack != null) {
        AddToPlaylistDialog(
            track = pendingTrack,
            playlists = playlistsState.userPlaylists,
            onSelectPlaylist = { item ->
                viewModel.addTrackToPlaylist(item.playlist.id, item.playlist.name, pendingTrack)
                trackPendingPlaylist = null
            },
            onCreateNewPlaylist = {
                showCreatePlaylistFromPicker = true
            },
            onDismiss = { trackPendingPlaylist = null }
        )
    }

    if (showCreatePlaylistFromPicker) {
        CreateOrEditPlaylistDialog(
            onDismiss = { showCreatePlaylistFromPicker = false },
            onConfirm = { name, desc ->
                viewModel.createPlaylist(name, desc)
                showCreatePlaylistFromPicker = false
            }
        )
    }
}
