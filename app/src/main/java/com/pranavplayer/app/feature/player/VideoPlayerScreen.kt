package com.pranavplayer.app.feature.player

import android.app.Activity
import android.app.PictureInPictureParams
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
import androidx.core.content.ContextCompat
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
import com.pranavplayer.app.core.media.ActiveVideoSessionMeta
import com.pranavplayer.app.core.media.FormatUtils
import com.pranavplayer.app.core.media.PopupVideoService
import com.pranavplayer.app.core.media.SmartDecoderRouter
import com.pranavplayer.app.core.ui.components.DoubleTapArcRipple
import com.pranavplayer.app.core.ui.components.FastForwardDropPill
import com.pranavplayer.app.core.ui.components.GlowingVideoSeekbar
import com.pranavplayer.app.core.ui.components.LiquidLevelCapsule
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
    siblingUris: List<Triple<String, String, String>> = emptyList(),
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

    var decoderMode by remember(mediaUri) { mutableStateOf(prefs.defaultDecoderMode) }
    var hadColorFiltersActive by remember(mediaUri) { mutableStateOf(false) }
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
    var doubleTapBadge by remember { mutableStateOf<Pair<Boolean, Int>?>(null) }
    var liquidLevelHud by remember { mutableStateOf<Pair<Boolean, Int>?>(null) }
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
    var autoPlayDismissed by remember(mediaUri) { mutableStateOf(false) }
    var skipIntroDismissed by remember(mediaUri) { mutableStateOf(false) }
    var activeSheet by remember { mutableStateOf(ActivePlayerSheet.NONE) }
    var audioSubSheetInitialTab by remember { mutableIntStateOf(0) }
    var embeddedAudioTracks by remember(mediaUri) { mutableStateOf<List<EmbeddedTrackOption>>(emptyList()) }
    var embeddedSubTracks by remember(mediaUri) { mutableStateOf<List<EmbeddedTrackOption>>(emptyList()) }
    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }
    var subtitleViewRef by remember { mutableStateOf<SubtitleView?>(null) }
    var handingOffToPopup by remember { mutableStateOf(false) }

    var dspSettings by remember {
        mutableStateOf(DspSettings(100, prefs.eqBandsDb, prefs.bassBoostDb, prefs.nightMode, prefs.downmixMode))
    }
    var eqPreset by remember { mutableStateOf(prefs.eqPreset) }

    val pickPrimarySub = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.loadExternalSubtitleFromUri(uri, isSecondary = false, delayMs = subtitleDelayMs)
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
            enterPipMode(activity, videoWidth, videoHeight)
            hudText = "Overlay declined · Using PiP"
        }
    }

    val (player, reusedFromPopup) = remember(mediaUri, engineRebuildToken) {
        val meta = ActiveVideoSessionMeta(
            mediaUri = mediaUri, mediaTitle = mediaTitle, rawFileName = rawFileName, mediaKey = mediaKey,
            absolutePath = absolutePath, showName = showName, fallbackDurationMs = fallbackDurationMs,
            fileSizeBytes = fallbackFileSizeBytes, isVaultItem = isVaultItem, decoderMode = decoderMode,
            siblingUris = siblingUris, siblingIndex = siblingIndex,
        )
        viewModel.sessionManager.acquireOrCreatePlayer(
            meta = meta, initialDsp = dspSettings, initialAudioDelayMs = audioDelayMs,
            exactFrameSeek = prefs.exactFrameSeek, forceRecreate = engineRebuildToken > 0,
        )
    }

    fun safeDurationNow(): Long = PlayerSeekMath.resolveSafeDuration(player.duration, durationMs.coerceAtLeast(fallbackDurationMs))

    fun persistNow() {
        val dur = safeDurationNow()
        val pos = player.currentPosition.takeIf { it > 0L } ?: lastValidPositionMs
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

    LaunchedEffect(mediaUri) {
        if (initialWidth > 0 && initialHeight > 0) applySmartOrientationIfNeeded(initialWidth, initialHeight, fallbackDurationMs)
    }

    fun switchDecoderPreservingPosition(nextDecoder: DecoderMode, toastTitle: String? = null, toastSub: String? = null) {
        if (nextDecoder == decoderMode) return
        val anchorPos = player.currentPosition.takeIf { it > 0L } ?: lastValidPositionMs
        lastValidPositionMs = anchorPos
        currentPosMs = anchorPos
        seekInFlightDeadlineMs = System.currentTimeMillis() + 2_500L
        textureViewRef?.let { player.clearVideoTextureView(it) }
        decoderMode = nextDecoder
        textureGeneration += 1
        engineRebuildToken += 1
        if (toastTitle != null) { hudText = toastTitle; hudSubtext = toastSub }
    }

    LaunchedEffect(player, prefs.exactFrameSeek) { viewModel.sessionManager.applySeekParameters(player, prefs.exactFrameSeek) }

    DisposableEffect(activity, componentActivity, isVaultItem, prefs.autoEnterPip) {
        val window = activity?.window
        if (window != null) {
            if (isVaultItem) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
            }
            WindowCompat.getInsetsController(window, window.decorView).apply {
                hide(WindowInsetsCompat.Type.systemBars())
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
        val userLeaveHintListener = Runnable {
            if (prefs.autoEnterPip && player.isPlaying && !isVaultItem && !handingOffToPopup) enterPipMode(activity, videoWidth, videoHeight)
        }
        componentActivity?.addOnUserLeaveHintListener(userLeaveHintListener)
        onDispose {
            componentActivity?.removeOnUserLeaveHintListener(userLeaveHintListener)
            if (window != null) {
                if (isVaultItem) window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                WindowCompat.getInsetsController(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
            }
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    LaunchedEffect(player, colorFilters) {
        if (!colorFilters.isActive) {
            if (hadColorFiltersActive) {
                hadColorFiltersActive = false
                runCatching { player.setVideoEffects(emptyList()) }
            }
            return@LaunchedEffect
        }
        hadColorFiltersActive = true
        val effects = buildList<Effect> {
            if (colorFilters.brightness != 0f) add(Brightness(colorFilters.brightness))
            if (colorFilters.contrast != 0f) add(Contrast(colorFilters.contrast))
            if (colorFilters.saturation != 0f) add(HslAdjustment.Builder().adjustSaturation(colorFilters.saturation).build())
            if (colorFilters.warmTint > 0.01f) add(RgbAdjustment.Builder().setRedScale(1f + colorFilters.warmTint * 0.12f).setGreenScale(1f - colorFilters.warmTint * 0.04f).setBlueScale(1f - colorFilters.warmTint * 0.30f).build())
        }
        runCatching { player.setVideoEffects(effects) }
    }

    LaunchedEffect(mediaUri) {
        val saved = viewModel.loadSavedState(mediaKey)
        savedExtSubUriForPostFrame = saved?.externalSubtitleUri
        if (reusedFromPopup) {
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
            player.playbackParameters = PlaybackParameters(playbackSpeed)
        }
        preferredAudioLang = targetAudioLang; preferredSubLang = targetSubLang
        if (!targetAudioLang.isNullOrBlank() || !targetSubLang.isNullOrBlank()) {
            val tb = player.trackSelectionParameters.buildUpon()
            targetAudioLang?.let { tb.setPreferredAudioLanguage(it) }
            targetSubLang?.let { tb.setPreferredTextLanguage(it) }
            player.trackSelectionParameters = tb.build()
        }
        val savedPos = saved?.takeIf { !it.isWatched }?.positionMs ?: 0L
        val rewindMs = if (prefs.smartRewindOnResume && savedPos > 3_000L) 2_000L else 0L
        val resumeMs = when {
            startFromZero || prefs.resumeBehavior == ResumeBehavior.START_OVER -> 0L
            prefs.resumeBehavior == ResumeBehavior.ASK_BEFORE_RESUMING && savedPos > 5_000L -> { askResumePromptMs = (savedPos - rewindMs).coerceAtLeast(0L); 0L }
            else -> (savedPos - rewindMs).coerceAtLeast(0L)
        }
        viewModel.sessionManager.audioDelaySink?.setAudioDelayMs(audioDelayMs)
        lastValidPositionMs = resumeMs; currentPosMs = resumeMs
        if (resumeMs > 0L) seekInFlightDeadlineMs = System.currentTimeMillis() + 2_000L
        player.setMediaItem(MediaItem.fromUri(viewModel.sessionManager.resolvePlayableUri(mediaUri, absolutePath)), resumeMs)
        player.prepare()
        player.playWhenReady = true
    }

    LaunchedEffect(engineRebuildToken) {
        if (engineRebuildToken <= 0) return@LaunchedEffect
        val restorePos = lastValidPositionMs.coerceAtLeast(0L)
        if (restorePos > 0L) seekInFlightDeadlineMs = System.currentTimeMillis() + 2_500L
        player.playbackParameters = PlaybackParameters(playbackSpeed)
        player.setMediaItem(MediaItem.fromUri(viewModel.sessionManager.resolvePlayableUri(mediaUri, absolutePath)), restorePos)
        player.prepare(); player.playWhenReady = true
    }

    LaunchedEffect(firstFrameRendered, mediaUri) {
        if (firstFrameRendered) viewModel.loadChaptersAndSubtitles(Uri.parse(mediaUri), absolutePath, savedExtSubUriForPostFrame, subtitleDelayMs)
    }

    DisposableEffect(player) {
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
                    val d = PlayerSeekMath.resolveSafeDuration(player.duration, durationMs.coerceAtLeast(fallbackDurationMs))
                    if (d > 0L) durationMs = d
                    if (player.currentPosition > 0L) lastValidPositionMs = player.currentPosition
                    applySmartOrientationIfNeeded(videoWidth, videoHeight, d)
                }
                if (state == Player.STATE_ENDED) {
                    persistNow()
                    when {
                        repeatMode == 1 -> { player.seekTo(0L); player.play() }
                        hasNextVideo && prefs.autoPlayNext && onPlayNextVideo != null && !autoPlayDismissed -> autoPlayCountdown = 5
                    }
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                val nextMode = SmartDecoderRouter.nextFallbackMode(decoderMode)
                if (nextMode != null) switchDecoderPreservingPosition(nextMode, "Switched to ${nextMode.badge}", "Resumed at ${FormatUtils.formatDuration(lastValidPositionMs)}")
                else { hudText = "Playback Error"; hudSubtext = error.errorCodeName }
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
        player.addListener(listener)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && activity?.isInPictureInPictureMode != true && !handingOffToPopup) { persistNow(); player.pause() }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            val isCurrentSessionPlayer = viewModel.sessionManager.currentPlayer === player
            if (isCurrentSessionPlayer) {
                persistNow()
            }
            runCatching { player.removeListener(listener) }
            textureViewRef?.let { runCatching { player.clearVideoTextureView(it) } }
            if (!handingOffToPopup && isCurrentSessionPlayer) {
                viewModel.clearScrubPreviewCache()
                viewModel.sessionManager.releaseIfNotInPopup()
            }
        }
    }

    LaunchedEffect(player, abLoopA, abLoopB, sleepTimerEndMs) {
        var tick = 0
        while (true) {
            val seekingNow = System.currentTimeMillis() < seekInFlightDeadlineMs && (player.playbackState == Player.STATE_BUFFERING || player.playbackState == Player.STATE_IDLE || player.currentPosition == 0L)
            if (!isScrubbing && pendingDoubleTapTargetMs == null && !seekingNow) {
                val p = player.currentPosition.coerceAtLeast(0L)
                currentPosMs = p
                if (p > 0L && player.playbackState == Player.STATE_READY) lastValidPositionMs = p
                val d = PlayerSeekMath.resolveSafeDuration(player.duration, durationMs.coerceAtLeast(fallbackDurationMs))
                if (d > 0L) durationMs = d
                if (hasNextVideo && prefs.autoPlayNext && onPlayNextVideo != null && !autoPlayDismissed && d > 30_000L && autoPlayCountdown < 0) {
                    if ((d - p) in 1_000L..15_000L && player.isPlaying) autoPlayCountdown = 5
                }
            }
            if (abLoopA >= 0L && abLoopB > abLoopA && currentPosMs >= abLoopB) player.seekTo(abLoopA)
            if (sleepTimerEndMs > 0L) {
                val remMs = sleepTimerEndMs - System.currentTimeMillis()
                when {
                    remMs <= 0L -> { player.pause(); player.volume = 1f; sleepTimerEndMs = 0L; hudText = "Sleep Timer Finished" }
                    remMs <= 5_000L -> player.volume = (remMs / 5_000f).coerceIn(0f, 1f)
                }
            }
            if (++tick % 12 == 0 && player.isPlaying) persistNow()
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

    fun applyDspUpdate(updated: DspSettings, preset: com.pranavplayer.core.nativebridge.EqPreset) {
        dspSettings = updated
        eqPreset = preset
        // Instant lock-free Rust DSP update — NEVER rebuilds ExoPlayer or resets position!
        viewModel.sessionManager.rustAudioProcessor?.updateSettings(updated)
        viewModel.saveDspSettings(preset, updated.eqBandsDb, updated.bassBoostDb, updated.nightMode, updated.downmixMode)
    }

    fun applyAudioDelayUpdate(ms: Long) {
        audioDelayMs = ms
        if (!isBtConnected) perVideoBaseAudioDelayMs = ms
        // Instant atomic delay update — NEVER rebuilds ExoPlayer or resets position!
        viewModel.sessionManager.audioDelaySink?.setAudioDelayMs(ms)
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
                viewModel.sessionManager.rustAudioProcessor?.updateSettings(flat)
            }
            hudAccentColor = Color.White
        } else {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, maxSys, 0)
            val updated = dspSettings.copy(boostPercent = clamped.toInt().coerceIn(100, 200))
            dspSettings = updated
            // Instant lock-free 101–200% Rust boost — NEVER rebuilds ExoPlayer!
            viewModel.sessionManager.rustAudioProcessor?.updateSettings(updated)
            hudAccentColor = Color(0xFFFF7A00)
        }
        val pct = clamped.toInt()
        if (pct == 100) PranavHaptics.tick(hostView)
        liquidLevelHud = true to pct
    }

    fun performSafeStepSeek(deltaMs: Long, showArc: Boolean = false, isRight: Boolean = deltaMs > 0L) {
        val target = PlayerSeekMath.computeStepSeekTargetMs(pendingDoubleTapTargetMs, player.currentPosition.takeIf { it > 0L } ?: lastValidPositionMs, deltaMs, safeDurationNow())
        pendingDoubleTapTargetMs = target; currentPosMs = target; lastValidPositionMs = target
        doubleTapCommitJob?.cancel()
        doubleTapCommitJob = scope.launch { delay(180L); seekInFlightDeadlineMs = System.currentTimeMillis() + 1_500L; player.seekTo(target); pendingDoubleTapTargetMs = null }
        if (showArc) {
            val stepSec = abs((deltaMs / 1000L).toInt()).coerceAtLeast(1)
            val prev = doubleTapBadge
            doubleTapBadge = isRight to (if (prev != null && prev.first == isRight) prev.second + stepSec else stepSec)
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    fun launchPopupPlayer() {
        if (isVaultItem) { hudText = "Pop-Up disabled for Vault videos"; return }
        if (Settings.canDrawOverlays(context)) {
            handingOffToPopup = true; persistNow()
            textureViewRef?.let { player.clearVideoTextureView(it) }
            ContextCompat.startForegroundService(context, Intent(context, PopupVideoService::class.java).setAction(PopupVideoService.ACTION_START))
            onBack()
        } else {
            overlayPermLauncher.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
        }
    }

    fun captureTextureFrame(asThumbnail: Boolean) {
        val bmp = textureViewRef?.bitmap ?: return
        scope.launch {
            if (asThumbnail) hudText = if (viewModel.saveFrameAsVideoThumbnail(mediaKey, bmp)) "Cover Thumbnail Saved" else "Thumbnail Save Failed"
            else {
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
    val isZoomedOrPanned = abs(zoomScale - 1.0f) >= 0.05f || abs(panOffset.x) > 4f || abs(panOffset.y) > 4f
    val qualitySubTag = remember(videoWidth, videoHeight, decoderMode) {
        listOfNotNull(FormatUtils.deriveResolutionBadge(videoWidth, videoHeight, null), decoderMode.badge).joinToString(" · ")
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
                            // Attach ONCE on creation; Media3 manages SurfaceTextureListener internally without re-creating Surfaces every frame!
                            player.setVideoTextureView(tv)
                        }
                    },
                    update = { tv ->
                        // Guard against recomposition spam: only rebind if player instance itself changed
                        if (tv.tag !== player) {
                            tv.tag = player
                            player.setVideoTextureView(tv)
                        }
                    },
                    onRelease = { tv ->
                        tv.tag = null
                        player.clearVideoTextureView(tv)
                    },
                    modifier = Modifier.fillMaxSize(),
                )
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
                .pointerInput(player, isLocked, prefs.gestureSensitivity, prefs.doubleTapSeekSeconds, prefs.longPressSpeed, baseSize, viewW, viewH, fillDetentScale) {
                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        val downPos = firstDown.position
                        val downTime = System.currentTimeMillis()
                        var state = UnifiedGestureState.IDLE
                        var totalDragX = 0f
                        var totalDragY = 0f
                        var seekStartPos = player.currentPosition.takeIf { it > 0L } ?: lastValidPositionMs
                        var seekAccumMs = 0L

                        val longPressJob = if (!isLocked) {
                            scope.launch {
                                delay(420L)
                                if (state == UnifiedGestureState.IDLE) {
                                    state = UnifiedGestureState.LONG_PRESS
                                    isLongPressBoostActive = true
                                    player.playbackParameters = PlaybackParameters(prefs.longPressSpeed)
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                            }
                        } else null

                        while (true) {
                            val event = awaitPointerEvent()
                            val pressedPointers = event.changes.filter { it.pressed }
                            val pressedCount = pressedPointers.size

                            if (pressedCount == 0) {
                                longPressJob?.cancel()
                                when (state) {
                                    UnifiedGestureState.LONG_PRESS -> { isLongPressBoostActive = false; player.playbackParameters = PlaybackParameters(playbackSpeed) }
                                    UnifiedGestureState.SEEK -> {
                                        val safeDur = safeDurationNow()
                                        if (safeDur > 0L) {
                                            val finalPos = (seekStartPos + seekAccumMs).coerceIn(0L, safeDur)
                                            lastValidPositionMs = finalPos; currentPosMs = finalPos; seekInFlightDeadlineMs = System.currentTimeMillis() + 1_500L; player.seekTo(finalPos)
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
                                    val (nextZoom, nextPan) = VideoZoomEngine.applyPinchZoomAroundCentroid(
                                        prevZoom, panOffset, zoomChange, panChange.x, panChange.y,
                                        centroid.x, centroid.y, baseSize.widthPx, baseSize.heightPx, viewW, viewH,
                                    )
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
                                        seekStartPos = player.currentPosition.takeIf { it > 0L } ?: lastValidPositionMs; seekAccumMs = 0L
                                    }
                                }
                            }

                            val sens = prefs.gestureSensitivity
                            when (state) {
                                UnifiedGestureState.BRIGHTNESS -> {
                                    change.consume()
                                    activity?.window?.let { w ->
                                        val lp = w.attributes
                                        val cur = if (lp.screenBrightness < 0f) 0.5f else lp.screenBrightness
                                        val next = (cur - (dy / viewH) * 1.4f * sens).coerceIn(0.01f, 1.0f)
                                        lp.screenBrightness = next; w.attributes = lp
                                        liquidLevelHud = false to (next * 100).toInt()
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
                    TextButton(onClick = { lastValidPositionMs = savedTarget; player.seekTo(savedTarget); askResumePromptMs = null }) { Text("Resume") }
                    TextButton(onClick = { askResumePromptMs = null }) { Text("Start Over") }
                }
            }
        }

        AnimatedVisibility(visible = showSkipIntro && !isLocked && !isScrubbing, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().displayCutoutPadding().padding(end = 20.dp, bottom = if (controlsVisible) 134.dp else 28.dp)) {
            Surface(onClick = { performSafeStepSeek(prefs.skipIntroSeconds * 1000L); skipIntroDismissed = true; hudText = "Skipped Intro (+${prefs.skipIntroSeconds}s)" }, shape = RoundedCornerShape(14.dp), color = Color.Black.copy(alpha = 0.82f), border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f))) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.FastForward, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text("Skip Intro (+${prefs.skipIntroSeconds}s)", style = MaterialTheme.typography.labelLarge, color = Color.White)
                }
            }
        }

        if (autoPlayCountdown >= 0 && hasNextVideo && onPlayNextVideo != null) {
            Surface(modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().displayCutoutPadding().padding(end = 20.dp, bottom = if (controlsVisible) 134.dp else 28.dp), shape = RoundedCornerShape(16.dp), color = Color(0xE6111318), border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f))) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Next: ${nextEpisodeLabel ?: "Episode"} (${autoPlayCountdown}s)", style = MaterialTheme.typography.labelLarge, color = Color.White)
                    TextButton(onClick = { autoPlayCountdown = -1; autoPlayDismissed = true }) { Text("Cancel") }
                    Button(onClick = { autoPlayCountdown = -1; onPlayNextVideo() }, shape = RoundedCornerShape(10.dp)) { Text("Play") }
                }
            }
        }

        FastForwardDropPill(isLongPressBoostActive, prefs.longPressSpeed, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 18.dp))
        liquidLevelHud?.let { (isVol, pct) -> LiquidLevelCapsule(isVol, pct, Modifier.align(if (isVol) Alignment.CenterEnd else Alignment.CenterStart).displayCutoutPadding().padding(horizontal = 24.dp)) }
        hudText?.let { text ->
            Surface(modifier = Modifier.align(Alignment.Center), shape = RoundedCornerShape(14.dp), color = Color.Black.copy(alpha = 0.80f), border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))) {
                Column(Modifier.padding(horizontal = 18.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text, style = MaterialTheme.typography.titleMedium, color = hudAccentColor)
                    hudSubtext?.let { Text(it, style = TabularLabelSmall, color = Color.White.copy(alpha = 0.78f)) }
                }
            }
        }
        doubleTapBadge?.let { (isRight, secs) -> DoubleTapArcRipple(isRight, secs, Modifier.align(if (isRight) Alignment.CenterEnd else Alignment.CenterStart)) }

        if (statsVisible) {
            Surface(modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().displayCutoutPadding().padding(top = 60.dp, start = 20.dp), shape = RoundedCornerShape(12.dp), color = Color.Black.copy(alpha = 0.80f)) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Stats for Nerds · Pranav v5.0", style = TabularLabelSmall, color = MaterialTheme.colorScheme.primary)
                    Text("Decoder: ${decoderMode.badge} · Rust DSP: ${if (dspSettings.isFlatBypass) "Bypass (0% CPU)" else "Active (${dspSettings.boostPercent}%)"}", style = TabularLabelSmall, color = Color.White, fontFamily = FontFamily.Monospace)
                    Text("Video: ${videoWidth}×${videoHeight} @ ${"%.2f".format(videoFps)} fps · $videoCodecName", style = TabularLabelSmall, color = Color.White, fontFamily = FontFamily.Monospace)
                    Text("Seekable: ${player.isCurrentMediaItemSeekable} · Zoom: ${(zoomScale * 100).toInt()}% · ${aspectRatioMode.label}", style = TabularLabelSmall, color = Color.White, fontFamily = FontFamily.Monospace)
                }
            }
        }

        AnimatedVisibility(visible = controlsVisible, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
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
                        if (isLandscape) {
                            Surface(modifier = Modifier.padding(horizontal = 4.dp).clip(RoundedCornerShape(8.dp)).clickable { activeSheet = ActivePlayerSheet.DECODER }, color = Color.White.copy(alpha = 0.14f), border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))) {
                                Text(decoderMode.badge, style = TabularLabelSmall, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp))
                            }
                            if (!isVaultItem) IconButton(onClick = ::launchPopupPlayer) { Icon(Icons.Rounded.PictureInPictureAlt, "Pop-Up", tint = Color.White) }
                        }
                        IconButton(onClick = { activeSheet = ActivePlayerSheet.TOOLS }) { Icon(Icons.Rounded.MoreVert, "More", tint = Color.White) }
                    }

                    Row(modifier = Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(if (isLandscape) 44.dp else 28.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(onClick = { performSafeStepSeek(-prefs.doubleTapSeekSeconds * 1000L) }, shape = CircleShape, color = Color.Black.copy(alpha = 0.50f), modifier = Modifier.size(50.dp)) {
                            Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Replay10, "Rewind", tint = Color.White, modifier = Modifier.size(28.dp)) }
                        }
                        MorphingPlayPauseButton(
                            isPlaying = isPlaying,
                            onClick = { if (player.isPlaying) player.pause() else player.play() },
                            buttonSize = 66.dp,
                            containerColor = Color.Black.copy(alpha = 0.66f),
                            iconColor = Color.White,
                        )
                        Surface(onClick = { performSafeStepSeek(prefs.doubleTapSeekSeconds * 1000L) }, shape = CircleShape, color = Color.Black.copy(alpha = 0.50f), modifier = Modifier.size(50.dp)) {
                            Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Forward10, "Forward", tint = Color.White, modifier = Modifier.size(28.dp)) }
                        }
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter).background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xBF000000)))).navigationBarsPadding().displayCutoutPadding().padding(horizontal = hSafePad, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (isZoomedOrPanned) {
                            Surface(
                                onClick = { zoomScale = 1.0f; panOffset = PanOffset2D(); PranavHaptics.confirm(hostView) },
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
                                    barScrubStartPos = player.currentPosition.takeIf { it > 0L } ?: lastValidPositionMs
                                    isScrubbing = true; currentPosMs = target; scrubTargetMs = target; scrubDeltaMs = target - barScrubStartPos
                                    viewModel.requestSeekPreview(Uri.parse(mediaUri), target)
                                },
                                onScrubMove = { target -> currentPosMs = target; scrubTargetMs = target; scrubDeltaMs = target - barScrubStartPos; viewModel.requestSeekPreview(Uri.parse(mediaUri), target) },
                                onScrubEnd = { target ->
                                    val safeDur = safeDurationNow()
                                    if (safeDur > 0L) { val clamped = target.coerceIn(0L, safeDur); lastValidPositionMs = clamped; currentPosMs = clamped; seekInFlightDeadlineMs = System.currentTimeMillis() + 1_500L; player.seekTo(clamped) }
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
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = { isLocked = true }) { Icon(Icons.Rounded.Lock, "Lock", tint = Color.White) }
                                    TextButton(onClick = { audioSubSheetInitialTab = 0; activeSheet = ActivePlayerSheet.AUDIO_AND_SUBS }) {
                                        Icon(Icons.Rounded.Subtitles, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(5.dp)); Text("Audio & Subs", style = MaterialTheme.typography.labelLarge, color = Color.White)
                                    }
                                    TextButton(onClick = { activeSheet = ActivePlayerSheet.SPEED }) { Text("%.2g×".format(playbackSpeed), style = MaterialTheme.typography.labelLarge, color = Color.White) }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = {
                                        val modes = AspectRatioMode.entries
                                        aspectRatioMode = modes[(modes.indexOf(aspectRatioMode) + 1) % modes.size]
                                        zoomScale = 1.0f; panOffset = PanOffset2D(); hudText = aspectRatioMode.label
                                    }) {
                                        Icon(Icons.Rounded.AspectRatio, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(5.dp)); Text(aspectRatioMode.label, style = MaterialTheme.typography.labelLarge, color = Color.White)
                                    }
                                    IconButton(onClick = ::toggleScreenOrientation) { Icon(Icons.Rounded.ScreenRotation, "Rotate", tint = Color.White) }
                                    if (hasNextVideo && onPlayNextVideo != null) {
                                        TextButton(onClick = onPlayNextVideo) {
                                            Icon(Icons.Rounded.SkipNext, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                            Spacer(Modifier.width(4.dp)); Text("Next Ep", style = MaterialTheme.typography.labelLarge, color = Color.White)
                                        }
                                    }
                                }
                            }
                        } else {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { isLocked = true }) { Icon(Icons.Rounded.Lock, "Lock", tint = Color.White) }
                                IconButton(onClick = { audioSubSheetInitialTab = 0; activeSheet = ActivePlayerSheet.AUDIO_AND_SUBS }) { Icon(Icons.Rounded.Subtitles, "Audio & Subs", tint = Color.White) }
                                TextButton(onClick = { activeSheet = ActivePlayerSheet.SPEED }) { Text("%.2g×".format(playbackSpeed), style = MaterialTheme.typography.labelLarge, color = Color.White) }
                                IconButton(onClick = {
                                    val modes = AspectRatioMode.entries
                                    aspectRatioMode = modes[(modes.indexOf(aspectRatioMode) + 1) % modes.size]
                                    zoomScale = 1.0f; panOffset = PanOffset2D(); hudText = aspectRatioMode.label
                                }) { Icon(Icons.Rounded.AspectRatio, "Aspect", tint = Color.White) }
                                IconButton(onClick = ::toggleScreenOrientation) { Icon(Icons.Rounded.ScreenRotation, "Rotate to Landscape", tint = MaterialTheme.colorScheme.primary) }
                            }
                        }
                    }
                }
            }
        }

        if (activeSheet != ActivePlayerSheet.NONE) {
            Box(Modifier.fillMaxSize().displayCutoutPadding(), contentAlignment = if (isLandscape) Alignment.CenterEnd else Alignment.BottomCenter) {
                when (activeSheet) {
                    ActivePlayerSheet.DECODER -> AdaptivePlayerSheet(isLandscape, "Decoder Mode", { activeSheet = ActivePlayerSheet.NONE }) {
                        DecoderMode.entries.forEach { mode ->
                            Row(Modifier.fillMaxWidth().clickable { if (mode != decoderMode) switchDecoderPreservingPosition(mode, "Decoder: ${mode.badge}", mode.label); activeSheet = ActivePlayerSheet.NONE }.padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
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
                                val group = player.currentTracks.groups.getOrNull(opt.groupIndex)?.mediaTrackGroup ?: return@AudioAndSubtitlesSheetContent
                                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setOverrideForType(TrackSelectionOverride(group, opt.trackIndex)).build()
                                preferredAudioLang = opt.language; viewModel.saveSeriesLanguagePref(showName, audioLang = opt.language, subtitleLang = null)
                            },
                            onAudioDelayChange = ::applyAudioDelayUpdate,
                            onToggleAutoBtDelay = { enabled -> if (enabled && isBtConnected) applyAudioDelayUpdate(prefs.bluetoothAudioDelayMs) else if (!enabled) applyAudioDelayUpdate(perVideoBaseAudioDelayMs) },
                            onSaveBtPreset = { ms -> viewModel.saveBluetoothDelay(ms); hudText = "Bluetooth Preset Saved (${ms}ms)" },
                            onOpenDspEq = { activeSheet = ActivePlayerSheet.DSP_EQ },
                            onSelectEmbeddedSub = { opt ->
                                val b = player.trackSelectionParameters.buildUpon()
                                if (opt == null) { b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true); preferredSubLang = null }
                                else {
                                    val g = player.currentTracks.groups.getOrNull(opt.groupIndex)?.mediaTrackGroup ?: return@AudioAndSubtitlesSheetContent
                                    b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).setOverrideForType(TrackSelectionOverride(g, opt.trackIndex))
                                    preferredSubLang = opt.language; viewModel.saveSeriesLanguagePref(showName, audioLang = null, subtitleLang = opt.language)
                                }
                                player.trackSelectionParameters = b.build()
                            },
                            onAutoMatchLocalSubs = { viewModel.autoMatchLocalSubtitles(absolutePath, subtitleDelayMs) { msg -> hudText = msg } },
                            onPickPrimaryExternal = { pickPrimarySub.launch(arrayOf("*/*")) },
                            onPickSecondaryExternal = { pickSecondarySub.launch(arrayOf("*/*")) },
                            onClearExternal = { viewModel.clearExternalSubtitle(it) },
                            onSubtitleDelayChange = { ms -> subtitleDelayMs = ms; viewModel.reapplySubtitleTiming(ms, 0.0, 0.0) },
                            onApplySubtitleFps = { s, d -> viewModel.reapplySubtitleTiming(subtitleDelayMs, s, d); hudText = "Subtitle FPS Converted" },
                            onUpdateAppearance = viewModel::saveSubtitleAppearance,
                        )
                    }
                    ActivePlayerSheet.DSP_EQ -> AdaptivePlayerSheet(isLandscape, "Equalizer & Night Mode", { activeSheet = ActivePlayerSheet.NONE }) { DspEqSheetContent(dspSettings, eqPreset, ::applyDspUpdate) }
                    ActivePlayerSheet.SPEED -> AdaptivePlayerSheet(isLandscape, "Playback Speed", { activeSheet = ActivePlayerSheet.NONE }) {
                        Text("Speed: %.2f×".format(playbackSpeed), style = MaterialTheme.typography.titleMedium)
                        Slider(value = playbackSpeed, onValueChange = { playbackSpeed = (it * 20).toInt() / 20f; player.playbackParameters = PlaybackParameters(playbackSpeed) }, valueRange = 0.25f..4.0f)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f).forEach { sp -> FilterChip(selected = abs(playbackSpeed - sp) < 0.02f, onClick = { playbackSpeed = sp; player.playbackParameters = PlaybackParameters(sp) }, label = { Text("${sp}×") }) }
                        }
                    }
                    ActivePlayerSheet.TOOLS -> AdaptivePlayerSheet(isLandscape, "Player Tools", { activeSheet = ActivePlayerSheet.NONE }) {
                        ProToolsSheetContent(
                            abLoopA.takeIf { it >= 0L }, abLoopB.takeIf { it >= 0L }, repeatMode, ultraDimAlpha, mirrorFlip, videoRotationDeg, statsVisible,
                            { abLoopA = player.currentPosition.coerceAtLeast(0L) }, { abLoopB = player.currentPosition.coerceAtLeast(0L) }, { abLoopA = -1L; abLoopB = -1L },
                            { repeatMode = (repeatMode + 1) % 3 }, { player.pause(); performSafeStepSeek(33L) },
                            { activeSheet = ActivePlayerSheet.NONE; captureTextureFrame(false) }, { activeSheet = ActivePlayerSheet.NONE; captureTextureFrame(true) },
                            { videoRotationDeg = (videoRotationDeg + 90) % 360 }, { mirrorFlip = !mirrorFlip }, { ultraDimAlpha = it },
                            { statsVisible = !statsVisible }, { activeSheet = ActivePlayerSheet.COLOR_FILTERS },
                            { activeSheet = ActivePlayerSheet.CHAPTERS_BOOKMARKS }, { activeSheet = ActivePlayerSheet.SLEEP_TIMER },
                            { val pos = player.currentPosition.coerceAtLeast(0L); player.pause(); onPlayAsBackgroundAudio(mediaUri, mediaTitle, pos) },
                        )
                    }
                    ActivePlayerSheet.COLOR_FILTERS -> AdaptivePlayerSheet(isLandscape, "Video Color Filters", { activeSheet = ActivePlayerSheet.NONE }) { ColorFiltersSheetContent(colorFilters) { colorFilters = it } }
                    ActivePlayerSheet.CHAPTERS_BOOKMARKS -> AdaptivePlayerSheet(isLandscape, "Chapters & Bookmarks", { activeSheet = ActivePlayerSheet.NONE }) {
                        ChaptersAndBookmarksSheetContent(chapters, bookmarks, currentPosMs, { pos -> lastValidPositionMs = pos; player.seekTo(pos); activeSheet = ActivePlayerSheet.NONE }, { viewModel.addBookmark(mediaKey, it, "Bookmark ${bookmarks.size + 1}") }, viewModel::deleteBookmark)
                    }
                    ActivePlayerSheet.SLEEP_TIMER -> AdaptivePlayerSheet(isLandscape, "Sleep Timer (5s Fade)", { activeSheet = ActivePlayerSheet.NONE }) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0, 15, 30, 45, 60, 90).forEach { m -> FilterChip(selected = false, onClick = { sleepTimerEndMs = if (m == 0) 0L else System.currentTimeMillis() + m * 60_000L; player.volume = 1f; hudText = if (m == 0) "Sleep Timer Off" else "Sleep Timer: ${m}m"; activeSheet = ActivePlayerSheet.NONE }, label = { Text(if (m == 0) "Off" else "$m min") }) }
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

private fun enterPipMode(activity: Activity?, width: Int, height: Int) {
    if (activity == null) return
    val ratio = Rational(width.coerceIn(1, 239), height.coerceIn(1, 239))
    runCatching { activity.enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(ratio).build()) }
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
