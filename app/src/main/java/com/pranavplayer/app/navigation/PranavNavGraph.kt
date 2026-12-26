package com.pranavplayer.app.navigation

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import com.pranavplayer.app.core.media.PopupVideoService
import android.os.Environment
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.pranavplayer.app.core.datastore.FolderViewMode
import com.pranavplayer.app.core.datastore.VaultSecretGesture
import com.pranavplayer.app.core.datastore.VideoLayoutMode
import com.pranavplayer.app.core.media.PopupSiblingItem
import com.pranavplayer.app.core.media.VideoItem
import com.pranavplayer.app.core.ui.components.AddToPlaylistDialog
import com.pranavplayer.app.core.ui.components.DeleteConfirmDialog
import com.pranavplayer.app.core.ui.components.FolderSortBottomSheet
import com.pranavplayer.app.core.ui.components.MediaInfoBottomSheet
import com.pranavplayer.app.core.ui.components.PermissionGateView
import com.pranavplayer.app.core.ui.components.RenameDialog
import com.pranavplayer.app.core.ui.components.ResumeLastVideoFab
import com.pranavplayer.app.core.ui.components.SortAndFilterBottomSheet
import com.pranavplayer.app.core.ui.components.LiquidSegmentedPill
import com.pranavplayer.app.core.ui.components.VaultHeaderUnlockTitle
import com.pranavplayer.app.core.ui.components.VideoActionsBottomSheet
import com.pranavplayer.app.core.ui.motion.PranavMotion
import com.pranavplayer.app.feature.diagnostics.DiagnosticsScreen
import com.pranavplayer.app.feature.library.FolderDetailScreen
import com.pranavplayer.app.feature.library.FoldersTab
import com.pranavplayer.app.feature.library.LibraryEvent
import com.pranavplayer.app.feature.library.LibraryViewModel
import com.pranavplayer.app.feature.library.CinemaTab
import com.pranavplayer.app.feature.library.SeriesDetailScreen
import com.pranavplayer.app.feature.library.VideosTab
import com.pranavplayer.app.feature.library.WatchLogScreen
import com.pranavplayer.app.feature.music.DockedMiniPlayer
import com.pranavplayer.app.feature.music.MusicControllerViewModel
import com.pranavplayer.app.feature.music.MusicLibraryView
import com.pranavplayer.app.feature.music.MusicSubTab
import com.pranavplayer.app.feature.music.NowPlayingScreen
import com.pranavplayer.app.feature.player.VideoPlayerScreen
import com.pranavplayer.app.feature.playlists.FavoritesAndHistoryScreen
import com.pranavplayer.app.feature.playlists.PlaylistDetailScreen
import com.pranavplayer.app.feature.playlists.VideoPlaylistsTab
import com.pranavplayer.app.feature.playlists.VideoPlaylistsViewModel
import androidx.activity.compose.ReportDrawnWhen
import com.pranavplayer.app.MainActivity
import com.pranavplayer.app.feature.onboarding.GestureGuideScreen
import com.pranavplayer.app.feature.onboarding.OnboardingQuickStartSheet
import com.pranavplayer.app.feature.studio.OfflineStudioScreen
import com.pranavplayer.app.feature.settings.HyperOsGuardScreen
import com.pranavplayer.app.feature.settings.SettingsScreen
import com.pranavplayer.app.feature.vault.StealthVaultScreen
import kotlinx.coroutines.launch

enum class AppSection(val label: String) { VIDEO("Video"), MUSIC("Music") }

enum class VideoHomeTab(val label: String, val icon: ImageVector) {
    CINEMA("Cinema", Icons.Rounded.VideoLibrary),
    FOLDERS("Folders", Icons.Rounded.Folder),
    WATCH_LOG("Watch Log", Icons.Rounded.History),
    PLAYLISTS("Playlists", Icons.AutoMirrored.Rounded.PlaylistPlay),
}

object Routes {
    const val HOME = "home"
    const val FOLDER_DETAIL = "folder/{path}/{name}"
    const val SERIES_DETAIL = "series/{show}"
    const val PLAYLIST_DETAIL = "playlist/{id}/{name}"
    const val WATCH_LOG = "watch_log"
    const val FAVORITES = "favorites"
    const val HISTORY = "history"
    const val VAULT = "vault"
    const val NOW_PLAYING = "now_playing"
    const val SETTINGS = "settings"
    const val HYPEROS_GUARD = "hyperos_guard"
    const val DIAGNOSTICS = "diagnostics"
    const val STUDIO = "studio"
    const val GESTURE_GUIDE = "gesture_guide"
    const val PLAYER = "player?uri={uri}&title={title}&raw={raw}&key={key}&path={path}&zero={zero}&vault={vault}&cinema={cinema}"

    fun folderDetail(path: String, name: String) = "folder/${Uri.encode(path)}/${Uri.encode(name)}"
    fun seriesDetail(show: String) = "series/${Uri.encode(show)}"
    fun playlistDetail(id: Long, name: String) = "playlist/$id/${Uri.encode(name)}"
    fun player(
        uri: String,
        title: String,
        rawName: String,
        key: String,
        absPath: String = "",
        fromZero: Boolean = false,
        isVault: Boolean = false,
        fromCinema: Boolean = false,
    ) = "player?uri=${Uri.encode(uri)}&title=${Uri.encode(title)}&raw=${Uri.encode(rawName)}&key=${Uri.encode(key)}&path=${Uri.encode(absPath)}&zero=$fromZero&vault=$isVault&cinema=$fromCinema"
}

