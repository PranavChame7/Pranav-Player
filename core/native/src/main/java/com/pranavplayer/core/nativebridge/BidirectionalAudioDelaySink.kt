package com.pranavplayer.core.nativebridge

import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import java.util.concurrent.atomic.AtomicLong

/**
 * Pure helper (JVM unit-testable) for Media3 audio-clock shifting:
 * - Positive `delayUs` advances reported audio clock so video plays earlier / audio is heard later (matching VLC).
 * - Negative `delayUs` retards reported audio clock so audio is heard earlier.
 */
object AudioDelayMath {
    const val MIN_DELAY_MS = -5_000L
    const val MAX_DELAY_MS = 5_000L

    fun clampDelayMs(delayMs: Long): Long = delayMs.coerceIn(MIN_DELAY_MS, MAX_DELAY_MS)

    fun shiftClockPositionUs(reportedPosUs: Long, delayUs: Long, notSetSentinel: Long): Long {
        if (reportedPosUs == notSetSentinel || delayUs == 0L) return reportedPosUs
        return (reportedPosUs + delayUs).coerceAtLeast(0L)
    }
}

/**
 * True bidirectional (-5000ms to +5000ms) audio delay wrapper around Media3's AudioSink.
 * Only shifts the reported MediaClock position (without touching input PTS in handleBuffer,
 * which previously cancelled the offset out). Positive delay = audio heard later, matching VLC.
 */
@UnstableApi
class BidirectionalAudioDelaySink(
    delegate: AudioSink,
) : ForwardingAudioSink(delegate) {

    private val delayUs = AtomicLong(0L)

    fun setAudioDelayMs(delayMs: Long) {
        delayUs.set(AudioDelayMath.clampDelayMs(delayMs) * 1_000L)
    }

    fun getAudioDelayMs(): Long = delayUs.get() / 1_000L

    override fun getCurrentPositionUs(sourceEnded: Boolean): Long {
        val pos = super.getCurrentPositionUs(sourceEnded)
        return AudioDelayMath.shiftClockPositionUs(pos, delayUs.get(), AudioSink.CURRENT_POSITION_NOT_SET)
    }
}
