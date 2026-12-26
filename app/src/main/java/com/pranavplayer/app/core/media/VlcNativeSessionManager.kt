package com.pranavplayer.app.core.media

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import androidx.core.content.ContextCompat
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
import org.videolan.libvlc.util.VLCVideoLayout
import java.io.File
import java.util.concurrent.atomic.AtomicLong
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
 * Native C/C++ LibVLC 3.7.6 Video Engine Manager (v7.0):
 * - Proper Android AudioFocusRequest handling (pauses on calls/other apps, ducks on notifications,
 *   resumes only after transient interruptions) + ACTION_AUDIO_BECOMING_NOISY headphone unplug pause.
 * - Disables VLC sidecar subtitle auto-loading (`--no-sub-autodetect-file`) so Compose overlay is the single renderer.
 * - Deadlock-free Main-Looper event dispatch guarded by `sessionGeneration`.
 */
@Singleton
class VlcNativeSessionManager @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val engineCoordinator: RuntimeEngineCoordinator,
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val sessionGeneration = AtomicLong(0L)
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var libVlc: LibVLC? = null
    private var mediaPlayer: MediaPlayer? = null
    private var activePfd: ParcelFileDescriptor? = null
    private var attachedLayout: VLCVideoLayout? = null
    private var pendingSeekMs: Long = -1L
    private var currentAspectMode: AspectRatioMode = AspectRatioMode.FIT
    private var desiredVolumePercent: Int = 100
    private var hasAudioFocus: Boolean = false
    private var resumeAfterFocusGain: Boolean = false
    private var noisyReceiverRegistered: Boolean = false

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { change ->
        val mp = mediaPlayer ?: return@OnAudioFocusChangeListener
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                resumeAfterFocusGain = false
                hasAudioFocus = false
                runCatching { if (mp.isPlaying) mp.pause() }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                resumeAfterFocusGain = runCatching { mp.isPlaying }.getOrDefault(false)
                if (resumeAfterFocusGain) runCatching { mp.pause() }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                val duckVol = (desiredVolumePercent * 0.25f).toInt().coerceIn(10, 50)
                runCatching { mp.volume = duckVol }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                hasAudioFocus = true
                runCatching { mp.volume = desiredVolumePercent }
                if (resumeAfterFocusGain) {
                    resumeAfterFocusGain = false
                    runCatching { mp.play() }
                }
            }
        }
    }

    private val focusRequest: AudioFocusRequest? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                    .build()
            )
            .setOnAudioFocusChangeListener(focusChangeListener, mainHandler)
            .build()
    } else null

    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                resumeAfterFocusGain = false
                pause()
            }
        }
    }

    private val _snapshot = MutableStateFlow(VlcPlaybackSnapshot())
    val snapshot: StateFlow<VlcPlaybackSnapshot> = _snapshot.asStateFlow()

    val isActive: Boolean get() = mediaPlayer != null

    init {
        engineCoordinator.registerVideoTeardown { release() }
    }

    private fun requestFocusAndNoisyReceiver(): Boolean {
        if (!noisyReceiverRegistered) {
            runCatching {
                ContextCompat.registerReceiver(
                    appContext,
                    noisyReceiver,
                    IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                    ContextCompat.RECEIVER_NOT_EXPORTED,
                )
                noisyReceiverRegistered = true
            }
        }
        if (hasAudioFocus) return true
        val res = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && focusRequest != null) {
            audioManager.requestAudioFocus(focusRequest)
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(focusChangeListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
        }
        hasAudioFocus = res == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        return hasAudioFocus
    }

    private fun abandonFocusAndNoisyReceiver() {
        resumeAfterFocusGain = false
        if (hasAudioFocus) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && focusRequest != null) {
                    audioManager.abandonAudioFocusRequest(focusRequest)
                } else {
                    @Suppress("DEPRECATION")
                    audioManager.abandonAudioFocus(focusChangeListener)
                }
            }
            hasAudioFocus = false
        }
        if (noisyReceiverRegistered) {
            runCatching { appContext.unregisterReceiver(noisyReceiver) }
            noisyReceiverRegistered = false
        }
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
        val existingLayout = attachedLayout
        releaseInternal(markIdle = false, clearLayoutRef = false)
        attachedLayout = existingLayout
        currentAspectMode = aspectRatioMode
        desiredVolumePercent = dspSettings.boostPercent.coerceIn(100, 200)
        val gen = sessionGeneration.incrementAndGet()

        val args = arrayListOf(
            "--file-caching=600",
            "--avcodec-fast",
            "--aout=android_audiotrack",
            "--audio-time-stretch",
            "--no-sub-autodetect-file", // Phase 2.6: Compose overlay is the single renderer for external text subtitles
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
            val evType = event.type
            val evBuffering = event.buffering
            val evTime = event.timeChanged
            val evLength = event.lengthChanged
            mainHandler.post {
                if (sessionGeneration.get() != gen || mediaPlayer !== mp) return@post
                handleEventOnMain(mp, evType, evBuffering, evTime, evLength)
            }
        }

        attachViewsIfReady()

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

        applyAspectRatio(aspectRatioMode)
        setPlaybackSpeed(playbackSpeed)
        setAudioDelayMs(audioDelayMs)
        setSubtitleDelayMs(subtitleDelayMs)
        applyDspEqualizer(dspSettings)

        if (requestFocusAndNoisyReceiver()) {
            mp.play()
        } else {
            _snapshot.value = _snapshot.value.copy(isPlaying = false, isBuffering = false)
        }
        attachedLayout?.post {
            if (sessionGeneration.get() == gen && mediaPlayer === mp) {
                attachViewsIfReady()
            }
        }
    }

    private fun handleEventOnMain(
        mp: MediaPlayer,
        evType: Int,
        evBuffering: Float,
        evTime: Long,
        evLength: Long,
    ) {
        when (evType) {
            MediaPlayer.Event.Opening,
            MediaPlayer.Event.Buffering -> {
                _snapshot.value = _snapshot.value.copy(isBuffering = evBuffering < 99f, errorMessage = null)
            }
            MediaPlayer.Event.Playing -> {
                val curTime = runCatching { mp.time }.getOrDefault(0L)
                if (pendingSeekMs > 2_000L && curTime < pendingSeekMs - 3_000L) {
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
                val t = evTime.coerceAtLeast(0L)
                val len = runCatching { mp.length }.getOrDefault(0L).coerceAtLeast(_snapshot.value.durationMs)
                _snapshot.value = _snapshot.value.copy(positionMs = t, durationMs = len, isBuffering = false)
            }
            MediaPlayer.Event.LengthChanged -> {
                val len = evLength.coerceAtLeast(0L)
                _snapshot.value = _snapshot.value.copy(durationMs = len)
            }
            MediaPlayer.Event.ESAdded,
            MediaPlayer.Event.ESSelected,
            MediaPlayer.Event.Vout -> {
                val playing = runCatching { mp.isPlaying }.getOrDefault(_snapshot.value.isPlaying)
                refreshTracksAndMetrics(mp, isPlaying = playing, isBuffering = false, ended = false)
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

    private fun attachViewsIfReady() {
        val mp = mediaPlayer ?: return
        val layout = attachedLayout ?: return
        runCatching {
            if (!mp.vlcVout.areViewsAttached()) {
                mp.attachViews(layout, null, /* subtitles = */ true, /* textureView = */ false)
                applyAspectRatio(currentAspectMode)
            }
        }
    }

    fun attachVideoLayout(layout: VLCVideoLayout) {
        if (attachedLayout === layout && mediaPlayer?.vlcVout?.areViewsAttached() == true) return
        if (attachedLayout != null && attachedLayout !== layout) {
            mediaPlayer?.let { mp -> runCatching { if (mp.vlcVout.areViewsAttached()) mp.detachViews() } }
        }
        attachedLayout = layout
        attachViewsIfReady()
    }

    fun detachVideoLayout(layout: VLCVideoLayout? = null) {
        if (layout != null && attachedLayout !== layout) return
        mediaPlayer?.let { mp ->
            runCatching { if (mp.vlcVout.areViewsAttached()) mp.detachViews() }
        }
        attachedLayout = null
    }

    fun play() {
        if (requestFocusAndNoisyReceiver()) {
            runCatching { mediaPlayer?.play() }
        }
    }

    fun pause() {
        resumeAfterFocusGain = false
        runCatching { mediaPlayer?.pause() }
    }

    fun togglePlayPause() {
        val mp = mediaPlayer ?: return
        runCatching {
            if (mp.isPlaying) {
                resumeAfterFocusGain = false
                mp.pause()
            } else if (requestFocusAndNoisyReceiver()) {
                mp.play()
            }
        }
    }

    fun seekTo(targetMs: Long) {
        val mp = mediaPlayer ?: return
        val safeTarget = targetMs.coerceAtLeast(0L)
        _snapshot.value = _snapshot.value.copy(positionMs = safeTarget)
        runCatching { mp.time = safeTarget }
    }

    fun currentPositionMs(): Long = runCatching { mediaPlayer?.time?.coerceAtLeast(0L) }.getOrNull() ?: _snapshot.value.positionMs
    fun currentDurationMs(): Long = runCatching { mediaPlayer?.length?.coerceAtLeast(0L) }.getOrNull() ?: _snapshot.value.durationMs

    fun setPlaybackSpeed(speed: Float) { runCatching { mediaPlayer?.rate = speed.coerceIn(0.25f, 4.0f) } }
    fun setVolumePercent(percent: Int) {
        desiredVolumePercent = percent.coerceIn(0, 200)
        runCatching { mediaPlayer?.volume = desiredVolumePercent }
    }
    fun setAudioDelayMs(delayMs: Long) { runCatching { mediaPlayer?.audioDelay = delayMs.coerceIn(-5_000L, 5_000L) * 1_000L } }
    fun setSubtitleDelayMs(delayMs: Long) { runCatching { mediaPlayer?.spuDelay = delayMs.coerceIn(-10_000L, 10_000L) * 1_000L } }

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

    fun applyAspectRatio(mode: AspectRatioMode) {
        currentAspectMode = mode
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
        desiredVolumePercent = dsp.boostPercent.coerceIn(100, 200)
        runCatching {
            mp.volume = desiredVolumePercent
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
        releaseInternal(markIdle = true, clearLayoutRef = true)
    }

    private fun releaseInternal(markIdle: Boolean, clearLayoutRef: Boolean) {
        sessionGeneration.incrementAndGet()
        mainHandler.removeCallbacksAndMessages(null)
        abandonFocusAndNoisyReceiver()
        mediaPlayer?.let { mp ->
            runCatching { mp.setEventListener(null) }
            runCatching { if (mp.vlcVout.areViewsAttached()) mp.detachViews() }
            runCatching { mp.stop() }
            runCatching { mp.release() }
        }
        if (clearLayoutRef) attachedLayout = null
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