@Immutable
data class ExternalPlayRequest(val uri: String, val title: String, val isAudio: Boolean)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PranavAppRoot(
    externalPlayRequest: ExternalPlayRequest?,
    resumePopupRequest: Bundle? = null,
    shortcutAction: String? = null,
    onExternalRequestConsumed: () -> Unit,
    onPopupResumeConsumed: () -> Unit = {},
    onShortcutConsumed: () -> Unit = {},
    libraryViewModel: LibraryViewModel = hiltViewModel(),
    musicViewModel: MusicControllerViewModel = hiltViewModel(),
    playlistsViewModel: VideoPlaylistsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    val libraryState by libraryViewModel.uiState.collectAsStateWithLifecycle()
    val musicState by musicViewModel.uiState.collectAsStateWithLifecycle()
    val playlistsState by playlistsViewModel.uiState.collectAsStateWithLifecycle()
    val mediaInfoState by libraryViewModel.mediaInfoState.collectAsStateWithLifecycle()

    val requiredPerms = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_AUDIO)
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    fun checkVideoPerm(): Boolean {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_VIDEO else Manifest.permission.READ_EXTERNAL_STORAGE
        return ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager())
    }

    fun checkAudioPerm(): Boolean {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
        return ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager())
    }

    ReportDrawnWhen { !libraryState.isLoading || !libraryState.hasPermission }

    LaunchedEffect(Unit) {
        libraryViewModel.onPermissionChanged(checkVideoPerm())
        musicViewModel.onPermissionChanged(checkAudioPerm())
    }

    var backupReminderShown by remember { mutableStateOf(false) }
    LaunchedEffect(libraryState.preferences.monthlyBackupReminder, libraryState.preferences.lastBackupAt) {
        val prefs = libraryState.preferences
        val thirtyDaysMs = 30L * 24L * 60L * 60L * 1000L
        if (!backupReminderShown && prefs.monthlyBackupReminder && prefs.lastBackupAt > 0L && (System.currentTimeMillis() - prefs.lastBackupAt) > thirtyDaysMs) {
            backupReminderShown = true
            snackbar.showSnackbar("Backup reminder: It's been 30+ days since your last backup (Settings → Quick Backup).")
        }
    }

    LaunchedEffect(shortcutAction) {
        when (shortcutAction) {
            MainActivity.ACTION_SHORTCUT_WATCH_LOG -> {
                navController.navigate(Routes.WATCH_LOG)
                onShortcutConsumed()
            }
            MainActivity.ACTION_SHORTCUT_STUDIO -> {
                navController.navigate(Routes.STUDIO)
                onShortcutConsumed()
            }
            MainActivity.ACTION_SHORTCUT_RESUME_VIDEO -> {
                val cw = libraryState.continueWatching.firstOrNull()
                if (cw != null) {
                    navController.navigate(Routes.player(cw.uri.toString(), cw.cinemaTitle, cw.displayName, cw.mediaKey, cw.absolutePath.orEmpty()))
                    onShortcutConsumed()
                } else {
                    val latest = libraryViewModel.getLatestResumableVideo()
                    if (latest != null) {
                        val title = latest.cleanTitle.ifBlank { latest.displayName }
                        navController.navigate(Routes.player(latest.uri, title, latest.displayName, latest.mediaKey))
                    }
                    onShortcutConsumed()
                }
            }
        }
    }

    val permsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        libraryViewModel.onPermissionChanged(checkVideoPerm())
        musicViewModel.onPermissionChanged(checkAudioPerm())
    }

    var pendingRename by remember { mutableStateOf<Pair<Uri, String>?>(null) }
    val intentSenderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        val approved = res.resultCode == Activity.RESULT_OK
        if (approved) {
            pendingRename?.let { (u, n) -> libraryViewModel.onRenamePermissionGranted(u, n) } ?: run {
                libraryViewModel.onPendingVaultDeleteResult(true)
                libraryViewModel.refresh()
                musicViewModel.refresh()
            }
        } else if (pendingRename == null) {
            libraryViewModel.onPendingVaultDeleteResult(false)
        }
        pendingRename = null
    }

    LaunchedEffect(Unit) {
        libraryViewModel.events.collect { ev ->
            when (ev) {
                is LibraryEvent.Snackbar -> snackbar.showSnackbar(ev.message)
                is LibraryEvent.LaunchIntentSender -> {
                    if (ev.pendingRenameUri != null && ev.pendingRenameName != null) pendingRename = ev.pendingRenameUri to ev.pendingRenameName
                    intentSenderLauncher.launch(IntentSenderRequest.Builder(ev.intentSender).build())
                }
                is LibraryEvent.ShareVideos -> shareUris(context, ev.uris)
            }
        }
    }

    LaunchedEffect(Unit) {
        musicViewModel.messages.collect { snackbar.showSnackbar(it) }
    }

    LaunchedEffect(externalPlayRequest) {
        externalPlayRequest?.let { req ->
            val uri = req.uri; val title = req.title; val isAudio = req.isAudio
            onExternalRequestConsumed()
            if (isAudio) {
                musicViewModel.playVideoAsAudio(uri, title, 0L)
                navController.navigate(Routes.NOW_PLAYING)
            } else {
                navController.navigate(Routes.player(uri, title, title, uri))
            }
        }
    }

    var showOnboardingManually by remember { mutableStateOf(false) }
    var customThumbTarget by remember { mutableStateOf<Pair<String, String>?>(null) } // (targetKey, targetType)
    val customThumbPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { imageUri ->
        val tgt = customThumbTarget
        if (imageUri != null && tgt != null) {
            libraryViewModel.setCustomThumbnailFromGallery(tgt.first, tgt.second, imageUri)
        }
        customThumbTarget = null
    }

    LaunchedEffect(resumePopupRequest) {
        resumePopupRequest?.let { b ->
            onPopupResumeConsumed()
            val u = b.getString(PopupVideoService.EXTRA_URI).orEmpty()
            val t = b.getString(PopupVideoService.EXTRA_TITLE).orEmpty()
            val raw = b.getString(PopupVideoService.EXTRA_RAW).orEmpty()
            val k = b.getString(PopupVideoService.EXTRA_KEY).orEmpty()
            val p = b.getString(PopupVideoService.EXTRA_PATH).orEmpty()
            if (u.isNotBlank()) {
                navController.navigate(Routes.player(u, t, raw, k, p, fromZero = false))
            }
        }
    }

    var activeActionVideo by remember { mutableStateOf<VideoItem?>(null) }
    var renameTarget by remember { mutableStateOf<VideoItem?>(null) }
    var deleteTargets by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var playlistAddTargets by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
    var showMediaInfo by remember { mutableStateOf(false) }
    var showVideoSort by remember { mutableStateOf(false) }
    var showFolderSort by remember { mutableStateOf(false) }

    fun openVideo(v: VideoItem, fromZero: Boolean = false, fromCinema: Boolean = false) {
        navController.navigate(
            Routes.player(
                uri = v.uri.toString(),
                title = v.effectiveTitle(libraryState.preferences.cleanTitleMode),
                rawName = v.displayName,
                key = v.mediaKey,
                absPath = v.absolutePath.orEmpty(),
                fromZero = fromZero,
                fromCinema = fromCinema,
            )
        )
    }

    NavHost(
        navController = navController,
        startDestination = Routes.HOME,
        enterTransition = {
            slideInHorizontally(PranavMotion.spatialDefault()) { it / 5 } + fadeIn(PranavMotion.effectDefault())
        },
        exitTransition = {
            slideOutHorizontally(PranavMotion.spatialDefault()) { -it / 8 } + fadeOut(PranavMotion.effectFast())
        },
        popEnterTransition = {
            slideInHorizontally(PranavMotion.spatialDefault()) { -it / 8 } + fadeIn(PranavMotion.effectDefault())
        },
        popExitTransition = {
            slideOutHorizontally(PranavMotion.spatialDefault()) { it / 5 } + fadeOut(PranavMotion.effectFast())
        },
    ) {
        composable(Routes.HOME) {
            var section by rememberSaveable { mutableStateOf(AppSection.VIDEO) }
            var videoTab by rememberSaveable { mutableStateOf(VideoHomeTab.CINEMA) }
            var musicTab by rememberSaveable { mutableStateOf(MusicSubTab.FOLDERS) }
            var searchOpen by rememberSaveable { mutableStateOf(false) }
            val folderListState = rememberLazyListState()
            val videoListState = rememberLazyListState()
            val videoGridState = rememberLazyGridState()
            val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

            val activeGesture = libraryState.preferences.vaultSecretGesture
            var lastBackPressMs by remember { mutableLongStateOf(0L) }

            // Complete System Navigation Back Guard: clears selection -> closes search -> navigates tabs -> double-back to exit
            BackHandler(enabled = true) {
                when {
                    libraryState.isSelectionMode && section == AppSection.VIDEO -> libraryViewModel.clearSelection()
                    searchOpen -> {
                        searchOpen = false
                        libraryViewModel.setSearchQuery("")
                    }
                    section == AppSection.MUSIC && musicTab != MusicSubTab.FOLDERS -> musicTab = MusicSubTab.FOLDERS
                    section == AppSection.MUSIC -> section = AppSection.VIDEO
                    videoTab != VideoHomeTab.CINEMA -> videoTab = VideoHomeTab.CINEMA
                    else -> {
                        val now = System.currentTimeMillis()
                        if (now - lastBackPressMs <= 2_000L) {
                            (context as? Activity)?.finish()
                        } else {
                            lastBackPressMs = now
                            scope.launch { snackbar.showSnackbar("Press Back again to exit") }
                        }
                    }
                }
            }

            val fabExpanded by remember(videoTab) {
                derivedStateOf {
                    when (videoTab) {
                        VideoHomeTab.FOLDERS -> folderListState.firstVisibleItemIndex == 0 && folderListState.firstVisibleItemScrollOffset < 80
                        VideoHomeTab.CINEMA -> if (libraryState.preferences.videoLayoutMode == VideoLayoutMode.GRID) {
                            videoGridState.firstVisibleItemIndex == 0 && videoGridState.firstVisibleItemScrollOffset < 80
                        } else {
                            videoListState.firstVisibleItemIndex == 0 && videoListState.firstVisibleItemScrollOffset < 80
                        }
                        else -> true
                    }
                }
            }

            Scaffold(
                modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snackbar) },
                topBar = {
                    if (libraryState.isSelectionMode && section == AppSection.VIDEO) {
                        TopAppBar(
                            title = { Text("${libraryState.selectedMediaKeys.size} selected") },
                            navigationIcon = { IconButton(onClick = libraryViewModel::clearSelection) { Icon(Icons.Rounded.Close, "Clear") } },
                            actions = {
                                IconButton(onClick = { libraryViewModel.selectAll(libraryState.filteredVideos) }) { Icon(Icons.Rounded.SelectAll, "Select all") }
                                IconButton(onClick = { libraryViewModel.shareVideos(libraryViewModel.selectedVideos()) }) { Icon(Icons.Rounded.Share, "Share") }
                                IconButton(onClick = { playlistAddTargets = libraryViewModel.selectedVideos() }) { Icon(Icons.Rounded.PlaylistAdd, "Playlist") }
                                IconButton(onClick = { libraryViewModel.markSelectedWatched(true) }) { Icon(Icons.Rounded.CheckCircle, "Watched") }
                                IconButton(onClick = { libraryViewModel.hideVideosToVault(libraryViewModel.selectedVideos()) }) { Icon(Icons.Rounded.Lock, "Hide to Vault") }
                                IconButton(onClick = { deleteTargets = libraryViewModel.selectedVideos() }) { Icon(Icons.Rounded.Delete, "Delete", tint = MaterialTheme.colorScheme.error) }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                        )
                    } else {
                        TopAppBar(
                            scrollBehavior = scrollBehavior,
                            title = {
                                VaultHeaderUnlockTitle(
                                    activeGesture = activeGesture,
                                    onUnlockVault = { navController.navigate(Routes.VAULT) },
                                )
                            },
                            actions = {
                                if (section == AppSection.VIDEO) {
                                    IconButton(onClick = { navController.navigate(Routes.WATCH_LOG) }) {
                                        Icon(Icons.Rounded.History, contentDescription = "What I Watched")
                                    }
                                    if (videoTab == VideoHomeTab.FOLDERS || videoTab == VideoHomeTab.CINEMA) {
                                        IconButton(onClick = {
                                            if (videoTab == VideoHomeTab.FOLDERS) videoTab = VideoHomeTab.CINEMA
                                            searchOpen = !searchOpen
                                            if (!searchOpen) libraryViewModel.setSearchQuery("")
                                        }) { Icon(Icons.Rounded.Search, "Search") }
                                        IconButton(onClick = { if (videoTab == VideoHomeTab.FOLDERS) showFolderSort = true else showVideoSort = true }) {
                                            Icon(Icons.AutoMirrored.Rounded.Sort, "Sort")
                                        }
                                        IconButton(onClick = {
                                            if (videoTab == VideoHomeTab.FOLDERS) libraryViewModel.toggleFolderViewMode()
                                            else libraryViewModel.cycleVideoLayoutMode()
                                        }) {
                                            val icon = if (videoTab == VideoHomeTab.FOLDERS) {
                                                if (libraryState.preferences.folderViewMode == FolderViewMode.FLAT) Icons.Rounded.AccountTree else Icons.Rounded.Folder
                                            } else when (libraryState.preferences.videoLayoutMode) {
                                                VideoLayoutMode.DETAILED_LIST -> Icons.Rounded.GridView
                                                VideoLayoutMode.GRID -> Icons.Rounded.ViewAgenda
                                                VideoLayoutMode.COMPACT_LIST -> Icons.Rounded.ViewList
                                            }
                                            Icon(icon, "View mode")
                                        }
                                    }
                                }
                                IconButton(onClick = { navController.navigate(Routes.SETTINGS) }) { Icon(Icons.Rounded.Settings, "Settings") }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.background,
                                scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            ),
                        )
                    }
                },
                bottomBar = {
                    Column {
                        // Docked translucent Mini-Player across both Video and Music sections
                        DockedMiniPlayer(
                            state = musicState,
                            onExpand = { navController.navigate(Routes.NOW_PLAYING) },
                            onTogglePlayPause = musicViewModel::togglePlayPause,
                            onSkipNext = musicViewModel::skipNext,
                            onSkipPrev = musicViewModel::skipPrevious,
                        )
                        if (section == AppSection.VIDEO) {
                            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                                VideoHomeTab.entries.forEach { tab ->
                                    NavigationBarItem(
                                        selected = videoTab == tab,
                                        onClick = { videoTab = tab },
                                        icon = { Icon(tab.icon, tab.label) },
                                        label = { Text(tab.label) },
                                    )
                                }
                            }
                        }
                    }
                },
                floatingActionButton = {
                    if (section == AppSection.VIDEO && (videoTab == VideoHomeTab.FOLDERS || videoTab == VideoHomeTab.CINEMA) && libraryState.hasPermission && !libraryState.isSelectionMode) {
                        ResumeLastVideoFab(
                            video = libraryState.lastPlayedVideo,
                            cleanTitleMode = libraryState.preferences.cleanTitleMode,
                            expanded = fabExpanded,
                            onClick = { openVideo(it) },
                        )
                    }
                },
            ) { innerPadding ->
                Column(Modifier.fillMaxSize().padding(innerPadding)) {
                    // Expressive Sliding Liquid-Spring Deck Switcher: Video | Music
                    LiquidSegmentedPill(
                        items = AppSection.entries,
                        selectedItem = section,
                        labelOf = { it.label },
                        iconOf = { if (it == AppSection.VIDEO) Icons.Rounded.VideoLibrary else Icons.Rounded.MusicNote },
                        onSelect = { section = it },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )

                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        AnimatedContent(
                            targetState = section,
                            transitionSpec = {
                                val dir = if (targetState == AppSection.MUSIC) 1 else -1
                                (slideInHorizontally(PranavMotion.spatialDefault()) { it / 4 * dir } + fadeIn(PranavMotion.effectDefault())) togetherWith
                                    (slideOutHorizontally(PranavMotion.spatialDefault()) { -it / 4 * dir } + fadeOut(PranavMotion.effectFast()))
                            },
                            label = "section_switch",
                        ) { activeSection ->
                            if (activeSection == AppSection.VIDEO) {
                                if (!libraryState.hasPermission && (videoTab == VideoHomeTab.FOLDERS || videoTab == VideoHomeTab.CINEMA)) {
                                    PermissionGateView(
                                        title = "Access Your Media Library",
                                        subtitle = "Pranav Player indexes local videos & music offline with zero ads or telemetry.",
                                        onRequestPermission = { permsLauncher.launch(requiredPerms) },
                                        onOpenAllFilesAccess = { openAllFilesPermission(context) },
                                        showAllFilesOption = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R,
                                    )
                                } else {
                                    when (videoTab) {
                                        VideoHomeTab.FOLDERS -> FoldersTab(
                                            uiState = libraryState,
                                            listState = folderListState,
                                            onRefresh = libraryViewModel::refresh,
                                            onResumeVideo = { openVideo(it) },
                                            onDismissContinueWatching = libraryViewModel::dismissContinueWatching,
                                            onOpenFolder = { navController.navigate(Routes.folderDetail(it.path, it.name)) },
                                            onHideFolder = libraryViewModel::hideFolder,
                                            onHideFolderToVault = libraryViewModel::hideFolderToVault,
                                            onPickFolderThumbnail = { folder ->
                                                customThumbTarget = "folder:${folder.path}" to "FOLDER"
                                                customThumbPicker.launch("image/*")
                                            },
                                            onResetFolderThumbnail = { folder ->
                                                libraryViewModel.resetCustomThumbnail("folder:${folder.path}")
                                            },
                                            onPlayVideo = { openVideo(it, fromCinema = false) },
                                            onVideoMenu = { activeActionVideo = it },
                                            onToggleSelect = { libraryViewModel.toggleSelection(it.mediaKey) },
                                            onSecretPinchVaultTrigger = { navController.navigate(Routes.VAULT) },
                                        )
                                        VideoHomeTab.CINEMA -> CinemaTab(
                                            uiState = libraryState,
                                            searchActive = searchOpen,
                                            listState = videoListState,
                                            onRefresh = libraryViewModel::refresh,
                                            onSearchChange = libraryViewModel::setSearchQuery,
                                            onSearchCommit = libraryViewModel::commitSearchQuery,
                                            onOpenSeries = { navController.navigate(Routes.seriesDetail(it.showName)) },
                                            onOpenFolder = { navController.navigate(Routes.folderDetail(it.path, it.name)) },
                                            onResumeVideo = { openVideo(it) },
                                            onDismissContinueWatching = libraryViewModel::dismissContinueWatching,
                                            onPlayVideo = { openVideo(it, fromCinema = true) },
                                            onVideoMenu = { activeActionVideo = it },
                                            onToggleSelect = { libraryViewModel.toggleSelection(it.mediaKey) },
                                        )
                                        
                                        VideoHomeTab.WATCH_LOG -> WatchLogScreen(
                                            entries = libraryState.watchLog,
                                            onBack = { videoTab = VideoHomeTab.FOLDERS },
                                            onReplay = { e -> navController.navigate(Routes.player(e.uri, e.displayTitle, e.cleanTitle, e.mediaKey)) },
                                            onRemove = libraryViewModel::removeWatchLogEntry,
                                        )
                                        VideoHomeTab.PLAYLISTS -> VideoPlaylistsTab(
                                            state = playlistsState,
                                            onOpenFavorites = { navController.navigate(Routes.FAVORITES) },
                                            onOpenWatchLog = { navController.navigate(Routes.WATCH_LOG) },
                                            onOpenHistory = { navController.navigate(Routes.HISTORY) },
                                            onOpenVault = { navController.navigate(Routes.VAULT) },
                                            onOpenStudio = { navController.navigate(Routes.STUDIO) },
                                            onOpenPlaylist = { navController.navigate(Routes.playlistDetail(it.id, it.name)) },
                                            onCreatePlaylist = playlistsViewModel::createPlaylist,
                                            onRenamePlaylist = playlistsViewModel::renamePlaylist,
                                            onDeletePlaylist = playlistsViewModel::deletePlaylist,
                                        )
                                    }
                                }
                            } else {
                                if (!musicState.hasPermission) {
                                    PermissionGateView(
                                        title = "Access Your Music Library",
                                        subtitle = "Grant audio permission to play lossless FLAC, synced lyrics, folders, and Rust EQ.",
                                        onRequestPermission = { permsLauncher.launch(requiredPerms) },
                                        onOpenAllFilesAccess = { openAllFilesPermission(context) },
                                        showAllFilesOption = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R,
                                    )
                                } else {
                                    MusicLibraryView(
                                        state = musicState,
                                        activeTab = musicTab,
                                        onSelectTab = { musicTab = it },
                                        onPlayTracks = { list, idx, shuf ->
                                            musicViewModel.playTracks(list, idx, shuf)
                                        },
                                        onAddPlayNext = musicViewModel::addPlayNext,
                                        onToggleFavorite = musicViewModel::toggleFavorite,
                                        onHideFolder = musicViewModel::hideMusicFolder,
                                        onHideTrackToVault = { track ->
                                            musicViewModel.hideTrackToVault(track) { sender ->
                                                intentSenderLauncher.launch(IntentSenderRequest.Builder(sender).build())
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        composable(
            route = Routes.FOLDER_DETAIL,
            arguments = listOf(navArgument("path") { type = NavType.StringType }, navArgument("name") { type = NavType.StringType }),
        ) { b ->
            val path = b.arguments?.getString("path").orEmpty()
            val name = b.arguments?.getString("name").orEmpty()
            FolderDetailScreen(
                folderPath = path,
                folderName = name,
                uiState = libraryState,
                onBack = { navController.popBackStack() },
                onCycleLayout = libraryViewModel::cycleVideoLayoutMode,
                onPlayVideo = { openVideo(it) },
                onVideoMenu = { activeActionVideo = it },
                onToggleSelect = { libraryViewModel.toggleSelection(it.mediaKey) },
                onUpdateSort = { spec, ov -> libraryViewModel.updateVideoSort(spec, path, ov) },
                onSelectFilter = libraryViewModel::updateFilter,
            )
        }

        composable(
            route = Routes.SERIES_DETAIL,
            arguments = listOf(navArgument("show") { type = NavType.StringType }),
        ) { b ->
            val show = b.arguments?.getString("show").orEmpty()
            SeriesDetailScreen(
                showName = show,
                series = libraryState.seriesByName(show),
                cleanTitleMode = libraryState.preferences.cleanTitleMode,
                onBack = { navController.popBackStack() },
                onPlayEpisode = { openVideo(it, fromCinema = true) },
                onVideoMenu = { activeActionVideo = it },
            )
        }

        composable(Routes.WATCH_LOG) {
            WatchLogScreen(
                entries = libraryState.watchLog,
                onBack = { navController.popBackStack() },
                onReplay = { e -> navController.navigate(Routes.player(e.uri, e.displayTitle, e.cleanTitle, e.mediaKey)) },
                onRemove = libraryViewModel::removeWatchLogEntry,
            )
        }

        composable(
            route = Routes.PLAYLIST_DETAIL,
            arguments = listOf(navArgument("id") { type = NavType.LongType }, navArgument("name") { type = NavType.StringType }),
        ) { b ->
            PlaylistDetailScreen(
                playlistId = b.arguments?.getLong("id") ?: 0L,
                playlistName = b.arguments?.getString("name").orEmpty(),
                viewModel = playlistsViewModel,
                onBack = { navController.popBackStack() },
                onPlayUri = { u, t, k -> navController.navigate(Routes.player(u, t, t, k)) },
            )
        }

        composable(Routes.FAVORITES) {
            FavoritesAndHistoryScreen("Favorites", playlistsState.favorites, false, { navController.popBackStack() }, {}, { navController.navigate(Routes.player(it.uri, it.cleanTitle.ifBlank { it.displayName }, it.displayName, it.mediaKey)) }, playlistsViewModel::removeFavorite)
        }

        composable(Routes.HISTORY) {
            FavoritesAndHistoryScreen("Watch History", playlistsState.history, true, { navController.popBackStack() }, playlistsViewModel::clearHistory, { navController.navigate(Routes.player(it.uri, it.cleanTitle.ifBlank { it.displayName }, it.displayName, it.mediaKey)) })
        }

        composable(Routes.VAULT) {
            StealthVaultScreen(
                onBack = { navController.popBackStack() },
                onPlayVaultVideo = { uri, title -> navController.navigate(Routes.player(uri.toString(), title, title, "vault_$uri", isVault = true)) },
                onPlayVaultAudio = { uri, title ->
                    musicViewModel.playVideoAsAudio(uri.toString(), title, 0L, isVaultItem = true)
                    navController.navigate(Routes.NOW_PLAYING)
                },
            )
        }

        composable(
            route = Routes.NOW_PLAYING,
            enterTransition = {
                slideInVertically(spring(dampingRatio = 0.84f, stiffness = 380f)) { it / 2 } +
                    scaleIn(spring(dampingRatio = 0.86f, stiffness = 380f), initialScale = 0.94f) +
                    fadeIn()
            },
            exitTransition = {
                slideOutVertically(spring(dampingRatio = 0.9f, stiffness = 420f)) { it / 2 } +
                    scaleOut(targetScale = 0.94f) +
                    fadeOut()
            },
            popExitTransition = {
                slideOutVertically(spring(dampingRatio = 0.9f, stiffness = 420f)) { it / 2 } +
                    scaleOut(targetScale = 0.94f) +
                    fadeOut()
            },
        ) {
            NowPlayingScreen(state = musicState, viewModel = musicViewModel, onCollapse = { navController.popBackStack() })
        }

        composable(Routes.SETTINGS) {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                onRescanLibrary = {
                    libraryViewModel.refresh()
                    musicViewModel.refresh()
                    scope.launch { snackbar.showSnackbar("Rescanning MediaStore…") }
                },
                onOpenVault = { navController.navigate(Routes.VAULT) },
                onOpenHyperOsGuard = { navController.navigate(Routes.HYPEROS_GUARD) },
                onOpenQuickGuide = { showOnboardingManually = true },
                onOpenGestureGuide = { navController.navigate(Routes.GESTURE_GUIDE) },
                onOpenStudio = { navController.navigate(Routes.STUDIO) },
                onOpenDiagnostics = { navController.navigate(Routes.DIAGNOSTICS) },
            )
        }

        composable(Routes.HYPEROS_GUARD) {
            HyperOsGuardScreen(onBack = { navController.popBackStack() })
        }

        composable(Routes.DIAGNOSTICS) {
            DiagnosticsScreen(onBack = { navController.popBackStack() })
        }

        composable(Routes.STUDIO) {
            OfflineStudioScreen(onBack = { navController.popBackStack() })
        }

        composable(Routes.GESTURE_GUIDE) {
            GestureGuideScreen(prefs = libraryState.preferences, onBack = { navController.popBackStack() })
        }

        composable(
            route = Routes.PLAYER,
            enterTransition = { scaleIn(PranavMotion.spatialDefault(), initialScale = 0.92f) + fadeIn(PranavMotion.effectDefault()) },
            exitTransition = { scaleOut(PranavMotion.effectFast(), targetScale = 0.94f) + fadeOut(PranavMotion.effectFast()) },
            popEnterTransition = { scaleIn(PranavMotion.spatialDefault(), initialScale = 0.94f) + fadeIn(PranavMotion.effectDefault()) },
            popExitTransition = { scaleOut(PranavMotion.effectFast(), targetScale = 0.92f) + fadeOut(PranavMotion.effectFast()) },
            arguments = listOf(
                navArgument("uri") { type = NavType.StringType; defaultValue = "" },
                navArgument("title") { type = NavType.StringType; defaultValue = "Video" },
                navArgument("raw") { type = NavType.StringType; defaultValue = "Video" },
                navArgument("key") { type = NavType.StringType; defaultValue = "" },
                navArgument("path") { type = NavType.StringType; defaultValue = "" },
                navArgument("zero") { type = NavType.BoolType; defaultValue = false },
                navArgument("vault") { type = NavType.BoolType; defaultValue = false },
                navArgument("cinema") { type = NavType.BoolType; defaultValue = false },
            ),
        ) { b ->
            val uri = b.arguments?.getString("uri").orEmpty()
            val title = b.arguments?.getString("title").orEmpty()
            val raw = b.arguments?.getString("raw").orEmpty()
            val key = b.arguments?.getString("key").orEmpty()
            val absPath = b.arguments?.getString("path").orEmpty().takeIf { it.isNotBlank() }
            val zero = b.arguments?.getBoolean("zero") ?: false
            val isVault = b.arguments?.getBoolean("vault") ?: false
            val fromCinema = b.arguments?.getBoolean("cinema") ?: false
            val currentVideoObj = remember(libraryState.allVideos, key) {
                libraryState.allVideos.firstOrNull { it.mediaKey == key }
            }
            val folderSiblings = remember(libraryState.allVideos, key, isVault) {
                if (isVault) emptyList() else libraryState.orderedSiblingsFor(key)
            }
            val siblingIdx = remember(folderSiblings, key) { folderSiblings.indexOfFirst { it.mediaKey == key } }
            val nextVideo = remember(folderSiblings, siblingIdx) {
                if (siblingIdx in 0 until folderSiblings.lastIndex) folderSiblings[siblingIdx + 1] else null
            }

            VideoPlayerScreen(
                mediaUri = uri,
                mediaTitle = title,
                rawFileName = raw,
                mediaKey = key,
                absolutePath = absPath,
                showName = currentVideoObj?.showName,
                nextEpisodeLabel = nextVideo?.episodePill ?: nextVideo?.cleanTitle,
                fallbackDurationMs = currentVideoObj?.durationMs ?: 0L,
                fallbackFileSizeBytes = currentVideoObj?.sizeBytes ?: 0L,
                initialWidth = currentVideoObj?.width ?: 0,
                initialHeight = currentVideoObj?.height ?: 0,
                isSeriesEpisode = currentVideoObj?.isSeriesEpisode == true,
                hasMovieYearTag = currentVideoObj?.year != null,
                openedFromCinemaTab = fromCinema,
                startFromZero = zero,
                isVaultItem = isVault,
                siblings = folderSiblings.map { PopupSiblingItem(it.uri.toString(), it.effectiveTitle(libraryState.preferences.cleanTitleMode), it.displayName, it.mediaKey, it.absolutePath, it.showName, it.durationMs, it.sizeBytes) },
                siblingIndex = siblingIdx,
                hasNextVideo = nextVideo != null,
                onPlayNextVideo = nextVideo?.let { nxt ->
                    {
                        navController.popBackStack()
                        openVideo(nxt, fromZero = false)
                    }
                },
                onPlayAsBackgroundAudio = { u, t, pos ->
                    musicViewModel.playVideoAsAudio(u, t, pos, isVaultItem = isVault)
                    navController.popBackStack()
                    navController.navigate(Routes.NOW_PLAYING)
                },
                onBack = { navController.popBackStack() },
            )
        }
    }

    // Shared Action Sheets & Dialogs
    activeActionVideo?.let { v ->
        VideoActionsBottomSheet(
            video = v,
            cleanTitleMode = libraryState.preferences.cleanTitleMode,
            onPlay = { activeActionVideo = null; openVideo(v) },
            onPlayFromStart = { activeActionVideo = null; openVideo(v, fromZero = true) },
            onPlayAsAudio = {
                activeActionVideo = null
                musicViewModel.playVideoAsAudio(v.uri.toString(), v.effectiveTitle(libraryState.preferences.cleanTitleMode), v.positionMs)
                navController.navigate(Routes.NOW_PLAYING)
            },
            onToggleFavorite = { activeActionVideo = null; libraryViewModel.toggleFavorite(v) },
            onAddToPlaylist = { activeActionVideo = null; playlistAddTargets = listOf(v) },
            onToggleWatched = { activeActionVideo = null; libraryViewModel.toggleWatched(v) },
            onRename = { activeActionVideo = null; renameTarget = v },
            onDelete = { activeActionVideo = null; deleteTargets = listOf(v) },
            onShare = { activeActionVideo = null; libraryViewModel.shareVideos(listOf(v)) },
            onHideToVault = { activeActionVideo = null; libraryViewModel.hideVideosToVault(listOf(v)) },
            onPickCustomThumbnail = {
                activeActionVideo = null
                customThumbTarget = v.mediaKey to "VIDEO"
                customThumbPicker.launch("image/*")
            },
            onResetCustomThumbnail = {
                activeActionVideo = null
                libraryViewModel.resetCustomThumbnail(v.mediaKey)
            },
            onMediaInfo = { activeActionVideo = null; showMediaInfo = true; libraryViewModel.loadMediaInfo(v) },
            onDismiss = { activeActionVideo = null },
        )
    }

    if (showMediaInfo) {
        MediaInfoBottomSheet(mediaInfoState.info, mediaInfoState.isLoading, { scope.launch { snackbar.showSnackbar("OpenSubtitles hash copied") } }) {
            showMediaInfo = false
            libraryViewModel.clearMediaInfo()
        }
    }
    renameTarget?.let { t -> RenameDialog(t.displayName, { libraryViewModel.renameVideo(t, it); renameTarget = null }, { renameTarget = null }) }
    if (deleteTargets.isNotEmpty()) {
        val list = deleteTargets
        DeleteConfirmDialog(list.size, list.singleOrNull()?.cleanTitle, { libraryViewModel.deleteVideos(list); deleteTargets = emptyList() }, { deleteTargets = emptyList() })
    }
    if (playlistAddTargets.isNotEmpty()) {
        val list = playlistAddTargets
        AddToPlaylistDialog(libraryState.playlists, { libraryViewModel.addVideosToPlaylist(it, list); playlistAddTargets = emptyList() }, { libraryViewModel.createPlaylistAndAdd(it, list); playlistAddTargets = emptyList() }, { playlistAddTargets = emptyList() })
    }
    if (showVideoSort) SortAndFilterBottomSheet(libraryState.preferences.videoSort, libraryState.preferences.activeFilter, onSelectSort = { s, _ -> libraryViewModel.updateVideoSort(s) }, onSelectFilter = libraryViewModel::updateFilter, onDismiss = { showVideoSort = false })
    if (showFolderSort) FolderSortBottomSheet(libraryState.preferences.folderSortField, libraryState.preferences.folderSortDirection, libraryViewModel::updateFolderSort) { showFolderSort = false }

    if (!libraryState.preferences.onboardingCompleted || showOnboardingManually) {
        OnboardingQuickStartSheet(
            hasMediaPermission = libraryState.hasPermission && musicState.hasPermission,
            onRequestMediaPermission = { permsLauncher.launch(requiredPerms) },
            onOpenHyperOsGuard = { navController.navigate(Routes.HYPEROS_GUARD) },
            onComplete = {
                showOnboardingManually = false
                libraryViewModel.setOnboardingCompleted(true)
            },
        )
    }
}

private fun openAllFilesPermission(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}")))
        }
    }
}

private fun shareUris(context: Context, uris: List<Uri>) {
    if (uris.isEmpty()) return
    val intent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).apply { type = "video/*"; putExtra(Intent.EXTRA_STREAM, uris.first()); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).apply { type = "video/*"; putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris)); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }
    runCatching { context.startActivity(Intent.createChooser(intent, "Share")) }
}
