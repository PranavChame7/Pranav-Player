package com.pranavplayer.app.core.media

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.pranavplayer.app.core.datastore.AspectRatioMode
import com.pranavplayer.app.core.datastore.DecoderMode
import com.pranavplayer.core.nativebridge.DspSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.interfaces.IMedia
import org.videolan.libvlc.util.VLCVideoLayout
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class VlcTrackItem(
    val id: Int,
    val name: String,
    val selected: Boolean,
)

data class VlcPlaybackSnapshot(
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = true,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val audioTracks: List<VlcTrackItem> = emptyList(),
    val subtitleTracks: List<VlcTrackItem> = emptyList(),
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val ended: Boolean = false,
    val errorMessage: String? = null,
)

/**
 * Pure mapping helper (JVM unit-testable) for LibVLC aspect scales and start-time options.
 */
object VlcEngineMapper {
    fun aspectScaleName(mode: AspectRatioMode): String = when (mode) {
        AspectRatioMode.FIT -> "SURFACE_BEST_FIT"
        AspectRatioMode.FILL_CROP -> "SURFACE_FILL"
        AspectRatioMode.RATIO_16_9 -> "SURFACE_16_9"
        AspectRatioMode.RATIO_4_3 -> "SURFACE_4_3"
        AspectRatioMode.STRETCH -> "SURFACE_FIT_SCREEN"
        AspectRatioMode.ORIGINAL -> "SURFACE_ORIGINAL"
    }

    fun startTimeOption(resumeMs: Long): String? =
        if (resumeMs >= 1_000L) ":start-time=${resumeMs / 1_000L}" else null
}

/**
 * Native C/C++ LibVLC 3.7.6 Video Engine Manager:
 * - Selectable alternative to Media3 + Rust for instant C-level MKV/AVI/TS demuxing & seeking.
 * - Strict zero-leak lifecycle: closes ParcelFileDescriptor, detaches VLCVideoLayout views,
 *   and coordinates strict mutual exclusion with Music & Media3 via RuntimeEngineCoordinator.
 * - Supports native 0–200% volume, 10-band EQ, bidirectional audio/subtitle delay, speed,
 *   embedded/external subtitle tracks, and HW/SW decoder selection.
 */
