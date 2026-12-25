package com.pranavplayer.core.nativebridge

import java.nio.ByteBuffer

object RustVideoCore {
    @Volatile
    private var loaded = false

    fun ensureLoaded() {
        if (!loaded) {
            synchronized(this) {
                if (!loaded) {
                    System.loadLibrary("video_core")
                    loaded = true
                }
            }
        }
    }

    init {
        ensureLoaded()
    }

    @JvmStatic external fun nativeCreateDspEngine(sampleRate: Int, channels: Int): Long
    @JvmStatic external fun nativeDestroyDspEngine(handle: Long)
    @JvmStatic external fun nativeConfigureDsp(
        handle: Long,
        boostGain: Float,
        eqBands: FloatArray,
        bassBoostDb: Float,
        nightMode: Boolean,
        downmixMode: Int,
        vocalReduction: Float,
        autotuneStrength: Float,
        autotuneKey: Int,
        autotuneScale: Int,
        autotuneRetuneSpeed: Float,
    )
    @JvmStatic external fun nativeResetDsp(handle: Long)
    @JvmStatic external fun nativeSetDspFftEnabled(handle: Long, enabled: Boolean)
    @JvmStatic external fun nativeGetDspFftBins(handle: Long, outBins: FloatArray): Int
    @JvmStatic external fun nativeGetDspRmsEnergy(handle: Long): Float
    @JvmStatic external fun nativeProcessPcm16(
        handle: Long,
        inputBuf: ByteBuffer,
        inputOffset: Int,
        inputBytes: Int,
        outputBuf: ByteBuffer,
    ): Int
    @JvmStatic external fun nativeParseSubtitle(
        rawBytes: ByteArray,
        formatHint: String,
        shiftMs: Long,
        srcFps: Double,
        dstFps: Double,
    ): String
    @JvmStatic external fun nativeConvertSubtitleToSrt(
        rawBytes: ByteArray,
        formatHint: String,
        shiftMs: Long,
        srcFps: Double,
        dstFps: Double,
    ): String
    @JvmStatic external fun nativeMatchSubtitles(videoPath: String, candidatesJson: String): String
    @JvmStatic external fun nativeParseLyrics(rawBytes: ByteArray): String
    @JvmStatic external fun nativeParseM3u(content: String): String
    @JvmStatic external fun nativeExportM3u(entriesJson: String): String
    @JvmStatic external fun nativeHashChunks(fileSize: Long, head64k: ByteArray, tail64k: ByteArray): String
    @JvmStatic external fun nativeParseFilename(filename: String): String
    @JvmStatic external fun nativeSelfTest(): String
}
