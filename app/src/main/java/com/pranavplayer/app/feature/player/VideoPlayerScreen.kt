package com.pranavplayer.app.feature.player

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.graphics.drawable.Icon
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.util.Rational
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
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.content.ContextCompat
import androidx.core.util.Consumer
import androidx.media3.exoplayer.SeekParameters
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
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
import com.pranavplayer.app.core.datastore.AspectRatioMode
import com.pranavplayer.app.core.datastore.DecoderMode
import com.pranavplayer.app.core.datastore.ResumeBehavior
import com.pranavplayer.app.core.datastore.SubtitleAppearance
import com.pranavplayer.app.core.datastore.VideoPlaybackEngine
import org.videolan.libvlc.util.VLCVideoLayout
import com.pranavplayer.app.core.media.ActiveVideoSessionMeta
import com.pranavplayer.app.core.media.FormatUtils
import com.pranavplayer.app.core.media.PopupSiblingItem
import com.pranavplayer.app.core.media.PopupVideoService
import com.pranavplayer.app.core.media.SmartDecoderRouter
import com.pranavplayer.app.core.ui.components.DoubleTapArcRipple
import com.pranavplayer.app.core.ui.components.FastForwardDropPill
import com.pranavplayer.app.core.ui.components.GlowingVideoSeekbar
import com.pranavplayer.app.core.ui.components.LiquidLevelCapsule
import com.pranavplayer.app.core.ui.components.ModernGlassIconButton
import com.pranavplayer.app.core.ui.components.ModernGlassPillButton
import com.pranavplayer.app.core.ui.components.MorphingPlayPauseButton
import com.pranavplayer.app.core.ui.motion.PranavHaptics
import com.pranavplayer.app.core.ui.theme.LocalPranavColors
import com.pranavplayer.app.core.ui.theme.TabularLabelSmall
import com.pranavplayer.core.nativebridge.DspSettings
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

