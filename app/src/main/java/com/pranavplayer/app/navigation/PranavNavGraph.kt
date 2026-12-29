package com.pranavplayer.app.navigation

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.ReportDrawnWhen
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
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
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.compose.ui.res.stringResource
import com.pranavplayer.app.MainActivity
import com.pranavplayer.app.R
import com.pranavplayer.app.core.datastore.FolderViewMode
import com.pranavplayer.app.core.datastore.VideoLayoutMode
import com.pranavplayer.app.core.media.MusicTrack
import com.pranavplayer.app.core.media.PopupSiblingItem
import com.pranavplayer.app.core.media.PopupVideoService
import com.pranavplayer.app.core.media.SmartPlaylistKind
import com.pranavplayer.app.core.media.VideoItem
import com.pranavplayer.app.core.ui.components.AddToPlaylistDialog
import com.pranavplayer.app.core.ui.components.DeleteConfirmDialog
import com.pranavplayer.app.core.ui.components.EditTitleDialog
import com.pranavplayer.app.core.ui.components.FolderSortBottomSheet
import com.pranavplayer.app.core.ui.components.MediaInfoBottomSheet
import com.pranavplayer.app.core.ui.components.PermissionGateView
import com.pranavplayer.app.core.ui.components.RenameDialog
import com.pranavplayer.app.core.ui.components.ResumeLastVideoFab
import com.pranavplayer.app.core.ui.components.SortAndFilterBottomSheet
import com.pranavplayer.app.core.ui.components.VaultHeaderUnlockTitle
import com.pranavplayer.app.core.ui.components.VideoActionsBottomSheet
import com.pranavplayer.app.core.ui.motion.LocalPranavMotionConfig
import com.pranavplayer.app.core.ui.motion.PranavMotion
import com.pranavplayer.app.feature.diagnostics.DiagnosticsScreen
import com.pranavplayer.app.feature.library.ExternalStorageBrowserScreen
import com.pranavplayer.app.feature.library.FolderDetailScreen
import com.pranavplayer.app.feature.library.LibraryEvent
import com.pranavplayer.app.feature.library.LibraryViewModel
import com.pranavplayer.app.feature.library.SeriesDetailScreen
import com.pranavplayer.app.feature.library.StorageCleanerScreen
import com.pranavplayer.app.feature.library.VideoHomeScreen
import com.pranavplayer.app.feature.library.VideoSubTab
import com.pranavplayer.app.feature.library.WatchLogScreen
import com.pranavplayer.app.feature.more.MoreScreen
import com.pranavplayer.app.feature.music.AudioTagEditorSheet
import com.pranavplayer.app.feature.music.DockedMiniPlayer
import com.pranavplayer.app.feature.music.MusicControllerViewModel
import com.pranavplayer.app.feature.music.MusicLibraryView
import com.pranavplayer.app.feature.music.MusicSubTab
import com.pranavplayer.app.feature.music.NowPlayingScreen
import com.pranavplayer.app.feature.onboarding.GestureGuideScreen
import com.pranavplayer.app.feature.onboarding.OnboardingQuickStartSheet
import com.pranavplayer.app.feature.player.VideoPlayerScreen
import com.pranavplayer.app.feature.playlists.FavoritesAndHistoryScreen
import com.pranavplayer.app.feature.playlists.PlaylistDetailScreen
import com.pranavplayer.app.feature.playlists.SmartPlaylistDetailScreen
import com.pranavplayer.app.feature.playlists.VideoPlaylistsTab
import com.pranavplayer.app.feature.playlists.VideoPlaylistsViewModel
import com.pranavplayer.app.feature.settings.HyperOsGuardScreen
import com.pranavplayer.app.feature.settings.LicencesScreen
import com.pranavplayer.app.feature.settings.SettingsScreen
import com.pranavplayer.app.feature.studio.OfflineStudioScreen
import com.pranavplayer.app.feature.vault.StealthVaultScreen
import kotlinx.coroutines.launch
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.pranavplayer.app.core.ui.components.FloatingGlassNavigationBar
import com.pranavplayer.app.core.ui.theme.LocalPranavColors

/** Phase 4 Navigation: Four bottom items (Videos, Music, Playlists, More). */
enum class MainDestination(val label: String, val labelRes: Int, val icon: ImageVector) {
    VIDEOS("Videos", R.string.nav_videos, Icons.Rounded.VideoLibrary),
    MUSIC("Music", R.string.nav_music, Icons.Rounded.MusicNote),
    PLAYLISTS("Playlists", R.string.nav_playlists, Icons.AutoMirrored.Rounded.PlaylistPlay),
    MORE("More", R.string.nav_more, Icons.Rounded.MoreHoriz),
}

object Routes {
    const val HOME = "home"
    const val FOLDER_DETAIL = "folder/{path}/{name}"
    const val SERIES_DETAIL = "series/{show}"
    const val PLAYLIST_DETAIL = "playlist/{id}/{name}"
    const val SMART_PLAYLIST = "smart_playlist/{kind}"
    const val STORAGE_BROWSER = "storage_browser"
    const val STORAGE_CLEANER = "storage_cleaner"
    const val WATCH_LOG = "watch_log"
    const val FAVORITES = "favorites"
    const val HISTORY = "history"
    const val VAULT = "vault"
    const val NOW_PLAYING = "now_playing"
    const val SETTINGS = "settings"
    const val HYPEROS_GUARD = "hyperos_guard"
    const val DIAGNOSTICS = "diagnostics"
    const val LICENCES = "licences"
    const val STUDIO = "studio"
    const val GESTURE_GUIDE = "gesture_guide"
    const val PLAYER = "player?uri={uri}&title={title}&raw={raw}&key={key}&path={path}&zero={zero}&vault={vault}&cinema={cinema}&playlist={playlist}&mime={mime}&size={size}"

