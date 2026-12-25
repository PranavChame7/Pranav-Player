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
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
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
    val showName: String? = null,
    val fallbackDurationMs: Long = 0L,
    val isVaultItem: Boolean = false,
    val decoderMode: DecoderMode = DecoderMode.AUTO,
    val siblingUris: List<Triple<String, String, String>> = emptyList(),
    val siblingIndex: Int = -1,
)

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
    private var _rustProcessor: RustAudioProcessor? = null
    private var _delaySink: BidirectionalAudioDelaySink? = null
    private var _usesCustomAudioPipeline: Boolean = false

    private val _activeMeta = MutableStateFlow<ActiveVideoSessionMeta?>(null)
    val activeMeta: StateFlow<ActiveVideoSessionMeta?> = _activeMeta.asStateFlow()

    private val _isPopupActive = MutableStateFlow(false)
    val isPopupActive: StateFlow<Boolean> = _isPopupActive.asStateFlow()

    private val _externalSubCues = MutableStateFlow<List<SubtitleCue>>(emptyList())
    val externalSubCues: StateFlow<List<SubtitleCue>> = _externalSubCues.asStateFlow()

    val currentPlayer: ExoPlayer? get() = _player
    val rustAudioProcessor: RustAudioProcessor? get() = _rustProcessor
    val audioDelaySink: BidirectionalAudioDelaySink? get() = _delaySink
    val usesCustomAudioPipeline: Boolean get() = _usesCustomAudioPipeline

    init {
        engineCoordinator.registerVideoTeardown { forceReleaseAll() }
    }

    fun acquireOrCreatePlayer(
        meta: ActiveVideoSessionMeta,
        initialDsp: DspSettings,
        initialAudioDelayMs: Long,
        exactFrameSeek: Boolean = false,
        forceRecreate: Boolean = false,
        requireCustomAudioPipeline: Boolean = false,
    ): Pair<ExoPlayer, Boolean> {
        engineCoordinator.activateVideoEngine()

        val needCustomAudio = requireCustomAudioPipeline || !initialDsp.isFlatBypass || initialAudioDelayMs != 0L
        val existing = _player
        val existingMeta = _activeMeta.value
        val canReuse = !forceRecreate &&
            existing != null &&
            existingMeta != null &&
            existingMeta.mediaKey == meta.mediaKey &&
            existingMeta.decoderMode == meta.decoderMode &&
            (!needCustomAudio || _usesCustomAudioPipeline)

        if (canReuse && existing != null) {
            _activeMeta.value = meta
            existing.setSeekParameters(if (exactFrameSeek) SeekParameters.EXACT else SeekParameters.CLOSEST_SYNC)
            return existing to true
        }

        releaseInternal(savePosition = false, markIdle = false)

        val extMode = when (meta.decoderMode) {
            DecoderMode.SW -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
            DecoderMode.HW_PLUS, DecoderMode.AUTO -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
            DecoderMode.HW -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF
        }

        val renderersFactory = if (needCustomAudio) {
            val processor = RustAudioProcessor(initialDsp)
            _rustProcessor = processor
            _usesCustomAudioPipeline = true
            object : NextRenderersFactory(appContext) {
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
        } else {
            _rustProcessor = null
            _delaySink = null
            _usesCustomAudioPipeline = false
            NextRenderersFactory(appContext)
                .setExtensionRendererMode(extMode)
                .setEnableDecoderFallback(true)
        }

        val dataSourceFactory = DefaultDataSource.Factory(appContext)
        val extractorsFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setConstantBitrateSeekingAlwaysEnabled(true)

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(2_500, 15_000, 500, 1_000)
            .setBackBuffer(5_000, true)
            .build()

        val built = ExoPlayer.Builder(appContext, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory))
            .setLoadControl(loadControl)
            .setSeekParameters(if (exactFrameSeek) SeekParameters.EXACT else SeekParameters.CLOSEST_SYNC)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        applyAudioOffloadPolicy(built, initialDsp)
        _player = built
        _activeMeta.value = meta
        return built to false
    }

    fun applySeekParameters(player: ExoPlayer, exactFrameSeek: Boolean) {
        player.setSeekParameters(if (exactFrameSeek) SeekParameters.EXACT else SeekParameters.CLOSEST_SYNC)
    }

    fun applyAudioOffloadPolicy(player: ExoPlayer, dsp: DspSettings) {
        val offloadMode = if (dsp.isFlatBypass && !_usesCustomAudioPipeline) {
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

    fun updateExternalSubCues(cues: List<SubtitleCue>) { _externalSubCues.value = cues }
    fun setPopupActive(active: Boolean) { _isPopupActive.value = active }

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
        player.setMediaItem(MediaItem.fromUri(Uri.parse(uri)), 0L)
        player.prepare()
        player.playWhenReady = true
        return true
    }

    fun persistCurrentPositionNow() {
        val player = _player ?: return
        val meta = _activeMeta.value ?: return
        if (meta.isVaultItem || meta.mediaKey.isBlank()) return
        val pos = player.currentPosition.coerceAtLeast(0L)
        val dur = player.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: meta.fallbackDurationMs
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
        if (!_isPopupActive.value) releaseInternal(savePosition = true, markIdle = true)
    }

    fun forceReleaseAll() {
        _isPopupActive.value = false
        releaseInternal(savePosition = true, markIdle = true)
    }

    private fun releaseInternal(savePosition: Boolean, markIdle: Boolean) {
        if (savePosition) persistCurrentPositionNow()
        _player?.run { clearVideoSurface(); release() }
        _player = null
        _rustProcessor = null
        _delaySink = null
        _usesCustomAudioPipeline = false
        _externalSubCues.value = emptyList()
        _activeMeta.value = null
        thumbnailManager.clearScrubPreviewCache()
        if (markIdle) engineCoordinator.markVideoIdle()
    }
}
