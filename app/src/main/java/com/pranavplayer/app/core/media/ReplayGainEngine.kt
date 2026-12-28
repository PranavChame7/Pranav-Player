package com.pranavplayer.app.core.media

import com.pranavplayer.app.core.datastore.ReplayGainMode
import java.util.Locale
import kotlin.math.pow

data class ReplayGainInfo(
    val trackGainDb: Float? = null,
    val trackPeak: Float? = null,
    val albumGainDb: Float? = null,
    val albumPeak: Float? = null,
) {
    val hasAnyTag: Boolean get() = trackGainDb != null || albumGainDb != null
}

/**
 * Pure JVM-testable ReplayGain tag parser & peak-safe linear volume multiplier (Phase 5, Item 7).
 */
object ReplayGainEngine {
    fun parseDbValue(raw: String?): Float? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim().lowercase(Locale.ROOT).removeSuffix("db").trim()
        return cleaned.toFloatOrNull()?.takeIf { it.isFinite() }
    }

    fun parsePeakValue(raw: String?): Float? {
        if (raw.isNullOrBlank()) return null
        return raw.trim().toFloatOrNull()?.takeIf { it.isFinite() && it > 0f }
    }

    fun parseTagMap(tags: Map<String, String>): ReplayGainInfo {
        var trackGain: Float? = null
        var trackPeak: Float? = null
        var albumGain: Float? = null
        var albumPeak: Float? = null
        tags.forEach { (k, v) ->
            when (k.trim().uppercase(Locale.ROOT)) {
                "REPLAYGAIN_TRACK_GAIN", "R128_TRACK_GAIN" -> trackGain = parseDbValue(v)
                "REPLAYGAIN_TRACK_PEAK" -> trackPeak = parsePeakValue(v)
                "REPLAYGAIN_ALBUM_GAIN", "R128_ALBUM_GAIN" -> albumGain = parseDbValue(v)
                "REPLAYGAIN_ALBUM_PEAK" -> albumPeak = parsePeakValue(v)
            }
        }
        return ReplayGainInfo(trackGain, trackPeak, albumGain, albumPeak)
    }

    /**
     * Computes linear player volume multiplier in `[0.05f, 1.0f]` applying ReplayGain + pre-amp
     * with hard peak clamping (`linearGain * peak <= 1.0`) to prevent clipping.
     */
    fun computeLinearVolume(
        info: ReplayGainInfo?,
        mode: ReplayGainMode,
        preAmpDb: Float = 0f,
    ): Float {
        if (mode == ReplayGainMode.OFF || info == null) return 1.0f
        val gainDb = when (mode) {
            ReplayGainMode.TRACK -> info.trackGainDb ?: info.albumGainDb
            ReplayGainMode.ALBUM -> info.albumGainDb ?: info.trackGainDb
            ReplayGainMode.OFF -> null
        } ?: return 1.0f
        val peak = when (mode) {
            ReplayGainMode.TRACK -> info.trackPeak ?: info.albumPeak ?: 1.0f
            ReplayGainMode.ALBUM -> info.albumPeak ?: info.trackPeak ?: 1.0f
            ReplayGainMode.OFF -> 1.0f
        }.coerceIn(0.05f, 2.0f)

        val totalDb = (gainDb + preAmpDb.coerceIn(-12f, 12f)).coerceIn(-24f, 12f)
        var linear = 10.0.pow(totalDb / 20.0).toFloat()
        if (linear * peak > 1.0f) {
            linear = 1.0f / peak
        }
        return linear.coerceIn(0.05f, 1.0f)
    }
}
