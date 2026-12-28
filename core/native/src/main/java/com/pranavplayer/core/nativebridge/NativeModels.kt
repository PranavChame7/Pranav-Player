package com.pranavplayer.core.nativebridge

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

enum class DownmixMode(val code: Int, val label: String) {
    PASSTHROUGH(0, "Original"),
    STEREO(1, "Stereo (2.0)"),
    MONO(2, "Mono (1.0)"),
}

enum class AutotuneKey(val semitone: Int, val label: String) {
    C(0, "C"),
    C_SHARP(1, "C#"),
    D(2, "D"),
    D_SHARP(3, "D#"),
    E(4, "E"),
    F(5, "F"),
    F_SHARP(6, "F#"),
    G(7, "G"),
    G_SHARP(8, "G#"),
    A(9, "A"),
    A_SHARP(10, "A#"),
    B(11, "B"),
}

enum class AutotuneScale(val code: Int, val label: String) {
    CHROMATIC(0, "Chromatic"),
    MAJOR(1, "Major"),
    MINOR(2, "Minor"),
    PENTATONIC(3, "Pentatonic"),
    HARMONIC_MINOR(4, "Harmonic Minor"),
}

enum class EqPreset(val label: String, val bandsDb: List<Float>) {
    FLAT("Flat", listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)),
    CINEMA("Cinema", listOf(4f, 3.5f, 1.5f, 0f, -1f, 0.5f, 2f, 2.5f, 3f, 2f)),
    CLEAR_VOICE("Clear Voice", listOf(-4f, -3f, -1.5f, 1.5f, 4f, 5.5f, 5f, 3f, 0.5f, -1.5f)),
    DIALOGUE("Dialogue / Vocal", listOf(-3f, -2.5f, -1f, 1.5f, 3.5f, 4.5f, 4f, 2.5f, 0.5f, -1f)),
    POP("Pop", listOf(-1f, 1.5f, 3f, 3.5f, 2f, 0f, -0.5f, 1.5f, 2.5f, 3f)),
    ROCK("Rock", listOf(4.5f, 3.5f, 2f, 0.5f, -1f, 0.5f, 2.5f, 3.5f, 4f, 3.5f)),
    CLASSICAL("Classical", listOf(3f, 2f, 1f, 0f, -0.5f, -0.5f, 0.5f, 2f, 3f, 3.5f)),
    BASS("Bass", listOf(6.5f, 5.5f, 4f, 2f, 0f, 0f, 0.5f, 1f, 1f, 0.5f)),
    CUSTOM("Custom", listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)),
}

data class DspSettings(
    val boostPercent: Int = 100,
    val eqBandsDb: List<Float> = EqPreset.FLAT.bandsDb,
    val bassBoostDb: Float = 0f,
    val nightMode: Boolean = false,
    val downmixMode: DownmixMode = DownmixMode.PASSTHROUGH,
    val vocalReductionPercent: Int = 0,
    val autotuneStrengthPercent: Int = 0,
    val autotuneKey: AutotuneKey = AutotuneKey.C,
    val autotuneScale: AutotuneScale = AutotuneScale.CHROMATIC,
    val autotuneRetuneSpeedPercent: Int = 65,
) {
    fun clampedBoostGain(): Float = boostPercent.coerceIn(100, 200) / 100f
    fun clampedEqArray(): FloatArray = FloatArray(10) { idx ->
        eqBandsDb.getOrElse(idx) { 0f }.coerceIn(-12f, 12f)
    }
    fun clampedBassBoostDb(): Float = bassBoostDb.coerceIn(0f, 12f)
    fun clampedVocalReduction(): Float = vocalReductionPercent.coerceIn(0, 100) / 100f
    fun clampedAutotuneStrength(): Float = autotuneStrengthPercent.coerceIn(0, 100) / 100f
    fun clampedAutotuneRetuneSpeed(): Float = autotuneRetuneSpeedPercent.coerceIn(0, 100) / 100f

    val isAutotuneActive: Boolean get() = autotuneStrengthPercent > 0

    val isClearVoiceActive: Boolean
        get() = nightMode && eqBandsDb == EqPreset.CLEAR_VOICE.bandsDb && bassBoostDb < 0.5f

    /** Applies an EQ preset; Clear Voice also enables Night Mode DRC and reduces boom bass to soften loud effects. */
    fun withPreset(preset: EqPreset): DspSettings = when (preset) {
        EqPreset.CLEAR_VOICE -> copy(
            eqBandsDb = preset.bandsDb,
            bassBoostDb = 0f,
            nightMode = true,
        )
        EqPreset.CUSTOM -> this
        else -> copy(eqBandsDb = preset.bandsDb)
    }

    val isFlatBypass: Boolean
        get() = boostPercent <= 100 &&
            bassBoostDb < 0.05f &&
            !nightMode &&
            downmixMode == DownmixMode.PASSTHROUGH &&
            vocalReductionPercent == 0 &&
            autotuneStrengthPercent == 0 &&
            eqBandsDb.all { kotlin.math.abs(it) < 0.05f }
}