    fun folderDetail(path: String, name: String) = "folder/${Uri.encode(path)}/${Uri.encode(name)}"
    fun seriesDetail(show: String) = "series/${Uri.encode(show)}"
    fun playlistDetail(id: Long, name: String) = "playlist/$id/${Uri.encode(name)}"
    fun smartPlaylist(kind: SmartPlaylistKind) = "smart_playlist/${kind.name}"
    fun player(
        uri: String,
        title: String,
        rawName: String,
        key: String,
        absPath: String = "",
        fromZero: Boolean = false,
        isVault: Boolean = false,
        fromCinema: Boolean = false,
        isPlaylist: Boolean = false,
        mimeType: String = "",
        sizeBytes: Long = 0L,
    ) = "player?uri=${Uri.encode(uri)}&title=${Uri.encode(title)}&raw=${Uri.encode(rawName)}&key=${Uri.encode(key)}&path=${Uri.encode(absPath)}&zero=$fromZero&vault=$isVault&cinema=$fromCinema&playlist=$isPlaylist&mime=${Uri.encode(mimeType)}&size=$sizeBytes"
}

@Immutable
data class ExternalPlayRequest(
    val uri: String,
    val title: String,
    val displayName: String = title,
    val sizeBytes: Long = 0L,
    val isAudio: Boolean = false,
    val mimeType: String = "",
)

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

    val motion = LocalPranavMotionConfig.current
    val libraryState by libraryViewModel.uiState.collectAsStateWithLifecycle()
    val musicState by musicViewModel.uiState.collectAsStateWithLifecycle()
    val playlistsState by playlistsViewModel.uiState.collectAsStateWithLifecycle()
    val mediaInfoState by libraryViewModel.mediaInfoState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val cleanerDuplicateGroups by libraryViewModel.duplicateGroups.collectAsStateWithLifecycle()
    val isScanningDuplicates by libraryViewModel.isScanningDuplicates.collectAsStateWithLifecycle()
    val vaultTransferProgress by libraryViewModel.vaultTransferProgress.collectAsStateWithLifecycle()

    val requiredPerms = remember {
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_AUDIO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_AUDIO,
            )
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    fun checkFullVideoPerm(): Boolean {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_VIDEO else Manifest.permission.READ_EXTERNAL_STORAGE
        return ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }

    fun checkPartialVideoPerm(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            !checkFullVideoPerm() &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED

    fun checkAudioPerm(): Boolean {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
        return ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }

    fun syncPermissionsNow() {
        val fullVideo = checkFullVideoPerm()
        val partialVideo = checkPartialVideoPerm()
        libraryViewModel.onPermissionChanged(granted = fullVideo || partialVideo, isPartial = partialVideo)
        musicViewModel.onPermissionChanged(checkAudioPerm())
    }

    ReportDrawnWhen { !libraryState.isLoading || !libraryState.hasPermission }

    DisposableEffect(lifecycleOwner) {
        syncPermissionsNow()
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) syncPermissionsNow()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var backupReminderShown by remember { mutableStateOf(false) }
    LaunchedEffect(libraryState.preferences.monthlyBackupReminder, libraryState.preferences.lastBackupAt) {
        val prefs = libraryState.preferences
        val thirtyDaysMs = 30L * 24L * 60L * 60L * 1000L
        if (!backupReminderShown && prefs.monthlyBackupReminder && prefs.lastBackupAt > 0L && (System.currentTimeMillis() - prefs.lastBackupAt) > thirtyDaysMs) {
            backupReminderShown = true
            snackbar.showSnackbar("Backup reminder: It's been 30+ days since your last backup (Settings → Advanced).")
        }
    }

    LaunchedEffect(shortcutAction) {
        when (shortcutAction) {
            MainActivity.ACTION_SHORTCUT_WATCH_LOG -> {
                navController.navigate(Routes.WATCH_LOG)
                onShortcutConsumed()
            }
            MainActivity.ACTION_SHORTCUT_STUDIO -> {
                if (libraryState.preferences.experimentalFeaturesEnabled) {
                    navController.navigate(Routes.STUDIO)
                } else {
                    scope.launch { snackbar.showSnackbar("Enable Experimental Features in Settings → Advanced to use Offline Studio") }
                }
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
                        navController.navigate(Routes.player(latest.uri, latest.cleanTitle.ifBlank { latest.displayName }, latest.displayName, latest.mediaKey))
                    }
                    onShortcutConsumed()
                }
            }
        }
    }

    val permsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        syncPermissionsNow()
    }

    var pendingRename by remember { mutableStateOf<Pair<Uri, String>?>(null) }
    var pendingMoveToMovies by remember { mutableStateOf<Pair<Uri, String>?>(null) }
    var pendingAudioVaultDelete by remember { mutableStateOf(false) }
    val intentSenderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        val approved = res.resultCode == Activity.RESULT_OK
        when {
            pendingRename != null -> {
                if (approved) pendingRename?.let { (u, n) -> libraryViewModel.onRenamePermissionGranted(u, n) }
                pendingRename = null
            }
            pendingMoveToMovies != null -> {
                if (approved) pendingMoveToMovies?.let { (u, k) -> libraryViewModel.onMoveToMoviesPermissionGranted(u, k) }
                pendingMoveToMovies = null
            }
            pendingAudioVaultDelete -> {
                pendingAudioVaultDelete = false
                musicViewModel.onPendingAudioVaultDeleteResult(approved)
            }
            else -> {
                libraryViewModel.onPendingVaultDeleteResult(approved)
                if (approved) {
                    libraryViewModel.refresh()
                    musicViewModel.refresh()
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        libraryViewModel.events.collect { ev ->
            when (ev) {
                is LibraryEvent.Snackbar -> snackbar.showSnackbar(ev.message)
                is LibraryEvent.LaunchIntentSender -> {
                    if (ev.pendingRenameUri != null && ev.pendingRenameName != null) pendingRename = ev.pendingRenameUri to ev.pendingRenameName
                    if (ev.pendingMoveToMoviesUri != null && ev.pendingMoveToMoviesKey != null) pendingMoveToMovies = ev.pendingMoveToMoviesUri to ev.pendingMoveToMoviesKey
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
            onExternalRequestConsumed()
            if (req.isAudio) {
                musicViewModel.playVideoAsAudio(req.uri, req.title, 0L)
                navController.navigate(Routes.NOW_PLAYING)
            } else {
                val matched = libraryViewModel.resolveExternalVideoMatch(req.uri, req.displayName, req.sizeBytes)
                if (matched != null) {
                    navController.navigate(
                        Routes.player(
                            uri = matched.uri.toString(),
                            title = matched.effectiveTitle(libraryState.preferences.cleanTitleMode),
                            rawName = matched.displayName,
                            key = matched.mediaKey,
                            absPath = matched.absolutePath.orEmpty(),
                            mimeType = matched.mimeType,
                            sizeBytes = matched.sizeBytes,
                        )
                    )
                } else {
                    navController.navigate(
                        Routes.player(
                            uri = req.uri,
                            title = req.title,
                            rawName = req.displayName,
                            key = req.uri,
                            mimeType = req.mimeType,
                            sizeBytes = req.sizeBytes,
                        )
                    )
                }
            }
        }
    }

    var showOnboardingManually by remember { mutableStateOf(false) }
    var customThumbTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    val customThumbPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { imageUri ->
        val tgt = customThumbTarget
        if (imageUri != null && tgt != null) libraryViewModel.setCustomThumbnailFromGallery(tgt.first, tgt.second, imageUri)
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
            if (u.isNotBlank()) navController.navigate(Routes.player(u, t, raw, k, p, fromZero = false))
        }
    }

    var activeActionVideo by remember { mutableStateOf<VideoItem?>(null) }
    var editingTagTrack by remember { mutableStateOf<MusicTrack?>(null) }
    var editTitleTarget by remember { mutableStateOf<VideoItem?>(null) }
    var attachSubtitleTarget by remember { mutableStateOf<VideoItem?>(null) }
    val attachSubtitlePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { subUri ->
        val tgt = attachSubtitleTarget
        attachSubtitleTarget = null
        if (subUri != null && tgt != null) {
            libraryViewModel.attachSubtitleToVideo(tgt, subUri)
        }
    }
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
            if (motion.isReduced) EnterTransition.None
            else slideInHorizontally(PranavMotion.videoOpenSpec()) { it / 6 } + fadeIn(PranavMotion.playPauseMorphSpec())
        },
        exitTransition = {
            if (motion.isReduced) ExitTransition.None
            else slideOutHorizontally(PranavMotion.videoOpenSpec()) { -it / 10 } + fadeOut(PranavMotion.playPauseMorphSpec())
        },
        popEnterTransition = {
            if (motion.isReduced) EnterTransition.None
            else slideInHorizontally(PranavMotion.videoOpenSpec()) { -it / 10 } + fadeIn(PranavMotion.playPauseMorphSpec())
        },
        popExitTransition = {
            if (motion.isReduced) ExitTransition.None
            else slideOutHorizontally(PranavMotion.videoOpenSpec()) { it / 6 } + fadeOut(PranavMotion.playPauseMorphSpec())
        },
    ) {
        composable(Routes.HOME) {
            var destination by rememberSaveable { mutableStateOf(MainDestination.VIDEOS) }
            var videoSubTab by rememberSaveable { mutableStateOf(VideoSubTab.FOLDERS) }
            var musicTab by rememberSaveable { mutableStateOf(MusicSubTab.SONGS) }
            var searchOpen by rememberSaveable { mutableStateOf(false) }

            val folderListState = rememberLazyListState()
            val videoListState = rememberLazyListState()
            val videoGridState = rememberLazyGridState()
            val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
            val activeGesture = libraryState.preferences.vaultSecretGesture
            var lastBackPressMs by remember { mutableLongStateOf(0L) }

            BackHandler(enabled = true) {
                when {
                    libraryState.isSelectionMode && destination == MainDestination.VIDEOS -> libraryViewModel.clearSelection()
                    searchOpen -> { searchOpen = false; libraryViewModel.setSearchQuery("") }
                    destination == MainDestination.MUSIC && musicTab != MusicSubTab.SONGS -> musicTab = MusicSubTab.SONGS
                    destination != MainDestination.VIDEOS -> destination = MainDestination.VIDEOS
                    videoSubTab != VideoSubTab.FOLDERS -> videoSubTab = VideoSubTab.FOLDERS
                    else -> {
                        val now = System.currentTimeMillis()
                        if (now - lastBackPressMs <= 2_000L) (context as? Activity)?.finish()
                        else {
                            lastBackPressMs = now
                            scope.launch { snackbar.showSnackbar("Press Back again to exit") }
                        }
                    }
                }
            }

            val fabExpanded by remember(destination, videoSubTab, libraryState.preferences.videoLayoutMode) {
                derivedStateOf {
                    when {
                        destination != MainDestination.VIDEOS -> false
                        videoSubTab == VideoSubTab.FOLDERS -> folderListState.firstVisibleItemIndex == 0 && folderListState.firstVisibleItemScrollOffset < 80
                        libraryState.preferences.videoLayoutMode == VideoLayoutMode.GRID -> videoGridState.firstVisibleItemIndex == 0 && videoGridState.firstVisibleItemScrollOffset < 80
                        else -> videoListState.firstVisibleItemIndex == 0 && videoListState.firstVisibleItemScrollOffset < 80
                    }
                }
            }

            val extColors = LocalPranavColors.current
            BoxWithConstraints(
                Modifier
                    .fillMaxSize()
                    .drawBehind {
                        drawRect(
                            Brush.radialGradient(
                                colors = listOf(extColors.accentCyan.copy(alpha = 0.13f), Color.Transparent),
                                center = Offset(size.width * 0.16f, 0f),
                                radius = size.width * 0.85f,
                            )
                        )
                        drawRect(
                            Brush.radialGradient(
                                colors = listOf(extColors.accentViolet.copy(alpha = 0.10f), Color.Transparent),
                                center = Offset(size.width * 0.88f, size.height * 0.10f),
                                radius = size.width * 0.72f,
                            )
                        )
                    }
            ) {
                val useNavigationRail = maxWidth >= 600.dp

                Row(Modifier.fillMaxSize()) {
                    if (useNavigationRail) {
                        NavigationRail(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                            MainDestination.entries.forEach { dest ->
                                val lbl = stringResource(dest.labelRes)
                                NavigationRailItem(
                                    selected = destination == dest,
                                    onClick = { destination = dest },
                                    icon = { Icon(dest.icon, lbl) },
                                    label = { Text(lbl, maxLines = 1) },
                                )
                            }
                        }
                    }

                    Scaffold(
                        modifier = Modifier.weight(1f).fillMaxHeight().nestedScroll(scrollBehavior.nestedScrollConnection),
                        containerColor = Color.Transparent,
                        contentColor = MaterialTheme.colorScheme.onBackground,
                        snackbarHost = { SnackbarHost(snackbar) },
                        topBar = {
                            if (libraryState.isSelectionMode && destination == MainDestination.VIDEOS) {
                                TopAppBar(
                                    title = { Text("${libraryState.selectedMediaKeys.size} selected") },
                                    navigationIcon = { IconButton(onClick = libraryViewModel::clearSelection) { Icon(Icons.Rounded.Close, "Clear selection") } },
                                    actions = {
                                        IconButton(onClick = { libraryViewModel.selectAll(libraryState.filteredVideos) }) { Icon(Icons.Rounded.SelectAll, "Select all") }
                                        IconButton(onClick = { libraryViewModel.shareVideos(libraryViewModel.selectedVideos()) }) { Icon(Icons.Rounded.Share, "Share") }
                                        IconButton(onClick = { playlistAddTargets = libraryViewModel.selectedVideos() }) { Icon(Icons.Rounded.PlaylistAdd, "Add to playlist") }
                                        IconButton(onClick = { libraryViewModel.markSelectedWatched(true) }) { Icon(Icons.Rounded.CheckCircle, "Mark watched") }
                                        IconButton(onClick = { libraryViewModel.hideVideosToVault(libraryViewModel.selectedVideos()) }) { Icon(Icons.Rounded.Lock, "Hide to Vault") }
                                        IconButton(onClick = { deleteTargets = libraryViewModel.selectedVideos() }) { Icon(Icons.Rounded.Delete, "Delete", tint = MaterialTheme.colorScheme.error) }
                                    },
                                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                                )
                            } else {
                                TopAppBar(
                                    scrollBehavior = scrollBehavior,
                                    title = {
                                        if (destination == MainDestination.VIDEOS) {
                                            VaultHeaderUnlockTitle(
                                                activeGesture = activeGesture,
                                                onUnlockVault = { navController.navigate(Routes.VAULT) },
                                            )
                                        } else {
                                            Text(stringResource(destination.labelRes))
                                        }
                                    },
                                    actions = {
                                        if (destination == MainDestination.VIDEOS) {
                                            IconButton(onClick = {
                                                searchOpen = !searchOpen
                                                if (searchOpen && videoSubTab == VideoSubTab.FOLDERS) videoSubTab = VideoSubTab.ALL_VIDEOS
                                                if (!searchOpen) libraryViewModel.setSearchQuery("")
                                            }) { Icon(Icons.Rounded.Search, "Search videos") }
                                            IconButton(onClick = {
                                                if (videoSubTab == VideoSubTab.FOLDERS) showFolderSort = true else showVideoSort = true
                                            }) { Icon(Icons.AutoMirrored.Rounded.Sort, "Sort") }
                                            IconButton(onClick = {
                                                if (videoSubTab == VideoSubTab.FOLDERS) libraryViewModel.toggleFolderViewMode()
                                                else libraryViewModel.cycleVideoLayoutMode()
                                            }) {
                                                val icon = if (videoSubTab == VideoSubTab.FOLDERS) {
                                                    if (libraryState.preferences.folderViewMode == FolderViewMode.FLAT) Icons.Rounded.AccountTree else Icons.Rounded.Folder
                                                } else when (libraryState.preferences.videoLayoutMode) {
                                                    VideoLayoutMode.DETAILED_LIST -> Icons.Rounded.GridView
                                                    VideoLayoutMode.GRID -> Icons.Rounded.ViewAgenda
                                                    VideoLayoutMode.COMPACT_LIST -> Icons.Rounded.ViewList
                                                }
                                                Icon(icon, "Switch grid or list view")
                                            }
                                        }
                                        IconButton(onClick = { navController.navigate(Routes.SETTINGS) }) {
                                            Icon(Icons.Rounded.Settings, contentDescription = "Settings")
                                        }
                                    },
                                    colors = TopAppBarDefaults.topAppBarColors(
                                        containerColor = Color.Transparent,
                                        scrolledContainerColor = extColors.glassElevatedFill,
                                        titleContentColor = MaterialTheme.colorScheme.onBackground,
                                        actionIconContentColor = MaterialTheme.colorScheme.onBackground,
                                    ),
                                )
                            }
                        },
                        bottomBar = {
                            Column {
                                DockedMiniPlayer(
                                    state = musicState,
                                    onExpand = { navController.navigate(Routes.NOW_PLAYING) },
                                    onTogglePlayPause = musicViewModel::togglePlayPause,
                                    onSkipNext = musicViewModel::skipNext,
                                    onSkipPrev = musicViewModel::skipPrevious,
                                )
                                if (!useNavigationRail) {
                                    FloatingGlassNavigationBar(
                                        items = MainDestination.entries,
                                        selectedItem = destination,
                                        labelOf = { stringResource(it.labelRes) },
                                        iconOf = { it.icon },
                                        onSelect = { destination = it },
                                    )
                                }
                            }
                        },
                        floatingActionButton = {
                            if (destination == MainDestination.VIDEOS && libraryState.hasPermission && !libraryState.isSelectionMode) {
                                ResumeLastVideoFab(
                                    video = libraryState.lastPlayedVideo,
                                    cleanTitleMode = libraryState.preferences.cleanTitleMode,
                                    expanded = fabExpanded,
                                    onClick = { openVideo(it) },
                                )
                            }
                        },
                    ) { innerPadding ->
                        Box(Modifier.fillMaxSize().padding(innerPadding)) {
                            AnimatedContent(
                                targetState = destination,
                                transitionSpec = { fadeIn(PranavMotion.effectDefault()) togetherWith fadeOut(PranavMotion.effectFast()) },
                                label = "main_dest_switch",
                            ) { activeDest ->
                                when (activeDest) {
                                    MainDestination.VIDEOS -> {
                                        if (!libraryState.hasPermission) {
                                            PermissionGateView(
                                                title = stringResource(R.string.permission_videos_title),
                                                subtitle = "Grant video permission so Pranav Player can index your local folders offline.",
                                                onRequestPermission = { permsLauncher.launch(requiredPerms) },
                                            )
                                        } else {
                                            VideoHomeScreen(
                                                uiState = libraryState,
                                                activeSubTab = videoSubTab,
                                                onSelectSubTab = { videoSubTab = it },
                                                searchActive = searchOpen,
                                                folderListState = folderListState,
                                                videoListState = videoListState,
                                                videoGridState = videoGridState,
                                                onRefresh = libraryViewModel::refresh,
                                                onSearchChange = libraryViewModel::setSearchQuery,
                                                onSearchCommit = libraryViewModel::commitSearchQuery,
                                                onRemoveRecentSearch = libraryViewModel::removeRecentSearch,
                                                onSelectFilter = libraryViewModel::updateFilter,
                                                onResumeVideo = { openVideo(it) },
                                                onDismissContinueWatching = libraryViewModel::dismissContinueWatching,
                                                onOpenFolder = { navController.navigate(Routes.folderDetail(it.path, it.name)) },
                                                onHideFolder = libraryViewModel::hideFolder,
                                                onHideFolderToVault = libraryViewModel::hideFolderToVault,
                                                onPickFolderThumbnail = { folder ->
                                                    customThumbTarget = "folder:${folder.path}" to "FOLDER"
                                                    customThumbPicker.launch("image/*")
                                                },
                                                onResetFolderThumbnail = { folder -> libraryViewModel.resetCustomThumbnail("folder:${folder.path}") },
                                                onPlayVideo = { openVideo(it) },
                                                onVideoMenu = { activeActionVideo = it; libraryViewModel.loadMediaInfo(it) },
                                                onToggleSelect = { libraryViewModel.toggleSelection(it.mediaKey) },
                                                onSecretPinchVaultTrigger = { navController.navigate(Routes.VAULT) },
                                                onOpenStorageCleaner = { navController.navigate(Routes.STORAGE_CLEANER) },
                                                onOpenSeries = { grp -> navController.navigate(Routes.seriesDetail(grp.showName)) },
                                                onRequestAllVideosPermission = { permsLauncher.launch(requiredPerms) },
                                            )
                                        }
                                    }
                                    MainDestination.MUSIC -> {
                                        if (!musicState.hasPermission) {
                                            PermissionGateView(
                                                title = stringResource(R.string.permission_music_title),
                                                subtitle = "Grant audio permission to play local MP3, FLAC, albums, lyrics, and 10-band EQ offline.",
                                                onRequestPermission = { permsLauncher.launch(requiredPerms) },
                                            )
                                        } else {
                                            MusicLibraryView(
                                                state = musicState,
                                                activeTab = musicTab,
                                                onSelectTab = { musicTab = it },
                                                onRefresh = musicViewModel::refresh,
                                                onPlayTracks = { list, idx, shuf -> musicViewModel.playTracks(list, idx, shuf) },
                                                onAddPlayNext = musicViewModel::addPlayNext,
                                                onToggleFavorite = musicViewModel::toggleFavorite,
                                                onHideFolder = musicViewModel::hideMusicFolder,
                                                onHideTrackToVault = { track ->
                                                    musicViewModel.hideTrackToVault(track) { sender ->
                                                        pendingAudioVaultDelete = true
                                                        intentSenderLauncher.launch(IntentSenderRequest.Builder(sender).build())
                                                    }
                                                },
                                                onEditTrackTags = { track -> editingTagTrack = track },
                                            )
                                        }
                                    }
                                    MainDestination.PLAYLISTS -> {
                                        VideoPlaylistsTab(
                                            state = playlistsState,
                                            allVideos = libraryState.allVideos,
                                            allTracks = musicState.tracks,
                                            onOpenSmartPlaylist = { kind -> navController.navigate(Routes.smartPlaylist(kind)) },
                                            onOpenPlaylist = { navController.navigate(Routes.playlistDetail(it.id, it.name)) },
                                            onCreatePlaylist = playlistsViewModel::createPlaylist,
                                            onRenamePlaylist = playlistsViewModel::renamePlaylist,
                                            onDeletePlaylist = playlistsViewModel::deletePlaylist,
                                        )
                                    }
                                    MainDestination.MORE -> {
                                        MoreScreen(
                                            historyCount = playlistsState.watchLogCount,
                                            favoritesCount = playlistsState.favorites.size,
                                            vaultCount = playlistsState.vaultCount,
                                            vaultStealthMode = playlistsState.stealthMode,
                                            showExperimental = libraryState.preferences.experimentalFeaturesEnabled,
                                            onOpenHistory = { navController.navigate(Routes.WATCH_LOG) },
                                            onOpenFavorites = { navController.navigate(Routes.FAVORITES) },
                                            onOpenVault = { navController.navigate(Routes.VAULT) },
                                            onOpenStorageCleaner = { navController.navigate(Routes.STORAGE_CLEANER) },
                                            onOpenStorageBrowser = { navController.navigate(Routes.STORAGE_BROWSER) },
                                            onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                                            onOpenGestureGuide = { navController.navigate(Routes.GESTURE_GUIDE) },
                                            onOpenHyperOsGuard = { navController.navigate(Routes.HYPEROS_GUARD) },
                                            onOpenDiagnostics = { navController.navigate(Routes.DIAGNOSTICS) },
                                            onOpenLicences = { navController.navigate(Routes.LICENCES) },
                                            onOpenStudio = { navController.navigate(Routes.STUDIO) },
                                        )
                                    }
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
                onVideoMenu = { activeActionVideo = it; libraryViewModel.loadMediaInfo(it) },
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
                onVideoMenu = { activeActionVideo = it; libraryViewModel.loadMediaInfo(it) },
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
                onPlayUri = { u, t, k -> navController.navigate(Routes.player(u, t, t, k, isPlaylist = true)) },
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
            enterTransition = { slideInVertically(spring(dampingRatio = 0.84f, stiffness = 380f)) { it / 2 } + scaleIn(spring(dampingRatio = 0.86f, stiffness = 380f), initialScale = 0.94f) + fadeIn() },
            exitTransition = { slideOutVertically(spring(dampingRatio = 0.9f, stiffness = 420f)) { it / 2 } + scaleOut(targetScale = 0.94f) + fadeOut() },
            popExitTransition = { slideOutVertically(spring(dampingRatio = 0.9f, stiffness = 420f)) { it / 2 } + scaleOut(targetScale = 0.94f) + fadeOut() },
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
                onOpenLicences = { navController.navigate(Routes.LICENCES) },
            )
        }

        composable(
            route = Routes.SMART_PLAYLIST,
            arguments = listOf(navArgument("kind") { type = NavType.StringType }),
        ) { b ->
            val kindName = b.arguments?.getString("kind").orEmpty()
            val kind = runCatching { SmartPlaylistKind.valueOf(kindName) }.getOrDefault(SmartPlaylistKind.RECENTLY_ADDED)
            SmartPlaylistDetailScreen(
                kind = kind,
                allVideos = libraryState.allVideos,
                allTracks = musicState.tracks,
                cleanTitleMode = libraryState.preferences.cleanTitleMode,
                onBack = { navController.popBackStack() },
                onPlayVideo = { openVideo(it) },
                onPlayTracks = { list, idx ->
                    musicViewModel.playTracks(list, idx, false)
                    navController.navigate(Routes.NOW_PLAYING)
                },
            )
        }

        composable(Routes.STORAGE_CLEANER) {
            StorageCleanerScreen(
                allVideos = libraryState.allVideos,
                duplicateGroups = cleanerDuplicateGroups,
                isScanningDuplicates = isScanningDuplicates,
                cleanTitleMode = libraryState.preferences.cleanTitleMode,
                onScanDuplicates = libraryViewModel::scanDuplicatesForCleaner,
                onDeleteVideos = libraryViewModel::deleteVideos,
                onBack = { navController.popBackStack() },
            )
        }

        composable(Routes.STORAGE_BROWSER) {
            ExternalStorageBrowserScreen(
                onBack = { navController.popBackStack() },
                onPlayVideoUri = { uriStr, name -> navController.navigate(Routes.player(uriStr, name.substringBeforeLast('.'), name, uriStr)) },
                onPlayAudioUri = { uriStr, name ->
                    musicViewModel.playVideoAsAudio(uriStr, name.substringBeforeLast('.'), 0L)
                    navController.navigate(Routes.NOW_PLAYING)
                },
            )
        }

        composable(Routes.HYPEROS_GUARD) { HyperOsGuardScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.DIAGNOSTICS) { DiagnosticsScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.LICENCES) { LicencesScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.STUDIO) { OfflineStudioScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.GESTURE_GUIDE) { GestureGuideScreen(prefs = libraryState.preferences, onBack = { navController.popBackStack() }) }

        composable(
            route = Routes.PLAYER,
            enterTransition = {
                if (motion.isReduced) EnterTransition.None
                else scaleIn(PranavMotion.videoOpenSpec(), initialScale = 0.82f) + fadeIn(PranavMotion.playPauseMorphSpec())
            },
            exitTransition = {
                if (motion.isReduced) ExitTransition.None
                else scaleOut(PranavMotion.videoOpenSpec(), targetScale = 0.92f) + fadeOut(PranavMotion.playPauseMorphSpec())
            },
            popEnterTransition = {
                if (motion.isReduced) EnterTransition.None
                else scaleIn(PranavMotion.videoOpenSpec(), initialScale = 0.92f) + fadeIn(PranavMotion.playPauseMorphSpec())
            },
            popExitTransition = {
                if (motion.isReduced) ExitTransition.None
                else scaleOut(PranavMotion.videoOpenSpec(), targetScale = 0.82f) + fadeOut(PranavMotion.playPauseMorphSpec())
            },
            arguments = listOf(
                navArgument("uri") { type = NavType.StringType; defaultValue = "" },
                navArgument("title") { type = NavType.StringType; defaultValue = "Video" },
                navArgument("raw") { type = NavType.StringType; defaultValue = "Video" },
                navArgument("key") { type = NavType.StringType; defaultValue = "" },
                navArgument("path") { type = NavType.StringType; defaultValue = "" },
                navArgument("zero") { type = NavType.BoolType; defaultValue = false },
                navArgument("vault") { type = NavType.BoolType; defaultValue = false },
                navArgument("cinema") { type = NavType.BoolType; defaultValue = false },
                navArgument("playlist") { type = NavType.BoolType; defaultValue = false },
                navArgument("mime") { type = NavType.StringType; defaultValue = "" },
                navArgument("size") { type = NavType.LongType; defaultValue = 0L },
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
            val isPlaylistCtx = b.arguments?.getBoolean("playlist") ?: false
            val navMime = b.arguments?.getString("mime").orEmpty()
            val navSize = b.arguments?.getLong("size") ?: 0L
            val currentVideoObj = remember(libraryState.allVideos, key) { libraryState.allVideos.firstOrNull { it.mediaKey == key } }
            val folderSiblings = remember(libraryState.allVideos, key, isVault) { if (isVault) emptyList() else libraryState.orderedSiblingsFor(key) }
            val siblingIdx = remember(folderSiblings, key) { folderSiblings.indexOfFirst { it.mediaKey == key } }
            val nextVideo = remember(folderSiblings, siblingIdx) { if (siblingIdx in 0 until folderSiblings.lastIndex) folderSiblings[siblingIdx + 1] else null }
            val firstVideoInFolder = remember(folderSiblings) { folderSiblings.firstOrNull() }

            VideoPlayerScreen(
                mediaUri = uri,
                mediaTitle = title,
                rawFileName = raw,
                mediaKey = key,
                absolutePath = absPath,
                folderPath = currentVideoObj?.folderPath.orEmpty(),
                volumeName = currentVideoObj?.volumeName.orEmpty(),
                showName = currentVideoObj?.showName,
                nextEpisodeLabel = nextVideo?.episodePill ?: nextVideo?.cleanTitle,
                fallbackDurationMs = currentVideoObj?.durationMs ?: 0L,
                fallbackFileSizeBytes = currentVideoObj?.sizeBytes ?: navSize,
                initialWidth = currentVideoObj?.width ?: 0,
                initialHeight = currentVideoObj?.height ?: 0,
                videoCodecBadge = currentVideoObj?.videoCodecBadge,
                audioCodecBadge = currentVideoObj?.audioCodecBadge,
                bitDepth = currentVideoObj?.bitDepth,
                mimeType = currentVideoObj?.mimeType ?: navMime,
                hdrBadge = currentVideoObj?.hdrBadge,
                isSeriesEpisode = currentVideoObj?.isSeriesEpisode == true,
                isPlaylistContext = isPlaylistCtx,
                hasMovieYearTag = currentVideoObj?.year != null,
                openedFromCinemaTab = fromCinema,
                startFromZero = zero,
                isVaultItem = isVault,
                siblings = folderSiblings.map { PopupSiblingItem(it.uri.toString(), it.effectiveTitle(libraryState.preferences.cleanTitleMode), it.displayName, it.mediaKey, it.absolutePath, it.showName, it.durationMs, it.sizeBytes) },
                siblingIndex = siblingIdx,
                hasNextVideo = nextVideo != null,
                onPlayNextVideo = nextVideo?.let { nxt -> { navController.popBackStack(); openVideo(nxt, fromZero = false) } },
                onPlayFirstInFolder = firstVideoInFolder?.let { first -> { navController.popBackStack(); openVideo(first, fromZero = true) } },
                onPlayAsBackgroundAudio = { u, t, pos ->
                    musicViewModel.playVideoAsAudio(u, t, pos, isVaultItem = isVault)
                    navController.popBackStack()
                    navController.navigate(Routes.NOW_PLAYING)
                },
                onDeleteCurrentMovie = if (isVault) null else {
                    { libraryViewModel.deleteVideoByKey(uri, key) }
                },
                onMoveCurrentMovieToMovies = if (isVault) null else {
                    { libraryViewModel.moveVideoToMoviesByKey(uri, key) }
                },
                onBack = { navController.popBackStack() },
            )
        }
    }

    activeActionVideo?.let { v ->
        VideoActionsBottomSheet(
            video = v,
            cleanTitleMode = libraryState.preferences.cleanTitleMode,
            detailsInfo = mediaInfoState.info,
            isLoadingDetails = mediaInfoState.isLoading,
            onPlay = { activeActionVideo = null; libraryViewModel.clearMediaInfo(); openVideo(v) },
            onPlayFromStart = { activeActionVideo = null; libraryViewModel.clearMediaInfo(); openVideo(v, fromZero = true) },
            onSelectMultiple = { activeActionVideo = null; libraryViewModel.clearMediaInfo(); libraryViewModel.toggleSelection(v.mediaKey) },
            onPlayAsAudio = {
                activeActionVideo = null
                musicViewModel.playVideoAsAudio(v.uri.toString(), v.effectiveTitle(libraryState.preferences.cleanTitleMode), v.positionMs)
                navController.navigate(Routes.NOW_PLAYING)
            },
            onToggleFavorite = { activeActionVideo = null; libraryViewModel.toggleFavorite(v) },
            onAddToPlaylist = { activeActionVideo = null; playlistAddTargets = listOf(v) },
            onToggleWatched = { activeActionVideo = null; libraryViewModel.toggleWatched(v) },
            onEditTitle = { activeActionVideo = null; editTitleTarget = v },
            onAttachSubtitle = {
                activeActionVideo = null
                attachSubtitleTarget = v
                attachSubtitlePicker.launch(arrayOf("*/*"))
            },
            onClearAttachedSubtitle = { activeActionVideo = null; libraryViewModel.clearAttachedSubtitle(v) },
            onMoveToMovies = { activeActionVideo = null; libraryViewModel.moveVideoToMovies(v) },
            onRename = { activeActionVideo = null; renameTarget = v },
            onDelete = { activeActionVideo = null; deleteTargets = listOf(v) },
            onShare = { activeActionVideo = null; libraryViewModel.shareVideos(listOf(v)) },
            onHideToVault = { activeActionVideo = null; libraryViewModel.hideVideosToVault(listOf(v)) },
            onPickCustomThumbnail = { activeActionVideo = null; customThumbTarget = v.mediaKey to "VIDEO"; customThumbPicker.launch("image/*") },
            onResetCustomThumbnail = { activeActionVideo = null; libraryViewModel.resetCustomThumbnail(v.mediaKey) },
            onMediaInfo = { activeActionVideo = null; showMediaInfo = true; if (mediaInfoState.info == null) libraryViewModel.loadMediaInfo(v) },
            onDismiss = { activeActionVideo = null; libraryViewModel.clearMediaInfo() },
        )
    }

    editingTagTrack?.let { track ->
        AudioTagEditorSheet(
            track = track,
            onSave = { title, artist, album, year, trackNum, genre, coverUri ->
                musicViewModel.saveAudioTagOverride(track, title, artist, album, year, trackNum, genre, coverUri)
                editingTagTrack = null
            },
            onResetTags = {
                musicViewModel.resetAudioTagOverride(track.mediaKey)
                editingTagTrack = null
            },
            onDismiss = { editingTagTrack = null },
        )
    }

    if (showMediaInfo) {
        MediaInfoBottomSheet(mediaInfoState.info, mediaInfoState.isLoading, { scope.launch { snackbar.showSnackbar("OpenSubtitles hash copied") } }) {
            showMediaInfo = false
            libraryViewModel.clearMediaInfo()
        }
    }
    editTitleTarget?.let { t ->
        EditTitleDialog(
            initialTitle = t.effectiveTitle(libraryState.preferences.cleanTitleMode),
            hasCustomTitle = !t.customTitle.isNullOrBlank(),
            onConfirm = { newTitle -> libraryViewModel.updateCustomTitle(t, newTitle); editTitleTarget = null },
            onReset = { libraryViewModel.updateCustomTitle(t, null); editTitleTarget = null },
            onDismiss = { editTitleTarget = null },
        )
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

    if (vaultTransferProgress.isTransferring) {
        val pct = (vaultTransferProgress.progressFraction * 100f).toInt().coerceIn(0, 100)
        AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.vault_moving_title)) },
            text = {
                Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${vaultTransferProgress.currentFileName} (${vaultTransferProgress.completedItems + 1}/${vaultTransferProgress.totalItems.coerceAtLeast(1)}) · $pct%",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    LinearProgressIndicator(progress = { vaultTransferProgress.progressFraction }, modifier = Modifier.fillMaxWidth())
                    Text(
                        text = stringResource(R.string.vault_uninstall_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = libraryViewModel::cancelVaultTransfer) {
                    Text(stringResource(R.string.action_cancel), color = MaterialTheme.colorScheme.error)
                }
            },
        )
    }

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

private fun shareUris(context: Context, uris: List<Uri>) {
    if (uris.isEmpty()) return
    val intent = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).apply { type = "video/*"; putExtra(Intent.EXTRA_STREAM, uris.first()); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).apply { type = "video/*"; putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris)); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }
    runCatching { context.startActivity(Intent.createChooser(intent, "Share")) }
}
