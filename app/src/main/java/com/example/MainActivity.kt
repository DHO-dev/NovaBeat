package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Whatshot
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.audio.MusicBlueprint
import com.example.core.NetworkMonitor
import com.example.core.configureAppCheck
import com.example.data.local.AppDatabase
import com.example.data.local.LocalMusicRepository
import com.example.data.local.StudioPreferences
import com.example.data.local.ThemePreferencesRepository
import com.example.data.remote.AiMusicGeneratorRepository
import com.example.ui.AudioEditorScreen
import com.example.ui.CatalogSocialScreen
import com.example.ui.FullPlayerSheet
import com.example.ui.LibraryOfflineScreen
import com.example.ui.MiniPlayerBar
import com.example.ui.StudioScreen
import com.example.ui.ThemesSettingsScreen
import com.example.ui.theme.NovaBeatTheme
import com.example.viewmodel.NovaBeatViewModel

const val ROUTE_STUDIO = "studio"
const val ROUTE_CATALOG = "catalog"
const val ROUTE_EDITOR = "editor"
const val ROUTE_OFFLINE = "offline"
const val ROUTE_THEMES = "themes"

private data class NavTabItem(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val NAV_TABS = listOf(
    NavTabItem(ROUTE_STUDIO, R.string.nav_studio, Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
    NavTabItem(ROUTE_CATALOG, R.string.nav_catalog, Icons.Rounded.Whatshot, Icons.Outlined.Whatshot),
    NavTabItem(ROUTE_EDITOR, R.string.nav_editor, Icons.Rounded.Tune, Icons.Outlined.Tune),
    NavTabItem(ROUTE_OFFLINE, R.string.nav_offline, Icons.Rounded.LibraryMusic, Icons.Outlined.LibraryMusic),
    NavTabItem(ROUTE_THEMES, R.string.nav_themes, Icons.Rounded.ColorLens, Icons.Outlined.ColorLens)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure App Check for Firebase AI Logic before any UI or ViewModel creation
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val themePrefsRepo = remember(context) { ThemePreferencesRepository(context.applicationContext) }
            val studioPrefs by themePrefsRepo.preferencesFlow.collectAsStateWithLifecycle(
                initialValue = StudioPreferences()
            )

            NovaBeatTheme(themeId = studioPrefs.themeId) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    NovaBeatStudioShell(themePrefsRepo = themePrefsRepo)
                }
            }
        }
    }
}

