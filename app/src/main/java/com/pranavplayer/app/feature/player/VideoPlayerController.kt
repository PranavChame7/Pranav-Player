package com.pranavplayer.app.feature.player

import androidx.annotation.OptIn
import androidx.compose.runtime.Immutable
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import com.pranavplayer.app.core.datastore.DecoderMode
import com.pranavplayer.app.core.media.DownloadIntegrityChecker
import com.pranavplayer.app.core.media.SharedVideoSessionManager
import com.pranavplayer.core.nativebridge.DspSettings
import java.util.Locale

/**
 * Single Media3 + NextLib + Rust video playback controller.
 */
@OptIn(UnstableApi::class)
class VideoPlayerController(
    private val player: ExoPlayer?,
    private val sessionManager: SharedVideoSessionManager,
    private val exactFrameSeekDefault: Boolean,
) {
    fun currentPositionMs(fallbackMs: Long): Long =
        player?.currentPosition?.takeIf { it > 0L } ?: fallbackMs

    fun currentDurationMs(): Long = player?.duration ?: 0L

    fun isPlaying(): Boolean = player?.isPlaying == true

    fun play() {
        player?.play()
    }

    fun pause() {
        player?.pause()
    }

    fun togglePlayPause() {
        val exo = player ?: return
        if (exo.isPlaying) exo.pause() else exo.play()
    }

    fun seekTo(targetMs: Long, exactOnce: Boolean = false) {
        val exo = player ?: return
        val safeTarget = targetMs.coerceAtLeast(0L)
        if (exactOnce && !exactFrameSeekDefault) {
            exo.setSeekParameters(SeekParameters.EXACT)
            exo.seekTo(safeTarget)
            sessionManager.applySeekParameters(exo, false)
        } else {
            exo.seekTo(safeTarget)
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        player?.playbackParameters = PlaybackParameters(speed.coerceIn(0.25f, 4.0f))
    }

    fun setAudioDelayMs(delayMs: Long) {
        sessionManager.audioDelaySink?.setAudioDelayMs(delayMs)
    }

    fun applyDsp(dsp: DspSettings) {
        sessionManager.rustAudioProcessor?.updateSettings(dsp)
    }

    fun setVolumePercent(percent: Int) {
        player?.volume = (percent.coerceIn(0, 100) / 100f)
    }
}

/**
 * Container compatibility policy for Media3 + NextLib playback.
 * - AVI, TS, M2TS, VOB, MPG, MPEG, and FLV play through Media3's built-in extractors + NextLib FFmpeg decoders.
 * - WMV, ASF, RMVB, and RM containers are not supported on Media3 and show a clear user-facing explanation.
 */
object VideoFormatPolicy {
    val UNSUPPORTED_EXTENSIONS: Set<String> = setOf("wmv", "asf", "rmvb", "rm")
    val LEGACY_MEDIA3_EXTENSIONS: Set<String> = setOf("avi", "ts", "m2ts", "vob", "mpg", "mpeg", "flv")

    private val UNSUPPORTED_MIME_TYPES: Set<String> = setOf(
        "video/x-ms-wmv",
        "video/x-ms-asf",
        "application/vnd.ms-asf",
        "application/vnd.rn-realmedia",
        "application/vnd.rn-realmedia-vbr",
        "video/vnd.rn-realvideo",
    )

    fun extensionOf(fileName: String): String =
        fileName.substringAfterLast('.', "").trim().lowercase(Locale.ROOT)

    fun isUnsupportedFormat(fileName: String, mimeType: String? = null): Boolean {
        val ext = extensionOf(fileName)
        if (ext in UNSUPPORTED_EXTENSIONS) return true
        val normMime = mimeType?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return normMime in UNSUPPORTED_MIME_TYPES
    }

    fun isLegacyMedia3Container(fileName: String): Boolean =
        extensionOf(fileName) in LEGACY_MEDIA3_EXTENSIONS

    fun unsupportedFormatReason(fileName: String, mimeType: String? = null): String {
        val ext = extensionOf(fileName).takeIf { it in UNSUPPORTED_EXTENSIONS }?.uppercase(Locale.ROOT)
        val formatLabel = when {
            ext != null -> ext
            mimeType?.contains("wmv", ignoreCase = true) == true -> "WMV"
            mimeType?.contains("asf", ignoreCase = true) == true -> "ASF"
            mimeType?.contains("real", ignoreCase = true) == true -> "RMVB"
            else -> "WMV / ASF / RMVB"
        }
        return "$formatLabel files are not supported by Media3. Use \"Open in another app\" to play this file."
    }
}

@Immutable
data class PlaybackFailureInfo(
    val title: String,
    val reason: String,
    val codecSummary: String,
    val errorCodeName: String? = null,
    val isUnsupportedFormat: Boolean = false,
    val isIncompleteDownload: Boolean = false,
    val canTrySwDecoder: Boolean = false,
)

object PlaybackErrorMapper {
    fun buildCodecSummary(
        rawFileName: String,
        videoCodec: String?,
        audioCodec: String?,
    ): String {
        val ext = VideoFormatPolicy.extensionOf(rawFileName).takeIf { it.isNotBlank() }?.uppercase(Locale.ROOT)
        val cleanVideo = videoCodec?.trim()?.takeIf { it.isNotBlank() && it != "-" }
        val cleanAudio = audioCodec?.trim()?.takeIf { it.isNotBlank() && it != "-" }
        val parts = buildList {
            ext?.let { add("Container: $it") }
            cleanVideo?.let { add("Video: $it") }
            cleanAudio?.let { add("Audio: $it") }
        }
        return if (parts.isEmpty()) "Codec details unavailable" else parts.joinToString(" · ")
    }

    fun forUnsupportedFormat(
        rawFileName: String,
        mimeType: String? = null,
        videoCodec: String? = null,
        audioCodec: String? = null,
    ): PlaybackFailureInfo = PlaybackFailureInfo(
        title = "Format Not Supported",
        reason = VideoFormatPolicy.unsupportedFormatReason(rawFileName, mimeType),
        codecSummary = buildCodecSummary(rawFileName, videoCodec, audioCodec),
        errorCodeName = "UNSUPPORTED_CONTAINER",
        isUnsupportedFormat = true,
        canTrySwDecoder = false,
    )

    fun forIncompleteDownload(
        rawFileName: String,
        videoCodec: String? = null,
        audioCodec: String? = null,
        errorCodeName: String? = "INCOMPLETE_DOWNLOAD",
        allowSwRetry: Boolean = false,
    ): PlaybackFailureInfo = PlaybackFailureInfo(
        title = DownloadIntegrityChecker.INCOMPLETE_MESSAGE,
        reason = "The file appears unfinished or damaged. If Chrome is still downloading it, wait for the download to finish or download it again.",
        codecSummary = buildCodecSummary(rawFileName, videoCodec, audioCodec),
        errorCodeName = errorCodeName,
        isUnsupportedFormat = false,
        isIncompleteDownload = true,
        canTrySwDecoder = allowSwRetry,
    )

    fun forPlaybackException(
        errorCode: Int,
        errorCodeName: String,
        errorMessage: String?,
        rawFileName: String,
        videoCodec: String?,
        audioCodec: String?,
        currentDecoderMode: DecoderMode,
        causeClassName: String? = null,
        fileSizeBytes: Long = 0L,
    ): PlaybackFailureInfo {
        if (DownloadIntegrityChecker.isIncompletePlaybackError(
                errorCode = errorCode,
                errorCodeName = errorCodeName,
                errorMessage = errorMessage,
                causeClassName = causeClassName,
                rawFileName = rawFileName,
                sizeBytes = fileSizeBytes,
            )
        ) {
            return forIncompleteDownload(
                rawFileName = rawFileName,
                videoCodec = videoCodec,
                audioCodec = audioCodec,
                errorCodeName = errorCodeName,
                allowSwRetry = false,
            )
        }
        val (title, reason) = when (errorCode) {
            in 2000..2999 -> "Cannot Read File" to "The video file could not be read. Make sure it still exists and has not been moved."
            in 3000..3999 -> DownloadIntegrityChecker.INCOMPLETE_MESSAGE to "The file could not be parsed and may be incomplete or damaged."
            in 4000..4999 -> "Decoder Failed" to "The current decoder could not decode this video or audio track."
            in 5000..5999 -> "Audio Output Error" to "Audio playback could not be started for this file."
            else -> "Cannot Play Video" to (errorMessage?.takeIf { it.isNotBlank() } ?: "Media3 could not play this video.")
        }
        return PlaybackFailureInfo(
            title = title,
            reason = reason,
            codecSummary = buildCodecSummary(rawFileName, videoCodec, audioCodec),
            errorCodeName = errorCodeName,
            isUnsupportedFormat = false,
            isIncompleteDownload = errorCode in 3000..3999,
            canTrySwDecoder = currentDecoderMode != DecoderMode.SW && errorCode !in 3000..3999,
        )
    }
}
