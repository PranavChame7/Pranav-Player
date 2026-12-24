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
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.util.Rational
import android.view.PixelCopy
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Sync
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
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
import com.pranavplayer.app.core.media.ActiveVideoSessionMeta
import com.pranavplayer.app.core.media.FormatUtils
import com.pranavplayer.app.core.media.PopupVideoService
import com.pranavplayer.app.core.media.SmartDecoderRouter
import com.pranavplayer.app.core.ui.components.DoubleTapArcRipple
import com.pranavplayer.app.core.ui.components.FastForwardDropPill
import com.pranavplayer.app.core.ui.components.GlowingVideoSeekbar
import com.pranavplayer.app.core.ui.components.LiquidLevelCapsule
import com.pranavplayer.app.core.ui.components.MorphingPlayPauseButton
import com.pranavplayer.app.core.ui.components.ZoomMagneticPill
import com.pranavplayer.app.core.ui.motion.LocalAnimatedVisibilityScope
import com.pranavplayer.app.core.ui.motion.LocalSharedTransitionScope
import com.pranavplayer.app.core.ui.motion.PranavHaptics
import com.pranavplayer.app.core.ui.theme.LocalPranavColors
import androidx.compose.ui.platform.LocalView
import com.pranavplayer.app.core.ui.theme.TabularLabelSmall
import com.pranavplayer.core.nativebridge.DspSettings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