private enum class UnifiedGestureState { IDLE, ZOOM_PAN, BRIGHTNESS, VOLUME, SEEK, LONG_PRESS }
private data class DoubleTapHudState(val isRight: Boolean, val seconds: Int)
private data class LevelHudState(val isVolume: Boolean, val percent: Int)
private data class AcquiredPlayerState(val player: androidx.media3.exoplayer.ExoPlayer?, val reusedFromPopup: Boolean)

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoPlayerScreen(
    mediaUri: String,
    mediaTitle: String,
    rawFileName: String,
    mediaKey: String,
    absolutePath: String? = null,
    showName: String? = null,
    nextEpisodeLabel: String? = null,
    fallbackDurationMs: Long = 0L,
    fallbackFileSizeBytes: Long = 0L,
    initialWidth: Int = 0,
    initialHeight: Int = 0,
    isSeriesEpisode: Boolean = false,
    hasMovieYearTag: Boolean = false,
    openedFromCinemaTab: Boolean = false,
    startFromZero: Boolean = false,
    isVaultItem: Boolean = false,
    siblings: List<PopupSiblingItem> = emptyList(),
    siblingIndex: Int = -1,
    hasNextVideo: Boolean = false,
    onPlayNextVideo: (() -> Unit)? = null,
    onPlayAsBackgroundAudio: (uri: String, title: String, positionMs: Long) -> Unit,
    onBack: () -> Unit,
    viewModel: VideoPlayerViewModel = hiltViewModel(),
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

    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val isBtConnected by viewModel.isBluetoothConnected.collectAsStateWithLifecycle()
    val chapters by viewModel.chapters.collectAsStateWithLifecycle()
    val bookmarks by viewModel.observeBookmarks(mediaKey).collectAsStateWithLifecycle(initialValue = emptyList())
    val primaryExtSub by viewModel.primaryExternalSub.collectAsStateWithLifecycle()
    val secondaryExtSub by viewModel.secondaryExternalSub.collectAsStateWithLifecycle()
    val scrubPreviewBitmap by viewModel.scrubPreviewBitmap.collectAsStateWithLifecycle()
    val vlcSnap by viewModel.vlcSessionManager.snapshot.collectAsStateWithLifecycle()
    var activeEngine by remember(mediaUri) { mutableStateOf(prefs.videoPlaybackEngine) }
    val isVlcEngine = activeEngine == VideoPlaybackEngine.VLC_NATIVE

    var decoderMode by remember(mediaUri) { mutableStateOf(prefs.defaultDecoderMode) }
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
    var showRemainingTime by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var currentPosMs by remember(mediaUri) { mutableLongStateOf(0L) }
    var durationMs by remember(mediaUri) { mutableLongStateOf(fallbackDurationMs.coerceAtLeast(0L)) }
    var playbackSpeed by remember(mediaUri) { mutableFloatStateOf(1.0f) }
    var isLongPressBoostActive by remember { mutableStateOf(false) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubTargetMs by remember { mutableLongStateOf(0L) }
    var scrubDeltaMs by remember { mutableLongStateOf(0L) }
    var barScrubStartPos by remember { mutableLongStateOf(0L) }
    var askResumePromptMs by remember(mediaUri) { mutableStateOf<Long?>(null) }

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
    var colorFilters by remember { mutableStateOf(ColorFilterState()) }
    var statsVisible by remember { mutableStateOf(false) }
    var autoPlayCountdown by remember(mediaUri) { mutableIntStateOf(-1) }
    var showUpNextBanner by remember(mediaUri) { mutableStateOf(false) }
    var autoPlayDismissed by remember(mediaUri) { mutableStateOf(false) }
    var skipIntroDismissed by remember(mediaUri) { mutableStateOf(false) }
    var activeSheet by remember { mutableStateOf(ActivePlayerSheet.NONE) }
    var audioSubSheetInitialTab by remember { mutableIntStateOf(0) }
    var embeddedAudioTracks by remember(mediaUri) { mutableStateOf<List<EmbeddedTrackOption>>(emptyList()) }
    var embeddedSubTracks by remember(mediaUri) { mutableStateOf<List<EmbeddedTrackOption>>(emptyList()) }
    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }
    var subtitleViewRef by remember { mutableStateOf<SubtitleView?>(null) }
    var handingOffToPopup by remember { mutableStateOf(false) }
    var isInPipMode by remember { mutableStateOf(activity?.isInPictureInPictureMode == true) }

    var dspSettings by remember {
        mutableStateOf(DspSettings(100, prefs.eqBandsDb, prefs.bassBoostDb, prefs.nightMode, prefs.downmixMode))
    }
    var eqPreset by remember { mutableStateOf(prefs.eqPreset) }

    val pickPrimarySub = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.loadExternalSubtitleFromUri(uri, isSecondary = false, delayMs = subtitleDelayMs, mediaKey = mediaKey)
    }
    val pickSecondarySub = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.loadExternalSubtitleFromUri(uri, isSecondary = true, delayMs = subtitleDelayMs)
    }
    val overlayPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (Settings.canDrawOverlays(context)) {
            handingOffToPopup = true
            textureViewRef?.let { viewModel.sessionManager.currentPlayer?.clearVideoTextureView(it) }
            ContextCompat.startForegroundService(context, Intent(context, PopupVideoService::class.java).setAction(PopupVideoService.ACTION_START))
            onBack()
        } else {
            val currentlyPlaying = if (isVlcEngine) vlcSnap.isPlaying else (viewModel.sessionManager.currentPlayer?.isPlaying == true)
            enterPipMode(activity, videoWidth, videoHeight, currentlyPlaying, hasNextVideo && onPlayNextVideo != null)
            hudText = "Overlay declined · Using PiP"
        }
    }

    val acquiredState = remember(mediaUri, engineRebuildToken, activeEngine) {
        if (activeEngine == VideoPlaybackEngine.VLC_NATIVE) {
            viewModel.sessionManager.forceReleaseAll()
            AcquiredPlayerState(player = null, reusedFromPopup = false)
        } else {
            viewModel.vlcSessionManager.release()
            val meta = ActiveVideoSessionMeta(
                mediaUri = mediaUri, mediaTitle = mediaTitle, rawFileName = rawFileName, mediaKey = mediaKey,
                absolutePath = absolutePath, showName = showName, fallbackDurationMs = fallbackDurationMs,
                fileSizeBytes = fallbackFileSizeBytes, isVaultItem = isVaultItem, decoderMode = decoderMode,
                siblings = siblings, siblingIndex = siblingIndex,
            )
            val result = viewModel.sessionManager.acquireOrCreatePlayer(
                meta = meta, initialDsp = dspSettings, initialAudioDelayMs = audioDelayMs,
                exactFrameSeek = prefs.exactFrameSeek, forceRecreate = engineRebuildToken > 0,
            )
            AcquiredPlayerState(player = result.player, reusedFromPopup = result.reusedFromPopup)
        }
    }
    val player = acquiredState.player
    val reusedFromPopup = acquiredState.reusedFromPopup

    fun enginePositionNow(): Long = if (isVlcEngine) {
        viewModel.vlcSessionManager.currentPositionMs().takeIf { it > 0L } ?: lastValidPositionMs
    } else {
        player?.currentPosition?.takeIf { it > 0L } ?: lastValidPositionMs
    }

    fun engineIsPlayingNow(): Boolean = if (isVlcEngine) vlcSnap.isPlaying else (player?.isPlaying == true)

    fun enginePlay() {
        if (isVlcEngine) viewModel.vlcSessionManager.play() else player?.play()
    }

    fun enginePause() {
        if (isVlcEngine) viewModel.vlcSessionManager.pause() else player?.pause()
    }

    fun engineTogglePlayPause() {
        if (isVlcEngine) viewModel.vlcSessionManager.togglePlayPause() else player?.let { if (it.isPlaying) it.pause() else it.play() }
    }

    fun engineSeekTo(targetMs: Long, exactOnce: Boolean = false) {
        val safeTarget = targetMs.coerceAtLeast(0L)
        lastValidPositionMs = safeTarget
        currentPosMs = safeTarget
        seekInFlightDeadlineMs = System.currentTimeMillis() + 1_200L
        if (isVlcEngine) {
            viewModel.vlcSessionManager.seekTo(safeTarget)
        } else {
            val exo = player ?: return
            if (exactOnce && !prefs.exactFrameSeek) {
                exo.setSeekParameters(SeekParameters.EXACT)
                exo.seekTo(safeTarget)
                viewModel.sessionManager.applySeekParameters(exo, false)
            } else {
                exo.seekTo(safeTarget)
            }
        }
    }

    fun engineSetSpeed(speed: Float) {
        if (isVlcEngine) viewModel.vlcSessionManager.setPlaybackSpeed(speed) else player?.playbackParameters = PlaybackParameters(speed)
    }

    fun safeDurationNow(): Long {
        val raw = if (isVlcEngine) viewModel.vlcSessionManager.currentDurationMs() else (player?.duration ?: 0L)
        return PlayerSeekMath.resolveSafeDuration(raw, durationMs.coerceAtLeast(fallbackDurationMs))
    }

    fun persistNow() {
        val dur = safeDurationNow()
        val pos = enginePositionNow()
        viewModel.persistProgressAndWatchLog(
            mediaKey = mediaKey, uri = mediaUri, rawTitle = rawFileName, isVaultItem = isVaultItem,
            positionMs = pos, durationMs = dur, audioDelayMs = perVideoBaseAudioDelayMs, subtitleDelayMs = subtitleDelayMs,
            aspectMode = aspectRatioMode, decoderMode = decoderMode, audioTrackLang = preferredAudioLang,
            subtitleTrackLang = preferredSubLang, playbackSpeed = playbackSpeed, zoomScale = zoomScale,
        )
    }

    // System Back Button Guard: close sheet -> warn if locked -> cleanly save & pop back to library (NEVER crashes/closes app)
    BackHandler(enabled = true) {
        when {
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
            isSeriesEpisode = isSeriesEpisode || !showName.isNullOrBlank(),
            hasMovieYearTag = hasMovieYearTag, openedFromCinemaTab = openedFromCinemaTab,
        )
        activity.requestedOrientation = if (target == PlayerLaunchOrientation.LANDSCAPE) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }

    LaunchedEffect(Unit) {
        viewModel.subtitleMessages.collect { msg -> hudText = msg }
    }

    LaunchedEffect(mediaUri) {
        if (initialWidth > 0 && initialHeight > 0) applySmartOrientationIfNeeded(initialWidth, initialHeight, fallbackDurationMs)
    }

    fun switchVideoEngine(nextEngine: VideoPlaybackEngine, persistPreference: Boolean = false) {
        if (nextEngine == activeEngine) return
        val anchorPos = enginePositionNow()
        lastValidPositionMs = anchorPos
        currentPosMs = anchorPos
        seekInFlightDeadlineMs = System.currentTimeMillis() + 2_500L
        if (isVlcEngine) {
            viewModel.vlcSessionManager.release()
        } else {
            textureViewRef?.let { player?.clearVideoTextureView(it) }
        }
        activeEngine = nextEngine
        textureGeneration += 1
        engineRebuildToken += 1
        if (persistPreference) viewModel.saveVideoPlaybackEngine(nextEngine)
        hudText = "Engine: ${nextEngine.badge}"
        hudSubtext = if (nextEngine == VideoPlaybackEngine.VLC_NATIVE) "Native C++ libVLC 3.7.6" else "Media3 + Rust + GPU Enhancer"
    }

    fun switchDecoderPreservingPosition(nextDecoder: DecoderMode, toastTitle: String? = null, toastSub: String? = null) {
        if (nextDecoder == decoderMode) return
        val anchorPos = enginePositionNow()
        lastValidPositionMs = anchorPos
        currentPosMs = anchorPos
        seekInFlightDeadlineMs = System.currentTimeMillis() + 2_500L
        if (isVlcEngine) {
            decoderMode = nextDecoder
            engineRebuildToken += 1
        } else {
            textureViewRef?.let { player?.clearVideoTextureView(it) }
            decoderMode = nextDecoder
            textureGeneration += 1
            engineRebuildToken += 1
        }
        if (toastTitle != null) { hudText = toastTitle; hudSubtext = toastSub }
    }

    LaunchedEffect(player, prefs.exactFrameSeek) { player?.let { viewModel.sessionManager.applySeekParameters(it, prefs.exactFrameSeek) } }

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
            if (prefs.autoEnterPip && engineIsPlayingNow() && !isVaultItem && !handingOffToPopup) {
                enterPipMode(activity, videoWidth, videoHeight, engineIsPlayingNow(), hasNextVideo && onPlayNextVideo != null)
            }
        }
        val pipModeListener = Consumer<PictureInPictureModeChangedInfo> { info ->
            isInPipMode = info.isInPictureInPictureMode
            if (info.isInPictureInPictureMode) {
                controlsVisible = false
                activeSheet = ActivePlayerSheet.NONE
            }
        }
        val pipActionReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                when (intent?.action) {
                    PIP_ACTION_TOGGLE_PLAY -> {
                        engineTogglePlayPause()
                        if (isInPipMode) {
                            updatePipParams(activity, videoWidth, videoHeight, !engineIsPlayingNow(), hasNextVideo && onPlayNextVideo != null)
                        }
                    }
                    PIP_ACTION_NEXT -> onPlayNextVideo?.invoke()
                }
            }
        }
        val pipFilter = IntentFilter().apply {
            addAction(PIP_ACTION_TOGGLE_PLAY)
            addAction(PIP_ACTION_NEXT)
        }
        runCatching { ContextCompat.registerReceiver(context, pipActionReceiver, pipFilter, ContextCompat.RECEIVER_NOT_EXPORTED) }
        componentActivity?.addOnUserLeaveHintListener(userLeaveHintListener)
        componentActivity?.addOnPictureInPictureModeChangedListener(pipModeListener)
        onDispose {
            runCatching { context.unregisterReceiver(pipActionReceiver) }
            componentActivity?.removeOnUserLeaveHintListener(userLeaveHintListener)
            componentActivity?.removeOnPictureInPictureModeChangedListener(pipModeListener)
            if (window != null) {
                if (isVaultItem) window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                // Phase 2.4: Restore system brightness when leaving VideoPlayerScreen
                window.attributes = window.attributes.apply {
                    screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                }
                WindowCompat.getInsetsController(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
            }
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    LaunchedEffect(player, colorFilters) {
        val exo = player ?: return@LaunchedEffect
        if (!colorFilters.isActive) {
            if (hadColorFiltersActive) {
                hadColorFiltersActive = false
                runCatching { exo.setVideoEffects(emptyList()) }
            }
            return@LaunchedEffect
        }
        hadColorFiltersActive = true
        val effects = buildList<Effect> {
            if (colorFilters.sharpness > 0.01f || colorFilters.clarity > 0.01f) {
                add(CinemaEnhanceEffect(colorFilters.sharpness, colorFilters.clarity))
            }
            if (colorFilters.brightness != 0f) add(Brightness(colorFilters.brightness))
            if (colorFilters.contrast != 0f) add(Contrast(colorFilters.contrast))
            if (colorFilters.saturation != 0f) add(HslAdjustment.Builder().adjustSaturation(colorFilters.saturation).build())
            if (colorFilters.warmTint > 0.01f) add(RgbAdjustment.Builder().setRedScale(1f + colorFilters.warmTint * 0.12f).setGreenScale(1f - colorFilters.warmTint * 0.04f).setBlueScale(1f - colorFilters.warmTint * 0.30f).build())
        }
        runCatching { exo.setVideoEffects(effects) }
    }

    LaunchedEffect(mediaUri) {
        val saved = viewModel.loadSavedState(mediaKey)
        savedExtSubUriForPostFrame = saved?.externalSubtitleUri
        if (reusedFromPopup && player != null) {
            val pos = player.currentPosition.coerceAtLeast(0L)
            lastValidPositionMs = pos; currentPosMs = pos
            durationMs = PlayerSeekMath.resolveSafeDuration(player.duration, fallbackDurationMs)
            isPlaying = player.isPlaying; playbackSpeed = player.playbackParameters.speed; firstFrameRendered = true
            return@LaunchedEffect
        }
        val seriesLang = prefs.languagePrefForSeries(showName)
        val targetAudioLang = saved?.audioTrackLang ?: seriesLang?.audioLang
        val targetSubLang = saved?.subtitleTrackLang ?: seriesLang?.subtitleLang
        if (saved != null) {
            perVideoBaseAudioDelayMs = saved.audioDelayMs
            audioDelayMs = if (isBtConnected && prefs.autoApplyBluetoothDelay) prefs.bluetoothAudioDelayMs else saved.audioDelayMs
            subtitleDelayMs = saved.subtitleDelayMs
            playbackSpeed = saved.playbackSpeed.coerceIn(0.25f, 4.0f)
            zoomScale = saved.zoomScale.coerceIn(VideoZoomEngine.MIN_ZOOM_SCALE, VideoZoomEngine.MAX_ZOOM_SCALE).let { if (abs(it - 1.0f) < 0.05f) 1.0f else it }
            saved.aspectRatioMode?.let { runCatching { aspectRatioMode = AspectRatioMode.valueOf(it) } }
        }
        preferredAudioLang = targetAudioLang; preferredSubLang = targetSubLang
        val savedPos = saved?.takeIf { !it.isWatched }?.positionMs ?: 0L
        val rewindMs = if (prefs.smartRewindOnResume && savedPos > 3_000L) 2_000L else 0L
        val resumeMs = when {
            startFromZero || prefs.resumeBehavior == ResumeBehavior.START_OVER -> 0L
            prefs.resumeBehavior == ResumeBehavior.ASK_BEFORE_RESUMING && savedPos > 5_000L -> { askResumePromptMs = (savedPos - rewindMs).coerceAtLeast(0L); 0L }
            else -> (savedPos - rewindMs).coerceAtLeast(0L)
        }
        lastValidPositionMs = resumeMs; currentPosMs = resumeMs
        if (resumeMs > 0L) seekInFlightDeadlineMs = System.currentTimeMillis() + 2_000L

        if (activeEngine == VideoPlaybackEngine.VLC_NATIVE) {
            viewModel.vlcSessionManager.start(
                mediaUri = mediaUri,
                absolutePath = absolutePath,
                resumeMs = resumeMs,
                decoderMode = decoderMode,
                playbackSpeed = playbackSpeed,
                audioDelayMs = audioDelayMs,
                subtitleDelayMs = subtitleDelayMs,
                dspSettings = dspSettings,
                aspectRatioMode = aspectRatioMode,
            )
            firstFrameRendered = true
        } else if (player != null) {
            engineSetSpeed(playbackSpeed)
            if (!targetAudioLang.isNullOrBlank() || !targetSubLang.isNullOrBlank()) {
                val tb = player.trackSelectionParameters.buildUpon()
                targetAudioLang?.let { tb.setPreferredAudioLanguage(it) }
                targetSubLang?.let { tb.setPreferredTextLanguage(it) }
                player.trackSelectionParameters = tb.build()
            }
            viewModel.sessionManager.audioDelaySink?.setAudioDelayMs(audioDelayMs)
            player.setMediaItem(MediaItem.fromUri(viewModel.sessionManager.resolvePlayableUri(mediaUri, absolutePath, forceContentUri = forceContentUriFallback)), resumeMs)
            player.prepare()
            player.playWhenReady = true
        }
    }

    LaunchedEffect(engineRebuildToken) {
        if (engineRebuildToken <= 0) return@LaunchedEffect
        val restorePos = lastValidPositionMs.coerceAtLeast(0L)
        if (restorePos > 0L) seekInFlightDeadlineMs = System.currentTimeMillis() + 2_500L
        if (activeEngine == VideoPlaybackEngine.VLC_NATIVE) {
            viewModel.vlcSessionManager.start(
                mediaUri = mediaUri,
                absolutePath = absolutePath,
                resumeMs = restorePos,
                decoderMode = decoderMode,
                playbackSpeed = playbackSpeed,
                audioDelayMs = audioDelayMs,
                subtitleDelayMs = subtitleDelayMs,
                dspSettings = dspSettings,
                aspectRatioMode = aspectRatioMode,
            )
            firstFrameRendered = true
        } else if (player != null) {
            engineSetSpeed(playbackSpeed)
            viewModel.sessionManager.audioDelaySink?.setAudioDelayMs(audioDelayMs)
            player.setMediaItem(MediaItem.fromUri(viewModel.sessionManager.resolvePlayableUri(mediaUri, absolutePath, forceContentUri = forceContentUriFallback)), restorePos)
            player.prepare()
            player.playWhenReady = true
        }
    }

    LaunchedEffect(isVlcEngine, vlcSnap) {
        if (!isVlcEngine) return@LaunchedEffect
        isPlaying = vlcSnap.isPlaying
        isBuffering = vlcSnap.isBuffering
        if (vlcSnap.isPlaying) activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val vlcSeekingNow = System.currentTimeMillis() < seekInFlightDeadlineMs && vlcSnap.isBuffering
        if (!isScrubbing && pendingDoubleTapTargetMs == null && !vlcSeekingNow && vlcSnap.positionMs > 0L) {
            currentPosMs = vlcSnap.positionMs
            lastValidPositionMs = vlcSnap.positionMs
        }
        if (vlcSnap.durationMs > 0L) durationMs = vlcSnap.durationMs
        if (vlcSnap.videoWidth > 0 && vlcSnap.videoHeight > 0) {
            videoWidth = vlcSnap.videoWidth
            videoHeight = vlcSnap.videoHeight
            applySmartOrientationIfNeeded(vlcSnap.videoWidth, vlcSnap.videoHeight, safeDurationNow())
        }
        embeddedAudioTracks = vlcSnap.audioTracks.map { t -> EmbeddedTrackOption(0, t.id, t.name, null, t.selected) }
        embeddedSubTracks = vlcSnap.subtitleTracks.map { t -> EmbeddedTrackOption(0, t.id, t.name, null, t.selected) }
        vlcSnap.errorMessage?.let { msg -> hudText = "VLC Engine Error"; hudSubtext = msg }
        if (vlcSnap.ended) {
            persistNow()
            when {
                repeatMode == 1 -> { engineSeekTo(0L); enginePlay() }
                hasNextVideo && prefs.autoPlayNext && onPlayNextVideo != null && !autoPlayDismissed -> autoPlayCountdown = 5
            }
        }
    }

    DisposableEffect(isVlcEngine, lifecycleOwner) {
        if (!isVlcEngine) return@DisposableEffect onDispose {}
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && activity?.isInPictureInPictureMode != true) {
                persistNow()
                viewModel.vlcSessionManager.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            persistNow()
            viewModel.vlcSessionManager.release()
        }
    }

    LaunchedEffect(firstFrameRendered, mediaUri) {
        if (firstFrameRendered) viewModel.loadChaptersAndSubtitles(Uri.parse(mediaUri), absolutePath, savedExtSubUriForPostFrame, subtitleDelayMs, mediaKey = mediaKey)
    }

    DisposableEffect(player) {
        val exo = player ?: return@DisposableEffect onDispose {}
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() { firstFrameRendered = true; isBuffering = false }
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (playing) activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); persistNow() }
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
                    when {
                        repeatMode == 1 -> { exo.seekTo(0L); exo.play() }
                        hasNextVideo && prefs.autoPlayNext && onPlayNextVideo != null && !autoPlayDismissed -> autoPlayCountdown = 5
                    }
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                val isIoError = error.errorCode in 2000..2999
                if (isIoError) {
                    // Retry once with Scoped Storage content:// URI instead of falsely forcing SW decoding
                    if (!forceContentUriFallback && !absolutePath.isNullOrBlank()) {
                        forceContentUriFallback = true
                        val restorePos = lastValidPositionMs.coerceAtLeast(0L)
                        seekInFlightDeadlineMs = System.currentTimeMillis() + 2_000L
                        exo.setMediaItem(MediaItem.fromUri(Uri.parse(mediaUri)), restorePos)
                        exo.prepare()
                        exo.playWhenReady = true
                        hudText = "Retrying via MediaStore…"
                        hudSubtext = "Resumed at ${FormatUtils.formatDuration(restorePos)}"
                    } else {
                        hudText = "File Read Error"
                        hudSubtext = error.errorCodeName
                    }
                    return
                }
                val nextMode = SmartDecoderRouter.nextFallbackMode(decoderMode)
                if (nextMode != null) {
                    switchDecoderPreservingPosition(nextMode, "Switched to ${nextMode.badge}", "Resumed at ${FormatUtils.formatDuration(lastValidPositionMs)}")
                } else {
                    hudText = "Playback Error"
                    hudSubtext = error.errorCodeName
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
                                if (fmt.frameRate > 0f) {
                                    videoFps = fmt.frameRate
                                    // Frame rate logged for Stats for Nerds; TextureView Surface stays exclusively owned by Media3.
                                }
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
            if (event == Lifecycle.Event.ON_STOP && activity?.isInPictureInPictureMode != true && !handingOffToPopup) { persistNow(); exo.pause() }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            val isCurrentSessionPlayer = viewModel.sessionManager.currentPlayer === exo
            if (isCurrentSessionPlayer) {
                persistNow()
            }
            runCatching { exo.removeListener(listener) }
            textureViewRef?.let { runCatching { exo.clearVideoTextureView(it) } }
            if (!handingOffToPopup && isCurrentSessionPlayer) {
                viewModel.clearScrubPreviewCache()
                viewModel.sessionManager.releaseIfNotInPopup()
            }
        }
    }

    LaunchedEffect(player, isVlcEngine, abLoopA, abLoopB, sleepTimerEndMs) {
        var tick = 0
        while (true) {
            if (!isVlcEngine && player != null) {
                val seekingNow = System.currentTimeMillis() < seekInFlightDeadlineMs && (player.playbackState == Player.STATE_BUFFERING || player.playbackState == Player.STATE_IDLE || player.currentPosition == 0L)
                if (!isScrubbing && pendingDoubleTapTargetMs == null && !seekingNow) {
                    val p = player.currentPosition.coerceAtLeast(0L)
                    currentPosMs = p
                    if (p > 0L && player.playbackState == Player.STATE_READY) lastValidPositionMs = p
                    val d = PlayerSeekMath.resolveSafeDuration(player.duration, durationMs.coerceAtLeast(fallbackDurationMs))
                    if (d > 0L) durationMs = d
                    if (repeatMode != 1 && hasNextVideo && prefs.autoPlayNext && onPlayNextVideo != null && !autoPlayDismissed && d > 15_000L) {
                        showUpNextBanner = (d - p) in 1L..5_000L && player.isPlaying
                    } else {
                        showUpNextBanner = false
                    }
                }
            } else if (isVlcEngine) {
                val d = safeDurationNow()
                if (repeatMode != 1 && hasNextVideo && prefs.autoPlayNext && onPlayNextVideo != null && !autoPlayDismissed && d > 15_000L) {
                    showUpNextBanner = (d - currentPosMs) in 1L..5_000L && vlcSnap.isPlaying
                } else {
                    showUpNextBanner = false
                }
            }
            if (abLoopA >= 0L && abLoopB > abLoopA && currentPosMs >= abLoopB) engineSeekTo(abLoopA)
            if (sleepTimerEndMs > 0L) {
                val remMs = sleepTimerEndMs - System.currentTimeMillis()
                when {
                    remMs <= 0L -> {
                        enginePause()
                        player?.volume = 1f
                        if (isVlcEngine) viewModel.vlcSessionManager.setVolumePercent(dspSettings.boostPercent)
                        sleepTimerEndMs = 0L
                        hudText = "Sleep Timer Finished"
                    }
                    remMs <= 5_000L -> {
                        val fade = (remMs / 5_000f).coerceIn(0f, 1f)
                        player?.volume = fade
                        if (isVlcEngine) viewModel.vlcSessionManager.setVolumePercent((fade * 100f).toInt())
                    }
                }
            }
            if (++tick % 12 == 0 && engineIsPlayingNow()) persistNow()
            delay(250L)
        }
    }

    LaunchedEffect(autoPlayCountdown) { if (autoPlayCountdown > 0) { delay(1_000L); autoPlayCountdown -= 1 } else if (autoPlayCountdown == 0) { autoPlayCountdown = -1; onPlayNextVideo?.invoke() } }
    LaunchedEffect(controlsVisible, isPlaying, isScrubbing, activeSheet) { if (controlsVisible && isPlaying && !isScrubbing && activeSheet == ActivePlayerSheet.NONE) { delay(3_200L); controlsVisible = false } }
    LaunchedEffect(hudText) { if (hudText != null) { delay(1_250L); hudText = null; hudSubtext = null } }
    LaunchedEffect(liquidLevelHud) { if (liquidLevelHud != null) { delay(1_150L); liquidLevelHud = null } }
    LaunchedEffect(doubleTapBadge) { if (doubleTapBadge != null) { delay(900L); doubleTapBadge = null } }
    LaunchedEffect(askResumePromptMs) { if (askResumePromptMs != null) { delay(7_000L); askResumePromptMs = null } }

    val activePrimaryExtCue = remember(primaryExtSub, currentPosMs) { primaryExtSub?.cues?.firstOrNull { currentPosMs in it.startMs..it.endMs }?.text }
    val activeSecondaryExtCue = remember(secondaryExtSub, currentPosMs) { secondaryExtSub?.cues?.firstOrNull { currentPosMs in it.startMs..it.endMs }?.text }

    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    var virtualVolume200 by remember {
        val maxV = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        mutableFloatStateOf((audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxV) * 100f)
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
                        if (isVlcEngine) viewModel.vlcSessionManager.setVolumePercent(100)
                        else viewModel.sessionManager.rustAudioProcessor?.updateSettings(flat)
                    }
                } else if (virtualVolume200 < 100f) {
                    virtualVolume200 = 100f
                }
            }
        }
        runCatching {
            ContextCompat.registerReceiver(context, volReceiver, IntentFilter("android.media.VOLUME_CHANGED_ACTION"), ContextCompat.RECEIVER_EXPORTED)
        }
        onDispose { runCatching { context.unregisterReceiver(volReceiver) } }
    }

    fun applyDspUpdate(updated: DspSettings, preset: com.pranavplayer.core.nativebridge.EqPreset) {
        dspSettings = updated
        eqPreset = preset
        // Instant lock-free Rust DSP update — NEVER rebuilds ExoPlayer or resets position!
        if (isVlcEngine) viewModel.vlcSessionManager.applyDspEqualizer(updated) else viewModel.sessionManager.rustAudioProcessor?.updateSettings(updated)
        viewModel.saveDspSettings(preset, updated.eqBandsDb, updated.bassBoostDb, updated.nightMode, updated.downmixMode)
    }

    fun applyAudioDelayUpdate(ms: Long) {
        audioDelayMs = ms
        if (!isBtConnected) perVideoBaseAudioDelayMs = ms
        // Instant atomic delay update — NEVER rebuilds ExoPlayer or resets position!
        if (isVlcEngine) viewModel.vlcSessionManager.setAudioDelayMs(ms) else viewModel.sessionManager.audioDelaySink?.setAudioDelayMs(ms)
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
                if (isVlcEngine) viewModel.vlcSessionManager.setVolumePercent(100) else viewModel.sessionManager.rustAudioProcessor?.updateSettings(flat)
            }
            hudAccentColor = Color.White
        } else {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, maxSys, 0)
            val updated = dspSettings.copy(boostPercent = clamped.toInt().coerceIn(100, 200))
            dspSettings = updated
            // Instant lock-free 101–200% Rust boost — NEVER rebuilds ExoPlayer!
            if (isVlcEngine) viewModel.vlcSessionManager.applyDspEqualizer(updated) else viewModel.sessionManager.rustAudioProcessor?.updateSettings(updated)
            hudAccentColor = Color(0xFFFF7A00)
        }
        val pct = clamped.toInt()
        if (pct == 100) PranavHaptics.tick(hostView)
        liquidLevelHud = LevelHudState(isVolume = true, percent = pct)
    }

    fun performSafeStepSeek(deltaMs: Long, showArc: Boolean = false, isRight: Boolean = deltaMs > 0L) {
        val isFirstTap = pendingDoubleTapTargetMs == null
        val target = PlayerSeekMath.computeStepSeekTargetMs(
            pendingDoubleTapTargetMs,
            enginePositionNow(),
            deltaMs,
            safeDurationNow(),
        )
        pendingDoubleTapTargetMs = target
        currentPosMs = target
        lastValidPositionMs = target
        doubleTapCommitJob?.cancel()
        if (isFirstTap) {
            // Zero-latency MX Player/VLC feel: seek immediately on first tap inside 30s/60s RAM window!
            engineSeekTo(target, exactOnce = true)
            doubleTapCommitJob = scope.launch {
                delay(240L)
                pendingDoubleTapTargetMs = null
            }
        } else {
            // Rapid double/triple tap (+20s, +30s): short 110ms coalesce then commit cleanly
            doubleTapCommitJob = scope.launch {
                delay(110L)
                engineSeekTo(target, exactOnce = true)
                pendingDoubleTapTargetMs = null
            }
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
        if (isVlcEngine) {
            hudText = "Switch to Media3 Engine for Pop-Up"
            hudSubtext = "Tap VLC C++ pill to switch"
            return
        }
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
        val liveBmp = if (!isVlcEngine) textureViewRef?.bitmap else null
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

    val showSkipIntro = (isSeriesEpisode || !showName.isNullOrBlank()) && !skipIntroDismissed && currentPosMs in 5_000L..240_000L && durationMs > 300_000L
    val isZoomedOrPanned = !isVlcEngine && (abs(zoomScale - 1.0f) >= 0.05f || abs(panOffset.x) > 4f || abs(panOffset.y) > 4f)
    val qualitySubTag = remember(videoWidth, videoHeight, decoderMode, activeEngine) {
        listOfNotNull(FormatUtils.deriveResolutionBadge(videoWidth, videoHeight, null), activeEngine.badge, decoderMode.badge).joinToString(" · ")
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black).clipToBounds()) {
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
        if (isVlcEngine) {
            // Render LibVLC VLCVideoLayout directly full-screen (SurfaceView must NOT sit inside graphicsLayer)
            key(mediaUri, activeEngine) {
                AndroidView(
                    factory = { ctx ->
                        VLCVideoLayout(ctx).also { layout ->
                            viewModel.vlcSessionManager.attachVideoLayout(layout)
                        }
                    },
                    update = { layout ->
                        viewModel.vlcSessionManager.attachVideoLayout(layout)
                        viewModel.vlcSessionManager.applyAspectRatio(aspectRatioMode)
                    },
                    onRelease = { layout ->
                        viewModel.vlcSessionManager.detachVideoLayout(layout)
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        } else {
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
        }

        AndroidView(
            factory = { ctx -> SubtitleView(ctx).also { subtitleViewRef = it } },
            update = { sv ->
                sv.setFractionalTextSize(prefs.subtitleAppearance.fontSizeSp / 320f)
                sv.setBottomPaddingFraction(prefs.subtitleAppearance.bottomMarginPercent / 100f)
                sv.setApplyEmbeddedStyles(!prefs.subtitleAppearance.overrideAssStyles)
            },
            modifier = Modifier.fillMaxSize(),
        )
        if (!activeSecondaryExtCue.isNullOrBlank()) {
            SubtitleTextPill(activeSecondaryExtCue, prefs.subtitleAppearance, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 56.dp, start = 24.dp, end = 24.dp))
        }
        if (!activePrimaryExtCue.isNullOrBlank()) {
            SubtitleTextPill(activePrimaryExtCue, prefs.subtitleAppearance, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = (prefs.subtitleAppearance.bottomMarginPercent * 3.5f).dp, start = 24.dp, end = 24.dp))
        }
        if (ultraDimAlpha > 0.01f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = ultraDimAlpha)))

        val edgeMarginPx = with(density) { 24.dp.toPx() }
        val touchSlopPx = with(density) { 10.dp.toPx() }
        var lastTapTimeMs by remember { mutableLongStateOf(0L) }
        var lastTapX by remember { mutableFloatStateOf(0f) }
        var pendingSingleTapJob by remember { mutableStateOf<Job?>(null) }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(player, isVlcEngine, isLocked, prefs.gestureSensitivity, prefs.doubleTapSeekSeconds, prefs.longPressSpeed, baseSize, viewW, viewH, fillDetentScale) {
                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        val downPos = firstDown.position
                        val downTime = System.currentTimeMillis()
                        var state = UnifiedGestureState.IDLE
                        var totalDragX = 0f
                        var totalDragY = 0f
                        var seekStartPos = enginePositionNow()
                        var seekAccumMs = 0L

                        val longPressJob = if (!isLocked) {
                            scope.launch {
                                delay(420L)
                                if (state == UnifiedGestureState.IDLE) {
                                    state = UnifiedGestureState.LONG_PRESS
                                    isLongPressBoostActive = true
                                    engineSetSpeed(prefs.longPressSpeed)
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                            }
                        } else null

                        try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressedPointers = event.changes.filter { it.pressed }
                            val pressedCount = pressedPointers.size

                            if (pressedCount == 0) {
                                longPressJob?.cancel()
                                when (state) {
                                    UnifiedGestureState.LONG_PRESS -> { isLongPressBoostActive = false; engineSetSpeed(playbackSpeed) }
                                    UnifiedGestureState.SEEK -> {
                                        val safeDur = safeDurationNow()
                                        if (safeDur > 0L) {
                                            val finalPos = (seekStartPos + seekAccumMs).coerceIn(0L, safeDur)
                                            engineSeekTo(finalPos)
                                        }
                                        isScrubbing = false; viewModel.clearSeekPreview()
                                    }
                                    UnifiedGestureState.ZOOM_PAN -> {
                                        if (abs(zoomScale - 1.0f) < 0.05f) {
                                            zoomScale = 1.0f
                                            panOffset = PanOffset2D()
                                        }
                                        zoomPillHideJob?.cancel()
                                        zoomPillHideJob = scope.launch { delay(1_000L); zoomPillVisible = false }
                                    }
                                    UnifiedGestureState.IDLE -> {
                                        if (System.currentTimeMillis() - downTime < 280L) {
                                            val now = System.currentTimeMillis()
                                            val isDoubleTap = !isLocked && (now - lastTapTimeMs) < 280L && abs(downPos.x - lastTapX) < size.width * 0.35f
                                            if (isDoubleTap) {
                                                pendingSingleTapJob?.cancel(); lastTapTimeMs = 0L
                                                val isRight = downPos.x > size.width / 2f
                                                performSafeStepSeek((if (isRight) prefs.doubleTapSeekSeconds else -prefs.doubleTapSeekSeconds) * 1000L, showArc = true, isRight = isRight)
                                            } else {
                                                lastTapTimeMs = now; lastTapX = downPos.x
                                                pendingSingleTapJob?.cancel()
                                                pendingSingleTapJob = scope.launch {
                                                    delay(if (isLocked) 0L else 240L)
                                                    if (activeSheet != ActivePlayerSheet.NONE) activeSheet = ActivePlayerSheet.NONE
                                                    else controlsVisible = !controlsVisible
                                                }
                                            }
                                        }
                                    }
                                    else -> Unit
                                }
                                break
                            }

                            if (isLocked) continue

                            if (pressedCount >= 2) {
                                longPressJob?.cancel()
                                if (state == UnifiedGestureState.LONG_PRESS || isLongPressBoostActive) {
                                    isLongPressBoostActive = false
                                    engineSetSpeed(playbackSpeed)
                                }
                                if (isVlcEngine) {
                                    hudText = "Use Aspect Ratio in VLC C++"
                                    hudSubtext = "Switch to Media3 for 400% Pinch Zoom"
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                    continue
                                }
                                if (state != UnifiedGestureState.ZOOM_PAN) {
                                    if (state == UnifiedGestureState.SEEK) { isScrubbing = false; viewModel.clearSeekPreview() }
                                    liquidLevelHud = null
                                    state = UnifiedGestureState.ZOOM_PAN
                                }
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                val centroid = event.calculateCentroid(useCurrent = true)
                                if (zoomChange != 1f || panChange != Offset.Zero) {
                                    val prevZoom = zoomScale
                                    val zpResult = VideoZoomEngine.applyPinchZoomAroundCentroid(
                                        prevZoom, panOffset, zoomChange, panChange.x, panChange.y,
                                        centroid.x, centroid.y, baseSize.widthPx, baseSize.heightPx, viewW, viewH,
                                    )
                                    val nextZoom = zpResult.zoom
                                    val nextPan = zpResult.pan
                                    val crossed100 = (prevZoom < 1.0f && nextZoom >= 1.0f) || (prevZoom > 1.0f && nextZoom <= 1.0f)
                                    val crossedFill = fillDetentScale > 1.05f && ((prevZoom < fillDetentScale && nextZoom >= fillDetentScale) || (prevZoom > fillDetentScale && nextZoom <= fillDetentScale))
                                    if (crossed100 || crossedFill) PranavHaptics.tick(hostView)
                                    zoomScale = nextZoom; panOffset = nextPan
                                    zoomPillHideJob?.cancel(); zoomPillVisible = true
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                }
                                continue
                            }

                            if (state == UnifiedGestureState.ZOOM_PAN) { event.changes.forEach { if (it.positionChanged()) it.consume() }; continue }
                            if (state == UnifiedGestureState.LONG_PRESS) continue

                            val change = pressedPointers.first()
                            val dx = change.position.x - change.previousPosition.x
                            val dy = change.position.y - change.previousPosition.y
                            totalDragX += dx; totalDragY += dy

                            if (state == UnifiedGestureState.IDLE) {
                                if (downPos.x < edgeMarginPx || downPos.x > (viewW - edgeMarginPx) || downPos.y < edgeMarginPx || downPos.y > (viewH - edgeMarginPx)) continue
                                if (abs(totalDragX) > touchSlopPx || abs(totalDragY) > touchSlopPx) {
                                    longPressJob?.cancel()
                                    val xFrac = downPos.x / viewW
                                    state = when {
                                        zoomScale > 1.05f && xFrac in 0.22f..0.78f -> UnifiedGestureState.ZOOM_PAN
                                        abs(totalDragX) > abs(totalDragY) * 1.15f && zoomScale <= 1.05f -> UnifiedGestureState.SEEK
                                        xFrac < 0.30f -> UnifiedGestureState.BRIGHTNESS
                                        xFrac > 0.70f -> UnifiedGestureState.VOLUME
                                        zoomScale <= 1.05f -> UnifiedGestureState.SEEK
                                        else -> UnifiedGestureState.ZOOM_PAN
                                    }
                                    if (state == UnifiedGestureState.SEEK) {
                                        seekStartPos = enginePositionNow(); seekAccumMs = 0L
                                    }
                                }
                            }

                            val sens = prefs.gestureSensitivity
                            when (state) {
                                UnifiedGestureState.BRIGHTNESS -> {
                                    change.consume()
                                    activity?.window?.let { w ->
                                        val lp = w.attributes
                                        val cur = if (lp.screenBrightness < 0f) readSystemBrightnessFraction(context) else lp.screenBrightness
                                        val next = (cur - (dy / viewH) * 1.4f * sens).coerceIn(0.01f, 1.0f)
                                        lp.screenBrightness = next; w.attributes = lp
                                        liquidLevelHud = LevelHudState(isVolume = false, percent = (next * 100).toInt())
                                    }
                                }
                                UnifiedGestureState.VOLUME -> { change.consume(); applyVolume200(virtualVolume200 - (dy / viewH) * 220f * sens) }
                                UnifiedGestureState.SEEK -> {
                                    change.consume()
                                    val safeDur = safeDurationNow()
                                    if (safeDur > 0L) {
                                        isScrubbing = true
                                        seekAccumMs += ((dx / viewW) * 120_000f * sens).toLong()
                                        val target = (seekStartPos + seekAccumMs).coerceIn(0L, safeDur)
                                        scrubTargetMs = target; scrubDeltaMs = target - seekStartPos; currentPosMs = target
                                        viewModel.requestSeekPreview(Uri.parse(mediaUri), target)
                                    }
                                }
                                UnifiedGestureState.ZOOM_PAN -> {
                                    change.consume()
                                    panOffset = VideoZoomEngine.clampPanOffset(panOffset.x + dx, panOffset.y + dy, baseSize.widthPx, baseSize.heightPx, zoomScale, viewW, viewH)
                                }
                                else -> Unit
                            }
                        }
                        } finally {
                            longPressJob?.cancel()
                            if (isLongPressBoostActive) {
                                isLongPressBoostActive = false
                                engineSetSpeed(playbackSpeed)
                            }
                        }
                    }
                },
        )

        if (isBuffering) CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, modifier = Modifier.align(Alignment.Center))

        if (isScrubbing) {
            val chName = chapters.lastOrNull { it.startMs <= scrubTargetMs }?.title
            Surface(modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 132.dp), shape = RoundedCornerShape(14.dp), color = Color.Black.copy(alpha = 0.88f), border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder)) {
                Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.width(172.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)).background(Color(0xFF14161B)), contentAlignment = Alignment.Center) {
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
            Surface(shape = RoundedCornerShape(14.dp), color = Color.Black.copy(alpha = 0.80f), border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))) {
                Text("${(zoomScale * 100f).toInt()}%", style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp))
            }
        }

        askResumePromptMs?.let { savedTarget ->
            Surface(modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 64.dp), shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f), border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder)) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Resume from ${FormatUtils.formatDuration(savedTarget)}?", style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { engineSeekTo(savedTarget); askResumePromptMs = null }) { Text("Resume") }
                    TextButton(onClick = { askResumePromptMs = null }) { Text("Start Over") }
                }
            }
        }

        AnimatedVisibility(visible = showSkipIntro && !isLocked && !isScrubbing && !isInPipMode, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().displayCutoutPadding().padding(end = 20.dp, bottom = if (controlsVisible) 134.dp else 28.dp)) {
            Surface(onClick = { performSafeStepSeek(prefs.skipIntroSeconds * 1000L); skipIntroDismissed = true; hudText = "Skipped Intro (+${prefs.skipIntroSeconds}s)" }, shape = RoundedCornerShape(14.dp), color = Color.Black.copy(alpha = 0.82f), border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f))) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.FastForward, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text("Skip Intro (+${prefs.skipIntroSeconds}s)", style = MaterialTheme.typography.labelLarge, color = Color.White)
                }
            }
        }

        if (!isInPipMode && repeatMode != 1 && (autoPlayCountdown >= 0 || showUpNextBanner) && hasNextVideo && onPlayNextVideo != null) {
            Surface(modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().displayCutoutPadding().padding(end = 20.dp, bottom = if (controlsVisible) 134.dp else 28.dp), shape = RoundedCornerShape(16.dp), color = Color(0xE6111318), border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f))) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (autoPlayCountdown >= 0) "Next: ${nextEpisodeLabel ?: "Episode"} (${autoPlayCountdown}s)" else "Up Next: ${nextEpisodeLabel ?: "Episode"}", style = MaterialTheme.typography.labelLarge, color = Color.White)
                    TextButton(onClick = { autoPlayCountdown = -1; showUpNextBanner = false; autoPlayDismissed = true }) { Text("Cancel") }
                    Button(onClick = { autoPlayCountdown = -1; onPlayNextVideo() }, shape = RoundedCornerShape(10.dp)) { Text("Play") }
                }
            }
        }

        FastForwardDropPill(isLongPressBoostActive, prefs.longPressSpeed, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 18.dp))
        liquidLevelHud?.let { hud -> LiquidLevelCapsule(hud.isVolume, hud.percent, Modifier.align(if (hud.isVolume) Alignment.CenterEnd else Alignment.CenterStart).displayCutoutPadding().padding(horizontal = 24.dp)) }
        hudText?.let { text ->
            Surface(modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 68.dp), shape = RoundedCornerShape(14.dp), color = Color.Black.copy(alpha = 0.80f), border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))) {
                Column(Modifier.padding(horizontal = 18.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text, style = MaterialTheme.typography.titleMedium, color = hudAccentColor)
                    hudSubtext?.let { Text(it, style = TabularLabelSmall, color = Color.White.copy(alpha = 0.78f)) }
                }
            }
        }
        doubleTapBadge?.let { badge -> DoubleTapArcRipple(badge.isRight, badge.seconds, Modifier.align(if (badge.isRight) Alignment.CenterEnd else Alignment.CenterStart)) }

        if (statsVisible && !isInPipMode) {
            Surface(modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().displayCutoutPadding().padding(top = 60.dp, start = 20.dp), shape = RoundedCornerShape(12.dp), color = Color.Black.copy(alpha = 0.80f)) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Stats for Nerds · Pranav v8.0 · ${activeEngine.badge}", style = TabularLabelSmall, color = MaterialTheme.colorScheme.primary)
                    Text("Engine: ${activeEngine.label} · Decoder: ${decoderMode.badge}", style = TabularLabelSmall, color = Color.White, fontFamily = FontFamily.Monospace)
                    Text("Video: ${videoWidth}×${videoHeight} @ ${"%.2f".format(videoFps)} fps · $videoCodecName", style = TabularLabelSmall, color = Color.White, fontFamily = FontFamily.Monospace)
                    Text(if (isVlcEngine) "Native C++ libVLC 3.7.6 · Vol ${dspSettings.boostPercent}% · Zoom ${(zoomScale * 100).toInt()}%" else "RAM 30s/60s · ${if (prefs.exactFrameSeek) "Exact" else "PREVIOUS_SYNC"} · Sharp ${(colorFilters.sharpness * 100).toInt()}% · Clarity ${(colorFilters.clarity * 100).toInt()}%", style = TabularLabelSmall, color = Color.White, fontFamily = FontFamily.Monospace)
                }
            }
        }

        AnimatedVisibility(visible = controlsVisible && !isInPipMode, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
            if (isLocked) {
                Box(Modifier.fillMaxSize()) {
                    Surface(modifier = Modifier.align(Alignment.CenterStart).displayCutoutPadding().padding(20.dp).clickable { isLocked = false }, shape = CircleShape, color = Color.Black.copy(alpha = 0.72f), border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f))) {
                        Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.LockOpen, "Unlock", tint = Color.White, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Unlock", style = MaterialTheme.typography.labelLarge, color = Color.White)
                        }
                    }
                }
            } else {
                val hSafePad = if (isLandscape) 20.dp else 12.dp
                Box(Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter).background(Brush.verticalGradient(listOf(Color(0xB3000000), Color.Transparent))).statusBarsPadding().displayCutoutPadding().padding(horizontal = hSafePad, vertical = 6.dp).height(56.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = { persistNow(); onBack() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White) }
                        Column(modifier = Modifier.weight(1f).padding(horizontal = 6.dp)) {
                            Text(mediaTitle, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (isLandscape && qualitySubTag.isNotBlank()) Text(qualitySubTag, style = TabularLabelSmall, color = Color.White.copy(alpha = 0.72f), maxLines = 1)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (!isVlcEngine) {
                                ModernGlassPillButton(
                                    label = if (colorFilters.isActive) "Enhanced" else "Enhance",
                                    icon = Icons.Rounded.AutoFixHigh,
                                    active = colorFilters.isActive,
                                    onClick = { activeSheet = ActivePlayerSheet.COLOR_FILTERS },
                                )
                            }
                            ModernGlassPillButton(
                                label = if (isVlcEngine) "VLC C++" else decoderMode.badge,
                                active = isVlcEngine || decoderMode != DecoderMode.AUTO,
                                onClick = { activeSheet = ActivePlayerSheet.DECODER },
                            )
                            if (isLandscape && !isVaultItem && !isVlcEngine) {
                                ModernGlassIconButton(Icons.Rounded.PictureInPictureAlt, "Pop-Up", ::launchPopupPlayer, size = 38.dp, iconSize = 19.dp)
                            }
                            ModernGlassIconButton(Icons.Rounded.MoreVert, "More", { activeSheet = ActivePlayerSheet.TOOLS }, size = 38.dp, iconSize = 20.dp)
                        }
                    }

                    Row(modifier = Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(if (isLandscape) 44.dp else 28.dp), verticalAlignment = Alignment.CenterVertically) {
                        ModernGlassIconButton(Icons.Rounded.Replay10, "Rewind", { performSafeStepSeek(-prefs.doubleTapSeekSeconds * 1000L) }, size = 52.dp, iconSize = 28.dp)
                        MorphingPlayPauseButton(
                            isPlaying = isPlaying,
                            onClick = ::engineTogglePlayPause,
                            buttonSize = 66.dp,
                            containerColor = Color.Black.copy(alpha = 0.66f),
                            iconColor = Color.White,
                        )
                        ModernGlassIconButton(Icons.Rounded.Forward10, "Forward", { performSafeStepSeek(prefs.doubleTapSeekSeconds * 1000L) }, size = 52.dp, iconSize = 28.dp)
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter).background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xBF000000)))).navigationBarsPadding().displayCutoutPadding().padding(horizontal = hSafePad, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (isZoomedOrPanned) {
                            Surface(
                                onClick = { zoomScale = 1.0f; panOffset = PanOffset2D(); persistNow(); PranavHaptics.confirm(hostView) },
                                shape = RoundedCornerShape(14.dp), color = Color.Black.copy(alpha = 0.72f), border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
                                modifier = Modifier.padding(bottom = 4.dp),
                            ) {
                                Text("Reset 100% (${(zoomScale * 100).toInt()}%)", style = TabularLabelSmall, color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp))
                            }
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(FormatUtils.formatDuration(currentPosMs), style = TabularLabelSmall, color = Color.White)
                            GlowingVideoSeekbar(
                                positionMs = currentPosMs, durationMs = safeDurationNow(), chapters = chapters,
                                onScrubStart = { target ->
                                    barScrubStartPos = enginePositionNow()
                                    isScrubbing = true; currentPosMs = target; scrubTargetMs = target; scrubDeltaMs = target - barScrubStartPos
                                    viewModel.requestSeekPreview(Uri.parse(mediaUri), target)
                                },
                                onScrubMove = { target -> currentPosMs = target; scrubTargetMs = target; scrubDeltaMs = target - barScrubStartPos; viewModel.requestSeekPreview(Uri.parse(mediaUri), target) },
                                onScrubEnd = { target ->
                                    val safeDur = safeDurationNow()
                                    if (safeDur > 0L) engineSeekTo(target.coerceIn(0L, safeDur))
                                    isScrubbing = false; viewModel.clearSeekPreview()
                                },
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = if (showRemainingTime) "-${FormatUtils.formatDuration((safeDurationNow() - currentPosMs).coerceAtLeast(0L))}" else FormatUtils.formatDuration(safeDurationNow()),
                                style = TabularLabelSmall, color = Color.White.copy(alpha = 0.88f),
                                modifier = Modifier.clickable { showRemainingTime = !showRemainingTime }.padding(vertical = 4.dp),
                            )
                        }
                        if (isLandscape) {
                            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    ModernGlassIconButton(Icons.Rounded.Lock, "Lock", { isLocked = true }, size = 38.dp, iconSize = 18.dp)
                                    ModernGlassPillButton("Audio & Subs", { audioSubSheetInitialTab = 0; activeSheet = ActivePlayerSheet.AUDIO_AND_SUBS }, icon = Icons.Rounded.Subtitles)
                                    ModernGlassPillButton("${formatPlaybackSpeed(playbackSpeed)}×", { activeSheet = ActivePlayerSheet.SPEED }, active = abs(playbackSpeed - 1f) > 0.02f)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    ModernGlassPillButton(
                                        label = aspectRatioMode.label,
                                        icon = Icons.Rounded.AspectRatio,
                                        onClick = {
                                            val modes = AspectRatioMode.entries
                                            aspectRatioMode = modes[(modes.indexOf(aspectRatioMode) + 1) % modes.size]
                                            zoomScale = 1.0f; panOffset = PanOffset2D(); hudText = aspectRatioMode.label
                                        },
                                    )
                                    ModernGlassIconButton(Icons.Rounded.ScreenRotation, "Rotate", ::toggleScreenOrientation, size = 38.dp, iconSize = 19.dp)
                                    if (hasNextVideo && onPlayNextVideo != null) {
                                        ModernGlassPillButton("Next Ep", onPlayNextVideo, icon = Icons.Rounded.SkipNext, active = true)
                                    }
                                }
                            }
                        } else {
                            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                                ModernGlassIconButton(Icons.Rounded.Lock, "Lock", { isLocked = true }, size = 40.dp, iconSize = 19.dp)
                                ModernGlassIconButton(Icons.Rounded.Subtitles, "Audio & Subs", { audioSubSheetInitialTab = 0; activeSheet = ActivePlayerSheet.AUDIO_AND_SUBS }, size = 40.dp, iconSize = 19.dp)
                                ModernGlassPillButton("${formatPlaybackSpeed(playbackSpeed)}×", { activeSheet = ActivePlayerSheet.SPEED }, active = abs(playbackSpeed - 1f) > 0.02f)
                                ModernGlassIconButton(Icons.Rounded.AspectRatio, "Aspect", {
                                    val modes = AspectRatioMode.entries
                                    aspectRatioMode = modes[(modes.indexOf(aspectRatioMode) + 1) % modes.size]
                                    zoomScale = 1.0f; panOffset = PanOffset2D(); hudText = aspectRatioMode.label
                                }, size = 40.dp, iconSize = 19.dp)
                                ModernGlassIconButton(Icons.Rounded.ScreenRotation, "Rotate", ::toggleScreenOrientation, active = true, size = 40.dp, iconSize = 19.dp)
                            }
                        }
                    }
                }
            }
        }

        if (activeSheet != ActivePlayerSheet.NONE) {
            Box(Modifier.fillMaxSize().displayCutoutPadding(), contentAlignment = if (isLandscape) Alignment.CenterEnd else Alignment.BottomCenter) {
                when (activeSheet) {
                    ActivePlayerSheet.DECODER -> AdaptivePlayerSheet(isLandscape, "Playback Engine & Decoder", { activeSheet = ActivePlayerSheet.NONE }) {
                        Text("Video Engine (Live Switch)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        VideoPlaybackEngine.entries.forEach { eng ->
                            val selected = activeEngine == eng
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable {
                                    switchVideoEngine(eng, persistPreference = false)
                                    activeSheet = ActivePlayerSheet.NONE
                                }.padding(vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(eng.label, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                                    Text(eng.description, style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (selected) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                        HorizontalDivider(color = LocalPranavColors.current.hairlineBorder)
                        Text("Decoder Mode", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        DecoderMode.entries.forEach { mode ->
                            Row(Modifier.fillMaxWidth().clickable { if (mode != decoderMode) switchDecoderPreservingPosition(mode, "Decoder: ${mode.badge}", mode.label); activeSheet = ActivePlayerSheet.NONE }.padding(vertical = 9.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${mode.badge} · ${mode.label}", color = if (decoderMode == mode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                                if (decoderMode == mode) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    ActivePlayerSheet.AUDIO_AND_SUBS -> AdaptivePlayerSheet(isLandscape, "Audio & Subtitles", { activeSheet = ActivePlayerSheet.NONE }) {
                        AudioAndSubtitlesSheetContent(
                            initialTab = audioSubSheetInitialTab, audioTracks = embeddedAudioTracks, embeddedSubTracks = embeddedSubTracks,
                            primaryExternal = primaryExtSub, secondaryExternal = secondaryExtSub, audioDelayMs = audioDelayMs, subtitleDelayMs = subtitleDelayMs,
                            isBluetoothConnected = isBtConnected, autoBtDelayEnabled = prefs.autoApplyBluetoothDelay, savedBtDelayMs = prefs.bluetoothAudioDelayMs,
                            appearance = prefs.subtitleAppearance,
                            onSelectAudioTrack = { opt ->
                                if (isVlcEngine) {
                                    viewModel.vlcSessionManager.selectAudioTrack(opt.trackIndex)
                                } else {
                                    val exo = player ?: return@AudioAndSubtitlesSheetContent
                                    val group = exo.currentTracks.groups.getOrNull(opt.groupIndex)?.mediaTrackGroup ?: return@AudioAndSubtitlesSheetContent
                                    exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon().setOverrideForType(TrackSelectionOverride(group, opt.trackIndex)).build()
                                    preferredAudioLang = opt.language; viewModel.saveSeriesLanguagePref(showName, audioLang = opt.language, subtitleLang = null)
                                }
                            },
                            onAudioDelayChange = ::applyAudioDelayUpdate,
                            onToggleAutoBtDelay = { enabled -> if (enabled && isBtConnected) applyAudioDelayUpdate(prefs.bluetoothAudioDelayMs) else if (!enabled) applyAudioDelayUpdate(perVideoBaseAudioDelayMs) },
                            onSaveBtPreset = { ms -> viewModel.saveBluetoothDelay(ms); hudText = "Bluetooth Preset Saved (${ms}ms)" },
                            onOpenDspEq = { activeSheet = ActivePlayerSheet.DSP_EQ },
                            onSelectEmbeddedSub = { opt ->
                                if (isVlcEngine) {
                                    viewModel.vlcSessionManager.selectSubtitleTrack(opt?.trackIndex ?: -1)
                                } else {
                                    val exo = player ?: return@AudioAndSubtitlesSheetContent
                                    val b = exo.trackSelectionParameters.buildUpon()
                                    if (opt == null) { b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true); preferredSubLang = null }
                                    else {
                                        val g = exo.currentTracks.groups.getOrNull(opt.groupIndex)?.mediaTrackGroup ?: return@AudioAndSubtitlesSheetContent
                                        b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).setOverrideForType(TrackSelectionOverride(g, opt.trackIndex))
                                        preferredSubLang = opt.language; viewModel.saveSeriesLanguagePref(showName, audioLang = null, subtitleLang = opt.language)
                                    }
                                    exo.trackSelectionParameters = b.build()
                                }
                            },
                            onAutoMatchLocalSubs = { viewModel.autoMatchLocalSubtitles(absolutePath, subtitleDelayMs) { msg -> hudText = msg } },
                            onPickPrimaryExternal = { pickPrimarySub.launch(arrayOf("*/*")) },
                            onPickSecondaryExternal = { pickSecondarySub.launch(arrayOf("*/*")) },
                            onClearExternal = { viewModel.clearExternalSubtitle(it) },
                            onSubtitleDelayChange = { ms -> subtitleDelayMs = ms; if (isVlcEngine) viewModel.vlcSessionManager.setSubtitleDelayMs(ms); viewModel.reapplySubtitleTiming(ms, 0.0, 0.0) },
                            onApplySubtitleFps = { s, d -> viewModel.reapplySubtitleTiming(subtitleDelayMs, s, d); hudText = "Subtitle FPS Converted" },
                            onUpdateAppearance = viewModel::saveSubtitleAppearance,
                        )
                    }
                    ActivePlayerSheet.DSP_EQ -> AdaptivePlayerSheet(isLandscape, "Equalizer & Night Mode", { activeSheet = ActivePlayerSheet.NONE }) { DspEqSheetContent(dspSettings, eqPreset, ::applyDspUpdate) }
                    ActivePlayerSheet.SPEED -> AdaptivePlayerSheet(isLandscape, "Playback Speed", { activeSheet = ActivePlayerSheet.NONE }) {
                        Text("Speed: %.2f×".format(playbackSpeed), style = MaterialTheme.typography.titleMedium)
                        Slider(value = playbackSpeed, onValueChange = { playbackSpeed = (it * 20).toInt() / 20f; engineSetSpeed(playbackSpeed) }, valueRange = 0.25f..4.0f)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f).forEach { sp -> FilterChip(selected = abs(playbackSpeed - sp) < 0.02f, onClick = { playbackSpeed = sp; engineSetSpeed(sp) }, label = { Text("${sp}×") }) }
                        }
                    }
                    ActivePlayerSheet.TOOLS -> AdaptivePlayerSheet(isLandscape, "Player Tools", { activeSheet = ActivePlayerSheet.NONE }) {
                        ProToolsSheetContent(
                            abLoopA.takeIf { it >= 0L }, abLoopB.takeIf { it >= 0L }, repeatMode, ultraDimAlpha, mirrorFlip, videoRotationDeg, statsVisible,
                            { abLoopA = enginePositionNow() }, { abLoopB = enginePositionNow() }, { abLoopA = -1L; abLoopB = -1L },
                            { repeatMode = (repeatMode + 1) % 3 }, { enginePause(); val frameMs = if (videoFps > 1f) (1000f / videoFps).toLong().coerceIn(16L, 67L) else 33L; engineSeekTo(enginePositionNow() + frameMs, exactOnce = true) },
                            { activeSheet = ActivePlayerSheet.NONE; captureTextureFrame(false) }, { activeSheet = ActivePlayerSheet.NONE; captureTextureFrame(true) },
                            { videoRotationDeg = (videoRotationDeg + 90) % 360 }, { mirrorFlip = !mirrorFlip }, { ultraDimAlpha = it },
                            { statsVisible = !statsVisible }, { activeSheet = ActivePlayerSheet.COLOR_FILTERS },
                            { activeSheet = ActivePlayerSheet.CHAPTERS_BOOKMARKS }, { activeSheet = ActivePlayerSheet.SLEEP_TIMER },
                            { val pos = enginePositionNow(); enginePause(); onPlayAsBackgroundAudio(mediaUri, mediaTitle, pos) },
                        )
                    }
                    ActivePlayerSheet.COLOR_FILTERS -> AdaptivePlayerSheet(isLandscape, "Sharpness, Clarity & Picture", { activeSheet = ActivePlayerSheet.NONE }) {
                        if (isVlcEngine) {
                            Text("GPU Sharpness & Clarity runs on the Media3 + Rust engine.", style = MaterialTheme.typography.bodyMedium)
                            Button(onClick = { switchVideoEngine(VideoPlaybackEngine.MEDIA3_RUST); activeSheet = ActivePlayerSheet.COLOR_FILTERS }, shape = RoundedCornerShape(12.dp)) {
                                Text("Switch to Media3 + Rust Engine")
                            }
                        } else {
                            ColorFiltersSheetContent(colorFilters) { colorFilters = it }
                        }
                    }
                    ActivePlayerSheet.CHAPTERS_BOOKMARKS -> AdaptivePlayerSheet(isLandscape, "Chapters & Bookmarks", { activeSheet = ActivePlayerSheet.NONE }) {
                        ChaptersAndBookmarksSheetContent(chapters, bookmarks, currentPosMs, { pos -> engineSeekTo(pos); activeSheet = ActivePlayerSheet.NONE }, { viewModel.addBookmark(mediaKey, it, "Bookmark ${bookmarks.size + 1}") }, viewModel::deleteBookmark)
                    }
                    ActivePlayerSheet.SLEEP_TIMER -> AdaptivePlayerSheet(isLandscape, "Sleep Timer (5s Fade)", { activeSheet = ActivePlayerSheet.NONE }) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0, 15, 30, 45, 60, 90).forEach { m -> FilterChip(selected = false, onClick = { sleepTimerEndMs = if (m == 0) 0L else System.currentTimeMillis() + m * 60_000L; player?.volume = 1f; if (isVlcEngine) viewModel.vlcSessionManager.setVolumePercent(dspSettings.boostPercent); hudText = if (m == 0) "Sleep Timer Off" else "Sleep Timer: ${m}m"; activeSheet = ActivePlayerSheet.NONE }, label = { Text(if (m == 0) "Off" else "$m min") }) }
                        }
                    }
                    ActivePlayerSheet.NONE -> Unit
                }
            }
        }
    }
}