@Composable
private fun NovaBeatStudioShell(themePrefsRepo: ThemePreferencesRepository) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    val viewModel: NovaBeatViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val localDb = AppDatabase.getInstance(app)
                NovaBeatViewModel(
                    appContext = app,
                    localRepo = LocalMusicRepository(localDb.trackDao()),
                    themePrefs = themePrefsRepo,
                    aiRepo = AiMusicGeneratorRepository(),
                    networkMonitor = NetworkMonitor(app)
                )
            }
        }
    )

    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val playerState by viewModel.playerState.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()
    val localTracks by viewModel.localTracks.collectAsStateWithLifecycle()
    val catalogTracks by viewModel.catalogTracks.collectAsStateWithLifecycle()
    val editorDraft by viewModel.editorState.collectAsStateWithLifecycle()
    val commentsTrackId by viewModel.commentsTrackId.collectAsStateWithLifecycle()
    val activeComments by viewModel.activeComments.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()

    val offlineIds = remember(localTracks) {
        localTracks.filter { it.isOfflineSaved }.map { it.id }.toSet()
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(toastMessage) {
        val msg = toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearToast()
    }

    var showFullPlayer by remember { mutableStateOf(false) }
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: ROUTE_STUDIO

    fun navigateTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    Column {
                        MiniPlayerBar(
                            playerState = playerState,
                            onTogglePlay = { viewModel.playerManager.togglePlayPause() },
                            onExpand = { showFullPlayer = true }
                        )
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            NAV_TABS.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTab(tab.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(id = tab.labelRes)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(id = tab.labelRes),
                                            maxLines = 1
                                        )
                                    },
                                    modifier = Modifier.testTag("nav_tab_${tab.route}")
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        NAV_TABS.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(id = tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(id = tab.labelRes)) },
                                modifier = Modifier.testTag("nav_rail_${tab.route}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_STUDIO,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        composable(ROUTE_STUDIO) {
                            StudioScreen(
                                aiState = aiState,
                                playerState = playerState,
                                visualizerStyle = preferences.visualizerStyle,
                                isOnline = isOnline,
                                offlineOnlyMode = preferences.offlineOnlyMode,
                                usingCustomApiKey = preferences.useCustomApiKey && preferences.customGeminiApiKey.isNotBlank(),
                                onOpenApiKeySettings = { navigateTab(ROUTE_THEMES) },
                                onGenerateMusic = { prompt, genre, bpm, bars ->
                                    viewModel.generateAiTrack(prompt, genre, bpm, bars)
                                },
                                onPlayTrack = { track -> viewModel.playOfflineTrack(track) },
                                onEditTrack = { track ->
                                    viewModel.loadOfflineTrackIntoEditor(track)
                                    navigateTab(ROUTE_EDITOR)
                                },
                                onPublishTrack = { track -> viewModel.publishOfflineTrackToCatalog(track) },
                                onShareTrack = { track ->
                                    viewModel.shareTrackViaAndroidSheet(
                                        context = context,
                                        trackId = track.id,
                                        title = track.title,
                                        artistName = track.artistName,
                                        genre = track.genre,
                                        bpm = track.bpm,
                                        blueprint = MusicBlueprint.fromJson(track.compositionJson)
                                    )
                                }
                            )
                        }

                        composable(ROUTE_CATALOG) {
                            CatalogSocialScreen(
                                catalogTracks = catalogTracks,
                                offlineIds = offlineIds,
                                playerState = playerState,
                                commentsTrackId = commentsTrackId,
                                activeComments = activeComments,
                                onPlayTrack = { track -> viewModel.playCatalogTrack(track) },
                                onToggleLike = { track -> viewModel.toggleLikeCatalogTrack(track) },
                                onOpenComments = { id -> viewModel.openComments(id) },
                                onCloseComments = { viewModel.closeComments() },
                                onSubmitComment = { id, text -> viewModel.submitComment(id, text) },
                                onDownloadOffline = { track -> viewModel.downloadTrackOffline(track) },
                                onRemixInEditor = { track ->
                                    viewModel.loadCatalogTrackIntoEditor(track)
                                    navigateTab(ROUTE_EDITOR)
                                },
                                onShareTrack = { track ->
                                    viewModel.shareTrackViaAndroidSheet(
                                        context = context,
                                        trackId = track.id,
                                        title = track.title,
                                        artistName = track.artistName,
                                        genre = track.genre,
                                        bpm = track.bpm,
                                        blueprint = MusicBlueprint.fromJson(track.compositionJson)
                                    )
                                }
                            )
                        }

                        composable(ROUTE_EDITOR) {
                            AudioEditorScreen(
                                draft = editorDraft,
                                playerState = playerState,
                                visualizerStyle = preferences.visualizerStyle,
                                onUpdateDraft = { transform -> viewModel.updateEditorDraft(transform) },
                                onToggleLaneStep = { lane, step ->
                                    if (preferences.hapticBeatEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    viewModel.toggleSequencerStep(lane, step)
                                },
                                onToggleHiHatStep = { step ->
                                    if (preferences.hapticBeatEnabled) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    viewModel.toggleHiHatStep(step)
                                },
                                onPreviewMix = { viewModel.previewEditorMix() },
                                onSaveTrack = { publish -> viewModel.saveEditorTrack(publish) }
                            )
                        }

                        composable(ROUTE_OFFLINE) {
                            LibraryOfflineScreen(
                                localTracks = localTracks,
                                playerState = playerState,
                                offlineOnlyMode = preferences.offlineOnlyMode,
                                onToggleOfflineOnlyMode = { enabled -> viewModel.setOfflineOnlyMode(enabled) },
                                onPlayTrack = { track -> viewModel.playOfflineTrack(track) },
                                onToggleOfflinePin = { track -> viewModel.toggleOfflineSaved(track) },
                                onEditTrack = { track ->
                                    viewModel.loadOfflineTrackIntoEditor(track)
                                    navigateTab(ROUTE_EDITOR)
                                },
                                onPublishTrack = { track -> viewModel.publishOfflineTrackToCatalog(track) },
                                onShareTrack = { track ->
                                    viewModel.shareTrackViaAndroidSheet(
                                        context = context,
                                        trackId = track.id,
                                        title = track.title,
                                        artistName = track.artistName,
                                        genre = track.genre,
                                        bpm = track.bpm,
                                        blueprint = MusicBlueprint.fromJson(track.compositionJson)
                                    )
                                },
                                onDeleteTrack = { track -> viewModel.deleteOfflineTrack(track) }
                            )
                        }

                        composable(ROUTE_THEMES) {
                            ThemesSettingsScreen(
                                preferences = preferences,
                                offlineTrackCount = offlineIds.size,
                                onUpdateArtistName = { name -> viewModel.setArtistName(name) },
                                onSaveCustomApiKey = { key -> viewModel.setCustomGeminiApiKey(key) },
                                onToggleUseCustomApiKey = { enabled -> viewModel.setUseCustomApiKey(enabled) },
                                onSelectTheme = { theme -> viewModel.selectTheme(theme) },
                                onSelectVisualizer = { style -> viewModel.selectVisualizerStyle(style) },
                                onToggleOfflineMode = { enabled -> viewModel.setOfflineOnlyMode(enabled) },
                                onToggleHapticBeat = { enabled -> viewModel.setHapticBeat(enabled) }
                            )
                        }
                    }

                    if (useRail) {
                        MiniPlayerBar(
                            playerState = playerState,
                            onTogglePlay = { viewModel.playerManager.togglePlayPause() },
                            onExpand = { showFullPlayer = true },
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }
                }
            }
        }
    }

    if (showFullPlayer && playerState.trackId != null) {
        FullPlayerSheet(
            playerState = playerState,
            visualizerStyle = preferences.visualizerStyle,
            onDismiss = { showFullPlayer = false },
            onTogglePlay = { viewModel.playerManager.togglePlayPause() },
            onSeekTo = { pos -> viewModel.playerManager.seekTo(pos) },
            onToggleLoop = { viewModel.playerManager.toggleLoop() },
            onShare = {
                val trackId = playerState.trackId ?: return@FullPlayerSheet
                val local = localTracks.firstOrNull { it.id == trackId }
                val bp = if (local != null) MusicBlueprint.fromJson(local.compositionJson) else MusicBlueprint()
                viewModel.shareTrackViaAndroidSheet(
                    context = context,
                    trackId = trackId,
                    title = playerState.title,
                    artistName = playerState.artistName,
                    genre = playerState.genre,
                    bpm = playerState.bpm,
                    blueprint = bp
                )
            }
        )
    }
}
