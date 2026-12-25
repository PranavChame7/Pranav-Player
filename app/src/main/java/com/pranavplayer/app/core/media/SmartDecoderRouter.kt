package com.pranavplayer.app.core.media

import com.pranavplayer.app.core.datastore.DecoderMode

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
        if (videoCodecBadge.equals("AV1", ignoreCase = true)) return DecoderMode.SW
        val needsFfmpegAudio = audioCodecBadge != null && audioCodecBadge in swOnlyAudioBadges
        return if (needsFfmpegAudio) DecoderMode.HW_PLUS else DecoderMode.HW
    }

    fun nextFallbackMode(current: DecoderMode): DecoderMode? = when (current) {
        DecoderMode.AUTO, DecoderMode.HW -> DecoderMode.HW_PLUS
        DecoderMode.HW_PLUS -> DecoderMode.SW
        DecoderMode.SW -> null
    }

    fun optimalSwThreadCount(): Int = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 4)
}
