package com.pranavplayer.app.core.media

import android.app.ActivityManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import com.pranavplayer.app.MainActivity
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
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
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class PlayerSessionResult(
    val player: ExoPlayer,
    val reusedFromPopup: Boolean,
    val resolvedDecoderMode: DecoderMode = DecoderMode.HW_PLUS,
)

data class PopupSiblingItem(
    val uri: String,
    val title: String,
    val rawFileName: String,
    val mediaKey: String,
    val absolutePath: String? = null,
    val showName: String? = null,
    val durationMs: Long = 0L,
    val fileSizeBytes: Long = 0L,
)

data class ActiveVideoSessionMeta(
    val mediaUri: String,
    val mediaTitle: String,
    val rawFileName: String,
    val mediaKey: String,
    val absolutePath: String? = null,
    val showName: String? = null,
    val fallbackDurationMs: Long = 0L,
    val fileSizeBytes: Long = 0L,
    val isVaultItem: Boolean = false,
    val decoderMode: DecoderMode = DecoderMode.AUTO,
    val width: Int = 0,
    val height: Int = 0,
    val videoCodecBadge: String? = null,
    val audioCodecBadge: String? = null,
    val bitDepth: Int? = null,
    val siblings: List<PopupSiblingItem> = emptyList(),
    val siblingIndex: Int = -1,
)

