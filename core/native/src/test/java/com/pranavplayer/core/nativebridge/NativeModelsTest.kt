package com.pranavplayer.core.nativebridge

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeModelsTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun dspSettingsClampsBoostEqAndVocalReduction() {
        val settings = DspSettings(
            boostPercent = 320,
            eqBandsDb = listOf(18f, -20f, 3f),
            bassBoostDb = 20f,
            nightMode = true,
            downmixMode = DownmixMode.STEREO,
            vocalReductionPercent = 140,
        )
        assertEquals(2.0f, settings.clampedBoostGain(), 0.0001f)
        assertEquals(1.0f, settings.clampedVocalReduction(), 0.0001f)
        assertEquals(12f, settings.clampedBassBoostDb(), 0.0001f)
        assertEquals(10, settings.clampedEqArray().size)
        assertFalse(settings.isFlatBypass)
        assertTrue(DspSettings().isFlatBypass)
        assertEquals(9, EqPreset.entries.size)
        val cv = DspSettings(bassBoostDb = 6f, nightMode = false).withPreset(EqPreset.CLEAR_VOICE)
        assertTrue(cv.nightMode)
        assertEquals(0f, cv.bassBoostDb, 0.0001f)
        assertEquals(EqPreset.CLEAR_VOICE.bandsDb, cv.eqBandsDb)
        assertTrue(cv.isClearVoiceActive)
        assertEquals(12, AutotuneKey.entries.size)
        assertEquals(5, AutotuneScale.entries.size)
        assertFalse(DspSettings(autotuneStrengthPercent = 65).isFlatBypass)
        // Phase 1.2: AudioDelayMath sign & clamping checks
        assertEquals(5_000L, AudioDelayMath.clampDelayMs(9_999L))
        assertEquals(-5_000L, AudioDelayMath.clampDelayMs(-9_999L))
        assertEquals(1_500_000L, AudioDelayMath.shiftClockPositionUs(1_000_000L, 500_000L, Long.MIN_VALUE))
        assertEquals(500_000L, AudioDelayMath.shiftClockPositionUs(1_000_000L, -500_000L, Long.MIN_VALUE))
        assertEquals(0L, AudioDelayMath.shiftClockPositionUs(200_000L, -500_000L, Long.MIN_VALUE))
        assertEquals(Long.MIN_VALUE, AudioDelayMath.shiftClockPositionUs(Long.MIN_VALUE, 500_000L, Long.MIN_VALUE))
    }

    @Test
    fun deserializesSelfTestV2AndSubtitleMatchSchema() {
        val report = json.decodeFromString<SelfTestReport>(
            """{"core_version":"2.0.0","dsp_ok":true,"vocal_reduction_ok":true,"fft_ok":true,"subtitle_ok":true,"sub_matcher_ok":true,"lyrics_ok":true,"playlist_ok":true,"hasher_ok":true,"filename_ok":true,"all_passed":true,"summary":"OK"}"""
        )
        assertEquals("2.0.0", report.coreVersion)
        assertTrue(report.allPassed && report.fftOk && report.subMatcherOk)
        val match = json.decodeFromString<SubtitleMatch>(
            """{"path":"/Movies/Subs/Dune.en.srt","score":102,"reason":"stem+lang · Subs subfolder"}"""
        )
        assertEquals(102, match.score)
    }

    @Test
    fun rustAudioProcessorEffectiveDownmixMatchesChannelCount() {
        val proc = RustAudioProcessor(DspSettings(downmixMode = DownmixMode.PASSTHROUGH))
        assertEquals(DownmixMode.MONO, proc.effectiveDownmixFor(DownmixMode.MONO, 6))
        assertEquals(DownmixMode.STEREO, proc.effectiveDownmixFor(DownmixMode.STEREO, 6))
        assertEquals(DownmixMode.PASSTHROUGH, proc.effectiveDownmixFor(DownmixMode.STEREO, 2))
        assertEquals(DownmixMode.PASSTHROUGH, proc.effectiveDownmixFor(DownmixMode.PASSTHROUGH, 6))
    }
}
