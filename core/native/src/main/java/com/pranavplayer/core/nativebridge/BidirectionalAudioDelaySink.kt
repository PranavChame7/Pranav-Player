package com.pranavplayer.core.nativebridge

import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicLong

/**
 * True bidirectional (-5000ms to +5000ms) audio presentation timestamp offset wrapper around Media3's AudioSink.
 * Shifts both incoming buffer presentation timestamps and the reported MediaClock position cleanly
 * so positive delays retard audio and negative offsets advance audio relative to video frames.
 */
@UnstableApi
class BidirectionalAudioDelaySink(
    delegate: AudioSink,
) : ForwardingAudioSink(delegate) {

    private val delayUs = AtomicLong(0L)

    fun setAudioDelayMs(delayMs: Long) {
        val clampedMs = delayMs.coerceIn(-5_000L, 5_000L)
        delayUs.set(clampedMs * 1_000L)
    }

    fun getAudioDelayMs(): Long = delayUs.get() / 1_000L

    override fun handleBuffer(
        buffer: ByteBuffer,
        presentationTimeUs: Long,
        encodedAccessUnitCount: Int,
    ): Boolean {
        val shiftedPts = (presentationTimeUs + delayUs.get()).coerceAtLeast(0L)
        return super.handleBuffer(buffer, shiftedPts, encodedAccessUnitCount)
    }

    override fun getCurrentPositionUs(sourceEnded: Boolean): Long {
        val pos = super.getCurrentPositionUs(sourceEnded)
        if (pos == AudioSink.CURRENT_POSITION_NOT_SET) return pos
        return (pos - delayUs.get()).coerceAtLeast(0L)
    }
}