@Serializable
data class SubtitleCue(
    val index: Int,
    @SerialName("start_ms") val startMs: Long,
    @SerialName("end_ms") val endMs: Long,
    val text: String,
    val style: String? = null,
)

@Serializable
data class ParsedSubtitle(
    @SerialName("detected_encoding") val detectedEncoding: String,
    val format: String,
    val cues: List<SubtitleCue>,
)

@Serializable
data class SubtitleMatch(
    val path: String,
    val score: Int,
    val reason: String,
)

@Serializable
data class LyricLine(
    @SerialName("timestamp_ms") val timestampMs: Long,
    val text: String,
)

@Serializable
data class ParsedLyrics(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    @SerialName("offset_ms") val offsetMs: Long = 0L,
    @SerialName("is_synced") val isSynced: Boolean = false,
    val lines: List<LyricLine> = emptyList(),
)

@Serializable
data class PlaylistEntry(
    val title: String,
    val url: String,
    val group: String? = null,
    val logo: String? = null,
    @SerialName("tvg_id") val tvgId: String? = null,
    @SerialName("duration_secs") val durationSecs: Long = -1L,
    val headers: Map<String, String> = emptyMap(),
)

@Serializable
data class ParsedFilename(
    @SerialName("raw_filename") val rawFilename: String,
    @SerialName("clean_title") val cleanTitle: String,
    @SerialName("display_title") val displayTitle: String = cleanTitle,
    @SerialName("show_name") val showName: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val year: Int? = null,
    val resolution: String? = null,
    val hdr: String? = null,
    @SerialName("bit_depth") val bitDepth: Int? = null,
    @SerialName("audio_codec") val audioCodec: String? = null,
    @SerialName("video_codec") val videoCodec: String? = null,
)

@Serializable
data class SelfTestReport(
    @SerialName("core_version") val coreVersion: String,
    @SerialName("dsp_ok") val dspOk: Boolean,
    @SerialName("vocal_reduction_ok") val vocalReductionOk: Boolean = true,
    @SerialName("autotune_ok") val autotuneOk: Boolean = true,
    @SerialName("fft_ok") val fftOk: Boolean = true,
    @SerialName("subtitle_ok") val subtitleOk: Boolean,
    @SerialName("sub_matcher_ok") val subMatcherOk: Boolean = true,
    @SerialName("lyrics_ok") val lyricsOk: Boolean = true,
    @SerialName("playlist_ok") val playlistOk: Boolean,
    @SerialName("hasher_ok") val hasherOk: Boolean,
    @SerialName("filename_ok") val filenameOk: Boolean,
    @SerialName("all_passed") val allPassed: Boolean,
    val summary: String,
)
