package com.pranavplayer.app.core.media

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.preload.DefaultPreloadManager
import androidx.media3.exoplayer.source.preload.TargetPreloadStatusControl
import com.pranavplayer.app.core.database.PlaybackStateDao
import com.pranavplayer.app.core.datastore.DecoderMode
import com.pranavplayer.core.nativebridge.BidirectionalAudioDelaySink
import com.pranavplayer.core.nativebridge.DspSettings
import com.pranavplayer.core.nativebridge.RustAudioProcessor
import com.pranavplayer.core.nativebridge.SubtitleCue
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

data class ActiveVideoSessionMeta(
    val mediaUri: String,
    val mediaTitle: String,
    val rawFileName: String,
    val mediaKey: String,
    val absolutePath: String? = null,
    val headersJson: String = "{}",
    val isVaultItem: Boolean = false,
    val decoderMode: DecoderMode = DecoderMode.AUTO,
    val siblingUris: List<Triple<String, String, String>> = emptyList(),
    val siblingIndex: Int = -1,
)

/**
 * Flagship Video Session Coordinator:
 * - Mutual exclusion via RuntimeEngineCoordinator (cleanly tears down Music when Video activates)
 * - Media3 DefaultPreloadManager pre-warming the next episode (3s range) within bounded RAM limits
 * - High-speed DefaultLoadControl with 15s back-buffer for instant seek-back/seek-forward
 * - Smart Audio Offload fast-path when Rust DSP is flat/off, seamless hot-activation on EQ/Boost
 * - Zero-reload handoff between Fullscreen VideoPlayerScreen and MX floating PopupVideoService
 */
