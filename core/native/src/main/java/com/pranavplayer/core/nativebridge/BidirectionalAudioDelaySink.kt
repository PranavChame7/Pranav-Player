package com.pranavplayer.core.nativebridge

import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicLong

/**
 * True bidirectional (-5000ms to +5000ms) audio presentation timestamp offset wrapper around Media3's AudioSink.
 * When delay == 0ms, acts as a 100% pure identity passthrough without touching or clamping Media3 timestamps.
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
        val d = delayUs.get()
        if (d == 0L) {
            return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
        }
        val shiftedPts = (presentationTimeUs + d).coerceAtLeast(0L)
        return super.handleBuffer(buffer, shiftedPts, encodedAccessUnitCount)
    }

    override fun getCurrentPositionUs(sourceEnded: Boolean): Long {
        val pos = super.getCurrentPositionUs(sourceEnded)
        val d = delayUs.get()
        if (d == 0L || pos == AudioSink.CURRENT_POSITION_NOT_SET) return pos
        return (pos - d).coerceAtLeast(0L)
    }
}
