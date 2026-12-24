package com.pranavplayer.app.core.media

import android.media.MediaCodecList
import android.os.Build
import com.pranavplayer.app.core.datastore.DecoderMode

/**
 * Hardware-aware decoder router optimized for Redmi 15 5G (Snapdragon 6s Gen 3: 1080p HW decode cap,
 * 2× Cortex-A78 + 6× Cortex-A55) and all Android 8–16 SoCs.
 * Routes standard 1080p H.264/HEVC/VP9 to HW MediaCodec, unsupported audio (EAC3/DTS/TrueHD) to HW+,
 * and 4K / 10-bit / AV1 streams exceeding MediaCodec capabilities cleanly to SW (FFmpeg / dav1d).
 */
object SmartDecoderRouter {

    private val swOnlyAudioBadges = setOf("EAC3", "AC3", "DTS", "DTS-HD MA", "DTS:X", "TrueHD", "TrueHD Atmos", "FLAC", "ALAC")

    fun resolveDecoderMode(
        requested: DecoderMode,
        width: Int,
        height: Int,
        videoCodecBadge: String?,
        audioCodecBadge: String?,
        bitDepth: Int?,
    ): DecoderMode {
        if (requested != DecoderMode.AUTO) return requested

        val longEdge = maxOf(width, height)
        val isAv1 = videoCodecBadge.equals("AV1", ignoreCase = true)
        val is10Bit = (bitDepth ?: 8) >= 10

        val mime = when {
            isAv1 -> "video/av01"
            videoCodecBadge.equals("HEVC", ignoreCase = true) -> "video/hevc"
            videoCodecBadge.equals("VP9", ignoreCase = true) -> "video/x-vnd.on2.vp9"
            else -> "video/avc"
        }

        val hwVideoSupported = isHardwareVideoSupported(mime, width.coerceAtLeast(1280), height.coerceAtLeast(720))
        val exceedsMidrangeHwCap = (longEdge > 2048 && !hwVideoSupported) || (isAv1 && !hwVideoSupported) || (is10Bit && !hwVideoSupported)

        if (exceedsMidrangeHwCap) {
            return DecoderMode.SW
        }

        val needsFfmpegAudio = audioCodecBadge != null && audioCodecBadge in swOnlyAudioBadges
        return if (needsFfmpegAudio) DecoderMode.HW_PLUS else DecoderMode.HW
    }

    /**
     * Caps FFmpeg/dav1d software decoding threads cleanly to avoid saturating big Cortex-A78 cores
     * and triggering thermal throttling on 8-core Snapdragon 6s Gen 3 class devices.
     */
    fun optimalSwThreadCount(): Int {
        val cores = Runtime.getRuntime().availableProcessors()
        return (cores / 2).coerceIn(2, 4)
    }

    private fun isHardwareVideoSupported(mime: String, width: Int, height: Int): Boolean {
        return runCatching {
            val codecList = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            codecList.codecInfos.any { info ->
                if (info.isEncoder) return@any false
                val isHw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    info.isHardwareAccelerated
                } else {
                    !info.name.startsWith("OMX.google.", ignoreCase = true) &&
                        !info.name.startsWith("c2.android.", ignoreCase = true)
                }
                if (!isHw) return@any false
                if (!info.supportedTypes.any { it.equals(mime, ignoreCase = true) }) return@any false
                val caps = info.getCapabilitiesForType(mime).videoCapabilities ?: return@any true
                caps.isSizeSupported(width, height)
            }
        }.getOrDefault(false)
    }
}
