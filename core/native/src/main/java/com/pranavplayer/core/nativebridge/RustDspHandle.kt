package com.pranavplayer.core.nativebridge

import java.io.Closeable
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicLong

class RustDspHandle(
    val sampleRate: Int,
    val inputChannels: Int,
) : Closeable {

    private val handle = AtomicLong(
        RustVideoCore.nativeCreateDspEngine(sampleRate, inputChannels)
    )

    val isOpen: Boolean get() = handle.get() != 0L

    fun configure(settings: DspSettings, effectiveDownmix: DownmixMode) {
        val ptr = handle.get()
        if (ptr == 0L) return
        RustVideoCore.nativeConfigureDsp(
            handle = ptr,
            boostGain = settings.clampedBoostGain(),
            eqBands = settings.clampedEqArray(),
            bassBoostDb = settings.clampedBassBoostDb(),
            nightMode = settings.nightMode,
            downmixMode = effectiveDownmix.code,
            vocalReduction = settings.clampedVocalReduction(),
            autotuneStrength = settings.clampedAutotuneStrength(),
            autotuneKey = settings.autotuneKey.semitone,
            autotuneScale = settings.autotuneScale.code,
            autotuneRetuneSpeed = settings.clampedAutotuneRetuneSpeed(),
        )
    }

    fun setFftEnabled(enabled: Boolean) {
        val ptr = handle.get()
        if (ptr != 0L) RustVideoCore.nativeSetDspFftEnabled(ptr, enabled)
    }

    fun readFftBins(out: FloatArray): Int {
        val ptr = handle.get()
        return if (ptr == 0L) 0 else RustVideoCore.nativeGetDspFftBins(ptr, out)
    }

    fun getLastRmsEnergy(): Float {
        val ptr = handle.get()
        return if (ptr == 0L) 0f else RustVideoCore.nativeGetDspRmsEnergy(ptr)
    }

    fun reset() {
        val ptr = handle.get()
        if (ptr != 0L) RustVideoCore.nativeResetDsp(ptr)
    }

    fun processPcm16(input: ByteBuffer, output: ByteBuffer): Int {
        val ptr = handle.get()
        if (ptr == 0L) return 0
        require(input.isDirect && output.isDirect) {
            "RustDspHandle requires DirectByteBuffers for zero-copy JNI audio processing."
        }
        val length = input.remaining()
        if (length <= 0) return 0
        return RustVideoCore.nativeProcessPcm16(
            handle = ptr,
            inputBuf = input,
            inputOffset = input.position(),
            inputBytes = length,
            outputBuf = output,
        )
    }

    override fun close() {
        val ptr = handle.getAndSet(0L)
        if (ptr != 0L) RustVideoCore.nativeDestroyDspEngine(ptr)
    }
}