private fun humanLanguageName(code: String?): String {
    if (code.isNullOrBlank() || code.equals("und", ignoreCase = true)) return "Original"
    val locale = Locale.forLanguageTag(code)
    return locale.getDisplayLanguage(Locale.ENGLISH).replaceFirstChar { it.uppercase() }.ifBlank { code.uppercase() }
}

@Composable
private fun SubtitleTextPill(text: String, appearance: SubtitleAppearance, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = RoundedCornerShape(8.dp), color = Color.Black.copy(alpha = appearance.backgroundAlpha)) {
        Text(
            text = text,
            style = TextStyle(
                color = Color(appearance.textColorArgb), fontSize = appearance.fontSizeSp.sp,
                fontWeight = if (appearance.bold) FontWeight.Bold else FontWeight.Medium,
                fontStyle = if (appearance.italic) FontStyle.Italic else FontStyle.Normal,
                shadow = Shadow(color = Color.Black, offset = Offset(1.5f, 1.5f), blurRadius = 3f),
            ),
            textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

private const val PIP_ACTION_TOGGLE_PLAY = "com.pranavplayer.pip.TOGGLE_PLAY"
private const val PIP_ACTION_NEXT = "com.pranavplayer.pip.NEXT"

internal fun formatPlaybackSpeed(speed: Float): String =
    "%.2f".format(Locale.US, speed).trimEnd('0').trimEnd('.')

internal fun computePipAspectRatio(width: Int, height: Int): Rational {
    val safeW = width.coerceAtLeast(1)
    val safeH = height.coerceAtLeast(1)
    val r = (safeW.toFloat() / safeH.toFloat()).coerceIn(0.42f, 2.38f)
    return Rational((r * 10_000f).toInt(), 10_000)
}

private fun readSystemBrightnessFraction(context: Context): Float = runCatching {
    val raw = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
    (raw.toFloat() / 255f).coerceIn(0.05f, 1.0f)
}.getOrDefault(0.5f)

private fun buildPipParams(activity: Activity, width: Int, height: Int, isPlaying: Boolean, hasNext: Boolean): PictureInPictureParams {
    val ratio = computePipAspectRatio(width, height)
    val actions = buildList {
        val togglePi = PendingIntent.getBroadcast(
            activity,
            101,
            Intent(PIP_ACTION_TOGGLE_PLAY).setPackage(activity.packageName),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        add(
            RemoteAction(
                Icon.createWithResource(activity, if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play),
                if (isPlaying) "Pause" else "Play",
                if (isPlaying) "Pause playback" else "Resume playback",
                togglePi,
            )
        )
        if (hasNext) {
            val nextPi = PendingIntent.getBroadcast(
                activity,
                102,
                Intent(PIP_ACTION_NEXT).setPackage(activity.packageName),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            add(
                RemoteAction(
                    Icon.createWithResource(activity, android.R.drawable.ic_media_next),
                    "Next",
                    "Next video",
                    nextPi,
                )
            )
        }
    }
    return PictureInPictureParams.Builder()
        .setAspectRatio(ratio)
        .setActions(actions)
        .build()
}

private fun enterPipMode(activity: Activity?, width: Int, height: Int, isPlaying: Boolean, hasNext: Boolean) {
    if (activity == null) return
    runCatching { activity.enterPictureInPictureMode(buildPipParams(activity, width, height, isPlaying, hasNext)) }
}

private fun updatePipParams(activity: Activity?, width: Int, height: Int, isPlaying: Boolean, hasNext: Boolean) {
    if (activity == null) return
    runCatching { activity.setPictureInPictureParams(buildPipParams(activity, width, height, isPlaying, hasNext)) }
}

private fun saveScreenshotBitmap(context: Context, bitmap: Bitmap, title: String): Boolean = runCatching {
    val safeName = "Pranav_${title.replace(Regex("[^A-Za-z0-9]"), "_").take(24)}_${System.currentTimeMillis()}.png"
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, safeName)
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/PranavPlayer")
    }
    val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
    context.contentResolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } ?: false
}.getOrDefault(false)
