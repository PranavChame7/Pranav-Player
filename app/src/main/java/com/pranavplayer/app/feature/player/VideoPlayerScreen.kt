package com.pranavplayer.app.feature.player

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.TextureView
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.content.ContextCompat
import androidx.core.util.Consumer
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.ColorInfo
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.RgbAdjustment
import androidx.media3.ui.SubtitleView
import com.pranavplayer.app.R
import com.pranavplayer.app.core.datastore.AspectRatioMode
import com.pranavplayer.app.core.datastore.DecoderMode
import com.pranavplayer.app.core.datastore.ResumeBehavior
import com.pranavplayer.app.core.datastore.UserPreferences
import com.pranavplayer.app.core.media.ActiveVideoSessionMeta
import com.pranavplayer.app.core.media.DownloadIntegrityChecker
import com.pranavplayer.app.core.media.DownloadedLibraryHelper
import com.pranavplayer.app.core.media.FormatUtils
import com.pranavplayer.app.core.media.PopupSiblingItem
import com.pranavplayer.app.core.media.PopupVideoService
import com.pranavplayer.app.core.media.SmartDecoderRouter
import com.pranavplayer.app.core.media.VaultCryptoEngine
import com.pranavplayer.app.core.ui.components.DoubleTapArcRipple
import com.pranavplayer.app.core.ui.components.FastForwardDropPill
import com.pranavplayer.app.core.ui.components.LiquidLevelCapsule
import com.pranavplayer.app.core.ui.components.MediaInfoBottomSheet
import com.pranavplayer.app.core.ui.motion.PranavHaptics
import com.pranavplayer.app.core.ui.theme.LocalPranavColors
import com.pranavplayer.app.core.ui.theme.LocalPranavTokens
import com.pranavplayer.app.core.ui.theme.PranavShapes
import com.pranavplayer.app.core.ui.theme.TabularLabelSmall
import com.pranavplayer.core.nativebridge.DspSettings
import com.pranavplayer.core.nativebridge.EqPreset
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Waits for real DataStore preferences before creating or initializing the video player (Phase 2 #1).
 */
@Composable
fun VideoPlayerScreen(
    mediaUri: String,
    mediaTitle: String,
    rawFileName: String,
    mediaKey: String,
    absolutePath: String? = null,
    folderPath: String = "",
    volumeName: String = "",
    showName: String? = null,
    nextEpisodeLabel: String? = null,
    fallbackDurationMs: Long = 0L,
    fallbackFileSizeBytes: Long = 0L,
    initialWidth: Int = 0,
    initialHeight: Int = 0,
    videoCodecBadge: String? = null,
    audioCodecBadge: String? = null,
    bitDepth: Int? = null,
    mimeType: String = "",
    hdrBadge: String? = null,
    isSeriesEpisode: Boolean = false,
    isPlaylistContext: Boolean = false,
    hasMovieYearTag: Boolean = false,
    openedFromCinemaTab: Boolean = false,
    startFromZero: Boolean = false,
    isVaultItem: Boolean = false,
    siblings: List<PopupSiblingItem> = emptyList(),
    siblingIndex: Int = -1,
    hasNextVideo: Boolean = false,
    onPlayNextVideo: (() -> Unit)? = null,
    onPlayFirstInFolder: (() -> Unit)? = null,
    onPlayAsBackgroundAudio: (uri: String, title: String, positionMs: Long) -> Unit,
    onDeleteCurrentMovie: (() -> Unit)? = null,
    onMoveCurrentMovieToMovies: (() -> Unit)? = null,
    onBack: () -> Unit,
    viewModel: VideoPlayerViewModel = hiltViewModel(),
) {
    val loadedPrefs by viewModel.loadedPreferences.collectAsStateWithLifecycle()
    val prefs = loadedPrefs
    if (prefs == null) {
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        }
        return
    }

    VideoPlayerContent(
        prefs = prefs,
        mediaUri = mediaUri,
        mediaTitle = mediaTitle,
        rawFileName = rawFileName,
        mediaKey = mediaKey,
        absolutePath = absolutePath,
        folderPath = folderPath,
        volumeName = volumeName,
        showName = showName,
        nextEpisodeLabel = nextEpisodeLabel,
        fallbackDurationMs = fallbackDurationMs,
        fallbackFileSizeBytes = fallbackFileSizeBytes,
        initialWidth = initialWidth,
        initialHeight = initialHeight,
        videoCodecBadge = videoCodecBadge,
        audioCodecBadge = audioCodecBadge,
        bitDepth = bitDepth,
        mimeType = mimeType,
        hdrBadge = hdrBadge,
        isSeriesEpisode = isSeriesEpisode,
        isPlaylistContext = isPlaylistContext,
        hasMovieYearTag = hasMovieYearTag,
        openedFromCinemaTab = openedFromCinemaTab,
        startFromZero = startFromZero,
        isVaultItem = isVaultItem,
        siblings = siblings,
        siblingIndex = siblingIndex,
        hasNextVideo = hasNextVideo,
        onPlayNextVideo = onPlayNextVideo,
        onPlayFirstInFolder = onPlayFirstInFolder,
        onPlayAsBackgroundAudio = onPlayAsBackgroundAudio,
        onDeleteCurrentMovie = onDeleteCurrentMovie,
        onMoveCurrentMovieToMovies = onMoveCurrentMovieToMovies,
        onBack = onBack,
        viewModel = viewModel,
    )
}

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VideoPlayerContent(
    prefs: UserPreferences,
    mediaUri: String,
    mediaTitle: String,
    rawFileName: String,
    mediaKey: String,
    absolutePath: String?,
    folderPath: String,
    volumeName: String,
    showName: String?,
    nextEpisodeLabel: String?,
    fallbackDurationMs: Long,
    fallbackFileSizeBytes: Long,
    initialWidth: Int,
    initialHeight: Int,
    videoCodecBadge: String?,
    audioCodecBadge: String?,
    bitDepth: Int?,
    mimeType: String,
    hdrBadge: String?,
    isSeriesEpisode: Boolean,
    isPlaylistContext: Boolean,
    hasMovieYearTag: Boolean,
    openedFromCinemaTab: Boolean,
    startFromZero: Boolean,
    isVaultItem: Boolean,
    siblings: List<PopupSiblingItem>,
    siblingIndex: Int,
    hasNextVideo: Boolean,
    onPlayNextVideo: (() -> Unit)?,
    onPlayFirstInFolder: (() -> Unit)?,
    onPlayAsBackgroundAudio: (uri: String, title: String, positionMs: Long) -> Unit,
    onDeleteCurrentMovie: (() -> Unit)?,
    onMoveCurrentMovieToMovies: (() -> Unit)?,
    onBack: () -> Unit,
    viewModel: VideoPlayerViewModel,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val componentActivity = context as? ComponentActivity
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val config = LocalConfiguration.current
    val isLandscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE
    val hostView = LocalView.current
    val density = LocalDensity.current

    val isBtConnected by viewModel.isBluetoothConnected.collectAsStateWithLifecycle()
    val chapters by viewModel.chapters.collectAsStateWithLifecycle()
    val bookmarks by viewModel.observeBookmarks(mediaKey).collectAsStateWithLifecycle(initialValue = emptyList())
    val primaryExtSub by viewModel.primaryExternalSub.collectAsStateWithLifecycle()
    val secondaryExtSub by viewModel.secondaryExternalSub.collectAsStateWithLifecycle()
    val scrubPreviewBitmap by viewModel.scrubPreviewBitmap.collectAsStateWithLifecycle()
    val fileInfoState by viewModel.fileInfoState.collectAsStateWithLifecycle()
    val player by viewModel.activePlayer.collectAsStateWithLifecycle()
    val effectiveDecoderMode by viewModel.resolvedDecoderMode.collectAsStateWithLifecycle()

    val isEncryptedVaultStream = isVaultItem || mediaUri.startsWith("${VaultCryptoEngine.VAULT_URI_SCHEME}://")
    val isSeries = isSeriesEpisode || !showName.isNullOrBlank()
    val isSeriesOrPlaylist = isSeries || isPlaylistContext
    val isStandaloneMovie = !isSeriesOrPlaylist && !isVaultItem

    val initialUnsupportedError = remember(mediaUri, rawFileName, mimeType, fallbackFileSizeBytes, videoCodecBadge, audioCodecBadge) {
        when {
            DownloadIntegrityChecker.looksIncompleteBeforePlayback(rawFileName, fallbackFileSizeBytes) ->
                PlaybackErrorMapper.forIncompleteDownload(
                    rawFileName = rawFileName,
                    videoCodec = videoCodecBadge,
                    audioCodec = audioCodecBadge,
                    allowSwRetry = false,
                )
            VideoFormatPolicy.isUnsupportedFormat(rawFileName, mimeType) ->
                PlaybackErrorMapper.forUnsupportedFormat(
                    rawFileName = rawFileName,
                    mimeType = mimeType,
                    videoCodec = videoCodecBadge,
                    audioCodec = audioCodecBadge,
                )
            else -> null
        }
    }
    var playbackFailure by remember(mediaUri) { mutableStateOf(initialUnsupportedError) }
    var showMovieFinishedOverlay by remember(mediaUri) { mutableStateOf(false) }
    var showFileInfoSheet by remember(mediaUri) { mutableStateOf(false) }
    var allFilesAccessGranted by remember { mutableStateOf(AllFilesAccessHelper.isGranted()) }

    var decoderMode by remember(mediaUri) { mutableStateOf(prefs.defaultDecoderMode) }
    var isHdrVideo by remember(mediaUri) { mutableStateOf(!hdrBadge.isNullOrBlank()) }
    var hadColorFiltersActive by remember(mediaUri) { mutableStateOf(false) }
    var forceContentUriFallback by remember(mediaUri) { mutableStateOf(false) }
    var engineRebuildToken by remember(mediaUri) { mutableIntStateOf(0) }
    var textureGeneration by remember(mediaUri) { mutableIntStateOf(0) }
    var lastValidPositionMs by remember(mediaUri) { mutableLongStateOf(0L) }
    var firstFrameRendered by remember(mediaUri) { mutableStateOf(false) }
    var initialOrientationApplied by remember(mediaUri) { mutableStateOf(false) }

    var aspectRatioMode by remember(mediaUri) { mutableStateOf(prefs.defaultAspectRatio) }
    var controlsVisible by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var isKidsLocked by remember { mutableStateOf(false) }
    var showRemainingTime by remember { mutableStateOf(false) }
    var isPlaying by remember(mediaUri) { mutableStateOf(initialUnsupportedError == null) }
    var isBuffering by remember(mediaUri) { mutableStateOf(initialUnsupportedError == null) }
    var currentPosMs by remember(mediaUri) { mutableLongStateOf(0L) }
    var durationMs by remember(mediaUri) { mutableLongStateOf(fallbackDurationMs.coerceAtLeast(0L)) }
    var playbackSpeed by remember(mediaUri) { mutableFloatStateOf(1.0f) }
    var isLongPressBoostActive by remember { mutableStateOf(false) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubBarStartPos by remember { mutableLongStateOf(0L) }
    var scrubTargetMs by remember { mutableLongStateOf(0L) }
    var scrubDeltaMs by remember { mutableLongStateOf(0L) }
    var askResumePromptMs by remember(mediaUri) { mutableStateOf<Long?>(null) }
    var showGestureGuide by remember(prefs.playerGestureGuideShown) { mutableStateOf(!prefs.playerGestureGuideShown) }

    var pendingDoubleTapTargetMs by remember { mutableStateOf<Long?>(null) }
    var seekInFlightDeadlineMs by remember(mediaUri) { mutableLongStateOf(0L) }
    var doubleTapCommitJob by remember { mutableStateOf<Job?>(null) }

    var hudText by remember { mutableStateOf<String?>(null) }
    var hudSubtext by remember { mutableStateOf<String?>(null) }
    var hudAccentColor by remember { mutableStateOf(Color.White) }
    var doubleTapBadge by remember { mutableStateOf<DoubleTapHudState?>(null) }
    var liquidLevelHud by remember { mutableStateOf<LevelHudState?>(null) }
    var zoomPillVisible by remember { mutableStateOf(false) }
    var zoomPillHideJob by remember { mutableStateOf<Job?>(null) }

    var zoomScale by remember(mediaUri) { mutableFloatStateOf(1.0f) }
    var panOffset by remember(mediaUri) { mutableStateOf(PanOffset2D()) }
    var videoRotationDeg by remember(mediaUri) { mutableIntStateOf(0) }
    var mirrorFlip by remember(mediaUri) { mutableStateOf(false) }
    var ultraDimAlpha by remember { mutableFloatStateOf(0f) }

    var videoWidth by remember(mediaUri) { mutableIntStateOf(initialWidth.takeIf { it > 0 } ?: 16) }
    var videoHeight by remember(mediaUri) { mutableIntStateOf(initialHeight.takeIf { it > 0 } ?: 9) }
    var videoPixelRatio by remember(mediaUri) { mutableFloatStateOf(1.0f) }
    var videoFps by remember(mediaUri) { mutableFloatStateOf(0f) }
    var videoCodecName by remember(mediaUri) { mutableStateOf("-") }
    var audioCodecName by remember(mediaUri) { mutableStateOf("-") }

    var audioDelayMs by remember(mediaUri) { mutableLongStateOf(0L) }
    var perVideoBaseAudioDelayMs by remember(mediaUri) { mutableLongStateOf(0L) }
    var subtitleDelayMs by remember(mediaUri) { mutableLongStateOf(0L) }
    var savedExtSubUriForPostFrame by remember(mediaUri) { mutableStateOf<String?>(null) }
    var preferredAudioLang by remember(mediaUri) { mutableStateOf<String?>(null) }
    var preferredSubLang by remember(mediaUri) { mutableStateOf<String?>(null) }
    var abLoopA by remember(mediaUri) { mutableLongStateOf(-1L) }
    var abLoopB by remember(mediaUri) { mutableLongStateOf(-1L) }
    var repeatMode by remember { mutableIntStateOf(0) }
    var sleepTimerEndMs by remember { mutableLongStateOf(0L) }
    var sleepAtEndOfVideo by remember(mediaUri) { mutableStateOf(false) }
    var subAdjustMode by remember(mediaUri) { mutableStateOf(false) }
    var liveSubAppearance by remember(prefs.subtitleAppearance) { mutableStateOf(prefs.subtitleAppearance) }
    var colorFilters by remember { mutableStateOf(ColorFilterState()) }
    var statsVisible by remember { mutableStateOf(false) }
    var autoPlayCountdown by remember(mediaUri) { mutableIntStateOf(-1) }
    var showUpNextBanner by remember(mediaUri) { mutableStateOf(false) }
    var autoPlayDismissed by remember(mediaUri) { mutableStateOf(false) }
    var skipIntroDismissed by remember(mediaUri) { mutableStateOf(false) }
    var activeSheet by remember { mutableStateOf(ActivePlayerSheet.NONE) }
    var audioSubSheetInitialTab by remember { mutableIntStateOf(1) }
    var embeddedAudioTracks by remember(mediaUri) { mutableStateOf<List<EmbeddedTrackOption>>(emptyList()) }
    var embeddedSubTracks by remember(mediaUri) { mutableStateOf<List<EmbeddedTrackOption>>(emptyList()) }
    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }
    var subtitleViewRef by remember { mutableStateOf<SubtitleView?>(null) }
    var handingOffToPopup by remember { mutableStateOf(false) }
    var isInPipMode by remember { mutableStateOf(activity?.isInPictureInPictureMode == true) }

    var dspSettings by remember(mediaUri) {
        mutableStateOf(DspSettings(100, prefs.eqBandsDb, prefs.bassBoostDb, prefs.nightMode, prefs.downmixMode))
    }
    var eqPreset by remember(mediaUri) { mutableStateOf(prefs.eqPreset) }

    val pickPrimarySub = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.loadExternalSubtitleFromUri(uri, isSecondary = false, delayMs = subtitleDelayMs, mediaKey = mediaKey)
    }
    val pickSecondarySub = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.loadExternalSubtitleFromUri(uri, isSecondary = true, delayMs = subtitleDelayMs)
    }
    val grantSubFolderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
        if (treeUri != null) {
            viewModel.grantSubtitleFolder(treeUri)
            viewModel.autoMatchLocalSubtitles(absolutePath, rawFileName, subtitleDelayMs) { msg -> hudText = msg }
        }
    }

    val playerController = remember(player, prefs.exactFrameSeek) {
        VideoPlayerController(player, viewModel.sessionManager, prefs.exactFrameSeek)
    }

    fun enginePositionNow(): Long = playerController.currentPositionMs(lastValidPositionMs)
    fun engineIsPlayingNow(): Boolean = playerController.isPlaying()
    fun enginePlay() = playerController.play()
    fun enginePause() = playerController.pause()
    fun engineTogglePlayPause() = playerController.togglePlayPause()

    fun engineSeekTo(targetMs: Long, exactOnce: Boolean = false) {
        val safeTarget = targetMs.coerceAtLeast(0L)
        lastValidPositionMs = safeTarget
        currentPosMs = safeTarget
        seekInFlightDeadlineMs = System.currentTimeMillis() + 1_200L
        playerController.seekTo(safeTarget, exactOnce)
    }

    fun engineSetSpeed(speed: Float) = playerController.setPlaybackSpeed(speed)
    fun safeDurationNow(): Long =
        PlayerSeekMath.resolveSafeDuration(playerController.currentDurationMs(), durationMs.coerceAtLeast(fallbackDurationMs))

    val overlayPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (Settings.canDrawOverlays(context)) {
            handingOffToPopup = true
            textureViewRef?.let { viewModel.sessionManager.currentPlayer?.clearVideoTextureView(it) }
            ContextCompat.startForegroundService(context, Intent(context, PopupVideoService::class.java).setAction(PopupVideoService.ACTION_START))
            onBack()
        } else {
            enterPipMode(activity, videoWidth, videoHeight, engineIsPlayingNow(), autoEnterEnabled = false)
            hudText = "Overlay declined · Using PiP"
        }
    }

    fun persistNow() {
        if (askResumePromptMs != null) return
        val dur = safeDurationNow()
        val pos = enginePositionNow()
        viewModel.persistProgressAndWatchLog(
            mediaKey = mediaKey, uri = mediaUri, rawTitle = rawFileName, isVaultItem = isVaultItem,
            positionMs = pos, durationMs = dur, audioDelayMs = perVideoBaseAudioDelayMs, subtitleDelayMs = subtitleDelayMs,
            aspectMode = aspectRatioMode, decoderMode = decoderMode, audioTrackLang = preferredAudioLang,
            subtitleTrackLang = preferredSubLang, playbackSpeed = playbackSpeed, zoomScale = zoomScale,
            folderPath = folderPath, volumeName = volumeName,
        )
    }

    BackHandler(enabled = true) {
        when {
            showFileInfoSheet -> { showFileInfoSheet = false; viewModel.clearFileInfo() }
            subAdjustMode -> subAdjustMode = false
            isKidsLocked -> {
                hudText = "Kids Lock Active"
                hudSubtext = "Tap 4 corners clockwise or hold badge 3s"
            }
            showGestureGuide -> { showGestureGuide = false; viewModel.markGestureGuideShown() }
            activeSheet != ActivePlayerSheet.NONE -> activeSheet = ActivePlayerSheet.NONE
            isLocked -> {
                controlsVisible = true
                hudText = "Screen Locked"
                hudSubtext = "Tap Unlock to exit"
            }
            else -> {
                persistNow()
                onBack()
            }
        }
    }

    fun applySmartOrientationIfNeeded(w: Int, h: Int, durMs: Long) {
        if (initialOrientationApplied || activity == null) return
        initialOrientationApplied = true
        val target = VideoZoomEngine.resolveInitialOrientation(
            mode = prefs.launchOrientationMode, movieThresholdMinutes = prefs.movieOrientationThresholdMin,
            videoWidth = w, videoHeight = h, durationMs = durMs,
            isSeriesEpisode = isSeries,
            hasMovieYearTag = hasMovieYearTag, openedFromCinemaTab = openedFromCinemaTab,
        )
        activity.requestedOrientation = if (target == PlayerLaunchOrientation.LANDSCAPE) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }

    LaunchedEffect(Unit) { viewModel.subtitleMessages.collect { msg -> hudText = msg } }
    LaunchedEffect(mediaUri) { if (initialWidth > 0 && initialHeight > 0) applySmartOrientationIfNeeded(initialWidth, initialHeight, fallbackDurationMs) }

    fun switchDecoderPreservingPosition(nextDecoder: DecoderMode, toastTitle: String? = null, toastSub: String? = null) {
        if (nextDecoder == decoderMode && playbackFailure == null) return
        val anchorPos = enginePositionNow()
        lastValidPositionMs = anchorPos
        currentPosMs = anchorPos
        seekInFlightDeadlineMs = System.currentTimeMillis() + 2_500L
        playbackFailure = null
        showMovieFinishedOverlay = false
        isBuffering = true
        textureViewRef?.let { player?.clearVideoTextureView(it) }
        textureGeneration += 1
        decoderMode = nextDecoder
        engineRebuildToken += 1
        if (toastTitle != null) { hudText = toastTitle; hudSubtext = toastSub }
    }

    LaunchedEffect(player, prefs.exactFrameSeek) { player?.let { viewModel.sessionManager.applySeekParameters(it, prefs.exactFrameSeek) } }

    // Phase 2 (#2): Player lifecycle runs cleanly inside LaunchedEffect via ViewModel (never inside remember {})
    LaunchedEffect(mediaUri, engineRebuildToken, initialUnsupportedError) {
        if (initialUnsupportedError != null) {
            viewModel.clearActivePlayerForUnsupportedFormat()
            isBuffering = false
            isPlaying = false
            return@LaunchedEffect
        }

        val isRebuild = engineRebuildToken > 0
        val saved = if (!isRebuild) viewModel.loadSavedState(mediaKey) else null
        if (!isRebuild) {
            savedExtSubUriForPostFrame = saved?.externalSubtitleUri
            val seriesPref = prefs.languagePrefForSeries(showName)
            val targetAudioLang = saved?.audioTrackLang ?: seriesPref?.audioLang
            val targetSubLang = saved?.subtitleTrackLang ?: seriesPref?.subtitleLang
            if (saved != null) {
                perVideoBaseAudioDelayMs = saved.audioDelayMs
                audioDelayMs = if (isBtConnected && prefs.autoApplyBluetoothDelay) prefs.bluetoothAudioDelayMs else saved.audioDelayMs
                subtitleDelayMs = saved.subtitleDelayMs
                playbackSpeed = (saved.playbackSpeed.takeIf { abs(it - 1.0f) > 0.01f } ?: seriesPref?.playbackSpeed ?: 1.0f).coerceIn(0.25f, 4.0f)
                zoomScale = saved.zoomScale.coerceIn(VideoZoomEngine.MIN_ZOOM_SCALE, VideoZoomEngine.MAX_ZOOM_SCALE).let { if (abs(it - 1.0f) < 0.05f) 1.0f else it }
                (saved.aspectRatioMode ?: seriesPref?.aspectRatioMode)?.let { runCatching { aspectRatioMode = AspectRatioMode.valueOf(it) } }
                saved.decoderMode?.let { runCatching { decoderMode = DecoderMode.valueOf(it) } }
            } else if (seriesPref != null) {
                seriesPref.playbackSpeed?.let { playbackSpeed = it.coerceIn(0.25f, 4.0f) }
                seriesPref.aspectRatioMode?.let { runCatching { aspectRatioMode = AspectRatioMode.valueOf(it) } }
            }
            preferredAudioLang = targetAudioLang
            preferredSubLang = targetSubLang
        }

        val meta = ActiveVideoSessionMeta(
            mediaUri = mediaUri, mediaTitle = mediaTitle, rawFileName = rawFileName, mediaKey = mediaKey,
            absolutePath = absolutePath, showName = showName, fallbackDurationMs = fallbackDurationMs,
            fileSizeBytes = fallbackFileSizeBytes, isVaultItem = isVaultItem, decoderMode = decoderMode,
            width = initialWidth, height = initialHeight, videoCodecBadge = videoCodecBadge,
            audioCodecBadge = audioCodecBadge, bitDepth = bitDepth,
            siblings = siblings, siblingIndex = siblingIndex,
        )
        val result = viewModel.acquirePlayerSession(
            meta = meta,
            initialDsp = dspSettings,
            initialAudioDelayMs = audioDelayMs,
            exactFrameSeek = prefs.exactFrameSeek,
            forceRecreate = isRebuild,
        )
        val exo = result.player

        if (result.reusedFromPopup && !isRebuild) {
            val pos = exo.currentPosition.coerceAtLeast(0L)
            lastValidPositionMs = pos
            currentPosMs = pos
            durationMs = PlayerSeekMath.resolveSafeDuration(exo.duration, fallbackDurationMs)
            isPlaying = exo.isPlaying
            playbackSpeed = exo.playbackParameters.speed
            firstFrameRendered = true
            return@LaunchedEffect
        }

        val targetPos: Long
        val shouldAutoPlay: Boolean
        if (isRebuild) {
            targetPos = lastValidPositionMs.coerceAtLeast(0L)
            shouldAutoPlay = askResumePromptMs == null
        } else {
            viewModel.recordVideoPlayStarted(
                mediaKey = mediaKey, isVaultItem = isVaultItem, uri = mediaUri, rawTitle = rawFileName,
                folderPath = folderPath, volumeName = volumeName, durationMs = fallbackDurationMs,
                sizeBytes = fallbackFileSizeBytes, width = initialWidth, height = initialHeight,
            )
            val savedPos = saved?.takeIf { !it.isWatched }?.positionMs ?: 0L
            val rewindMs = if (prefs.smartRewindOnResume && savedPos > 3_000L) 2_000L else 0L
            when {
                startFromZero || prefs.resumeBehavior == ResumeBehavior.START_OVER -> {
                    targetPos = 0L
                    shouldAutoPlay = true
                }
                prefs.resumeBehavior == ResumeBehavior.ASK_BEFORE_RESUMING && savedPos > 5_000L -> {
                    val resumeCandidate = (savedPos - rewindMs).coerceAtLeast(0L)
                    askResumePromptMs = resumeCandidate
                    viewModel.sessionManager.setAwaitingResumeChoice(true)
                    targetPos = 0L
                    shouldAutoPlay = false
                }
                else -> {
                    targetPos = (savedPos - rewindMs).coerceAtLeast(0L)
                    shouldAutoPlay = true
                }
            }
        }

        lastValidPositionMs = targetPos
        currentPosMs = targetPos
        if (targetPos > 0L) seekInFlightDeadlineMs = System.currentTimeMillis() + 2_500L

        exo.playbackParameters = PlaybackParameters(playbackSpeed.coerceIn(0.25f, 4.0f))
        if (!preferredAudioLang.isNullOrBlank() || !preferredSubLang.isNullOrBlank()) {
            val tb = exo.trackSelectionParameters.buildUpon()
            preferredAudioLang?.let { tb.setPreferredAudioLanguage(it) }
            preferredSubLang?.let { tb.setPreferredTextLanguage(it) }
            exo.trackSelectionParameters = tb.build()
        }
        viewModel.sessionManager.audioDelaySink?.setAudioDelayMs(audioDelayMs)
        val playableUri = viewModel.sessionManager.resolvePlayableUri(mediaUri, absolutePath, forceContentUri = forceContentUriFallback)
        exo.setMediaItem(viewModel.sessionManager.buildVideoMediaItem(playableUri, meta), targetPos)
        exo.prepare()
        exo.playWhenReady = shouldAutoPlay
        isPlaying = shouldAutoPlay
    }

    // Re-check All Files Access when returning from Settings
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val nowGranted = AllFilesAccessHelper.isGranted()
                if (nowGranted && !allFilesAccessGranted) {
                    allFilesAccessGranted = true
                    if (primaryExtSub == null) {
                        viewModel.loadChaptersAndSubtitles(Uri.parse(mediaUri), absolutePath, savedExtSubUriForPostFrame, subtitleDelayMs, mediaKey)
                    }
                } else {
                    allFilesAccessGranted = nowGranted
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    val togglePlay by rememberUpdatedState({ engineTogglePlayPause() })
    val isPlayingNow by rememberUpdatedState({ engineIsPlayingNow() })
    val pipStepSeekNow by rememberUpdatedState({ deltaMs: Long ->
        val target = PlayerSeekMath.computeStepSeekTargetMs(null, enginePositionNow(), deltaMs, safeDurationNow())
        engineSeekTo(target, exactOnce = true)
    })
    val playNextNow by rememberUpdatedState(onPlayNextVideo)
    val playFirstInFolderNow by rememberUpdatedState(onPlayFirstInFolder)
    val latestRepeatMode by rememberUpdatedState(repeatMode)
    val latestAutoPlayNext by rememberUpdatedState(prefs.autoPlayNext)
    val latestAutoPlayDismissed by rememberUpdatedState(autoPlayDismissed)
    val latestSleepAtEndOfVideo by rememberUpdatedState(sleepAtEndOfVideo)
    val latestHasNextVideo by rememberUpdatedState(hasNextVideo)
    val latestVideoWidth by rememberUpdatedState(videoWidth)
    val latestVideoHeight by rememberUpdatedState(videoHeight)
    val latestHandingOffToPopup by rememberUpdatedState(handingOffToPopup)
    val latestAutoEnterPip by rememberUpdatedState(prefs.autoEnterPip)

    // Phase 5 (#1): Android 12+ native auto PiP synced live with -10 / Play / +10 buttons
    LaunchedEffect(activity, videoWidth, videoHeight, isPlaying, prefs.autoEnterPip, isVaultItem, handingOffToPopup, playbackFailure) {
        val shouldAutoEnter = prefs.autoEnterPip && isPlaying && !isVaultItem && !handingOffToPopup && playbackFailure == null
        updatePipParams(activity, videoWidth, videoHeight, isPlaying, autoEnterEnabled = shouldAutoEnter)
    }

    DisposableEffect(activity, componentActivity, isVaultItem, prefs.autoEnterPip, prefs.fillAroundCutout, hasNextVideo) {
        val window = activity?.window
        if (window != null) {
            if (isVaultItem) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode = if (prefs.fillAroundCutout) {
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    } else {
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_NEVER
                    }
                }
            }
            WindowCompat.getInsetsController(window, window.decorView).apply {
                hide(WindowInsetsCompat.Type.systemBars())
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
        val userLeaveHintListener = Runnable {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                val playing = isPlayingNow()
                if (latestAutoEnterPip && playing && !isVaultItem && !latestHandingOffToPopup) {
                    enterPipMode(activity, latestVideoWidth, latestVideoHeight, playing, autoEnterEnabled = false)
                }
            }
        }
        val pipModeListener = Consumer<PictureInPictureModeChangedInfo> { info ->
            isInPipMode = info.isInPictureInPictureMode
            if (info.isInPictureInPictureMode) {
                controlsVisible = false
                subAdjustMode = false
                activeSheet = ActivePlayerSheet.NONE
            }
        }
        val pipActionReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    PIP_ACTION_REW10 -> pipStepSeekNow(-10_000L)
                    PIP_ACTION_TOGGLE_PLAY -> {
                        val wasPlaying = isPlayingNow()
                        togglePlay()
                        updatePipParams(
                            activity = activity,
                            width = latestVideoWidth,
                            height = latestVideoHeight,
                            isPlaying = !wasPlaying,
                            autoEnterEnabled = latestAutoEnterPip && !wasPlaying && !isVaultItem && !latestHandingOffToPopup,
                        )
                    }
                    PIP_ACTION_FF10 -> pipStepSeekNow(10_000L)
                    PIP_ACTION_NEXT -> playNextNow?.invoke()
                }
            }
        }
        val pipFilter = IntentFilter().apply {
            addAction(PIP_ACTION_REW10)
            addAction(PIP_ACTION_TOGGLE_PLAY)
            addAction(PIP_ACTION_FF10)
            addAction(PIP_ACTION_NEXT)
        }
        runCatching { ContextCompat.registerReceiver(context, pipActionReceiver, pipFilter, ContextCompat.RECEIVER_NOT_EXPORTED) }
        componentActivity?.addOnUserLeaveHintListener(userLeaveHintListener)
        componentActivity?.addOnPictureInPictureModeChangedListener(pipModeListener)
        onDispose {
            disableAutoPip(activity)
            runCatching { context.unregisterReceiver(pipActionReceiver) }
            componentActivity?.removeOnUserLeaveHintListener(userLeaveHintListener)
            componentActivity?.removeOnPictureInPictureModeChangedListener(pipModeListener)
            if (window != null) {
                if (isVaultItem) window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                window.attributes = window.attributes.apply {
                    screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                }
                WindowCompat.getInsetsController(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
            }
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Phase 2 (#15): Disable Picture Enhance for HDR & initialize GL effects cleanly before prepare()
    LaunchedEffect(player, colorFilters, isHdrVideo) {
        val exo = player ?: return@LaunchedEffect
        if (isHdrVideo || !colorFilters.isActive) {
            if (hadColorFiltersActive) {
                hadColorFiltersActive = false
                runCatching { exo.setVideoEffects(emptyList()) }
            }
            return@LaunchedEffect
        }
        val effects = buildList<Effect> {
            if (colorFilters.sharpness > 0.01f || colorFilters.clarity > 0.01f) add(CinemaEnhanceEffect(colorFilters.sharpness, colorFilters.clarity))
            if (colorFilters.brightness != 0f) add(Brightness(colorFilters.brightness))
            if (colorFilters.contrast != 0f) add(Contrast(colorFilters.contrast))
            if (colorFilters.saturation != 0f) add(HslAdjustment.Builder().adjustSaturation(colorFilters.saturation).build())
            if (colorFilters.warmTint > 0.01f) add(RgbAdjustment.Builder().setRedScale(1f + colorFilters.warmTint * 0.12f).setGreenScale(1f - colorFilters.warmTint * 0.04f).setBlueScale(1f - colorFilters.warmTint * 0.30f).build())
        }
        val firstActivation = !hadColorFiltersActive
        hadColorFiltersActive = true
        if (firstActivation && exo.playbackState != Player.STATE_IDLE && exo.mediaItemCount > 0) {
            val anchorPos = exo.currentPosition.takeIf { it > 0L } ?: lastValidPositionMs
            val shouldPlay = exo.playWhenReady
            seekInFlightDeadlineMs = System.currentTimeMillis() + 2_000L
            runCatching {
                exo.stop()
                exo.setVideoEffects(effects)
                exo.seekTo(anchorPos)
                exo.prepare()
                exo.playWhenReady = shouldPlay
            }
        } else {
            runCatching { exo.setVideoEffects(effects) }
        }
    }

    LaunchedEffect(firstFrameRendered, mediaUri) {
        if (firstFrameRendered) viewModel.loadChaptersAndSubtitles(Uri.parse(mediaUri), absolutePath, savedExtSubUriForPostFrame, subtitleDelayMs, mediaKey = mediaKey)
    }

    DisposableEffect(player) {
        val exo = player ?: return@DisposableEffect onDispose {}
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() { firstFrameRendered = true; isBuffering = false; playbackFailure = null }
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (playing) {
                    showMovieFinishedOverlay = false
                    activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    persistNow()
                }
            }
            override fun onPlaybackSuppressionReasonChanged(reason: Int) { if (reason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) persistNow() }
            override fun onPlaybackStateChanged(state: Int) {
                isBuffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) {
                    val d = PlayerSeekMath.resolveSafeDuration(exo.duration, durationMs.coerceAtLeast(fallbackDurationMs))
                    if (d > 0L) durationMs = d
                    if (exo.currentPosition > 0L) lastValidPositionMs = exo.currentPosition
                    applySmartOrientationIfNeeded(videoWidth, videoHeight, d)
                }
                if (state == Player.STATE_ENDED) {
                    persistNow()
                    if (latestSleepAtEndOfVideo) {
                        sleepAtEndOfVideo = false
                        exo.pause()
                        playerController.setVolumePercent(dspSettings.boostPercent)
                        hudText = "Sleep Timer Finished"
                        hudSubtext = "Stopped at end of video"
                        controlsVisible = true
                    } else if (isStandaloneMovie && latestRepeatMode == 0) {
                        showMovieFinishedOverlay = true
                        controlsVisible = false
                    } else {
                        when (
                            PlayerSeekMath.resolveEndAction(
                                repeatMode = latestRepeatMode,
                                hasNextVideo = latestHasNextVideo && isSeriesOrPlaylist,
                                canPlayNext = playNextNow != null,
                                canPlayFirstInFolder = playFirstInFolderNow != null && isSeriesOrPlaylist,
                                autoPlayNext = latestAutoPlayNext,
                                autoPlayDismissed = latestAutoPlayDismissed,
                                sleepAtEndOfVideo = false,
                            )
                        ) {
                            VideoEndAction.SLEEP_PAUSE -> exo.pause()
                            VideoEndAction.REPLAY_CURRENT -> { exo.seekTo(0L); exo.play() }
                            VideoEndAction.PLAY_NEXT_NOW -> playNextNow?.invoke()
                            VideoEndAction.PLAY_FIRST_IN_FOLDER -> playFirstInFolderNow?.invoke()
                            VideoEndAction.COUNTDOWN_NEXT -> autoPlayCountdown = 5
                            VideoEndAction.NONE -> Unit
                        }
                    }
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                val isIoError = error.errorCode in 2000..2999
                val resolvedVideoCodec = videoCodecName.takeIf { it != "-" } ?: videoCodecBadge
                val resolvedAudioCodec = audioCodecName.takeIf { it != "-" } ?: audioCodecBadge
                if (isIoError) {
                    if (!forceContentUriFallback && !absolutePath.isNullOrBlank()) {
                        forceContentUriFallback = true
                        val restorePos = lastValidPositionMs.coerceAtLeast(0L)
                        seekInFlightDeadlineMs = System.currentTimeMillis() + 2_000L
                        val meta = viewModel.sessionManager.activeMeta.value
                        val item = if (meta != null) viewModel.sessionManager.buildVideoMediaItem(Uri.parse(mediaUri), meta)
                        else MediaItem.fromUri(Uri.parse(mediaUri))
                        exo.setMediaItem(item, restorePos)
                        exo.prepare()
                        exo.playWhenReady = true
                        hudText = "Retrying via MediaStore…"
                        hudSubtext = "Resumed at ${FormatUtils.formatDuration(restorePos)}"
                    } else {
                        isBuffering = false
                        isPlaying = false
                        playbackFailure = PlaybackErrorMapper.forPlaybackException(
                            errorCode = error.errorCode,
                            errorCodeName = error.errorCodeName,
                            errorMessage = error.message,
                            rawFileName = rawFileName,
                            videoCodec = resolvedVideoCodec,
                            audioCodec = resolvedAudioCodec,
                            currentDecoderMode = effectiveDecoderMode,
                            causeClassName = error.cause?.javaClass?.name,
                            fileSizeBytes = fallbackFileSizeBytes,
                        )
                    }
                    return
                }
                val looksIncomplete = DownloadIntegrityChecker.isIncompletePlaybackError(
                    errorCode = error.errorCode,
                    errorCodeName = error.errorCodeName,
                    errorMessage = error.message,
                    causeClassName = error.cause?.javaClass?.name,
                    rawFileName = rawFileName,
                    sizeBytes = fallbackFileSizeBytes,
                )
                val nextMode = if (looksIncomplete) null else SmartDecoderRouter.nextFallbackMode(effectiveDecoderMode)
                if (nextMode != null) {
                    switchDecoderPreservingPosition(nextMode, "Switched to ${nextMode.badge}", "Resumed at ${FormatUtils.formatDuration(lastValidPositionMs)}")
                } else {
                    isBuffering = false
                    isPlaying = false
                    playbackFailure = PlaybackErrorMapper.forPlaybackException(
                        errorCode = error.errorCode,
                        errorCodeName = error.errorCodeName,
                        errorMessage = error.message,
                        rawFileName = rawFileName,
                        videoCodec = resolvedVideoCodec,
                        audioCodec = resolvedAudioCodec,
                        currentDecoderMode = effectiveDecoderMode,
                        causeClassName = error.cause?.javaClass?.name,
                        fileSizeBytes = fallbackFileSizeBytes,
                    )
                }
            }
            override fun onVideoSizeChanged(size: VideoSize) {
                if (size.width > 0 && size.height > 0) {
                    videoWidth = size.width; videoHeight = size.height; videoPixelRatio = size.pixelWidthHeightRatio
                    applySmartOrientationIfNeeded(size.width, size.height, safeDurationNow())
                }
            }
            override fun onTracksChanged(tracks: Tracks) {
                val aList = mutableListOf<EmbeddedTrackOption>()
                val sList = mutableListOf<EmbeddedTrackOption>()
                tracks.groups.forEachIndexed { gIdx, group ->
                    for (tIdx in 0 until group.length) {
                        val fmt = group.getTrackFormat(tIdx)
                        when (group.type) {
                            C.TRACK_TYPE_VIDEO -> if (group.isTrackSelected(tIdx)) {
                                videoCodecName = fmt.codecs ?: fmt.sampleMimeType?.substringAfter('/') ?: "-"
                                if (fmt.frameRate > 0f) videoFps = fmt.frameRate
                                if (ColorInfo.isTransferHdr(fmt.colorInfo)) isHdrVideo = true
                            }
                            C.TRACK_TYPE_AUDIO -> {
                                val ch = when (fmt.channelCount) { 1 -> "Mono"; 2 -> "Stereo"; 6 -> "5.1"; 8 -> "7.1"; else -> "${fmt.channelCount}ch" }
                                val codec = fmt.sampleMimeType?.substringAfter('/')?.uppercase() ?: "AUDIO"
                                val label = listOfNotNull(fmt.label ?: humanLanguageName(fmt.language), "$codec $ch").joinToString(" · ")
                                if (group.isTrackSelected(tIdx)) { audioCodecName = "$codec · $ch"; preferredAudioLang = fmt.language }
                                aList.add(EmbeddedTrackOption(gIdx, tIdx, label, fmt.language, group.isTrackSelected(tIdx)))
                            }
                            C.TRACK_TYPE_TEXT -> {
                                val codec = fmt.sampleMimeType?.substringAfter('/')?.uppercase() ?: "SUB"
                                val label = listOfNotNull(fmt.label ?: humanLanguageName(fmt.language), codec).joinToString(" · ")
                                if (group.isTrackSelected(tIdx)) preferredSubLang = fmt.language
                                sList.add(EmbeddedTrackOption(gIdx, tIdx, label, fmt.language, group.isTrackSelected(tIdx)))
                            }
                        }
                    }
                }
                embeddedAudioTracks = aList; embeddedSubTracks = sList
            }
            override fun onCues(cueGroup: androidx.media3.common.text.CueGroup) { subtitleViewRef?.setCues(cueGroup.cues) }
        }
        exo.addListener(listener)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && activity?.isInPictureInPictureMode != true && !handingOffToPopup) {
                persistNow()
                exo.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            val isCurrentSessionPlayer = viewModel.sessionManager.currentPlayer === exo
            if (isCurrentSessionPlayer) persistNow()
            runCatching { exo.removeListener(listener) }
            textureViewRef?.let { runCatching { exo.clearVideoTextureView(it) } }
            if (!handingOffToPopup && isCurrentSessionPlayer) {
                viewModel.clearScrubPreviewCache()
                viewModel.sessionManager.releaseIfNotInPopup()
            }
        }
    }

    LaunchedEffect(player, abLoopA, abLoopB, sleepTimerEndMs, sleepAtEndOfVideo) {
        var tick = 0
        while (true) {
            if (player != null) {
                val exo = player!!
                val seekingNow = System.currentTimeMillis() < seekInFlightDeadlineMs && (exo.playbackState == Player.STATE_BUFFERING || exo.playbackState == Player.STATE_IDLE || exo.currentPosition == 0L)
                if (!isScrubbing && pendingDoubleTapTargetMs == null && !seekingNow) {
                    val p = exo.currentPosition.coerceAtLeast(0L)
                    currentPosMs = p
                    if (p > 0L && exo.playbackState == Player.STATE_READY) lastValidPositionMs = p
                    val d = PlayerSeekMath.resolveSafeDuration(exo.duration, durationMs.coerceAtLeast(fallbackDurationMs))
                    if (d > 0L) durationMs = d
                    showUpNextBanner = isSeriesOrPlaylist && !sleepAtEndOfVideo && repeatMode != 1 && hasNextVideo && prefs.autoPlayNext && onPlayNextVideo != null && !autoPlayDismissed && d > 15_000L && (d - p) in 1L..5_000L && exo.isPlaying
                    if (sleepAtEndOfVideo && d > 15_000L && (d - p) in 1L..5_000L && exo.isPlaying) {
                        val fade = ((d - p) / 5_000f).coerceIn(0f, 1f)
                        playerController.setVolumePercent((fade * 100f).toInt())
                    }
                }
            }
            if (abLoopA >= 0L && abLoopB > abLoopA && currentPosMs >= abLoopB) engineSeekTo(abLoopA)
            if (sleepTimerEndMs > 0L) {
                val remMs = sleepTimerEndMs - System.currentTimeMillis()
                when {
                    remMs <= 0L -> {
                        enginePause()
                        playerController.setVolumePercent(dspSettings.boostPercent)
                        sleepTimerEndMs = 0L
                        hudText = "Sleep Timer Finished"
                    }
                    remMs <= 5_000L -> {
                        val fade = (remMs / 5_000f).coerceIn(0f, 1f)
                        playerController.setVolumePercent((fade * 100f).toInt())
                    }
                }
            }
            if (++tick % 12 == 0 && engineIsPlayingNow()) persistNow()
            delay(250L)
        }
    }

    LaunchedEffect(autoPlayCountdown) { if (autoPlayCountdown > 0) { delay(1_000L); autoPlayCountdown -= 1 } else if (autoPlayCountdown == 0) { autoPlayCountdown = -1; onPlayNextVideo?.invoke() } }
    LaunchedEffect(controlsVisible, isPlaying, isScrubbing, activeSheet, showGestureGuide, askResumePromptMs) {
        if (controlsVisible && isPlaying && !isScrubbing && !showGestureGuide && askResumePromptMs == null && activeSheet == ActivePlayerSheet.NONE) {
            delay(3_200L)
            controlsVisible = false
        }
    }
    LaunchedEffect(hudText) { if (hudText != null) { delay(1_250L); hudText = null; hudSubtext = null } }
    LaunchedEffect(liquidLevelHud) { if (liquidLevelHud != null) { delay(1_150L); liquidLevelHud = null } }
    LaunchedEffect(doubleTapBadge) { if (doubleTapBadge != null) { delay(900L); doubleTapBadge = null } }

    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    var virtualVolume200 by remember {
        val maxV = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        mutableFloatStateOf((audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxV) * 100f)
    }
    var currentBrightnessPct by remember {
        mutableIntStateOf((readSystemBrightnessFraction(context) * 100f).toInt().coerceIn(1, 100))
    }
    DisposableEffect(context, audioManager) {
        val volReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val maxV = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                val curV = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                val sysPct = (curV.toFloat() / maxV) * 100f
                if (curV < maxV) {
                    virtualVolume200 = sysPct
                    if (dspSettings.boostPercent > 100) {
                        val flat = dspSettings.copy(boostPercent = 100)
                        dspSettings = flat
                        playerController.applyDsp(flat)
                    }
                } else if (virtualVolume200 < 100f) {
                    virtualVolume200 = 100f
                }
            }
        }
        runCatching { ContextCompat.registerReceiver(context, volReceiver, IntentFilter("android.media.VOLUME_CHANGED_ACTION"), ContextCompat.RECEIVER_EXPORTED) }
        onDispose { runCatching { context.unregisterReceiver(volReceiver) } }
    }

    fun applyDspUpdate(updated: DspSettings, preset: EqPreset) {
        val downmixChanged = updated.downmixMode != dspSettings.downmixMode
        dspSettings = updated
        eqPreset = preset
        playerController.applyDsp(updated)
        viewModel.saveDspSettings(preset, updated.eqBandsDb, updated.bassBoostDb, updated.nightMode, updated.downmixMode)
        if (downmixChanged) {
            seekInFlightDeadlineMs = System.currentTimeMillis() + 2_000L
            lastValidPositionMs = viewModel.reconfigureAudioForDownmix(lastValidPositionMs)
            hudText = "Downmix: ${updated.downmixMode.label}"
        }
    }

    fun applyAudioDelayUpdate(ms: Long) {
        audioDelayMs = ms
        if (!isBtConnected) perVideoBaseAudioDelayMs = ms
        playerController.setAudioDelayMs(ms)
    }

    fun applyBrightnessPercent(newPercent: Float) {
        val clamped = newPercent.coerceIn(1f, 100f)
        val frac = (clamped / 100f).coerceIn(0.01f, 1f)
        activity?.window?.let { win ->
            val lp = win.attributes
            lp.screenBrightness = frac
            win.attributes = lp
        }
        val pct = clamped.toInt()
        currentBrightnessPct = pct
        liquidLevelHud = LevelHudState(isVolume = false, percent = pct)
    }

    fun applyVolume200(newPercent: Float) {
        val clamped = newPercent.coerceIn(0f, 200f)
        virtualVolume200 = clamped
        val maxSys = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        if (clamped <= 100f) {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, ((clamped / 100f) * maxSys).toInt(), 0)
            if (dspSettings.boostPercent != 100) {
                val flat = dspSettings.copy(boostPercent = 100)
                dspSettings = flat
                playerController.applyDsp(flat)
            }
            hudAccentColor = Color.White
        } else {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, maxSys, 0)
            val updated = dspSettings.copy(boostPercent = clamped.toInt().coerceIn(100, 200))
            dspSettings = updated
            playerController.applyDsp(updated)
            hudAccentColor = Color(0xFFFFB547)
        }
        val pct = clamped.toInt()
        if (pct == 100) PranavHaptics.tick(hostView)
        liquidLevelHud = LevelHudState(isVolume = true, percent = pct)
    }

    fun performSafeStepSeek(deltaMs: Long, showArc: Boolean = false, isRight: Boolean = deltaMs > 0L) {
        val isFirstTap = pendingDoubleTapTargetMs == null
        val target = PlayerSeekMath.computeStepSeekTargetMs(pendingDoubleTapTargetMs, enginePositionNow(), deltaMs, safeDurationNow())
        pendingDoubleTapTargetMs = target
        currentPosMs = target
        lastValidPositionMs = target
        doubleTapCommitJob?.cancel()
        if (isFirstTap) {
            engineSeekTo(target, exactOnce = true)
            doubleTapCommitJob = scope.launch { delay(240L); pendingDoubleTapTargetMs = null }
        } else {
            doubleTapCommitJob = scope.launch { delay(110L); engineSeekTo(target, exactOnce = true); pendingDoubleTapTargetMs = null }
        }
        if (showArc) {
            val stepSec = abs((deltaMs / 1000L).toInt()).coerceAtLeast(1)
            val prev = doubleTapBadge
            doubleTapBadge = DoubleTapHudState(isRight = isRight, seconds = if (prev != null && prev.isRight == isRight) prev.seconds + stepSec else stepSec)
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    fun launchPopupPlayer() {
        if (isVaultItem) { hudText = "Pop-Up disabled for Vault videos"; return }
        if (Settings.canDrawOverlays(context)) {
            handingOffToPopup = true; persistNow()
            textureViewRef?.let { player?.clearVideoTextureView(it) }
            ContextCompat.startForegroundService(context, Intent(context, PopupVideoService::class.java).setAction(PopupVideoService.ACTION_START))
            onBack()
        } else {
            overlayPermLauncher.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
        }
    }

    fun captureTextureFrame(asThumbnail: Boolean) {
        val capturePosMs = enginePositionNow()
        val liveBmp = textureViewRef?.bitmap
        scope.launch {
            val bmp = liveBmp ?: viewModel.extractFrameForCapture(Uri.parse(mediaUri), capturePosMs)
            if (bmp == null) {
                hudText = if (asThumbnail) "Thumbnail Capture Unavailable" else "Screenshot Unavailable"
                return@launch
            }
            if (asThumbnail) {
                hudText = if (viewModel.saveFrameAsVideoThumbnail(mediaKey, bmp)) "Cover Thumbnail Saved" else "Thumbnail Save Failed"
            } else {
                val ok = saveScreenshotBitmap(context, bmp, mediaTitle)
                hudText = if (ok) "Screenshot Saved" else "Screenshot Failed"
                hudSubtext = if (ok) "Pictures/PranavPlayer" else null
            }
        }
    }

    fun toggleScreenOrientation() {
        activity?.requestedOrientation = if (isLandscape) ActivityInfo.SCREEN_ORIENTATION_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }

    val seriesKeyName = showName?.takeIf { it.isNotBlank() } ?: if (isSeriesEpisode) mediaTitle.substringBefore(" ·").trim() else null
    val rememberedIntroEndMs = prefs.languagePrefForSeries(seriesKeyName)?.introEndMs
    val showSkipIntro = SkipIntroResolver.shouldShowSkipIntroPill(
        isSeries = isSeries,
        dismissed = skipIntroDismissed,
        currentPosMs = currentPosMs,
        durationMs = safeDurationNow(),
        rememberedIntroEndMs = rememberedIntroEndMs,
    )
    val canMarkIntroNow = SkipIntroResolver.canMarkIntroEnd(isSeries, currentPosMs, safeDurationNow())
    val hasActiveSubtitles = primaryExtSub != null || secondaryExtSub != null || embeddedSubTracks.any { it.selected }

    val isZoomedOrPanned = abs(zoomScale - 1.0f) >= 0.05f || abs(panOffset.x) > 4f || abs(panOffset.y) > 4f
    val videoTokens = LocalPranavTokens.current
    val controlsShowingUnlocked = controlsVisible && !isLocked && !isInPipMode
    val effectiveEmbeddedSubBottomFraction = remember(liveSubAppearance.bottomMarginPercent, controlsShowingUnlocked, isLandscape) {
        val baseFrac = liveSubAppearance.bottomMarginPercent / 100f
        if (controlsShowingUnlocked) maxOf(baseFrac, if (isLandscape) 0.27f else 0.22f) else baseFrac
    }
    val effectiveExtSubBottomDp = remember(liveSubAppearance.bottomMarginPercent, controlsShowingUnlocked) {
        val baseDp = liveSubAppearance.bottomMarginPercent * 3.8f
        if (controlsShowingUnlocked) maxOf(baseDp, 132f).dp else baseDp.dp
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(videoTokens.videoBlack).clipToBounds()) {
        val viewW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val viewH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val baseSize = remember(viewW, viewH, videoWidth, videoHeight, videoPixelRatio, aspectRatioMode) {
            VideoZoomEngine.computeVideoBaseSize(viewW, viewH, videoWidth, videoHeight, videoPixelRatio, aspectRatioMode)
        }
        val fillDetentScale = remember(viewW, viewH, baseSize) {
            VideoZoomEngine.computeFillDetentScale(viewW, viewH, baseSize.widthPx, baseSize.heightPx)
        }

        LaunchedEffect(viewW, viewH, baseSize, zoomScale) {
            panOffset = VideoZoomEngine.clampPanOffset(panOffset.x, panOffset.y, baseSize.widthPx, baseSize.heightPx, zoomScale, viewW, viewH)
        }

        val baseWidthDp = with(density) { baseSize.widthPx.toDp() }
        val baseHeightDp = with(density) { baseSize.heightPx.toDp() }

        // 1. Video Canvas Layer
        key(textureGeneration) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .width(baseWidthDp)
                    .height(baseHeightDp)
                    .graphicsLayer {
                        scaleX = zoomScale * if (mirrorFlip) -1f else 1f
                        scaleY = zoomScale
                        translationX = panOffset.x
                        translationY = panOffset.y
                        rotationZ = videoRotationDeg.toFloat()
                    },
            ) {
                AndroidView(
                    factory = { ctx ->
                        TextureView(ctx).also { tv ->
                            textureViewRef = tv
                            tv.isOpaque = false
                            tv.tag = player
                            player?.setVideoTextureView(tv)
                        }
                    },
                    update = { tv ->
                        if (tv.tag !== player) {
                            tv.tag = player
                            player?.setVideoTextureView(tv)
                        }
                    },
                    onRelease = { tv ->
                        tv.tag = null
                        player?.clearVideoTextureView(tv)
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // 2. Subtitle Layer (frame-accurate binary search overlapping cues + direct drag/pinch)
        VideoPlayerSubtitleLayer(
            player = player,
            isPlaying = isPlaying,
            isLocked = isLocked,
            viewHeightPx = viewH,
            fallbackPositionMs = currentPosMs,
            primaryExternalSub = primaryExtSub,
            secondaryExternalSub = secondaryExtSub,
            appearance = liveSubAppearance,
            embeddedBottomFraction = effectiveEmbeddedSubBottomFraction,
            externalBottomDp = effectiveExtSubBottomDp,
            onSubtitleViewReady = { subtitleViewRef = it },
            onSubtitleDraggedOrPinched = { updated ->
                liveSubAppearance = updated
                viewModel.saveSubtitleAppearance(updated)
                hudText = "Subtitles · ${updated.fontSizeSp.toInt()}sp · ${updated.bottomMarginPercent.toInt()}%"
            },
        )

        if (ultraDimAlpha > 0.01f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = ultraDimAlpha)))

        // 3. Unified Gesture Layer
        VideoPlayerGestureLayer(
            gestureKey = player,
            isLocked = isLocked || askResumePromptMs != null,
            isVaultItem = isVaultItem,
            subAdjustMode = subAdjustMode,
            liveSubAppearance = liveSubAppearance,
            prefs = prefs,
            baseSize = baseSize,
            viewW = viewW,
            viewH = viewH,
            fillDetentScale = fillDetentScale,
            zoomScale = zoomScale,
            panOffset = panOffset,
            virtualVolume200 = virtualVolume200,
            activity = activity,
            context = context,
            hostView = hostView,
            haptics = haptics,
            scope = scope,
            getPositionMs = ::enginePositionNow,
            getSafeDurationMs = ::safeDurationNow,
            onSingleTap = {
                if (activeSheet != ActivePlayerSheet.NONE) activeSheet = ActivePlayerSheet.NONE
                else controlsVisible = !controlsVisible
            },
            onDoubleTapSeek = { delta, isRight -> performSafeStepSeek(delta, showArc = true, isRight = isRight) },
            onTwoFingerTapPlayPause = {
                val wasPlaying = engineIsPlayingNow()
                engineTogglePlayPause()
                hudText = if (wasPlaying) "Paused" else "Playing"
            },
            onSwipeDownPip = {
                enterPipMode(activity, videoWidth, videoHeight, engineIsPlayingNow(), autoEnterEnabled = prefs.autoEnterPip)
            },
            onSubtitleAdjusted = { updated ->
                liveSubAppearance = updated
                viewModel.saveSubtitleAppearance(updated)
                hudText = "Subtitles · ${updated.fontSizeSp.toInt()}sp · ${updated.bottomMarginPercent.toInt()}%"
            },
            onLongPressBoostChanged = { active ->
                isLongPressBoostActive = active
                engineSetSpeed(if (active) prefs.longPressSpeed else playbackSpeed)
            },
            onScrubStartOrUpdate = { target, delta ->
                isScrubbing = true
                scrubTargetMs = target
                scrubDeltaMs = delta
                currentPosMs = target
                viewModel.requestSeekPreview(Uri.parse(mediaUri), target)
            },
            onScrubCommit = { target ->
                engineSeekTo(target)
                isScrubbing = false
                viewModel.clearSeekPreview()
            },
            onScrubCancel = {
                isScrubbing = false
                viewModel.clearSeekPreview()
            },
            onVolumePercentChanged = ::applyVolume200,
            onBrightnessHud = { pct ->
                currentBrightnessPct = pct.coerceIn(0, 100)
                liquidLevelHud = LevelHudState(isVolume = false, percent = pct)
            },
            onClearLevelHud = { liquidLevelHud = null },
            onZoomPanChanged = { z, p ->
                zoomScale = z
                panOffset = p
                zoomPillHideJob?.cancel()
                zoomPillVisible = true
            },
            onZoomPanFinished = {
                if (abs(zoomScale - 1.0f) < 0.05f) {
                    zoomScale = 1.0f
                    panOffset = PanOffset2D()
                }
                zoomPillHideJob?.cancel()
                zoomPillHideJob = scope.launch { delay(1_000L); zoomPillVisible = false }
            },
        )

        if (isBuffering && playbackFailure == null && askResumePromptMs == null) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, modifier = Modifier.align(Alignment.Center))
        }

        if (isScrubbing) {
            val chName = chapters.lastOrNull { it.startMs <= scrubTargetMs }?.title
            Surface(modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 132.dp), shape = PranavShapes.Card, color = Color(0xCC0A0D14), border = BorderStroke(1.dp, LocalPranavColors.current.glassHighlightBorder), shadowElevation = 10.dp) {
                Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.width(172.dp).aspectRatio(16f / 9f).clip(PranavShapes.Thumbnail).background(Color(0xFF141A24)), contentAlignment = Alignment.Center) {
                        val bmp = scrubPreviewBitmap
                        if (bmp != null) Image(bmp.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        else CircularProgressIndicator(strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    }
                    Text("${FormatUtils.formatDuration(scrubTargetMs)}  (${FormatUtils.formatDelta(scrubDeltaMs)})", style = MaterialTheme.typography.labelLarge, color = Color.White)
                    if (!chName.isNullOrBlank()) Text(chName, style = TabularLabelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        AnimatedVisibility(visible = zoomPillVisible && !isLocked, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.Center)) {
            Surface(shape = PranavShapes.Card, color = Color.Black.copy(alpha = 0.80f), border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))) {
                Text("${(zoomScale * 100f).toInt()}%", style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp))
            }
        }

        // Phase 2 (#7): Paused "Ask before resuming" modal (never overwrites saved position)
        askResumePromptMs?.let { savedTarget ->
            Box(
                modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    modifier = Modifier.padding(horizontal = 24.dp),
                    shape = PranavShapes.Card,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.player_resume_prompt, FormatUtils.formatDuration(savedTarget)),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TextButton(onClick = {
                                askResumePromptMs = null
                                viewModel.sessionManager.setAwaitingResumeChoice(false)
                                engineSeekTo(0L)
                                enginePlay()
                            }) { Text(stringResource(R.string.action_start_over)) }
                            Button(
                                onClick = {
                                    askResumePromptMs = null
                                    viewModel.sessionManager.setAwaitingResumeChoice(false)
                                    engineSeekTo(savedTarget)
                                    enginePlay()
                                },
                                shape = PranavShapes.Card,
                            ) { Text(stringResource(R.string.action_resume)) }
                        }
                    }
                }
            }
        }

        // Phase 5 (#3): Quick on-screen subtitle delay + Move / Size bar
        AnimatedVisibility(
            visible = hasActiveSubtitles && (subAdjustMode || controlsShowingUnlocked) && !isScrubbing && !isInPipMode && playbackFailure == null && !showMovieFinishedOverlay && askResumePromptMs == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .displayCutoutPadding()
                .padding(top = 76.dp, end = 16.dp),
        ) {
            QuickSubtitleControlBar(
                subtitleDelayMs = subtitleDelayMs,
                isAdjustMode = subAdjustMode,
                fontSizeSp = liveSubAppearance.fontSizeSp,
                bottomMarginPercent = liveSubAppearance.bottomMarginPercent,
                onStepDelay = { delta ->
                    val next = (subtitleDelayMs + delta).coerceIn(SubtitleSyncMath.MIN_DELAY_MS, SubtitleSyncMath.MAX_DELAY_MS)
                    subtitleDelayMs = next
                    viewModel.reapplySubtitleTiming(next, 0.0, 0.0)
                    hudText = "Subtitle Delay: %+d ms".format(next)
                },
                onResetDelay = {
                    subtitleDelayMs = 0L
                    viewModel.reapplySubtitleTiming(0L, 0.0, 0.0)
                    hudText = "Subtitle Delay Reset"
                },
                onToggleAdjustMode = {
                    subAdjustMode = !subAdjustMode
                    if (subAdjustMode) {
                        controlsVisible = false
                        hudText = "Drag to move · Pinch to resize"
                    }
                },
            )
        }

        // Phase 5 (#5): Per-series Skip Intro + 1-tap Mark Intro End
        AnimatedVisibility(
            visible = (showSkipIntro || (controlsShowingUnlocked && canMarkIntroNow && rememberedIntroEndMs == null)) && !isLocked && !isScrubbing && !isInPipMode && !subAdjustMode && askResumePromptMs == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .displayCutoutPadding()
                .padding(end = 20.dp, bottom = if (controlsVisible) 136.dp else 28.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (canMarkIntroNow && rememberedIntroEndMs == null && seriesKeyName != null) {
                    Surface(
                        onClick = {
                            val markPos = enginePositionNow()
                            viewModel.saveSeriesPlaybackPref(seriesKeyName, introEndMs = markPos)
                            skipIntroDismissed = true
                            hudText = "Intro End Saved (${FormatUtils.formatDuration(markPos)})"
                            hudSubtext = "Remembered for $seriesKeyName"
                        },
                        shape = PranavShapes.Pill,
                        color = Color.Black.copy(alpha = 0.80f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                    ) {
                        Text(
                            text = "Mark intro end",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        )
                    }
                }
                if (showSkipIntro) {
                    Surface(
                        onClick = {
                            val target = SkipIntroResolver.computeSkipTargetMs(
                                currentPosMs = enginePositionNow(),
                                durationMs = safeDurationNow(),
                                rememberedIntroEndMs = rememberedIntroEndMs,
                                defaultSkipSeconds = prefs.skipIntroSeconds,
                            )
                            engineSeekTo(target, exactOnce = true)
                            skipIntroDismissed = true
                            hudText = if (rememberedIntroEndMs != null) {
                                "Skipped Intro → ${FormatUtils.formatDuration(target)}"
                            } else {
                                "Skipped Intro (+${prefs.skipIntroSeconds}s)"
                            }
                        },
                        shape = PranavShapes.Pill,
                        color = Color.Black.copy(alpha = 0.84f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)),
                    ) {
                        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.FastForward, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Text(
                                text = if (rememberedIntroEndMs != null) "Skip Intro (${FormatUtils.formatDuration(rememberedIntroEndMs)})" else "Skip Intro (+${prefs.skipIntroSeconds}s)",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                            )
                        }
                    }
                }
            }
        }

        if (!isInPipMode && isSeriesOrPlaylist && !sleepAtEndOfVideo && repeatMode != 1 && (autoPlayCountdown >= 0 || showUpNextBanner) && hasNextVideo && onPlayNextVideo != null) {
            Surface(modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().displayCutoutPadding().padding(end = 20.dp, bottom = if (controlsVisible) 136.dp else 28.dp), shape = PranavShapes.Card, color = videoTokens.overlayGlassFill.copy(alpha = 0.92f), border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f))) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (autoPlayCountdown >= 0) "Next: ${nextEpisodeLabel ?: "Episode"} (${autoPlayCountdown}s)" else "Up Next: ${nextEpisodeLabel ?: "Episode"}", style = MaterialTheme.typography.labelLarge, color = Color.White)
                    TextButton(onClick = { autoPlayCountdown = -1; showUpNextBanner = false; autoPlayDismissed = true }) { Text("Cancel") }
                    Button(onClick = { autoPlayCountdown = -1; onPlayNextVideo() }, shape = PranavShapes.Pill) { Text("Play") }
                }
            }
        }

        FastForwardDropPill(isLongPressBoostActive, prefs.longPressSpeed, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 18.dp))
        liquidLevelHud?.let { hud -> LiquidLevelCapsule(hud.isVolume, hud.percent, Modifier.align(if (hud.isVolume) Alignment.CenterEnd else Alignment.CenterStart).displayCutoutPadding().padding(horizontal = 24.dp)) }
        hudText?.let { text ->
            Surface(modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 80.dp), shape = PranavShapes.Pill, color = Color(0xBA0A0D14), border = BorderStroke(1.dp, LocalPranavColors.current.glassHighlightBorder), shadowElevation = 8.dp) {
                Column(Modifier.padding(horizontal = 18.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text, style = MaterialTheme.typography.titleMedium, color = hudAccentColor)
                    hudSubtext?.let { Text(it, style = TabularLabelSmall, color = Color.White.copy(alpha = 0.78f)) }
                }
            }
        }
        doubleTapBadge?.let { badge -> DoubleTapArcRipple(badge.isRight, badge.seconds, Modifier.align(if (badge.isRight) Alignment.CenterEnd else Alignment.CenterStart)) }

        if (statsVisible && prefs.experimentalFeaturesEnabled && !isInPipMode) {
            Surface(modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().displayCutoutPadding().padding(top = 60.dp, start = 20.dp), shape = PranavShapes.Thumbnail, color = Color.Black.copy(alpha = 0.80f)) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Stats · Media3 · ${effectiveDecoderMode.badge}${if (isHdrVideo) " · HDR" else ""}", style = TabularLabelSmall, color = MaterialTheme.colorScheme.primary)
                    Text("${videoWidth}×${videoHeight} @ ${"%.2f".format(videoFps)} fps · $videoCodecName · $audioCodecName", style = TabularLabelSmall, color = Color.White, fontFamily = FontFamily.Monospace)
                }
            }
        }

        // 4. V10 Liquid Glass Cinema HUD
        val hudResolutionBadge = remember(videoWidth, videoHeight) {
            FormatUtils.deriveResolutionBadge(videoWidth, videoHeight, null)
        }
        val hudDecoderBadge = if (decoderMode == DecoderMode.AUTO) effectiveDecoderMode.badge else decoderMode.badge
        val hudAudioBadge = audioCodecName.takeIf { it.isNotBlank() && it != "-" } ?: audioCodecBadge
        VideoPlayerControlsHud(
            visible = controlsVisible && !isInPipMode && !showGestureGuide && !isKidsLocked && playbackFailure == null && !showMovieFinishedOverlay && askResumePromptMs == null && !subAdjustMode,
            isLocked = isLocked,
            isLandscape = isLandscape,
            mediaTitle = mediaTitle,
            resolutionLabel = hudResolutionBadge,
            decoderBadge = hudDecoderBadge,
            audioCodecLabel = hudAudioBadge,
            isHdrVideo = isHdrVideo,
            isEnhanceActive = colorFilters.isActive && !isHdrVideo,
            isClearVoiceActive = dspSettings.isClearVoiceActive,
            isEqActive = !dspSettings.isFlatBypass,
            isAbLoopActive = abLoopA >= 0L,
            canOpenPopup = !isVaultItem,
            hasNextVideo = hasNextVideo && onPlayNextVideo != null,
            showEdgeSliders = isLandscape && liquidLevelHud == null && !isScrubbing,
            brightnessPercent = currentBrightnessPct,
            volumePercent = virtualVolume200.toInt(),
            isSleepTimerActive = sleepTimerEndMs > 0L || sleepAtEndOfVideo,
            isPlaying = isPlaying,
            currentPosMs = currentPosMs,
            safeDurationMs = safeDurationNow(),
            showRemainingTime = showRemainingTime,
            chapters = chapters,
            playbackSpeed = playbackSpeed,
            aspectRatioMode = aspectRatioMode,
            isZoomedOrPanned = isZoomedOrPanned,
            zoomScale = zoomScale,
            doubleTapSeekSeconds = prefs.doubleTapSeekSeconds,
            onBack = { persistNow(); onBack() },
            onUnlock = { isLocked = false },
            onLock = { isLocked = true },
            onTogglePlayPause = ::engineTogglePlayPause,
            onStepSeek = { delta -> performSafeStepSeek(delta) },
            onToggleRemainingTime = { showRemainingTime = !showRemainingTime },
            onScrubStart = { target ->
                scrubBarStartPos = enginePositionNow()
                isScrubbing = true; currentPosMs = target; scrubTargetMs = target; scrubDeltaMs = target - scrubBarStartPos
                viewModel.requestSeekPreview(Uri.parse(mediaUri), target)
            },
            onScrubMove = { target -> currentPosMs = target; scrubTargetMs = target; scrubDeltaMs = target - scrubBarStartPos; viewModel.requestSeekPreview(Uri.parse(mediaUri), target) },
            onScrubEnd = { target ->
                val safeDur = safeDurationNow()
                if (safeDur > 0L) engineSeekTo(target.coerceIn(0L, safeDur))
                isScrubbing = false; viewModel.clearSeekPreview()
            },
            onResetZoom = { zoomScale = 1.0f; panOffset = PanOffset2D(); persistNow(); PranavHaptics.confirm(hostView) },
            onOpenSubtitles = { audioSubSheetInitialTab = 1; activeSheet = ActivePlayerSheet.AUDIO_AND_SUBS },
            onOpenAudio = { audioSubSheetInitialTab = 0; activeSheet = ActivePlayerSheet.AUDIO_AND_SUBS },
            onOpenSpeed = { activeSheet = ActivePlayerSheet.SPEED },
            onCycleAspect = {
                val modes = AspectRatioMode.entries
                aspectRatioMode = modes[(modes.indexOf(aspectRatioMode) + 1) % modes.size]
                zoomScale = 1.0f; panOffset = PanOffset2D(); hudText = aspectRatioMode.label
                viewModel.saveSeriesPlaybackPref(showName, aspectRatioMode = aspectRatioMode.name)
            },
            onEnterPip = {
                if (isVaultItem) {
                    hudText = "PiP disabled for Vault videos"
                } else {
                    enterPipMode(activity, videoWidth, videoHeight, engineIsPlayingNow(), autoEnterEnabled = prefs.autoEnterPip)
                }
            },
            onOpenMore = { activeSheet = ActivePlayerSheet.TOOLS },
            onRotate = ::toggleScreenOrientation,
            onOpenEnhance = { activeSheet = ActivePlayerSheet.COLOR_FILTERS },
            onOpenDecoder = { activeSheet = ActivePlayerSheet.DECODER },
            onToggleClearVoice = {
                if (dspSettings.isClearVoiceActive) {
                    applyDspUpdate(dspSettings.copy(eqBandsDb = EqPreset.FLAT.bandsDb, nightMode = false), EqPreset.FLAT)
                    hudText = "Clear Voice Off"
                } else {
                    applyDspUpdate(dspSettings.withPreset(EqPreset.CLEAR_VOICE), EqPreset.CLEAR_VOICE)
                    hudText = "Clear Voice On"
                    hudSubtext = "Dialogue lifted · Loud effects softened"
                }
            },
            onLaunchPopup = { launchPopupPlayer() },
            onOpenEq = { activeSheet = ActivePlayerSheet.DSP_EQ },
            onOpenBookmarks = { activeSheet = ActivePlayerSheet.CHAPTERS_BOOKMARKS },
            onCycleAbLoop = {
                when {
                    abLoopA < 0L -> {
                        abLoopA = enginePositionNow()
                        hudText = "A-B Loop: Point A set"
                    }
                    abLoopB < 0L -> {
                        val pos = enginePositionNow()
                        if (pos > abLoopA + 500L) {
                            abLoopB = pos
                            hudText = "A-B Loop Active"
                        } else {
                            abLoopA = -1L; abLoopB = -1L
                            hudText = "A-B Loop Cleared"
                        }
                    }
                    else -> {
                        abLoopA = -1L; abLoopB = -1L
                        hudText = "A-B Loop Cleared"
                    }
                }
            },
            onSnapshot = { captureTextureFrame(false) },
            onPlayNextVideo = onPlayNextVideo?.let { nextAction ->
                {
                    persistNow()
                    nextAction()
                }
            },
            onBrightnessPercentChanged = ::applyBrightnessPercent,
            onVolumePercentChanged = ::applyVolume200,
            onOpenSleepTimer = { activeSheet = ActivePlayerSheet.SLEEP_TIMER },
        )

        if (isKidsLocked && !isInPipMode) {
            KidsLockOverlay(
                onUnlocked = {
                    isKidsLocked = false
                    isLocked = false
                    controlsVisible = true
                    hudText = "Kids Lock Off"
                },
            )
        }

        if (showMovieFinishedOverlay && !isInPipMode && playbackFailure == null) {
            MovieFinishedActionOverlay(
                mediaTitle = mediaTitle,
                fileSizeBytes = fallbackFileSizeBytes,
                canMoveToMovies = !isVaultItem && onMoveCurrentMovieToMovies != null && !DownloadedLibraryHelper.isInMoviesFolder(folderPath, folderPath.substringAfterLast('/')),
                canDelete = !isVaultItem && onDeleteCurrentMovie != null,
                onKeep = { persistNow(); onBack() },
                onMoveToMovies = {
                    persistNow()
                    onMoveCurrentMovieToMovies?.invoke()
                    onBack()
                },
                onDeleteConfirmed = {
                    onDeleteCurrentMovie?.invoke()
                    onBack()
                },
                onReplay = {
                    showMovieFinishedOverlay = false
                    engineSeekTo(0L)
                    enginePlay()
                },
            )
        }

        playbackFailure?.let { failure ->
            VideoPlaybackErrorOverlay(
                mediaTitle = mediaTitle,
                failure = failure,
                canOpenInAnotherApp = !isEncryptedVaultStream,
                onTrySwDecoder = {
                    switchDecoderPreservingPosition(DecoderMode.SW, "Decoder: SW", DecoderMode.SW.label)
                },
                onOpenInAnotherApp = {
                    val launched = openVideoInExternalApp(context, mediaUri, absolutePath, rawFileName)
                    if (!launched) hudText = "No compatible app found"
                },
                onShowFileInfo = {
                    showFileInfoSheet = true
                    viewModel.loadFileInfo(
                        uri = Uri.parse(mediaUri),
                        rawFileName = rawFileName,
                        filePath = absolutePath ?: folderPath,
                        sizeBytes = fallbackFileSizeBytes,
                        durationMs = safeDurationNow(),
                        width = videoWidth.takeIf { it > 16 } ?: initialWidth,
                        height = videoHeight.takeIf { it > 9 } ?: initialHeight,
                        mimeType = mimeType,
                        videoCodecBadge = videoCodecName.takeIf { it != "-" } ?: videoCodecBadge,
                        bitDepth = bitDepth,
                    )
                },
                onBack = { persistNow(); onBack() },
            )
        }

        if (showFileInfoSheet) {
            MediaInfoBottomSheet(
                info = fileInfoState.info,
                isLoading = fileInfoState.isLoading,
                onHashCopied = { hudText = "OpenSubtitles hash copied" },
                onDismiss = {
                    showFileInfoSheet = false
                    viewModel.clearFileInfo()
                },
            )
        }

        if (showGestureGuide && !isInPipMode && !isKidsLocked && playbackFailure == null && askResumePromptMs == null) {
            PlayerGestureGuideOverlay(
                doubleTapSec = prefs.doubleTapSeekSeconds,
                holdSpeed = prefs.longPressSpeed,
                onDismiss = {
                    showGestureGuide = false
                    viewModel.markGestureGuideShown()
                },
            )
        }

        // 5. Sheets Layer
        if (activeSheet != ActivePlayerSheet.NONE) {
            Box(Modifier.fillMaxSize().displayCutoutPadding(), contentAlignment = if (isLandscape) Alignment.CenterEnd else Alignment.BottomCenter) {
                when (activeSheet) {
                    ActivePlayerSheet.DECODER -> AdaptivePlayerSheet(isLandscape, "Decoder Mode", { activeSheet = ActivePlayerSheet.NONE }) {
                        DecoderMode.entries.forEach { mode ->
                            val isSelected = decoderMode == mode
                            val label = if (mode == DecoderMode.AUTO && isSelected) {
                                "${mode.badge} · ${mode.label} (${effectiveDecoderMode.badge})"
                            } else {
                                "${mode.badge} · ${mode.label}"
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (mode != decoderMode) switchDecoderPreservingPosition(mode, "Decoder: ${mode.badge}", mode.label)
                                        activeSheet = ActivePlayerSheet.NONE
                                    }
                                    .padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(label, color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                                if (isSelected) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    ActivePlayerSheet.AUDIO_AND_SUBS -> AdaptivePlayerSheet(isLandscape, "Audio & Subtitles", { activeSheet = ActivePlayerSheet.NONE }) {
                        AudioAndSubtitlesSheetContent(
                            initialTab = audioSubSheetInitialTab, audioTracks = embeddedAudioTracks, embeddedSubTracks = embeddedSubTracks,
                            primaryExternal = primaryExtSub, secondaryExternal = secondaryExtSub, audioDelayMs = audioDelayMs, subtitleDelayMs = subtitleDelayMs,
                            currentPositionMs = currentPosMs,
                            isBluetoothConnected = isBtConnected, autoBtDelayEnabled = prefs.autoApplyBluetoothDelay, savedBtDelayMs = prefs.bluetoothAudioDelayMs,
                            appearance = liveSubAppearance,
                            onSelectAudioTrack = { opt ->
                                val exo = player ?: return@AudioAndSubtitlesSheetContent
                                val group = exo.currentTracks.groups.getOrNull(opt.groupIndex)?.mediaTrackGroup ?: return@AudioAndSubtitlesSheetContent
                                exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon().setOverrideForType(TrackSelectionOverride(group, opt.trackIndex)).build()
                                preferredAudioLang = opt.language; viewModel.saveSeriesPlaybackPref(showName, audioLang = opt.language)
                            },
                            onAudioDelayChange = ::applyAudioDelayUpdate,
                            onToggleAutoBtDelay = { enabled -> if (enabled && isBtConnected) applyAudioDelayUpdate(prefs.bluetoothAudioDelayMs) else if (!enabled) applyAudioDelayUpdate(perVideoBaseAudioDelayMs) },
                            onSaveBtPreset = { ms -> viewModel.saveBluetoothDelay(ms); hudText = "Bluetooth Preset Saved (${ms}ms)" },
                            onOpenDspEq = { activeSheet = ActivePlayerSheet.DSP_EQ },
                            onSelectEmbeddedSub = { opt ->
                                val exo = player ?: return@AudioAndSubtitlesSheetContent
                                val b = exo.trackSelectionParameters.buildUpon()
                                if (opt == null) { b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true); preferredSubLang = null }
                                else {
                                    val g = exo.currentTracks.groups.getOrNull(opt.groupIndex)?.mediaTrackGroup ?: return@AudioAndSubtitlesSheetContent
                                    b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).setOverrideForType(TrackSelectionOverride(g, opt.trackIndex))
                                    preferredSubLang = opt.language; viewModel.saveSeriesPlaybackPref(showName, subtitleLang = opt.language)
                                }
                                exo.trackSelectionParameters = b.build()
                            },
                            grantedSubtitleFolderCount = prefs.subtitleFolderUris.size,
                            allFilesAccessGranted = allFilesAccessGranted,
                            onOpenAllFilesAccess = { AllFilesAccessHelper.openAllFilesSettings(context) },
                            onGrantSubtitleFolder = { grantSubFolderLauncher.launch(null) },
                            onAutoMatchLocalSubs = { viewModel.autoMatchLocalSubtitles(absolutePath, rawFileName, subtitleDelayMs) { msg -> hudText = msg } },
                            onPickPrimaryExternal = { pickPrimarySub.launch(arrayOf("*/*")) },
                            onPickSecondaryExternal = { pickSecondarySub.launch(arrayOf("*/*")) },
                            onClearExternal = { sec -> viewModel.clearExternalSubtitle(sec, mediaKey) },
                            onSubtitleDelayChange = { ms -> subtitleDelayMs = ms; viewModel.reapplySubtitleTiming(ms, 0.0, 0.0) },
                            onTapSyncCue = { cue ->
                                val newDelay = SubtitleSyncMath.computeTapSyncDelayMs(enginePositionNow(), cue.startMs, subtitleDelayMs)
                                subtitleDelayMs = newDelay
                                viewModel.reapplySubtitleTiming(newDelay, 0.0, 0.0)
                                hudText = "Subtitle Synced (%+d ms)".format(newDelay)
                            },
                            onApplySubtitleFps = { s, d -> viewModel.reapplySubtitleTiming(subtitleDelayMs, s, d); hudText = "Subtitle FPS Converted" },
                            onUpdateAppearance = { updated -> liveSubAppearance = updated; viewModel.saveSubtitleAppearance(updated) },
                            onOpenOnScreenSubAdjust = {
                                activeSheet = ActivePlayerSheet.NONE
                                controlsVisible = false
                                subAdjustMode = true
                                hudText = "Drag to move · Pinch to resize"
                            },
                        )
                    }
                    ActivePlayerSheet.DSP_EQ -> AdaptivePlayerSheet(isLandscape, "Equalizer & Clear Voice", { activeSheet = ActivePlayerSheet.NONE }) { DspEqSheetContent(dspSettings, eqPreset, ::applyDspUpdate) }
                    ActivePlayerSheet.SPEED -> AdaptivePlayerSheet(isLandscape, "Playback Speed", { activeSheet = ActivePlayerSheet.NONE }) {
                        Text("Speed: ${formatPlaybackSpeed(playbackSpeed)}×", style = MaterialTheme.typography.titleMedium)
                        Slider(
                            value = playbackSpeed,
                            onValueChange = {
                                playbackSpeed = (it * 20).toInt() / 20f
                                engineSetSpeed(playbackSpeed)
                                viewModel.saveSeriesPlaybackPref(showName, playbackSpeed = playbackSpeed)
                            },
                            valueRange = 0.25f..4.0f,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f).forEach { sp ->
                                FilterChip(
                                    selected = abs(playbackSpeed - sp) < 0.02f,
                                    onClick = {
                                        playbackSpeed = sp
                                        engineSetSpeed(sp)
                                        viewModel.saveSeriesPlaybackPref(showName, playbackSpeed = sp)
                                    },
                                    label = { Text("${formatPlaybackSpeed(sp)}×") },
                                )
                            }
                        }
                    }
                    ActivePlayerSheet.TOOLS -> AdaptivePlayerSheet(isLandscape, "More Tools", { activeSheet = ActivePlayerSheet.NONE }) {
                        ProToolsSheetContent(
                            abLoopA = abLoopA.takeIf { it >= 0L },
                            abLoopB = abLoopB.takeIf { it >= 0L },
                            repeatMode = repeatMode,
                            ultraDimAlpha = ultraDimAlpha,
                            mirrorFlip = mirrorFlip,
                            videoRotationDeg = videoRotationDeg,
                            statsVisible = statsVisible,
                            decoderBadge = if (decoderMode == DecoderMode.AUTO) "AUTO · ${effectiveDecoderMode.badge}" else decoderMode.badge,
                            canOpenPopup = !isVaultItem,
                            showExperimentalTools = prefs.experimentalFeaturesEnabled,
                            isClearVoiceActive = dspSettings.isClearVoiceActive,
                            canMarkIntroEnd = canMarkIntroNow && seriesKeyName != null,
                            hasRememberedIntroEnd = rememberedIntroEndMs != null && seriesKeyName != null,
                            onToggleClearVoice = {
                                if (dspSettings.isClearVoiceActive) {
                                    applyDspUpdate(dspSettings.copy(eqBandsDb = EqPreset.FLAT.bandsDb, nightMode = false), EqPreset.FLAT)
                                    hudText = "Clear Voice Off"
                                } else {
                                    applyDspUpdate(dspSettings.withPreset(EqPreset.CLEAR_VOICE), EqPreset.CLEAR_VOICE)
                                    hudText = "Clear Voice On"
                                    hudSubtext = "Dialogue lifted · Loud effects softened"
                                }
                            },
                            onMarkIntroEnd = {
                                val markPos = enginePositionNow()
                                viewModel.saveSeriesPlaybackPref(seriesKeyName, introEndMs = markPos)
                                activeSheet = ActivePlayerSheet.NONE
                                hudText = "Intro End Saved (${FormatUtils.formatDuration(markPos)})"
                                hudSubtext = "Remembered for ${seriesKeyName.orEmpty()}"
                            },
                            onClearIntroEnd = {
                                viewModel.saveSeriesPlaybackPref(seriesKeyName, clearIntroEnd = true)
                                activeSheet = ActivePlayerSheet.NONE
                                hudText = "Intro End Cleared"
                            },
                            onOpenDecoder = { activeSheet = ActivePlayerSheet.DECODER },
                            onLaunchPopup = { activeSheet = ActivePlayerSheet.NONE; launchPopupPlayer() },
                            onOpenAudioTracks = { audioSubSheetInitialTab = 0; activeSheet = ActivePlayerSheet.AUDIO_AND_SUBS },
                            onOpenDspEq = { activeSheet = ActivePlayerSheet.DSP_EQ },
                            onEnableKidsLock = {
                                activeSheet = ActivePlayerSheet.NONE
                                controlsVisible = false
                                isLocked = true
                                isKidsLocked = true
                                hudText = "Kids Lock Enabled"
                                hudSubtext = "Tap 4 corners clockwise or hold badge 3s"
                            },
                            onSetLoopA = { abLoopA = enginePositionNow() },
                            onSetLoopB = { abLoopB = enginePositionNow() },
                            onClearAbLoop = { abLoopA = -1L; abLoopB = -1L },
                            onCycleRepeat = { repeatMode = (repeatMode + 1) % 3 },
                            onFrameStep = { enginePause(); val frameMs = if (videoFps > 1f) (1000f / videoFps).toLong().coerceIn(16L, 67L) else 33L; engineSeekTo(enginePositionNow() + frameMs, exactOnce = true) },
                            onScreenshot = { activeSheet = ActivePlayerSheet.NONE; captureTextureFrame(false) },
                            onSetFrameAsThumbnail = { activeSheet = ActivePlayerSheet.NONE; captureTextureFrame(true) },
                            onRotate90 = { videoRotationDeg = (videoRotationDeg + 90) % 360 },
                            onToggleMirror = { mirrorFlip = !mirrorFlip },
                            onUltraDimChange = { ultraDimAlpha = it },
                            onToggleStats = { statsVisible = !statsVisible },
                            onOpenColorFilters = { activeSheet = ActivePlayerSheet.COLOR_FILTERS },
                            onOpenChapters = { activeSheet = ActivePlayerSheet.CHAPTERS_BOOKMARKS },
                            onOpenSleepTimer = { activeSheet = ActivePlayerSheet.SLEEP_TIMER },
                            onPlayAsAudio = { val pos = enginePositionNow(); enginePause(); onPlayAsBackgroundAudio(mediaUri, mediaTitle, pos) },
                        )
                    }
                    ActivePlayerSheet.COLOR_FILTERS -> AdaptivePlayerSheet(isLandscape, "Picture Enhance", { activeSheet = ActivePlayerSheet.NONE }) {
                        ColorFiltersSheetContent(state = colorFilters, isHdrVideo = isHdrVideo) { colorFilters = it }
                    }
                    ActivePlayerSheet.CHAPTERS_BOOKMARKS -> AdaptivePlayerSheet(isLandscape, "Chapters & Bookmarks", { activeSheet = ActivePlayerSheet.NONE }) {
                        ChaptersAndBookmarksSheetContent(chapters, bookmarks, currentPosMs, { pos -> engineSeekTo(pos); activeSheet = ActivePlayerSheet.NONE }, { viewModel.addBookmark(mediaKey, it, "Bookmark ${bookmarks.size + 1}") }, viewModel::deleteBookmark)
                    }
                    ActivePlayerSheet.SLEEP_TIMER -> AdaptivePlayerSheet(isLandscape, "Sleep Timer (5s Fade)", { activeSheet = ActivePlayerSheet.NONE }) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = sleepAtEndOfVideo,
                                onClick = {
                                    sleepAtEndOfVideo = !sleepAtEndOfVideo
                                    if (sleepAtEndOfVideo) sleepTimerEndMs = 0L
                                    playerController.setVolumePercent(dspSettings.boostPercent)
                                    hudText = if (sleepAtEndOfVideo) "Sleep Timer: End of this video" else "Sleep Timer Off"
                                    activeSheet = ActivePlayerSheet.NONE
                                },
                                label = { Text("End of this video") },
                            )
                            listOf(0, 15, 30, 45, 60, 90).forEach { m ->
                                FilterChip(
                                    selected = (m == 0 && sleepTimerEndMs == 0L && !sleepAtEndOfVideo),
                                    onClick = {
                                        sleepAtEndOfVideo = false
                                        sleepTimerEndMs = if (m == 0) 0L else System.currentTimeMillis() + m * 60_000L
                                        playerController.setVolumePercent(dspSettings.boostPercent)
                                        hudText = if (m == 0) "Sleep Timer Off" else "Sleep Timer: ${m}m"
                                        activeSheet = ActivePlayerSheet.NONE
                                    },
                                    label = { Text(if (m == 0) "Off" else "$m min") },
                                )
                            }
                        }
                    }
                    ActivePlayerSheet.NONE -> Unit
                }
            }
        }
    }
}
