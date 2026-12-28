package com.pranavplayer.core.nativebridge

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

@UnstableApi
class RustAudioProcessor(
    initialSettings: DspSettings = DspSettings(),
) : BaseAudioProcessor() {

    private val desiredSettings = AtomicReference(initialSettings)
    private val pendingUpdate = AtomicReference<DspSettings?>(null)
    private val fftRequested = AtomicBoolean(false)
    private val fftBinsSnapshot = AtomicReference(FloatArray(32))
    private val fftScratch = FloatArray(32)

    private var dspHandle: RustDspHandle? = null
    @Volatile
    private var configuredDownmix = DownmixMode.PASSTHROUGH
    @Volatile
    private var lastInputChannels = 0
    private var scratchInput: ByteBuffer? = null
    @Volatile
    private var smoothedEnergy: Float = 0f

    fun latestAudioEnergy(): Float = smoothedEnergy
    fun latestFftBins(): FloatArray = fftBinsSnapshot.get()

    fun setFftVisualizerActive(active: Boolean) {
        fftRequested.set(active)
        if (!active) {
            fftBinsSnapshot.set(FloatArray(32))
        }
    }

    fun updateSettings(settings: DspSettings) {
        desiredSettings.set(settings)
        pendingUpdate.set(settings)
    }

    fun currentSettings(): DspSettings = desiredSettings.get()
    fun isFlatBypass(): Boolean = desiredSettings.get().isFlatBypass && !fftRequested.get()

    fun effectiveDownmixFor(mode: DownmixMode, inputChannels: Int): DownmixMode = when (mode) {
        DownmixMode.MONO -> DownmixMode.MONO
        DownmixMode.STEREO -> if (inputChannels > 2) DownmixMode.STEREO else DownmixMode.PASSTHROUGH
        DownmixMode.PASSTHROUGH -> DownmixMode.PASSTHROUGH
    }

    fun needsReconfigureForCurrentSettings(): Boolean {
        val ch = lastInputChannels
        if (ch <= 0) return false
        return effectiveDownmixFor(desiredSettings.get().downmixMode, ch) != configuredDownmix
    }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        val settings = desiredSettings.get()
        lastInputChannels = inputAudioFormat.channelCount
        val effectiveDownmix = effectiveDownmixFor(settings.downmixMode, inputAudioFormat.channelCount)
        val outputChannels = when (effectiveDownmix) {
            DownmixMode.MONO -> 1
            DownmixMode.STEREO -> 2
            DownmixMode.PASSTHROUGH -> inputAudioFormat.channelCount
        }

        dspHandle?.close()
        val handle = runCatching {
            RustDspHandle(
                sampleRate = inputAudioFormat.sampleRate,
                inputChannels = inputAudioFormat.channelCount,
            ).also {
                it.configure(settings, effectiveDownmix)
                it.setFftEnabled(fftRequested.get())
            }
        }.getOrNull()
        dspHandle = handle
        configuredDownmix = effectiveDownmix
        pendingUpdate.set(null)

        return AudioFormat(inputAudioFormat.sampleRate, outputChannels, C.ENCODING_PCM_16BIT)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val handle = dspHandle
        val activeSettings = desiredSettings.get()
        val wantFft = fftRequested.get()

        pendingUpdate.getAndSet(null)?.let { updated ->
            handle?.configure(updated, configuredDownmix)
        }
        handle?.setFftEnabled(wantFft)

        // Fast-path zero-JNI bypass when all DSP controls are flat/off AND FFT visualizer is hidden
        if (handle == null || !handle.isOpen || (!wantFft && activeSettings.isFlatBypass && configuredDownmix == DownmixMode.PASSTHROUGH)) {
            sampleLightweightEnergy(inputBuffer)
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        val inCh = inputAudioFormat.channelCount
        val outCh = outputAudioFormat.channelCount
        val frames = remaining / (inCh * 2)
        val outBytesRequired = frames * outCh * 2
        if (outBytesRequired <= 0) {
            inputBuffer.position(inputBuffer.limit())
            return
        }

        val directInput = if (inputBuffer.isDirect) {
            inputBuffer
        } else {
            val scratch = ensureScratchDirect(remaining)
            scratch.clear()
            scratch.put(inputBuffer)
            scratch.flip()
            scratch
        }

        val outBuffer = replaceOutputBuffer(outBytesRequired)
        val written = handle.processPcm16(directInput, outBuffer)
        smoothedEnergy = handle.getLastRmsEnergy()
        if (wantFft && handle.readFftBins(fftScratch) == 32) {
            fftBinsSnapshot.set(fftScratch.copyOf())
        }
        if (written > 0) {
            outBuffer.limit(written)
            outBuffer.position(0)
        } else {
            outBuffer.limit(0)
            outBuffer.position(0)
        }

        if (inputBuffer.isDirect) {
            inputBuffer.position(inputBuffer.position() + frames * inCh * 2)
        }
    }

    private fun ensureScratchDirect(minCapacity: Int): ByteBuffer {
        val existing = scratchInput
        if (existing != null && existing.capacity() >= minCapacity) return existing
        return ByteBuffer.allocateDirect(minCapacity)
            .order(ByteOrder.nativeOrder())
            .also { scratchInput = it }
    }

    private fun sampleLightweightEnergy(buf: ByteBuffer) {
        val pos = buf.position()
        val lim = buf.limit()
        if (lim - pos < 4) return
        val stride = ((lim - pos) / 32).coerceAtLeast(2) and 1.inv()
        var acc = 0f
        var cnt = 0
        var i = pos
        while (i + 1 < lim && cnt < 16) {
            val lo = buf.get(i).toInt() and 0xFF
            val hi = buf.get(i + 1).toInt()
            val sample = ((hi shl 8) or lo).toShort().toFloat() / 32768f
            acc += sample * sample
            cnt++
            i += stride
        }
        if (cnt > 0) {
            val rms = kotlin.math.sqrt(acc / cnt).coerceIn(0f, 1f)
            smoothedEnergy = smoothedEnergy * 0.65f + rms * 0.35f
        }
    }

    override fun onFlush() {
        smoothedEnergy = 0f
        fftBinsSnapshot.set(FloatArray(32))
        dspHandle?.reset()
    }

    override fun onReset() {
        dspHandle?.close()
        dspHandle = null
        configuredDownmix = DownmixMode.PASSTHROUGH
        lastInputChannels = 0
        scratchInput = null
    }
}