@OptIn(UnstableApi::class)
@Singleton
class SharedVideoSessionManager @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val playbackStateDao: PlaybackStateDao,
    private val engineCoordinator: RuntimeEngineCoordinator,
    private val thumbnailManager: ThumbnailManager,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var _player: ExoPlayer? = null
    private var _preloadManager: DefaultPreloadManager? = null
    private var _preloadControl: NextEpisodePreloadControl? = null
    private var _rustProcessor: RustAudioProcessor? = null
    private var _delaySink: BidirectionalAudioDelaySink? = null

    private val _activeMeta = MutableStateFlow<ActiveVideoSessionMeta?>(null)
    val activeMeta: StateFlow<ActiveVideoSessionMeta?> = _activeMeta.asStateFlow()

    private val _isPopupActive = MutableStateFlow(false)
    val isPopupActive: StateFlow<Boolean> = _isPopupActive.asStateFlow()

    private val _externalSubCues = MutableStateFlow<List<SubtitleCue>>(emptyList())
    val externalSubCues: StateFlow<List<SubtitleCue>> = _externalSubCues.asStateFlow()

    val currentPlayer: ExoPlayer? get() = _player
    val rustAudioProcessor: RustAudioProcessor? get() = _rustProcessor
    val audioDelaySink: BidirectionalAudioDelaySink? get() = _delaySink

    init {
        engineCoordinator.registerVideoTeardown {
            forceReleaseAll()
        }
    }

    fun acquireOrCreatePlayer(
        meta: ActiveVideoSessionMeta,
        initialDsp: DspSettings,
        initialAudioDelayMs: Long,
        forceRecreate: Boolean = false,
    ): Pair<ExoPlayer, Boolean> {
        // Dedicate 100% of media resources exclusively to the Video Engine
        engineCoordinator.activateVideoEngine()

        val existing = _player
        val existingMeta = _activeMeta.value
        val canReuse = !forceRecreate &&
            existing != null &&
            existingMeta != null &&
            existingMeta.mediaKey == meta.mediaKey &&
            existingMeta.decoderMode == meta.decoderMode

        if (canReuse && existing != null) {
            _activeMeta.value = meta
            preloadUpcomingSibling(meta)
            return existing to true
        }

        releaseInternal(savePosition = false, markIdle = false)

        val extMode = when (meta.decoderMode) {
            DecoderMode.SW -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
            DecoderMode.HW_PLUS, DecoderMode.AUTO -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
            DecoderMode.HW -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF
        }

        val processor = RustAudioProcessor(initialDsp)
        _rustProcessor = processor

        val renderersFactory = object : NextRenderersFactory(appContext) {
            override fun buildAudioSink(
                ctx: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink {
                val baseSink = DefaultAudioSink.Builder(ctx)
                    .setEnableFloatOutput(false)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(processor))
                    .build()
                return BidirectionalAudioDelaySink(baseSink).also {
                    it.setAudioDelayMs(initialAudioDelayMs)
                    _delaySink = it
                }
            }
        }.setExtensionRendererMode(extMode).setEnableDecoderFallback(true)

        val dataSourceFactory = DefaultDataSource.Factory(appContext)

        // Generous flagship buffers + 15s back-buffer for instant seek-back/seek-forward without rebuffering
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 20_000,
                /* maxBufferMs = */ 50_000,
                /* bufferForPlaybackMs = */ 1_200,
                /* bufferForPlaybackAfterRebufferMs = */ 2_500,
            )
            .setBackBuffer(15_000, true)
            .build()

        val preloadControl = NextEpisodePreloadControl()
        _preloadControl = preloadControl

        val preloadBuilder = DefaultPreloadManager.Builder(appContext, preloadControl)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setRenderersFactory(renderersFactory)
            .setLoadControl(loadControl)

        val preloadManager = preloadBuilder.build()
        _preloadManager = preloadManager

        val exoBuilder = ExoPlayer.Builder(appContext, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setLoadControl(loadControl)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)

        val built = preloadBuilder.buildExoPlayer(exoBuilder)
        applyAudioOffloadPolicy(built, initialDsp)

        _player = built
        _activeMeta.value = meta
        preloadUpcomingSibling(meta)
        return built to false
    }

    /**
     * Retrieves a preloaded MediaSource from DefaultPreloadManager if warm, or returns null for direct fallback.
     */
    fun consumePreloadedMediaSource(mediaItem: MediaItem): MediaSource? =
        runCatching { _preloadManager?.getMediaSource(mediaItem) }.getOrNull()

    fun applyAudioOffloadPolicy(player: ExoPlayer, dsp: DspSettings) {
        val offloadMode = if (dsp.isFlatBypass) {
            TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
        } else {
            TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED
        }
        val offloadPrefs = TrackSelectionParameters.AudioOffloadPreferences.Builder()
            .setAudioOffloadMode(offloadMode)
            .build()
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setAudioOffloadPreferences(offloadPrefs)
            .build()
    }

    fun preloadUpcomingSibling(meta: ActiveVideoSessionMeta) {
        val pm = _preloadManager ?: return
        val ctrl = _preloadControl ?: return
        if (meta.isVaultItem || meta.siblingUris.isEmpty() || meta.siblingIndex < 0) return
        runCatching {
            pm.reset()
            ctrl.currentPlayingIndex = meta.siblingIndex
            val nextIdx = meta.siblingIndex + 1
            if (nextIdx in meta.siblingUris.indices) {
                val nextUri = meta.siblingUris[nextIdx].first
                pm.add(MediaItem.fromUri(Uri.parse(nextUri)), nextIdx)
            }
            pm.setCurrentPlayingIndex(meta.siblingIndex)
            pm.invalidate()
        }
    }

    fun updateExternalSubCues(cues: List<SubtitleCue>) {
        _externalSubCues.value = cues
    }

    fun setPopupActive(active: Boolean) {
        _isPopupActive.value = active
    }

    fun switchSiblingInPopup(delta: Int): Boolean {
        val meta = _activeMeta.value ?: return false
        val player = _player ?: return false
        if (meta.siblingUris.isEmpty() || meta.siblingIndex < 0) return false
        val nextIdx = (meta.siblingIndex + delta).coerceIn(0, meta.siblingUris.lastIndex)
        if (nextIdx == meta.siblingIndex) return false
        persistCurrentPositionNow()
        val (uri, title, key) = meta.siblingUris[nextIdx]
        val updatedMeta = meta.copy(mediaUri = uri, mediaTitle = title, rawFileName = title, mediaKey = key, siblingIndex = nextIdx)
        _activeMeta.value = updatedMeta
        val mediaItem = MediaItem.fromUri(Uri.parse(uri))
        val preloaded = consumePreloadedMediaSource(mediaItem)
        if (preloaded != null) player.setMediaSource(preloaded, 0L) else player.setMediaItem(mediaItem, 0L)
        player.prepare()
        player.playWhenReady = true
        preloadUpcomingSibling(updatedMeta)
        return true
    }

    fun persistCurrentPositionNow() {
        val player = _player ?: return
        val meta = _activeMeta.value ?: return
        if (meta.isVaultItem || meta.mediaKey.isBlank()) return
        val pos = player.currentPosition.coerceAtLeast(0L)
        val dur = player.duration.coerceAtLeast(0L)
        val watched = dur > 0L && (pos.toFloat() / dur.toFloat()) >= 0.95f
        scope.launch {
            playbackStateDao.updateProgress(
                mediaKey = meta.mediaKey,
                positionMs = if (watched) 0L else pos,
                durationMs = dur,
                playedAt = System.currentTimeMillis(),
                isWatched = watched,
            )
        }
    }

    fun releaseIfNotInPopup() {
        if (!_isPopupActive.value) {
            releaseInternal(savePosition = true, markIdle = true)
        }
    }

    fun forceReleaseAll() {
        _isPopupActive.value = false
        releaseInternal(savePosition = true, markIdle = true)
    }

    private fun releaseInternal(savePosition: Boolean, markIdle: Boolean) {
        if (savePosition) persistCurrentPositionNow()
        runCatching { _preloadManager?.release() }
        _preloadManager = null
        _preloadControl = null
        _player?.run {
            setScrubbingModeEnabled(false)
            clearVideoSurface()
            release()
        }
        _player = null
        _rustProcessor = null
        _delaySink = null
        _externalSubCues.value = emptyList()
        _activeMeta.value = null
        thumbnailManager.clearScrubPreviewCache()
        if (markIdle) engineCoordinator.markVideoIdle()
    }

    private class NextEpisodePreloadControl :
        TargetPreloadStatusControl<Int, DefaultPreloadManager.PreloadStatus> {
        @Volatile
        var currentPlayingIndex: Int = C.INDEX_UNSET

        override fun getTargetPreloadStatus(rankingData: Int): DefaultPreloadManager.PreloadStatus {
            if (currentPlayingIndex == C.INDEX_UNSET) {
                return DefaultPreloadManager.PreloadStatus.PRELOAD_STATUS_NOT_PRELOADED
            }
            return when (rankingData - currentPlayingIndex) {
                1 -> DefaultPreloadManager.PreloadStatus.specifiedRangeLoaded(3_000L)
                else -> DefaultPreloadManager.PreloadStatus.PRELOAD_STATUS_NOT_PRELOADED
            }
        }
    }
}