@Singleton
class VlcNativeSessionManager @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val engineCoordinator: RuntimeEngineCoordinator,
) {
    private var libVlc: LibVLC? = null
    private var mediaPlayer: MediaPlayer? = null
    private var activePfd: ParcelFileDescriptor? = null
    private var attachedLayout: VLCVideoLayout? = null
    private var pendingSeekMs: Long = -1L

    private val _snapshot = MutableStateFlow(VlcPlaybackSnapshot())
    val snapshot: StateFlow<VlcPlaybackSnapshot> = _snapshot.asStateFlow()

    val isActive: Boolean get() = mediaPlayer != null

    init {
        engineCoordinator.registerVideoTeardown { release() }
    }

    fun start(
        mediaUri: String,
        absolutePath: String?,
        resumeMs: Long,
        decoderMode: DecoderMode,
        playbackSpeed: Float,
        audioDelayMs: Long,
        subtitleDelayMs: Long,
        dspSettings: DspSettings,
        aspectRatioMode: AspectRatioMode,
    ) {
        engineCoordinator.activateVideoEngine()
        releaseInternal(markIdle = false)

        val args = arrayListOf(
            "--no-drop-late-frames",
            "--no-skip-frames",
            "--file-caching=600",
            "--avcodec-fast",
            "--aout=android_audiotrack",
            "--audio-time-stretch",
        )
        val vlc = runCatching { LibVLC(appContext, args) }.getOrNull()
        if (vlc == null) {
            _snapshot.value = VlcPlaybackSnapshot(isPlaying = false, isBuffering = false, errorMessage = "Native LibVLC unavailable on this ABI")
            return
        }
        val mp = runCatching { MediaPlayer(vlc) }.getOrNull()
        if (mp == null) {
            runCatching { vlc.release() }
            _snapshot.value = VlcPlaybackSnapshot(isPlaying = false, isBuffering = false, errorMessage = "Unable to initialize LibVLC player")
            return
        }
        libVlc = vlc
        mediaPlayer = mp
        pendingSeekMs = resumeMs.coerceAtLeast(0L)
        _snapshot.value = VlcPlaybackSnapshot(isPlaying = false, isBuffering = true, positionMs = resumeMs.coerceAtLeast(0L))

        mp.setEventListener { event ->
            when (event.type) {
                MediaPlayer.Event.Opening,
                MediaPlayer.Event.Buffering -> {
                    val buf = event.buffering
                    _snapshot.value = _snapshot.value.copy(isBuffering = buf < 99f, errorMessage = null)
                }
                MediaPlayer.Event.Playing -> {
                    if (pendingSeekMs > 2_000L && mp.time < pendingSeekMs - 3_000L) {
                        val target = pendingSeekMs
                        pendingSeekMs = -1L
                        runCatching { mp.time = target }
                    } else {
                        pendingSeekMs = -1L
                    }
                    refreshTracksAndMetrics(mp, isPlaying = true, isBuffering = false, ended = false)
                }
                MediaPlayer.Event.Paused -> {
                    refreshTracksAndMetrics(mp, isPlaying = false, isBuffering = false, ended = false)
                }
                MediaPlayer.Event.TimeChanged -> {
                    val t = event.timeChanged.coerceAtLeast(0L)
                    val len = mp.length.coerceAtLeast(_snapshot.value.durationMs)
                    _snapshot.value = _snapshot.value.copy(positionMs = t, durationMs = len, isBuffering = false)
                }
                MediaPlayer.Event.LengthChanged -> {
                    val len = event.lengthChanged.coerceAtLeast(0L)
                    _snapshot.value = _snapshot.value.copy(durationMs = len)
                }
                MediaPlayer.Event.ESAdded,
                MediaPlayer.Event.ESSelected,
                MediaPlayer.Event.Vout -> {
                    refreshTracksAndMetrics(mp, isPlaying = mp.isPlaying, isBuffering = false, ended = false)
                }
                MediaPlayer.Event.EndReached -> {
                    _snapshot.value = _snapshot.value.copy(isPlaying = false, isBuffering = false, ended = true)
                }
                MediaPlayer.Event.EncounteredError -> {
                    _snapshot.value = _snapshot.value.copy(
                        isPlaying = false,
                        isBuffering = false,
                        errorMessage = "LibVLC could not decode this file",
                    )
                }
            }
        }

        val media = createMedia(vlc, mediaUri, absolutePath)
        if (media == null) {
            _snapshot.value = _snapshot.value.copy(isBuffering = false, errorMessage = "Unable to open local media file")
            return
        }

        val hwEnabled = decoderMode != DecoderMode.SW
        media.setHWDecoderEnabled(hwEnabled, false)
        VlcEngineMapper.startTimeOption(resumeMs)?.let { media.addOption(it) }

        mp.media = media
        media.release()

        attachedLayout?.let { layout ->
            runCatching { mp.attachViews(layout, null, /* subtitles = */ true, /* textureView = */ true) }
        }
        applyAspectRatio(aspectRatioMode)
        setPlaybackSpeed(playbackSpeed)
        setAudioDelayMs(audioDelayMs)
        setSubtitleDelayMs(subtitleDelayMs)
        applyDspEqualizer(dspSettings)

        mp.play()
    }

    private fun createMedia(vlc: LibVLC, mediaUri: String, absolutePath: String?): Media? {
        if (!absolutePath.isNullOrBlank()) {
            val f = File(absolutePath)
            if (f.exists() && f.isFile && f.canRead() && f.length() > 0L) {
                return Media(vlc, f.absolutePath)
            }
        }
        val parsed = Uri.parse(mediaUri)
        if (parsed.scheme == "content") {
            val pfd = runCatching { appContext.contentResolver.openFileDescriptor(parsed, "r") }.getOrNull()
            if (pfd != null) {
                activePfd = pfd
                return Media(vlc, pfd.fileDescriptor)
            }
        }
        return runCatching { Media(vlc, parsed) }.getOrNull()
    }

    fun attachVideoLayout(layout: VLCVideoLayout) {
        if (attachedLayout === layout && mediaPlayer?.vlcVout?.areViewsAttached() == true) return
        detachVideoLayout()
        attachedLayout = layout
        mediaPlayer?.let { mp ->
            runCatching { mp.attachViews(layout, null, /* subtitles = */ true, /* textureView = */ true) }
        }
    }

    fun detachVideoLayout(layout: VLCVideoLayout? = null) {
        if (layout != null && attachedLayout !== layout) return
        mediaPlayer?.let { mp ->
            runCatching { if (mp.vlcVout.areViewsAttached()) mp.detachViews() }
        }
        attachedLayout = null
    }

    fun play() { runCatching { mediaPlayer?.play() } }
    fun pause() { runCatching { mediaPlayer?.pause() } }

    fun togglePlayPause() {
        val mp = mediaPlayer ?: return
        runCatching { if (mp.isPlaying) mp.pause() else mp.play() }
    }

    fun seekTo(targetMs: Long) {
        val mp = mediaPlayer ?: return
        val safeTarget = targetMs.coerceAtLeast(0L)
        _snapshot.value = _snapshot.value.copy(positionMs = safeTarget)
        runCatching { mp.time = safeTarget }
    }

    fun currentPositionMs(): Long = runCatching { mediaPlayer?.time?.coerceAtLeast(0L) }.getOrNull() ?: _snapshot.value.positionMs
    fun currentDurationMs(): Long = runCatching { mediaPlayer?.length?.coerceAtLeast(0L) }.getOrNull() ?: _snapshot.value.durationMs

    fun setPlaybackSpeed(speed: Float) {
        runCatching { mediaPlayer?.rate = speed.coerceIn(0.25f, 4.0f) }
    }

    /** Native LibVLC software volume in [0..200] percent. */
    fun setVolumePercent(percent: Int) {
        runCatching { mediaPlayer?.volume = percent.coerceIn(0, 200) }
    }

    fun setAudioDelayMs(delayMs: Long) {
        runCatching { mediaPlayer?.audioDelay = delayMs.coerceIn(-5_000L, 5_000L) * 1_000L }
    }

    fun setSubtitleDelayMs(delayMs: Long) {
        runCatching { mediaPlayer?.spuDelay = delayMs.coerceIn(-10_000L, 10_000L) * 1_000L }
    }

    fun selectAudioTrack(trackId: Int) {
        val mp = mediaPlayer ?: return
        runCatching {
            mp.audioTrack = trackId
            refreshTracksAndMetrics(mp, mp.isPlaying, false, false)
        }
    }

    fun selectSubtitleTrack(trackId: Int) {
        val mp = mediaPlayer ?: return
        runCatching {
            mp.spuTrack = trackId
            refreshTracksAndMetrics(mp, mp.isPlaying, false, false)
        }
    }

    fun addExternalSubtitle(uri: Uri) {
        runCatching { mediaPlayer?.addSlave(IMedia.Slave.Type.Subtitle, uri, true) }
    }

    fun applyAspectRatio(mode: AspectRatioMode) {
        val mp = mediaPlayer ?: return
        val scaleType = when (mode) {
            AspectRatioMode.FIT -> MediaPlayer.ScaleType.SURFACE_BEST_FIT
            AspectRatioMode.FILL_CROP -> MediaPlayer.ScaleType.SURFACE_FILL
            AspectRatioMode.RATIO_16_9 -> MediaPlayer.ScaleType.SURFACE_16_9
            AspectRatioMode.RATIO_4_3 -> MediaPlayer.ScaleType.SURFACE_4_3
            AspectRatioMode.STRETCH -> MediaPlayer.ScaleType.SURFACE_FIT_SCREEN
            AspectRatioMode.ORIGINAL -> MediaPlayer.ScaleType.SURFACE_ORIGINAL
        }
        runCatching { mp.videoScale = scaleType }
    }

    fun applyDspEqualizer(dsp: DspSettings) {
        val mp = mediaPlayer ?: return
        runCatching {
            mp.volume = dsp.boostPercent.coerceIn(100, 200)
            if (dsp.isFlatBypass) {
                mp.setEqualizer(null)
            } else {
                val eq = MediaPlayer.Equalizer.create()
                val bands = dsp.clampedEqArray()
                val count = minOf(bands.size, MediaPlayer.Equalizer.getBandCount())
                for (i in 0 until count) {
                    val bassExtra = if (i <= 1) dsp.clampedBassBoostDb() * 0.5f else 0f
                    eq.setAmp(i, (bands[i] + bassExtra).coerceIn(-20f, 20f))
                }
                mp.setEqualizer(eq)
            }
        }
    }

    private fun refreshTracksAndMetrics(mp: MediaPlayer, isPlaying: Boolean, isBuffering: Boolean, ended: Boolean) {
        val curAudioId = runCatching { mp.audioTrack }.getOrDefault(-1)
        val audioList = runCatching {
            mp.audioTracks?.filter { it.id >= 0 }?.map { td ->
                VlcTrackItem(id = td.id, name = td.name.orEmpty().ifBlank { "Track ${td.id}" }, selected = td.id == curAudioId)
            }.orEmpty()
        }.getOrDefault(emptyList())

        val curSpuId = runCatching { mp.spuTrack }.getOrDefault(-1)
        val subList = runCatching {
            mp.spuTracks?.filter { it.id >= 0 }?.map { td ->
                VlcTrackItem(id = td.id, name = td.name.orEmpty().ifBlank { "Subtitle ${td.id}" }, selected = td.id == curSpuId)
            }.orEmpty()
        }.getOrDefault(emptyList())

        val videoTrack = runCatching { mp.currentVideoTrack }.getOrNull()
        val w = videoTrack?.width ?: _snapshot.value.videoWidth
        val h = videoTrack?.height ?: _snapshot.value.videoHeight
        val dur = runCatching { mp.length.coerceAtLeast(0L) }.getOrDefault(_snapshot.value.durationMs)
        val pos = runCatching { mp.time.coerceAtLeast(0L) }.getOrDefault(_snapshot.value.positionMs)

        _snapshot.value = _snapshot.value.copy(
            isPlaying = isPlaying,
            isBuffering = isBuffering,
            positionMs = pos,
            durationMs = if (dur > 0L) dur else _snapshot.value.durationMs,
            audioTracks = audioList,
            subtitleTracks = subList,
            videoWidth = w,
            videoHeight = h,
            ended = ended,
        )
    }

    fun release() {
        releaseInternal(markIdle = true)
    }

    private fun releaseInternal(markIdle: Boolean) {
        detachVideoLayout()
        mediaPlayer?.let { mp ->
            runCatching { mp.setEventListener(null) }
            runCatching { mp.stop() }
            runCatching { mp.release() }
        }
        mediaPlayer = null
        libVlc?.let { vlc -> runCatching { vlc.release() } }
        libVlc = null
        activePfd?.let { pfd -> runCatching { pfd.close() } }
        activePfd = null
        pendingSeekMs = -1L
        _snapshot.value = VlcPlaybackSnapshot(isPlaying = false, isBuffering = false)
        if (markIdle) engineCoordinator.markVideoIdle()
    }
}