/**
 * Media3 + NextLib Local Video Session Coordinator:
 * - Permanently wires RustAudioProcessor (zero-JNI bypass when flat) + BidirectionalAudioDelaySink (identity when 0ms),
 *   so Volume Boost (101–200%), 10-band EQ, Bass Boost, Night Mode, and Audio Delay apply LIVE with ZERO player rebuilds
 *   and ZERO resets to 00:00.
 * - Uses SeekableLocalExtractorsFactory(fileSizeBytes) so unindexed & broken-Cues MKV movies always seek accurately.
 * - Lean local-file buffering (2.5s / 15s / 500ms) + SeekParameters.PREVIOUS_SYNC default for instant startup & seeks.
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
    private var _mediaSession: MediaSession? = null
    private var _rustProcessor: RustAudioProcessor? = null
    private var _delaySink: BidirectionalAudioDelaySink? = null
    @Volatile
    private var awaitingResumeChoice: Boolean = false

    private val _activeMeta = MutableStateFlow<ActiveVideoSessionMeta?>(null)
    val activeMeta: StateFlow<ActiveVideoSessionMeta?> = _activeMeta.asStateFlow()

    private val _isPopupActive = MutableStateFlow(false)
    val isPopupActive: StateFlow<Boolean> = _isPopupActive.asStateFlow()

    private val _externalSubCues = MutableStateFlow<List<SubtitleCue>>(emptyList())
    val externalSubCues: StateFlow<List<SubtitleCue>> = _externalSubCues.asStateFlow()

    val currentPlayer: ExoPlayer? get() = _player
    val videoMediaSession: MediaSession? get() = _mediaSession
    val rustAudioProcessor: RustAudioProcessor? get() = _rustProcessor
    val audioDelaySink: BidirectionalAudioDelaySink? get() = _delaySink

    fun setAwaitingResumeChoice(awaiting: Boolean) {
        awaitingResumeChoice = awaiting
    }

    fun buildVideoMediaItem(uri: Uri, meta: ActiveVideoSessionMeta): MediaItem {
        val metadata = if (meta.isVaultItem) {
            MediaMetadata.Builder()
                .setTitle("Private Video")
                .setSubtitle("Pranav Player")
                .build()
        } else {
            MediaMetadata.Builder()
                .setTitle(meta.mediaTitle.ifBlank { meta.rawFileName.substringBeforeLast('.') })
                .setSubtitle(meta.showName ?: "Pranav Player")
                .build()
        }
        return MediaItem.Builder()
            .setMediaId(meta.mediaKey.ifBlank { uri.toString() })
            .setUri(uri)
            .setMediaMetadata(metadata)
            .build()
    }

    init {
        engineCoordinator.registerVideoTeardown { forceReleaseAll() }
    }

    fun acquireOrCreatePlayer(
        meta: ActiveVideoSessionMeta,
        initialDsp: DspSettings,
        initialAudioDelayMs: Long,
        exactFrameSeek: Boolean = false,
        forceRecreate: Boolean = false,
    ): PlayerSessionResult {
        engineCoordinator.activateVideoEngine()

        val resolvedDecoder = SmartDecoderRouter.resolveDecoderMode(
            requested = meta.decoderMode,
            width = meta.width,
            height = meta.height,
            videoCodecBadge = meta.videoCodecBadge,
            audioCodecBadge = meta.audioCodecBadge,
            bitDepth = meta.bitDepth,
            rawFileName = meta.rawFileName,
        )

        val existing = _player
        val existingMeta = _activeMeta.value
        val canReuse = !forceRecreate &&
            existing != null &&
            existingMeta != null &&
            existingMeta.mediaKey == meta.mediaKey &&
            existingMeta.decoderMode == meta.decoderMode

        if (canReuse && existing != null) {
            _activeMeta.value = meta
            existing.setSeekParameters(if (exactFrameSeek) SeekParameters.EXACT else SeekParameters.PREVIOUS_SYNC)
            return PlayerSessionResult(existing, true, resolvedDecoder)
        }

        releaseInternal(savePosition = false, markIdle = false)

        val extMode = when (resolvedDecoder) {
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

        val resolvedFileSize = resolveFileSizeBytes(meta.absolutePath, meta.fileSizeBytes)
        // Routes pranavvault:// URIs through seekable EncryptedVaultDataSource and local files through DefaultDataSource
        val dataSourceFactory = VaultAwareDataSourceFactory(appContext)
        val extractorsFactory = SeekableLocalExtractorsFactory(resolvedFileSize)

        // Phase 1.7: Bounded RAM LoadControl — scales down on low-memory devices so 60+ Mbps 4K never OOMs
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val isLowRam = am?.isLowRamDevice == true || (am?.memoryClass ?: 256) < 256
        val targetBufferBytes = if (isLowRam) 48 * 1024 * 1024 else 96 * 1024 * 1024
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 15_000,
                /* maxBufferMs = */ 50_000,
                /* bufferForPlaybackMs = */ 500,
                /* bufferForPlaybackAfterRebufferMs = */ 1_500,
            )
            .setTargetBufferBytes(targetBufferBytes)
            .setPrioritizeTimeOverSizeThresholds(false)
            .setBackBuffer(/* backBufferDurationMs = */ 5_000, /* retainBackBufferFromKeyframe = */ true)
            .build()

        val built = ExoPlayer.Builder(appContext, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory))
            .setLoadControl(loadControl)
            .setSeekParameters(if (exactFrameSeek) SeekParameters.EXACT else SeekParameters.PREVIOUS_SYNC)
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

        val sessionIntent = PendingIntent.getActivity(
            appContext,
            401,
            Intent(appContext, MainActivity::class.java).apply { addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP) },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        _mediaSession = runCatching {
            MediaSession.Builder(appContext, built)
                .setId("pranav_video_session")
                .setSessionActivity(sessionIntent)
                .build()
        }.getOrNull()

        _player = built
        _activeMeta.value = meta
        return PlayerSessionResult(built, false, resolvedDecoder)
    }

    private fun resolveFileSizeBytes(absolutePath: String?, fallbackBytes: Long): Long {
        if (!absolutePath.isNullOrBlank()) {
            val len = runCatching { File(absolutePath).takeIf { it.exists() && it.isFile }?.length() ?: 0L }.getOrDefault(0L)
            if (len > 0L) return len
        }
        return if (fallbackBytes > 0L) fallbackBytes else C.LENGTH_UNSET.toLong()
    }

    fun resolvePlayableUri(mediaUri: String, absolutePath: String?, forceContentUri: Boolean = false): Uri {
        if (mediaUri.startsWith("${VaultCryptoEngine.VAULT_URI_SCHEME}://")) {
            return Uri.parse(mediaUri)
        }
        if (!forceContentUri && !absolutePath.isNullOrBlank()) {
            val f = File(absolutePath)
            if (f.exists() && f.isFile && f.canRead() && f.length() > 0L) {
                return Uri.fromFile(f)
            }
        }
        return Uri.parse(mediaUri)
    }

    fun applySeekParameters(player: ExoPlayer, exactFrameSeek: Boolean) {
        player.setSeekParameters(if (exactFrameSeek) SeekParameters.EXACT else SeekParameters.PREVIOUS_SYNC)
    }

    fun reconfigureAudioPipelinePreservingPosition(fallbackPosMs: Long): Long {
        val player = _player ?: return fallbackPosMs
        if (player.mediaItemCount <= 0 || player.playbackState == Player.STATE_IDLE) return fallbackPosMs
        val pos = player.currentPosition.takeIf { it > 0L } ?: fallbackPosMs.coerceAtLeast(0L)
        val shouldPlay = player.playWhenReady
        val activeItem = player.currentMediaItem
        player.stop()
        if (activeItem != null) {
            player.setMediaItem(activeItem, pos)
        } else {
            player.seekTo(pos)
        }
        player.prepare()
        player.playWhenReady = shouldPlay
        return pos
    }

    fun updateExternalSubCues(cues: List<SubtitleCue>) { _externalSubCues.value = cues }
    fun setPopupActive(active: Boolean) { _isPopupActive.value = active }

    fun switchSiblingInPopup(delta: Int): Boolean {
        val meta = _activeMeta.value ?: return false
        val player = _player ?: return false
        if (meta.siblings.isEmpty() || meta.siblingIndex < 0) return false
        val nextIdx = (meta.siblingIndex + delta).coerceIn(0, meta.siblings.lastIndex)
        if (nextIdx == meta.siblingIndex) return false
        persistCurrentPositionNow()
        val sib = meta.siblings[nextIdx]
        val updatedMeta = meta.copy(
            mediaUri = sib.uri,
            mediaTitle = sib.title,
            rawFileName = sib.rawFileName,
            mediaKey = sib.mediaKey,
            absolutePath = sib.absolutePath,
            showName = sib.showName,
            fallbackDurationMs = sib.durationMs,
            fileSizeBytes = sib.fileSizeBytes,
            siblingIndex = nextIdx,
        )
        _activeMeta.value = updatedMeta
        _externalSubCues.value = emptyList()
        player.setMediaItem(buildVideoMediaItem(resolvePlayableUri(sib.uri, sib.absolutePath), updatedMeta), 0L)
        player.prepare()
        player.playWhenReady = true
        return true
    }

    fun persistCurrentPositionNow() {
        if (awaitingResumeChoice) return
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
        awaitingResumeChoice = false
        runCatching { _mediaSession?.release() }
        _mediaSession = null
        _player?.run { clearVideoSurface(); release() }
        _player = null
        _rustProcessor = null
        _delaySink = null
        _externalSubCues.value = emptyList()
        _activeMeta.value = null
        thumbnailManager.clearScrubPreviewCache()
        if (markIdle) engineCoordinator.markVideoIdle()
    }
}