@OptIn(UnstableApi::class, ExperimentalSharedTransitionApi::class, ExperimentalLayoutApi::class)
@Composable
fun VideoPlayerScreen(
    mediaUri: String,
    mediaTitle: String,
    rawFileName: String,
    mediaKey: String,
    absolutePath: String? = null,
    headersJson: String = "{}",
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
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val config = LocalConfiguration.current
    val isLandscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE

    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val isBtConnected by viewModel.isBluetoothConnected.collectAsStateWithLifecycle()
    val chapters by viewModel.chapters.collectAsStateWithLifecycle()
    val bookmarks by viewModel.observeBookmarks(mediaKey).collectAsStateWithLifecycle(initialValue = emptyList())
    val primaryExtSub by viewModel.primaryExternalSub.collectAsStateWithLifecycle()
    val secondaryExtSub by viewModel.secondaryExternalSub.collectAsStateWithLifecycle()
    val scrubPreviewBitmap by viewModel.scrubPreviewBitmap.collectAsStateWithLifecycle()

    // Core playback state
    var decoderMode by remember { mutableStateOf(prefs.defaultDecoderMode) }
    var surfaceGeneration by remember { mutableIntStateOf(0) }
    var aspectRatioMode by remember { mutableStateOf(prefs.defaultAspectRatio) }
    var controlsVisible by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var showRemainingTime by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var currentPosMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var isLongPressBoostActive by remember { mutableStateOf(false) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubTargetMs by remember { mutableLongStateOf(0L) }
    var scrubDeltaMs by remember { mutableLongStateOf(0L) }
    var askResumePromptMs by remember { mutableStateOf<Long?>(null) }

    // HUD & overlays
    var hudText by remember { mutableStateOf<String?>(null) }
    var hudSubtext by remember { mutableStateOf<String?>(null) }
    var hudAccentColor by remember { mutableStateOf(Color.White) }
    var doubleTapBadge by remember { mutableStateOf<Pair<Boolean, Int>?>(null) }
    var liquidLevelHud by remember { mutableStateOf<Pair<Boolean, Int>?>(null) } // (isVolume, percent)
    val hostView = LocalView.current

    // Zoom, Pan, Rotation, Mirror, Ultra-Dim
    var zoomScale by remember { mutableFloatStateOf(1.0f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var videoRotationDeg by remember { mutableIntStateOf(0) }
    var mirrorFlip by remember { mutableStateOf(false) }
    var ultraDimAlpha by remember { mutableFloatStateOf(0f) }

    // VLC Power Features & per-video restored preferences
    var audioDelayMs by remember { mutableLongStateOf(0L) }
    var perVideoBaseAudioDelayMs by remember { mutableLongStateOf(0L) }
    var subtitleDelayMs by remember { mutableLongStateOf(0L) }
    var preferredAudioLang by remember { mutableStateOf<String?>(null) }
    var preferredSubLang by remember { mutableStateOf<String?>(null) }
    var abLoopA by remember { mutableLongStateOf(-1L) }
    var abLoopB by remember { mutableLongStateOf(-1L) }
    var repeatMode by remember { mutableIntStateOf(0) }
    var sleepTimerEndMs by remember { mutableLongStateOf(0L) }
    var colorFilters by remember { mutableStateOf(ColorFilterState()) }
    var statsVisible by remember { mutableStateOf(false) }
    var autoPlayCountdown by remember { mutableIntStateOf(-1) }
    var activeSheet by remember { mutableStateOf(ActivePlayerSheet.NONE) }
    var embeddedAudioTracks by remember { mutableStateOf<List<EmbeddedTrackOption>>(emptyList()) }
    var embeddedSubTracks by remember { mutableStateOf<List<EmbeddedTrackOption>>(emptyList()) }
    var videoWidth by remember { mutableIntStateOf(16) }
    var videoHeight by remember { mutableIntStateOf(9) }
    var videoFps by remember { mutableFloatStateOf(0f) }
    var videoCodecName by remember { mutableStateOf("-") }
    var audioCodecName by remember { mutableStateOf("-") }
    var surfaceViewRef by remember { mutableStateOf<SurfaceView?>(null) }
    var subtitleViewRef by remember { mutableStateOf<SubtitleView?>(null) }
    var handingOffToPopup by remember { mutableStateOf(false) }

    var dspSettings by remember {
        mutableStateOf(DspSettings(100, prefs.eqBandsDb, prefs.bassBoostDb, prefs.nightMode, prefs.downmixMode))
    }
    var eqPreset by remember { mutableStateOf(prefs.eqPreset) }

    // External subtitle pickers
    val pickPrimarySub = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.loadExternalSubtitleFromUri(uri, isSecondary = false, delayMs = subtitleDelayMs)
    }
    val pickSecondarySub = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.loadExternalSubtitleFromUri(uri, isSecondary = true, delayMs = subtitleDelayMs)
    }

    // Overlay permission launcher for MX Pop-Up Video (graceful PiP fallback if declined)
    val overlayPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (Settings.canDrawOverlays(context)) {
            handingOffToPopup = true
            surfaceViewRef?.let { viewModel.sessionManager.currentPlayer?.clearVideoSurfaceView(it) }
            val intent = Intent(context, PopupVideoService::class.java).setAction(PopupVideoService.ACTION_START)
            ContextCompat.startForegroundService(context, intent)
            onBack()
        } else {
            enterPipMode(activity, videoWidth, videoHeight)
            hudText = "Overlay declined · Using PiP"
        }
    }

    // Acquire or reuse live ExoPlayer from SharedVideoSessionManager (zero-reload Fullscreen <-> Pop-Up!)
    val (player, reusedFromPopup) = remember(mediaKey, decoderMode) {
        val meta = ActiveVideoSessionMeta(
            mediaUri = mediaUri,
            mediaTitle = mediaTitle,
            rawFileName = rawFileName,
            mediaKey = mediaKey,
            absolutePath = absolutePath,
            headersJson = headersJson,
            isVaultItem = isVaultItem,
            decoderMode = decoderMode,
            siblingUris = siblingUris,
            siblingIndex = siblingIndex,
        )
        viewModel.sessionManager.acquireOrCreatePlayer(
            meta = meta,
            initialDsp = dspSettings,
            initialAudioDelayMs = audioDelayMs,
        )
    }

    fun persistNow() {
        viewModel.persistProgressAndWatchLog(
            mediaKey = mediaKey,
            uri = mediaUri,
            rawTitle = rawFileName,
            isVaultItem = isVaultItem,
            positionMs = player.currentPosition,
            durationMs = player.duration,
            audioDelayMs = perVideoBaseAudioDelayMs,
            subtitleDelayMs = subtitleDelayMs,
            aspectMode = aspectRatioMode,
            decoderMode = decoderMode,
            audioTrackLang = preferredAudioLang,
            subtitleTrackLang = preferredSubLang,
            playbackSpeed = playbackSpeed,
            zoomScale = zoomScale,
        )
    }

    // Immersive fullscreen + FLAG_SECURE for Stealth Vault
    DisposableEffect(activity, isVaultItem) {
        val window = activity?.window
        if (window != null) {
            if (isVaultItem) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            WindowCompat.getInsetsController(window, window.decorView).apply {
                hide(WindowInsetsCompat.Type.systemBars())
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
        onDispose {
            if (window != null) {
                if (isVaultItem) window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                WindowCompat.getInsetsController(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
            }
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Apply real-time media3-effect color filters
    LaunchedEffect(player, colorFilters) {
        val effects = buildList<Effect> {
            if (colorFilters.brightness != 0f) add(Brightness(colorFilters.brightness))
            if (colorFilters.contrast != 0f) add(Contrast(colorFilters.contrast))
            if (colorFilters.saturation != 0f) add(HslAdjustment.Builder().adjustSaturation(colorFilters.saturation).build())
            if (colorFilters.warmTint > 0.01f) {
                add(RgbAdjustment.Builder().setRedScale(1f + colorFilters.warmTint * 0.12f).setGreenScale(1f - colorFilters.warmTint * 0.04f).setBlueScale(1f - colorFilters.warmTint * 0.30f).build())
            }
        }
        runCatching { player.setVideoEffects(effects) }
    }

    // Clean Bluetooth A2DP / LE Audio delay apply & automatic removal on disconnect
    LaunchedEffect(isBtConnected, prefs.autoApplyBluetoothDelay, prefs.bluetoothAudioDelayMs) {
        if (prefs.autoApplyBluetoothDelay) {
            val targetDelay = if (isBtConnected) prefs.bluetoothAudioDelayMs else perVideoBaseAudioDelayMs
            audioDelayMs = targetDelay
            viewModel.sessionManager.audioDelaySink?.setAudioDelayMs(targetDelay)
        }
    }

    // Exact Resume Engine: restore millisecond position (-2s smart rewind), tracks, speed, zoom, delay, external sub
    LaunchedEffect(player, mediaUri, mediaKey, startFromZero, reusedFromPopup) {
        val saved = viewModel.loadSavedState(mediaKey)
        viewModel.loadChaptersAndSubtitles(Uri.parse(mediaUri), absolutePath, saved?.externalSubtitleUri, saved?.subtitleDelayMs ?: 0L)

        if (reusedFromPopup) {
            // Returning from Pop-Up: zero reload! Sync UI state directly from running player
            currentPosMs = player.currentPosition.coerceAtLeast(0L)
            durationMs = player.duration.coerceAtLeast(0L)
            isPlaying = player.isPlaying
            playbackSpeed = player.playbackParameters.speed
            return@LaunchedEffect
        }

        if (saved != null && currentPosMs == 0L) {
            perVideoBaseAudioDelayMs = saved.audioDelayMs
            audioDelayMs = if (isBtConnected && prefs.autoApplyBluetoothDelay) prefs.bluetoothAudioDelayMs else saved.audioDelayMs
            viewModel.sessionManager.audioDelaySink?.setAudioDelayMs(audioDelayMs)
            subtitleDelayMs = saved.subtitleDelayMs
            preferredAudioLang = saved.audioTrackLang
            preferredSubLang = saved.subtitleTrackLang
            playbackSpeed = saved.playbackSpeed.coerceIn(0.25f, 4.0f)
            zoomScale = saved.zoomScale.coerceIn(0.5f, 4.0f)
            saved.aspectRatioMode?.let { runCatching { aspectRatioMode = AspectRatioMode.valueOf(it) } }
            player.playbackParameters = PlaybackParameters(playbackSpeed)
            if (!saved.audioTrackLang.isNullOrBlank() || !saved.subtitleTrackLang.isNullOrBlank()) {
                val tb = player.trackSelectionParameters.buildUpon()
                saved.audioTrackLang?.let { tb.setPreferredAudioLanguage(it) }
                saved.subtitleTrackLang?.let { tb.setPreferredTextLanguage(it) }
                player.trackSelectionParameters = tb.build()
            }
        }

        val savedPos = saved?.takeIf { !it.isWatched }?.positionMs ?: 0L
        val rewindMs = if (prefs.smartRewindOnResume && savedPos > 3_000L) 2_000L else 0L
        val resumeMs = when {
            currentPosMs > 0L -> currentPosMs // decoder switch preservation
            startFromZero -> 0L
            prefs.resumeBehavior == ResumeBehavior.START_OVER -> 0L
            prefs.resumeBehavior == ResumeBehavior.ASK_BEFORE_RESUMING && savedPos > 5_000L -> {
                askResumePromptMs = (savedPos - rewindMs).coerceAtLeast(0L)
                0L
            }
            else -> (savedPos - rewindMs).coerceAtLeast(0L)
        }

        val targetItem = MediaItem.fromUri(Uri.parse(mediaUri))
        val preloadedSource = viewModel.sessionManager.consumePreloadedMediaSource(targetItem)
        if (preloadedSource != null) {
            player.setMediaSource(preloadedSource, resumeMs)
        } else {
            player.setMediaItem(targetItem, resumeMs)
        }
        player.prepare()
        player.playWhenReady = true
    }

    // Player listener + lifecycle checkpointing & safe release
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (playing) activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else {
                    activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    persistNow()
                }
            }

            override fun onPlaybackSuppressionReasonChanged(reason: Int) {
                if (reason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) persistNow()
            }

            override fun onPlaybackStateChanged(state: Int) {
                isBuffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) durationMs = player.duration.coerceAtLeast(0L)
                if (state == Player.STATE_ENDED) {
                    persistNow()
                    when {
                        repeatMode == 1 -> { player.seekTo(0L); player.play() }
                        hasNextVideo && prefs.autoPlayNext && onPlayNextVideo != null -> autoPlayCountdown = 5
                    }
                }
            }

            override fun onVideoSizeChanged(size: VideoSize) {
                if (size.width > 0 && size.height > 0) {
                    videoWidth = size.width
                    videoHeight = size.height
                    if (size.width > size.height) activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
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
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                        surfaceViewRef?.holder?.surface?.takeIf { it.isValid }?.let { surf ->
                                            runCatching { surf.setFrameRate(fmt.frameRate, Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE) }
                                        }
                                    }
                                }
                            }
                            C.TRACK_TYPE_AUDIO -> {
                                val lang = fmt.language?.uppercase() ?: "UND"
                                val ch = when (fmt.channelCount) { 1 -> "Mono"; 2 -> "Stereo"; 6 -> "5.1"; 8 -> "7.1"; else -> "${fmt.channelCount}ch" }
                                val codec = fmt.sampleMimeType?.substringAfter('/')?.uppercase() ?: "AUDIO"
                                if (group.isTrackSelected(tIdx)) {
                                    audioCodecName = "$codec · $ch"
                                    preferredAudioLang = fmt.language
                                }
                                aList.add(EmbeddedTrackOption(gIdx, tIdx, "${fmt.label ?: lang} · $codec · $ch", group.isTrackSelected(tIdx)))
                            }
                            C.TRACK_TYPE_TEXT -> {
                                val lang = fmt.language?.uppercase() ?: "SUB"
                                val codec = fmt.sampleMimeType?.substringAfter('/')?.uppercase() ?: "TEXT"
                                if (group.isTrackSelected(tIdx)) preferredSubLang = fmt.language
                                sList.add(EmbeddedTrackOption(gIdx, tIdx, "${fmt.label ?: lang} ($codec)", group.isTrackSelected(tIdx)))
                            }
                        }
                    }
                }
                embeddedAudioTracks = aList
                embeddedSubTracks = sList
            }

            override fun onCues(cueGroup: androidx.media3.common.text.CueGroup) {
                subtitleViewRef?.setCues(cueGroup.cues)
            }
        }
        player.addListener(listener)

        val leaveHintListener = Runnable {
            if (prefs.autoEnterPip && player.isPlaying && !isVaultItem && !handingOffToPopup) {
                enterPipMode(activity, videoWidth, videoHeight)
            }
        }
        val componentActivity = activity as? androidx.activity.ComponentActivity
        componentActivity?.addOnUserLeaveHintListener(leaveHintListener)

        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && activity?.isInPictureInPictureMode != true && !handingOffToPopup) {
                persistNow()
                player.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            componentActivity?.removeOnUserLeaveHintListener(leaveHintListener)
            lifecycleOwner.lifecycle.removeObserver(observer)
            persistNow()
            player.removeListener(listener)
            surfaceViewRef?.let { player.clearVideoSurfaceView(it) }
            if (!handingOffToPopup) {
                viewModel.clearScrubPreviewCache()
                viewModel.sessionManager.releaseIfNotInPopup()
            }
        }
    }

    // 3-second exact resume checkpointing + A-B loop + Sleep Timer 5s fade
    LaunchedEffect(player, abLoopA, abLoopB, sleepTimerEndMs) {
        var tick = 0
        while (true) {
            if (!isScrubbing) {
                currentPosMs = player.currentPosition.coerceAtLeast(0L)
                if (player.duration > 0L) durationMs = player.duration
            }
            if (abLoopA >= 0L && abLoopB > abLoopA && currentPosMs >= abLoopB) player.seekTo(abLoopA)
            if (sleepTimerEndMs > 0L) {
                val remMs = sleepTimerEndMs - System.currentTimeMillis()
                when {
                    remMs <= 0L -> { player.pause(); player.volume = 1f; sleepTimerEndMs = 0L; hudText = "Sleep Timer Finished" }
                    remMs <= 5_000L -> player.volume = (remMs / 5_000f).coerceIn(0f, 1f)
                }
            }
            if (++tick % 12 == 0 && player.isPlaying) persistNow() // Every 3.0s
            delay(250L)
        }
    }

    LaunchedEffect(autoPlayCountdown) {
        if (autoPlayCountdown > 0) { delay(1_000L); autoPlayCountdown -= 1 }
        else if (autoPlayCountdown == 0) { autoPlayCountdown = -1; onPlayNextVideo?.invoke() }
    }
    LaunchedEffect(controlsVisible, isPlaying, isScrubbing, activeSheet) {
        if (controlsVisible && isPlaying && !isScrubbing && activeSheet == ActivePlayerSheet.NONE) {
            delay(3_200L)
            controlsVisible = false
        }
    }
    LaunchedEffect(hudText) { if (hudText != null) { delay(1_150L); hudText = null; hudSubtext = null } }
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

    fun applyVolume200(newPercent: Float) {
        val clamped = newPercent.coerceIn(0f, 200f)
        virtualVolume200 = clamped
        val maxSys = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        if (clamped <= 100f) {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, ((clamped / 100f) * maxSys).toInt(), 0)
            if (dspSettings.boostPercent != 100) {
                dspSettings = dspSettings.copy(boostPercent = 100)
                viewModel.sessionManager.rustAudioProcessor?.updateSettings(dspSettings)
            viewModel.sessionManager.applyAudioOffloadPolicy(player, dspSettings)
                viewModel.sessionManager.applyAudioOffloadPolicy(player, dspSettings)
            }
            hudAccentColor = Color.White
        } else {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, maxSys, 0)
            dspSettings = dspSettings.copy(boostPercent = clamped.toInt().coerceIn(100, 200))
            viewModel.sessionManager.rustAudioProcessor?.updateSettings(dspSettings)
            viewModel.sessionManager.applyAudioOffloadPolicy(player, dspSettings)
            hudAccentColor = Color(0xFFFB923C)
        }
        val pct = clamped.toInt()
        if (pct == 100) PranavHaptics.tick(hostView)
        liquidLevelHud = true to pct
    }

    fun switchDecoderSafely(nextMode: DecoderMode) {
        if (nextMode == decoderMode) return
        currentPosMs = player.currentPosition.coerceAtLeast(0L)
        surfaceViewRef?.let { player.clearVideoSurfaceView(it) }
        surfaceGeneration += 1
        decoderMode = nextMode
        hudText = "Decoder: ${nextMode.badge}"
        hudSubtext = nextMode.label
    }

    fun launchPopupPlayer() {
        if (isVaultItem) {
            hudText = "Pop-Up disabled for Vault videos"
            return
        }
        if (Settings.canDrawOverlays(context)) {
            handingOffToPopup = true
            persistNow()
            surfaceViewRef?.let { player.clearVideoSurfaceView(it) }
            val intent = Intent(context, PopupVideoService::class.java).setAction(PopupVideoService.ACTION_START)
            ContextCompat.startForegroundService(context, intent)
            onBack()
        } else {
            val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
            overlayPermLauncher.launch(intent)
        }
    }

    fun captureSurfaceFrame(asThumbnail: Boolean) {
        val sv = surfaceViewRef ?: return
        if (sv.width <= 0 || sv.height <= 0) return
        val bmp = Bitmap.createBitmap(sv.width, sv.height, Bitmap.Config.ARGB_8888)
        PixelCopy.request(sv, bmp, { result ->
            if (result == PixelCopy.SUCCESS) {
                scope.launch {
                    if (asThumbnail) {
                        val ok = viewModel.saveFrameAsVideoThumbnail(mediaKey, bmp)
                        hudText = if (ok) "Frame Set as Cover Thumbnail" else "Thumbnail Save Failed"
                    } else {
                        val ok = saveScreenshotBitmap(context, bmp, mediaTitle)
                        hudText = if (ok) "Screenshot Saved" else "Screenshot Failed"
                        hudSubtext = if (ok) "Pictures/PranavPlayer" else null
                    }
                }
            }
        }, Handler(Looper.getMainLooper()))
    }

    val resolvedDecoder = remember(decoderMode, videoWidth, videoHeight, videoCodecName, audioCodecName) {
        SmartDecoderRouter.resolveDecoderMode(decoderMode, videoWidth, videoHeight, videoCodecName, audioCodecName, null)
    }

    val safeCutoutModifier = if (prefs.fillAroundCutout) Modifier else Modifier.displayCutoutPadding()

    val sharedScope = LocalSharedTransitionScope.current
    val animVisScope = LocalAnimatedVisibilityScope.current
    val playerSharedMod = if (sharedScope != null && animVisScope != null) {
        with(sharedScope) { Modifier.sharedElement(rememberSharedContentState("video_thumb_$mediaKey"), animVisScope) }
    } else Modifier
    Box(Modifier.fillMaxSize().then(playerSharedMod).background(Color.Black).then(safeCutoutModifier)) {
        // 1. Video SurfaceView with explicit recreation key (SW <-> HW safety guard)
        key(surfaceGeneration) {
            val aspectModifier = remember(aspectRatioMode, zoomScale, panOffset, videoRotationDeg, mirrorFlip) {
                Modifier.fillMaxSize().graphicsLayer {
                    val base = when (aspectRatioMode) { AspectRatioMode.FILL_CROP -> 1.28f; AspectRatioMode.ORIGINAL -> 0.85f; else -> 1f }
                    scaleX = base * zoomScale * (if (mirrorFlip) -1f else 1f)
                    scaleY = base * zoomScale
                    translationX = panOffset.x
                    translationY = panOffset.y
                    rotationZ = videoRotationDeg.toFloat()
                }
            }
            AndroidView(
                factory = { ctx ->
                    SurfaceView(ctx).also { sv ->
                        surfaceViewRef = sv
                        sv.holder.addCallback(object : SurfaceHolder.Callback {
                            override fun surfaceCreated(holder: SurfaceHolder) {
                                player.setVideoSurfaceView(sv)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && videoFps > 0f) {
                                    runCatching { holder.surface.setFrameRate(videoFps, Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE) }
                                }
                            }
                            override fun surfaceChanged(holder: SurfaceHolder, f: Int, w: Int, h: Int) = Unit
                            override fun surfaceDestroyed(holder: SurfaceHolder) { player.clearVideoSurfaceView(sv) }
                        })
                    }
                },
                modifier = aspectModifier,
            )
        }

        // 2. Embedded SubtitleView + Dual Rust External Subtitles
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
            SubtitleTextPill(activeSecondaryExtCue, prefs.subtitleAppearance, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 54.dp, start = 24.dp, end = 24.dp))
        }
        if (!activePrimaryExtCue.isNullOrBlank()) {
            SubtitleTextPill(activePrimaryExtCue, prefs.subtitleAppearance, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = (prefs.subtitleAppearance.bottomMarginPercent * 3.5f).dp, start = 24.dp, end = 24.dp))
        }

        if (ultraDimAlpha > 0.01f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = ultraDimAlpha)))

        // 3. MX Player Gesture Layer (with Live Thumbnail Scrub Preview on Horizontal Swipe)
        var dragMode by remember { mutableIntStateOf(0) }
        var seekStartPos by remember { mutableLongStateOf(0L) }
        var seekAccumMs by remember { mutableLongStateOf(0L) }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(isLocked, prefs.gestureSensitivity, prefs.doubleTapSeekSeconds, prefs.longPressSpeed) {
                    detectTapGestures(
                        onTap = { if (activeSheet != ActivePlayerSheet.NONE) activeSheet = ActivePlayerSheet.NONE else controlsVisible = !controlsVisible },
                        onDoubleTap = { offset ->
                            if (isLocked) return@detectTapGestures
                            val isRight = offset.x > size.width / 2f
                            val stepSec = prefs.doubleTapSeekSeconds
                            val deltaMs = (if (isRight) stepSec else -stepSec) * 1000L
                            player.seekTo((player.currentPosition + deltaMs).coerceIn(0L, durationMs.coerceAtLeast(Long.MAX_VALUE)))
                            val prev = doubleTapBadge
                            doubleTapBadge = isRight to (if (prev != null && prev.first == isRight) prev.second + stepSec else stepSec)
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        },
                        onLongPress = {
                            if (isLocked) return@detectTapGestures
                            isLongPressBoostActive = true
                            player.playbackParameters = PlaybackParameters(prefs.longPressSpeed)
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                        onPress = {
                            tryAwaitRelease()
                            if (isLongPressBoostActive) {
                                isLongPressBoostActive = false
                                player.playbackParameters = PlaybackParameters(playbackSpeed)
                            }
                        },
                    )
                }
                .pointerInput(isLocked, prefs.gestureSensitivity) {
                    if (isLocked) return@pointerInput
                    detectDragGestures(
                        onDragStart = { start ->
                            if (start.x < 24f || start.x > size.width - 24f || start.y < 36f || start.y > size.height - 36f) { dragMode = 0; return@detectDragGestures }
                            dragMode = 0
                            seekStartPos = player.currentPosition
                            seekAccumMs = 0L
                        },
                        onDragEnd = {
                            if (dragMode == 3) {
                                val finalPos = (seekStartPos + seekAccumMs).coerceIn(0L, durationMs.coerceAtLeast(0L))
                                player.setScrubbingModeEnabled(false)
                                player.seekTo(finalPos)
                                isScrubbing = false
                                viewModel.clearSeekPreview()
                            }
                            dragMode = 0
                        },
                        onDragCancel = {
                            player.setScrubbingModeEnabled(false)
                            isScrubbing = false
                            viewModel.clearSeekPreview()
                            dragMode = 0
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val sens = prefs.gestureSensitivity
                            if (dragMode == 0) {
                                dragMode = if (abs(dragAmount.x) > abs(dragAmount.y) * 1.2f) 3 else if (change.position.x < size.width / 2f) 1 else 2
                            }
                            when (dragMode) {
                                1 -> {
                                    val w = activity?.window ?: return@detectDragGestures
                                    val lp = w.attributes
                                    val cur = if (lp.screenBrightness < 0f) 0.5f else lp.screenBrightness
                                    val next = (cur - (dragAmount.y / size.height) * 1.4f * sens).coerceIn(0.01f, 1.0f)
                                    lp.screenBrightness = next; w.attributes = lp
                                    liquidLevelHud = false to (next * 100).toInt()
                                }
                                2 -> applyVolume200(virtualVolume200 - (dragAmount.y / size.height) * 220f * sens)
                                3 -> {
                                    if (!isScrubbing) {
                                        isScrubbing = true
                                        player.setScrubbingModeEnabled(true)
                                    }
                                    seekAccumMs += ((dragAmount.x / size.width) * 120_000f * sens).toLong()
                                    val target = (seekStartPos + seekAccumMs).coerceIn(0L, durationMs.coerceAtLeast(0L))
                                    scrubTargetMs = target
                                    scrubDeltaMs = seekAccumMs
                                    currentPosMs = target
                                    player.seekTo(target)
                                    viewModel.requestSeekPreview(Uri.parse(mediaUri), target)
                                }
                            }
                        },
                    )
                }
                .pointerInput(isLocked) {
                    if (isLocked) return@pointerInput
                    detectTransformGestures { _, pan, zoom, _ ->
                        if (zoom != 1f || zoomScale > 1.02f) {
                            val rawNext = (zoomScale * zoom).coerceIn(0.5f, 4.0f)
                            val snapped = if (abs(rawNext - 1.0f) < 0.04f) {
                                if (abs(zoomScale - 1.0f) >= 0.04f) PranavHaptics.confirm(hostView)
                                1.0f
                            } else rawNext
                            zoomScale = snapped
                            panOffset = if (zoomScale > 1.02f) panOffset + pan else Offset.Zero
                        }
                    }
                },
        )

        if (isBuffering) CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, modifier = Modifier.align(Alignment.Center))

        // 4. Live 16:9 Seekbar Thumbnail Preview Card (during scrub OR horizontal swipe!)
        if (isScrubbing) {
            val chName = chapters.lastOrNull { it.startMs <= scrubTargetMs }?.title
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 128.dp),
                shape = RoundedCornerShape(16.dp),
                color = Color.Black.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, LocalPranavColors.current.accentCyan.copy(alpha = 0.55f)),
                shadowElevation = 10.dp,
            ) {
                Column(Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .width(176.dp)
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF141821)),
                        contentAlignment = Alignment.Center,
                    ) {
                        val bmp = scrubPreviewBitmap
                        if (bmp != null) {
                            Image(bitmap = bmp.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        } else {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                        }
                    }
                    Text(
                        text = "${FormatUtils.formatDuration(scrubTargetMs)}  (${FormatUtils.formatDelta(scrubDeltaMs)})",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                    )
                    if (!chName.isNullOrBlank()) {
                        Text(chName, style = TabularLabelSmall, color = LocalPranavColors.current.accentCyan, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        // 5. "Ask Before Resuming" Floating Pill
        askResumePromptMs?.let { savedTarget ->
            Surface(
                modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 64.dp),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, LocalPranavColors.current.accentCyan.copy(alpha = 0.5f)),
            ) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Resume from ${FormatUtils.formatDuration(savedTarget)}?", style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { player.seekTo(savedTarget); askResumePromptMs = null }) { Text("Resume") }
                    TextButton(onClick = { askResumePromptMs = null }) { Text("Start Over") }
                }
            }
        }

        FastForwardDropPill(
            visible = isLongPressBoostActive,
            speed = prefs.longPressSpeed,
            modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 18.dp),
        )

        liquidLevelHud?.let { (isVol, pct) ->
            LiquidLevelCapsule(
                isVolume = isVol,
                percent = pct,
                modifier = Modifier
                    .align(if (isVol) Alignment.CenterEnd else Alignment.CenterStart)
                    .padding(horizontal = 24.dp),
            )
        }

        hudText?.let { text ->
            Surface(modifier = Modifier.align(Alignment.Center), shape = RoundedCornerShape(18.dp), color = Color.Black.copy(alpha = 0.78f), border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))) {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text, style = MaterialTheme.typography.titleMedium, color = hudAccentColor)
                    hudSubtext?.let { Text(it, style = TabularLabelSmall, color = Color.White.copy(alpha = 0.78f)) }
                }
            }
        }

        doubleTapBadge?.let { (isRight, secs) ->
            DoubleTapArcRipple(
                isRight = isRight,
                cumulativeSeconds = secs,
                modifier = Modifier.align(if (isRight) Alignment.CenterEnd else Alignment.CenterStart),
            )
        }

        ZoomMagneticPill(
            visible = abs(zoomScale - 1.0f) > 0.05f && !isLocked,
            zoomPercent = (zoomScale * 100).toInt(),
            onReset = { zoomScale = 1.0f; panOffset = Offset.Zero; PranavHaptics.confirm(hostView) },
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 110.dp),
        )

        if (statsVisible) {
            Surface(modifier = Modifier.align(Alignment.TopStart).statusBarsPadding().padding(top = 60.dp, start = 16.dp), shape = RoundedCornerShape(12.dp), color = Color.Black.copy(alpha = 0.75f)) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Stats for Nerds · Pranav v1.0", style = TabularLabelSmall, color = LocalPranavColors.current.accentCyan)
                    Text("Decoder: ${decoderMode.badge} (${resolvedDecoder.badge}) · SW Threads: ${SmartDecoderRouter.optimalSwThreadCount()}", style = TabularLabelSmall, color = Color.White, fontFamily = FontFamily.Monospace)
                    Text("Video: ${videoWidth}×${videoHeight} @ ${"%.2f".format(videoFps)} fps · $videoCodecName", style = TabularLabelSmall, color = Color.White, fontFamily = FontFamily.Monospace)
                    Text("Audio: $audioCodecName · Delay ${audioDelayMs}ms · Boost ${dspSettings.boostPercent}%", style = TabularLabelSmall, color = Color.White, fontFamily = FontFamily.Monospace)
                    Text("BT Connected: $isBtConnected · Night DRC: ${dspSettings.nightMode}", style = TabularLabelSmall, color = Color.White, fontFamily = FontFamily.Monospace)
                }
            }
        }

        if (autoPlayCountdown >= 0) {
            Surface(modifier = Modifier.align(Alignment.Center), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.94f), border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder)) {
                Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Playing Next in ${autoPlayCountdown}s", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TextButton(onClick = { autoPlayCountdown = -1 }) { Text("Cancel") }
                        Button(onClick = { autoPlayCountdown = -1; onPlayNextVideo?.invoke() }) { Text("Play Now") }
                    }
                }
            }
        }

        // 6. Player Controls HUD
        AnimatedVisibility(visible = controlsVisible, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
            if (isLocked) {
                Box(Modifier.fillMaxSize()) {
                    Surface(modifier = Modifier.align(Alignment.CenterStart).padding(20.dp).clickable { isLocked = false }, shape = CircleShape, color = Color.Black.copy(alpha = 0.72f), border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))) {
                        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.LockOpen, "Unlock", tint = Color.White, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Unlock", style = MaterialTheme.typography.labelLarge, color = Color.White)
                        }
                    }
                }
            } else {
                Box(Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter).background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.84f), Color.Transparent))).statusBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = Color.White) }
                        Text(mediaTitle, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Surface(
                            modifier = Modifier.padding(horizontal = 4.dp).clip(RoundedCornerShape(8.dp)).clickable { activeSheet = ActivePlayerSheet.DECODER },
                            color = LocalPranavColors.current.accentCyan.copy(alpha = 0.22f),
                            border = BorderStroke(1.dp, LocalPranavColors.current.accentCyan),
                        ) {
                            Text(decoderMode.badge, style = TabularLabelSmall, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                        }
                        IconButton(onClick = { activeSheet = ActivePlayerSheet.AUDIO_AND_DSP }) { Icon(Icons.Rounded.Audiotrack, "Audio & EQ", tint = Color.White) }
                        IconButton(onClick = { activeSheet = ActivePlayerSheet.SUBTITLES }) { Icon(Icons.Rounded.Subtitles, "Subtitles", tint = Color.White) }
                        if (!isVaultItem) {
                            IconButton(onClick = ::launchPopupPlayer) { Icon(Icons.Rounded.PictureInPictureAlt, "MX Pop-Up Video", tint = Color.White) }
                        }
                        IconButton(onClick = { activeSheet = ActivePlayerSheet.TOOLS }) { Icon(Icons.Rounded.MoreVert, "More tools", tint = Color.White) }
                    }

                    Row(modifier = Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(26.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { player.seekTo((player.currentPosition - prefs.doubleTapSeekSeconds * 1000L).coerceAtLeast(0L)) }, modifier = Modifier.size(52.dp)) {
                            Icon(Icons.Rounded.Replay10, "Rewind", tint = Color.White, modifier = Modifier.size(34.dp))
                        }
                        MorphingPlayPauseButton(
                            isPlaying = isPlaying,
                            onClick = { if (player.isPlaying) player.pause() else player.play() },
                            buttonSize = 66.dp,
                        )
                        IconButton(onClick = { player.seekTo((player.currentPosition + prefs.doubleTapSeekSeconds * 1000L).coerceAtMost(durationMs.coerceAtLeast(Long.MAX_VALUE))) }, modifier = Modifier.size(52.dp)) {
                            Icon(Icons.Rounded.Forward10, "Forward", tint = Color.White, modifier = Modifier.size(34.dp))
                        }
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter).background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f)))).navigationBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        GlowingVideoSeekbar(
                            positionMs = currentPosMs,
                            durationMs = durationMs,
                            chapters = chapters,
                            onScrubStart = { target ->
                                seekStartPos = player.currentPosition
                                isScrubbing = true
                                player.setScrubbingModeEnabled(true)
                                currentPosMs = target
                                scrubTargetMs = target
                                scrubDeltaMs = target - seekStartPos
                                player.seekTo(target)
                                viewModel.requestSeekPreview(Uri.parse(mediaUri), target)
                            },
                            onScrubMove = { target ->
                                currentPosMs = target
                                scrubTargetMs = target
                                scrubDeltaMs = target - seekStartPos
                                player.seekTo(target)
                                viewModel.requestSeekPreview(Uri.parse(mediaUri), target)
                            },
                            onScrubEnd = { target ->
                                player.setScrubbingModeEnabled(false)
                                player.seekTo(target)
                                isScrubbing = false
                                viewModel.clearSeekPreview()
                            },
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(FormatUtils.formatDuration(currentPosMs), style = TabularLabelSmall, color = Color.White)
                            Text(
                                text = if (showRemainingTime) "-${FormatUtils.formatDuration((durationMs - currentPosMs).coerceAtLeast(0L))}" else FormatUtils.formatDuration(durationMs),
                                style = TabularLabelSmall,
                                color = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.clickable { showRemainingTime = !showRemainingTime }.padding(4.dp),
                            )
                        }
                        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { isLocked = true }) { Icon(Icons.Rounded.Lock, "Lock", tint = Color.White) }
                            IconButton(onClick = {
                                val modes = AspectRatioMode.entries
                                aspectRatioMode = modes[(modes.indexOf(aspectRatioMode) + 1) % modes.size]
                                hudText = "Aspect: ${aspectRatioMode.label}"
                            }) { Icon(Icons.Rounded.AspectRatio, "Aspect", tint = Color.White) }
                            TextButton(onClick = { activeSheet = ActivePlayerSheet.SPEED }) { Text("%.2g×".format(playbackSpeed), style = MaterialTheme.typography.labelLarge, color = Color.White) }
                            IconButton(onClick = { activeSheet = ActivePlayerSheet.SYNC }) { Icon(Icons.Rounded.Sync, "Sync", tint = Color.White) }
                            IconButton(onClick = { val pos = player.currentPosition; player.pause(); onPlayAsBackgroundAudio(mediaUri, mediaTitle, pos) }) { Icon(Icons.Rounded.Headphones, "Play as Audio", tint = Color.White) }
                            if (hasNextVideo && onPlayNextVideo != null) {
                                IconButton(onClick = onPlayNextVideo) { Icon(Icons.Rounded.SkipNext, "Next", tint = Color.White) }
                            }
                        }
                    }
                }
            }
        }

        // 7. Adaptive Non-Pausing Sheets
        if (activeSheet != ActivePlayerSheet.NONE) {
            Box(Modifier.fillMaxSize(), contentAlignment = if (isLandscape) Alignment.CenterEnd else Alignment.BottomCenter) {
                when (activeSheet) {
                    ActivePlayerSheet.DECODER -> AdaptivePlayerSheet(isLandscape, "Decoder Mode", { activeSheet = ActivePlayerSheet.NONE }) {
                        DecoderMode.entries.forEach { mode ->
                            Row(Modifier.fillMaxWidth().clickable { switchDecoderSafely(mode); activeSheet = ActivePlayerSheet.NONE }.padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${mode.badge} · ${mode.label}", color = if (decoderMode == mode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                                if (decoderMode == mode) Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    ActivePlayerSheet.AUDIO_AND_DSP -> AdaptivePlayerSheet(isLandscape, "Audio & Rust DSP", { activeSheet = ActivePlayerSheet.NONE }) {
                        AudioAndDspSheetContent(
                            audioTracks = embeddedAudioTracks,
                            dsp = dspSettings,
                            activePreset = eqPreset,
                            onSelectAudioTrack = { opt ->
                                val group = player.currentTracks.groups.getOrNull(opt.groupIndex)?.mediaTrackGroup ?: return@AudioAndDspSheetContent
                                player.trackSelectionParameters = player.trackSelectionParameters.buildUpon().setOverrideForType(TrackSelectionOverride(group, opt.trackIndex)).build()
                            },
                            onUpdateDsp = { updated, preset ->
                                dspSettings = updated; eqPreset = preset
                                viewModel.sessionManager.rustAudioProcessor?.updateSettings(updated)
                                viewModel.sessionManager.applyAudioOffloadPolicy(player, updated)
                                viewModel.saveDspSettings(preset, updated.eqBandsDb, updated.bassBoostDb, updated.nightMode, updated.downmixMode)
                            },
                        )
                    }
                    ActivePlayerSheet.SUBTITLES -> AdaptivePlayerSheet(isLandscape, "Subtitles & Dual Sub", { activeSheet = ActivePlayerSheet.NONE }) {
                        SubtitlesSheetContent(
                            embeddedTracks = embeddedSubTracks,
                            primaryExternal = primaryExtSub,
                            secondaryExternal = secondaryExtSub,
                            appearance = prefs.subtitleAppearance,
                            onSelectEmbedded = { opt ->
                                val b = player.trackSelectionParameters.buildUpon()
                                if (opt == null) b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                                else {
                                    val g = player.currentTracks.groups.getOrNull(opt.groupIndex)?.mediaTrackGroup ?: return@SubtitlesSheetContent
                                    b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false).setOverrideForType(TrackSelectionOverride(g, opt.trackIndex))
                                }
                                player.trackSelectionParameters = b.build()
                            },
                            onPickPrimaryExternal = { pickPrimarySub.launch(arrayOf("*/*")) },
                            onPickSecondaryExternal = { pickSecondarySub.launch(arrayOf("*/*")) },
                            onClearExternal = { viewModel.clearExternalSubtitle(it) },
                            onUpdateAppearance = viewModel::saveSubtitleAppearance,
                        )
                    }
                    ActivePlayerSheet.SPEED -> AdaptivePlayerSheet(isLandscape, "Playback Speed", { activeSheet = ActivePlayerSheet.NONE }) {
                        Text("Speed: %.2f× (Pitch Corrected)".format(playbackSpeed), style = MaterialTheme.typography.titleMedium)
                        Slider(value = playbackSpeed, onValueChange = { playbackSpeed = (it * 20).toInt() / 20f; player.playbackParameters = PlaybackParameters(playbackSpeed) }, valueRange = 0.25f..4.0f)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f).forEach { sp ->
                                FilterChip(selected = abs(playbackSpeed - sp) < 0.02f, onClick = { playbackSpeed = sp; player.playbackParameters = PlaybackParameters(sp) }, label = { Text("${sp}×") })
                            }
                        }
                    }
                    ActivePlayerSheet.SYNC -> AdaptivePlayerSheet(isLandscape, "Audio & Subtitle Sync", { activeSheet = ActivePlayerSheet.NONE }) {
                        SyncSheetContent(
                            audioDelayMs = audioDelayMs,
                            subtitleDelayMs = subtitleDelayMs,
                            isBluetoothConnected = isBtConnected,
                            savedBtDelayMs = prefs.bluetoothAudioDelayMs,
                            onAudioDelayChange = { ms ->
                                audioDelayMs = ms
                                if (!isBtConnected) perVideoBaseAudioDelayMs = ms
                                viewModel.sessionManager.audioDelaySink?.setAudioDelayMs(ms)
                            },
                            onSaveBtPreset = { ms -> viewModel.saveBluetoothDelay(ms); hudText = "Bluetooth Preset Saved (${ms}ms)" },
                            onSubtitleDelayChange = { ms -> subtitleDelayMs = ms; viewModel.reapplySubtitleTiming(ms, 0.0, 0.0) },
                            onApplySubtitleFps = { s, d -> viewModel.reapplySubtitleTiming(subtitleDelayMs, s, d); hudText = "Subtitle FPS Converted" },
                        )
                    }
                    ActivePlayerSheet.TOOLS -> AdaptivePlayerSheet(isLandscape, "VLC Pro Tools", { activeSheet = ActivePlayerSheet.NONE }) {
                        ProToolsSheetContent(
                            abLoopA = abLoopA.takeIf { it >= 0L },
                            abLoopB = abLoopB.takeIf { it >= 0L },
                            repeatMode = repeatMode,
                            ultraDimAlpha = ultraDimAlpha,
                            mirrorFlip = mirrorFlip,
                            videoRotationDeg = videoRotationDeg,
                            statsVisible = statsVisible,
                            onSetLoopA = { abLoopA = player.currentPosition },
                            onSetLoopB = { abLoopB = player.currentPosition },
                            onClearAbLoop = { abLoopA = -1L; abLoopB = -1L },
                            onCycleRepeat = { repeatMode = (repeatMode + 1) % 3 },
                            onFrameStep = { player.pause(); player.seekTo((player.currentPosition + 33L).coerceAtMost(durationMs.coerceAtLeast(Long.MAX_VALUE))) },
                            onScreenshot = { activeSheet = ActivePlayerSheet.NONE; captureSurfaceFrame(asThumbnail = false) },
                            onSetFrameAsThumbnail = { activeSheet = ActivePlayerSheet.NONE; captureSurfaceFrame(asThumbnail = true) },
                            onRotate90 = { videoRotationDeg = (videoRotationDeg + 90) % 360 },
                            onToggleMirror = { mirrorFlip = !mirrorFlip },
                            onUltraDimChange = { ultraDimAlpha = it },
                            onToggleStats = { statsVisible = !statsVisible },
                            onOpenColorFilters = { activeSheet = ActivePlayerSheet.COLOR_FILTERS },
                            onOpenChapters = { activeSheet = ActivePlayerSheet.CHAPTERS_BOOKMARKS },
                            onOpenSleepTimer = { activeSheet = ActivePlayerSheet.SLEEP_TIMER },
                            onPlayAsAudio = { val pos = player.currentPosition; player.pause(); onPlayAsBackgroundAudio(mediaUri, mediaTitle, pos) },
                        )
                    }
                    ActivePlayerSheet.COLOR_FILTERS -> AdaptivePlayerSheet(isLandscape, "Video Color Filters", { activeSheet = ActivePlayerSheet.NONE }) {
                        ColorFiltersSheetContent(colorFilters) { colorFilters = it }
                    }
                    ActivePlayerSheet.CHAPTERS_BOOKMARKS -> AdaptivePlayerSheet(isLandscape, "Chapters & Bookmarks", { activeSheet = ActivePlayerSheet.NONE }) {
                        ChaptersAndBookmarksSheetContent(chapters, bookmarks, currentPosMs, { player.seekTo(it); activeSheet = ActivePlayerSheet.NONE }, { viewModel.addBookmark(mediaKey, it, "Bookmark ${bookmarks.size + 1}") }, viewModel::deleteBookmark)
                    }
                    ActivePlayerSheet.SLEEP_TIMER -> AdaptivePlayerSheet(isLandscape, "Sleep Timer (5s Fade)", { activeSheet = ActivePlayerSheet.NONE }) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0, 15, 30, 45, 60, 90).forEach { m ->
                                FilterChip(selected = false, onClick = { sleepTimerEndMs = if (m == 0) 0L else System.currentTimeMillis() + m * 60_000L; player.volume = 1f; hudText = if (m == 0) "Sleep Timer Off" else "Sleep Timer: ${m}m"; activeSheet = ActivePlayerSheet.NONE }, label = { Text(if (m == 0) "Off" else "$m min") })
                            }
                        }
                    }
                    ActivePlayerSheet.NONE -> Unit
                }
            }
        }
    }
}

@Composable
private fun SubtitleTextPill(text: String, appearance: com.pranavplayer.app.core.datastore.SubtitleAppearance, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = RoundedCornerShape(8.dp), color = Color.Black.copy(alpha = appearance.backgroundAlpha)) {
        Text(
            text = text,
            color = Color(appearance.textColorArgb),
            fontSize = appearance.fontSizeSp.sp,
            fontWeight = if (appearance.bold) FontWeight.Bold else FontWeight.Medium,
            fontStyle = if (appearance.italic) FontStyle.Italic else FontStyle.Normal,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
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
