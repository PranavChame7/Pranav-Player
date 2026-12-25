use crate::autotune::{AutotuneConfig, AutotuneEngine};
use crate::fft::{FftAnalyzer, FFT_BAND_COUNT};
use std::f32::consts::PI;

pub const EQ_BAND_COUNT: usize = 10;
pub const MAX_CHANNELS: usize = 8;
pub const EQ_FREQUENCIES: [f32; EQ_BAND_COUNT] = [
    31.0, 62.0, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0,
];
const BASS_SHELF_FREQ: f32 = 80.0;
const FILTER_COUNT: usize = EQ_BAND_COUNT + 1;

#[inline(always)]
fn sanitize(x: f32) -> f32 {
    if x.is_finite() { x } else { 0.0 }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum DownmixMode {
    Passthrough = 0,
    Stereo = 1,
    Mono = 2,
}

impl DownmixMode {
    pub fn from_i32(v: i32) -> Self {
        match v {
            1 => DownmixMode::Stereo,
            2 => DownmixMode::Mono,
            _ => DownmixMode::Passthrough,
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct DspConfig {
    /// Linear software volume boost in [1.0, 2.0] (100%–200%).
    pub boost_gain: f32,
    /// 10-band parametric peaking EQ gains in dB [-12.0, +12.0].
    pub eq_bands_db: [f32; EQ_BAND_COUNT],
    /// Low-shelf bass boost in dB [0.0, +12.0].
    pub bass_boost_db: f32,
    /// Night Mode dynamic range compressor (lifts quiet dialogue, tames explosions).
    pub night_mode: bool,
    /// Multi-channel downmix mode (Passthrough / Stereo / Mono).
    pub downmix_mode: DownmixMode,
    /// Mid-Side vocal attenuation amount in [0.0, 1.0].
    pub vocal_reduction: f32,
    /// Real-time AutoTune pitch correction configuration.
    pub autotune: AutotuneConfig,
}

impl Default for DspConfig {
    fn default() -> Self {
        Self {
            boost_gain: 1.0,
            eq_bands_db: [0.0; EQ_BAND_COUNT],
            bass_boost_db: 0.0,
            night_mode: false,
            downmix_mode: DownmixMode::Passthrough,
            vocal_reduction: 0.0,
            autotune: AutotuneConfig::default(),
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum EqPreset {
    Flat,
    Cinema,
    Dialogue,
    Pop,
    Rock,
    Classical,
    Bass,
}

impl EqPreset {
    pub fn bands_db(self) -> [f32; EQ_BAND_COUNT] {
        match self {
            EqPreset::Flat => [0.0; EQ_BAND_COUNT],
            EqPreset::Cinema => [4.0, 3.5, 1.5, 0.0, -1.0, 0.5, 2.0, 2.5, 3.0, 2.0],
            EqPreset::Dialogue => [-3.0, -2.5, -1.0, 1.5, 3.5, 4.5, 4.0, 2.5, 0.5, -1.0],
            EqPreset::Pop => [-1.0, 1.5, 3.0, 3.5, 2.0, 0.0, -0.5, 1.5, 2.5, 3.0],
            EqPreset::Rock => [4.5, 3.5, 2.0, 0.5, -1.0, 0.5, 2.5, 3.5, 4.0, 3.5],
            EqPreset::Classical => [3.0, 2.0, 1.0, 0.0, -0.5, -0.5, 0.5, 2.0, 3.0, 3.5],
            EqPreset::Bass => [6.5, 5.5, 4.0, 2.0, 0.0, 0.0, 0.5, 1.0, 1.0, 0.5],
        }
    }
}

#[derive(Debug, Clone, Copy)]
struct BiquadCoeffs {
    b0: f32,
    b1: f32,
    b2: f32,
    a1: f32,
    a2: f32,
    active: bool,
}

impl Default for BiquadCoeffs {
    fn default() -> Self {
        Self { b0: 1.0, b1: 0.0, b2: 0.0, a1: 0.0, a2: 0.0, active: false }
    }
}

impl BiquadCoeffs {
    fn peaking(sample_rate: f32, freq: f32, q: f32, gain_db: f32) -> Self {
        let g = sanitize(gain_db).clamp(-12.0, 12.0);
        if g.abs() < 0.05 || freq >= sample_rate * 0.45 || sample_rate <= 0.0 || q <= 0.0 {
            return Self::default();
        }
        let a = 10.0_f32.powf(g / 40.0);
        let w0 = 2.0 * PI * freq / sample_rate;
        let cos_w0 = w0.cos();
        let sin_w0 = w0.sin();
        let alpha = sin_w0 / (2.0 * q);

        let b0 = 1.0 + alpha * a;
        let b1 = -2.0 * cos_w0;
        let b2 = 1.0 - alpha * a;
        let a0 = 1.0 + alpha / a;
        let a1 = -2.0 * cos_w0;
        let a2 = 1.0 - alpha / a;
        if a0.abs() < 1e-12 {
            return Self::default();
        }
        Self { b0: b0 / a0, b1: b1 / a0, b2: b2 / a0, a1: a1 / a0, a2: a2 / a0, active: true }
    }

    fn low_shelf(sample_rate: f32, freq: f32, gain_db: f32) -> Self {
        let g = sanitize(gain_db).clamp(0.0, 12.0);
        if g.abs() < 0.05 || freq >= sample_rate * 0.45 || sample_rate <= 0.0 {
            return Self::default();
        }
        let a = 10.0_f32.powf(g / 40.0);
        let w0 = 2.0 * PI * freq / sample_rate;
        let cos_w0 = w0.cos();
        let sin_w0 = w0.sin();
        let alpha = (sin_w0 / 2.0) * std::f32::consts::SQRT_2;
        let two_sqrt_a_alpha = 2.0 * a.sqrt() * alpha;

        let b0 = a * ((a + 1.0) - (a - 1.0) * cos_w0 + two_sqrt_a_alpha);
        let b1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cos_w0);
        let b2 = a * ((a + 1.0) - (a - 1.0) * cos_w0 - two_sqrt_a_alpha);
        let a0 = (a + 1.0) + (a - 1.0) * cos_w0 + two_sqrt_a_alpha;
        let a1 = -2.0 * ((a - 1.0) + (a + 1.0) * cos_w0);
        let a2 = (a + 1.0) + (a - 1.0) * cos_w0 - two_sqrt_a_alpha;
        if a0.abs() < 1e-12 {
            return Self::default();
        }
        Self { b0: b0 / a0, b1: b1 / a0, b2: b2 / a0, a1: a1 / a0, a2: a2 / a0, active: true }
    }

    fn low_pass(sample_rate: f32, freq: f32, q: f32) -> Self {
        if freq >= sample_rate * 0.45 || sample_rate <= 0.0 || q <= 0.0 {
            return Self::default();
        }
        let w0 = 2.0 * PI * freq / sample_rate;
        let cos_w0 = w0.cos();
        let sin_w0 = w0.sin();
        let alpha = sin_w0 / (2.0 * q);
        let b0 = (1.0 - cos_w0) * 0.5;
        let b1 = 1.0 - cos_w0;
        let b2 = (1.0 - cos_w0) * 0.5;
        let a0 = 1.0 + alpha;
        let a1 = -2.0 * cos_w0;
        let a2 = 1.0 - alpha;
        if a0.abs() < 1e-12 {
            return Self::default();
        }
        Self { b0: b0 / a0, b1: b1 / a0, b2: b2 / a0, a1: a1 / a0, a2: a2 / a0, active: true }
    }
}

#[derive(Debug, Clone, Copy, Default)]
struct BiquadState {
    z1: f32,
    z2: f32,
}

impl BiquadState {
    #[inline(always)]
    fn process(&mut self, x: f32, c: &BiquadCoeffs) -> f32 {
        let sx = sanitize(x);
        let y = sanitize(c.b0 * sx + self.z1);
        self.z1 = sanitize(c.b1 * sx - c.a1 * y + self.z2);
        self.z2 = sanitize(c.b2 * sx - c.a2 * y);
        if self.z1.abs() < 1e-24 { self.z1 = 0.0; }
        if self.z2.abs() < 1e-24 { self.z2 = 0.0; }
        y
    }

    fn reset(&mut self) {
        self.z1 = 0.0;
        self.z2 = 0.0;
    }
}

pub struct DspEngine {
    sample_rate: u32,
    input_channels: usize,
    config: DspConfig,
    coeffs: [BiquadCoeffs; FILTER_COUNT],
    states: [[BiquadState; FILTER_COUNT]; MAX_CHANNELS],
    vocal_bass_lp_coeffs: BiquadCoeffs,
    vocal_bass_lp_state: BiquadState,
    drc_env: f32,
    drc_gain: f32,
    attack_coeff: f32,
    release_coeff: f32,
    last_rms_energy: f32,
    fft_enabled: bool,
    fft: FftAnalyzer,
    autotune: AutotuneEngine,
}

impl DspEngine {
    pub fn new(sample_rate: u32, input_channels: usize) -> Self {
        let sr = sample_rate.clamp(8_000, 384_000);
        let ch = input_channels.clamp(1, MAX_CHANNELS);
        let attack_coeff = (-1.0 / (0.005 * sr as f32)).exp();
        let release_coeff = (-1.0 / (0.180 * sr as f32)).exp();
        let vocal_bass_lp_coeffs = BiquadCoeffs::low_pass(sr as f32, 180.0, 0.707);

        let mut engine = Self {
            sample_rate: sr,
            input_channels: ch,
            config: DspConfig::default(),
            coeffs: [BiquadCoeffs::default(); FILTER_COUNT],
            states: [[BiquadState::default(); FILTER_COUNT]; MAX_CHANNELS],
            vocal_bass_lp_coeffs,
            vocal_bass_lp_state: BiquadState::default(),
            drc_env: 0.0,
            drc_gain: 1.0,
            attack_coeff,
            release_coeff,
            last_rms_energy: 0.0,
            fft_enabled: false,
            fft: FftAnalyzer::new(),
            autotune: AutotuneEngine::new(sr),
        };
        engine.recompute_filters();
        engine
    }

    pub fn output_channels(&self) -> usize {
        match self.config.downmix_mode {
            DownmixMode::Mono => 1,
            DownmixMode::Stereo if self.input_channels > 2 => 2,
            _ => self.input_channels,
        }
    }

    pub fn configure(&mut self, mut config: DspConfig) {
        config.boost_gain = sanitize(config.boost_gain).clamp(1.0, 2.0);
        config.bass_boost_db = sanitize(config.bass_boost_db).clamp(0.0, 12.0);
        config.vocal_reduction = sanitize(config.vocal_reduction).clamp(0.0, 1.0);
        for band in &mut config.eq_bands_db {
            *band = sanitize(*band).clamp(-12.0, 12.0);
        }
        self.autotune.configure(config.autotune);
        self.config = config;
        self.recompute_filters();
    }

    pub fn set_fft_enabled(&mut self, enabled: bool) {
        if !enabled && self.fft_enabled {
            self.fft.reset();
        }
        self.fft_enabled = enabled;
    }

    pub fn copy_fft_bins(&self, out: &mut [f32]) -> usize {
        self.fft.copy_bands_into(out)
    }

    pub fn last_rms_energy(&self) -> f32 {
        self.last_rms_energy
    }

    pub fn reset_state(&mut self) {
        for ch in &mut self.states {
            for st in ch.iter_mut() {
                st.reset();
            }
        }
        self.vocal_bass_lp_state.reset();
        self.drc_env = 0.0;
        self.drc_gain = 1.0;
        self.last_rms_energy = 0.0;
        self.fft.reset();
        self.autotune.reset();
    }

    fn recompute_filters(&mut self) {
        let sr = self.sample_rate as f32;
        for (i, ((coeff, &freq), &gain)) in self.coeffs.iter_mut()
            .zip(EQ_FREQUENCIES.iter())
            .zip(self.config.eq_bands_db.iter())
            .enumerate()
        {
            if i < EQ_BAND_COUNT {
                *coeff = BiquadCoeffs::peaking(sr, freq, 1.414, gain);
            }
        }
        if let Some(bass_slot) = self.coeffs.get_mut(EQ_BAND_COUNT) {
            *bass_slot = BiquadCoeffs::low_shelf(sr, BASS_SHELF_FREQ, self.config.bass_boost_db);
        }
    }

    #[inline(always)]
    fn soft_limit(x: f32) -> f32 {
        const KNEE: f32 = 0.85;
        const HEADROOM: f32 = 1.0 - KNEE;
        let sx = sanitize(x);
        let abs_x = sx.abs();
        let out = if abs_x <= KNEE {
            sx
        } else {
            let over = (abs_x - KNEE) / HEADROOM;
            sx.signum() * (KNEE + HEADROOM * over.tanh())
        };
        sanitize(out).clamp(-1.0, 1.0)
    }

    #[inline(always)]
    fn step_night_mode(&mut self, frame_peak: f32) -> f32 {
        let peak = sanitize(frame_peak).abs();
        let coeff = if peak > self.drc_env { self.attack_coeff } else { self.release_coeff };
        self.drc_env = sanitize(coeff * self.drc_env + (1.0 - coeff) * peak);

        let target_gain = if self.drc_env < 0.0018 {
            1.0
        } else if self.drc_env < 0.12 {
            let ratio = ((0.12 - self.drc_env) / 0.12).clamp(0.0, 1.0);
            1.0 + ratio * 1.65
        } else if self.drc_env > 0.28 {
            let desired = 0.28 + (self.drc_env - 0.28) * 0.25;
            (desired / self.drc_env).clamp(0.25, 1.0)
        } else {
            1.0
        };

        self.drc_gain = sanitize(0.985 * self.drc_gain + 0.015 * target_gain).clamp(0.25, 3.0);
        self.drc_gain
    }

    #[inline(always)]
    fn apply_mid_side_vocal_stage(&mut self, left: f32, right: f32, vocal_red: f32, autotune_on: bool) -> [f32; 2] {
        let mid = 0.5 * (left + right);
        let side = 0.5 * (left - right);
        let bass_mid = self.vocal_bass_lp_state.process(mid, &self.vocal_bass_lp_coeffs);
        let mut vocal_band = mid - bass_mid;
        if autotune_on {
            vocal_band = self.autotune.process_vocal_sample(vocal_band);
        }
        let processed_mid = if vocal_red > 0.005 {
            bass_mid + vocal_band * (1.0 - vocal_red)
        } else {
            bass_mid + vocal_band
        };
        let side_makeup = if vocal_red > 0.005 { side * (1.0 + 0.25 * vocal_red) } else { side };
        [sanitize(processed_mid + side_makeup), sanitize(processed_mid - side_makeup)]
    }

    #[inline(always)]
    fn downmix_frame_to_stereo(frame: &[f32; MAX_CHANNELS], ch_count: usize) -> [f32; 2] {
        const INV_SQRT2: f32 = 0.70710677;
        let f0 = frame.first().copied().unwrap_or(0.0);
        let f1 = frame.get(1).copied().unwrap_or(0.0);
        let f2 = frame.get(2).copied().unwrap_or(0.0);
        let f3 = frame.get(3).copied().unwrap_or(0.0);
        let f4 = frame.get(4).copied().unwrap_or(0.0);
        let f5 = frame.get(5).copied().unwrap_or(0.0);
        let f6 = frame.get(6).copied().unwrap_or(0.0);
        let f7 = frame.get(7).copied().unwrap_or(0.0);
        match ch_count {
            6 => {
                let l = (f0 + INV_SQRT2 * f2 + INV_SQRT2 * f4 + 0.35 * f3) * 0.65;
                let r = (f1 + INV_SQRT2 * f2 + INV_SQRT2 * f5 + 0.35 * f3) * 0.65;
                [l, r]
            }
            8 => {
                let l = (f0 + INV_SQRT2 * f2 + 0.5 * f4 + 0.5 * f6 + 0.35 * f3) * 0.60;
                let r = (f1 + INV_SQRT2 * f2 + 0.5 * f5 + 0.5 * f7 + 0.35 * f3) * 0.60;
                [l, r]
            }
            n => {
                let mut l = f0;
                let mut r = f1;
                for (idx, &sample) in frame.iter().enumerate().take(n).skip(2) {
                    if idx % 2 == 0 { l += 0.5 * sample; } else { r += 0.5 * sample; }
                }
                [l * 0.7, r * 0.7]
            }
        }
    }

    /// Zero-allocation real-time PCM16 LE audio DSP hot loop with zero unchecked indexing.
    pub fn process_pcm16_bytes(&mut self, input: &[u8], output: &mut [u8]) -> usize {
        let in_ch = self.input_channels;
        let out_ch = self.output_channels();
        let in_frame_bytes = in_ch.saturating_mul(2);
        let out_frame_bytes = out_ch.saturating_mul(2);

        if in_frame_bytes == 0 || out_frame_bytes == 0 || input.len() < in_frame_bytes || output.len() < out_frame_bytes {
            return 0;
        }

        let frame_count = (input.len() / in_frame_bytes).min(output.len() / out_frame_bytes);
        let downmix_mode = self.config.downmix_mode;
        let night_mode = self.config.night_mode;
        let boost = self.config.boost_gain;
        let vocal_red = self.config.vocal_reduction;
        let autotune_on = self.autotune.is_active();
        let fft_active = self.fft_enabled;

        let mut in_frame = [0.0_f32; MAX_CHANNELS];
        let mut work_frame = [0.0_f32; MAX_CHANNELS];
        let mut energy_accum = 0.0_f32;

        for (in_chunk, out_chunk) in input
            .chunks_exact(in_frame_bytes)
            .zip(output.chunks_exact_mut(out_frame_bytes))
            .take(frame_count)
        {
            let (in_pairs, _) = in_chunk.as_chunks::<2>();
            for (dst, pair) in in_frame.iter_mut().take(in_ch).zip(in_pairs.iter()) {
                let sample = i16::from_le_bytes(*pair);
                *dst = (sample as f32) / 32768.0;
            }

            // 1. Channel Downmix
            match downmix_mode {
                DownmixMode::Mono => {
                    let sum: f32 = in_frame.iter().take(in_ch).copied().sum();
                    if let Some(w0) = work_frame.first_mut() {
                        *w0 = sum / (in_ch as f32);
                    }
                }
                DownmixMode::Stereo if in_ch > 2 => {
                    let [st0, st1] = Self::downmix_frame_to_stereo(&in_frame, in_ch);
                    if let Some(w0) = work_frame.first_mut() { *w0 = st0; }
                    if let Some(w1) = work_frame.get_mut(1) { *w1 = st1; }
                }
                _ => {
                    for (dst, &src) in work_frame.iter_mut().take(out_ch).zip(in_frame.iter().take(out_ch)) {
                        *dst = src;
                    }
                }
            }

            // 2. Mid-Side Real-Time AutoTune + Sing Mode Vocal Attenuation
            if out_ch == 2 && (vocal_red > 0.005 || autotune_on) {
                let l = work_frame.first().copied().unwrap_or(0.0);
                let r = work_frame.get(1).copied().unwrap_or(0.0);
                let [p0, p1] = self.apply_mid_side_vocal_stage(l, r, vocal_red, autotune_on);
                if let Some(w0) = work_frame.first_mut() { *w0 = p0; }
                if let Some(w1) = work_frame.get_mut(1) { *w1 = p1; }
            } else if out_ch == 1 && autotune_on {
                if let Some(w0) = work_frame.first_mut() {
                    let bass = self.vocal_bass_lp_state.process(*w0, &self.vocal_bass_lp_coeffs);
                    let tuned = self.autotune.process_vocal_sample(*w0 - bass);
                    *w0 = sanitize(bass + tuned);
                }
            }

            // 3. 10-band Parametric EQ + Low-Shelf Bass Boost
            let mut frame_peak = 0.0_f32;
            for (w_sample, ch_states) in work_frame.iter_mut().take(out_ch).zip(self.states.iter_mut().take(out_ch)) {
                let mut s = *w_sample;
                for (st, c) in ch_states.iter_mut().zip(self.coeffs.iter()) {
                    if c.active {
                        s = st.process(s, c);
                    }
                }
                *w_sample = s;
                frame_peak = frame_peak.max(s.abs());
            }

            // 4. Night Mode DRC
            let drc_mult = if night_mode { self.step_night_mode(frame_peak) } else { 1.0 };

            // 5. 100%–200% Software Boost + Soft-Clipping Brickwall Limiter
            let total_gain = boost * drc_mult;
            let mut mono_sum = 0.0_f32;
            let (out_pairs, _) = out_chunk.as_chunks_mut::<2>();
            for (&w_sample, out_pair) in work_frame.iter().take(out_ch).zip(out_pairs.iter_mut()) {
                let limited = Self::soft_limit(w_sample * total_gain);
                energy_accum += limited * limited;
                mono_sum += limited;
                let pcm = (limited * 32767.0).round().clamp(-32768.0, 32767.0) as i16;
                *out_pair = pcm.to_le_bytes();
            }

            if fft_active {
                self.fft.push_mono_sample(mono_sum / (out_ch as f32));
            }
        }

        if frame_count > 0 && out_ch > 0 {
            let rms = sanitize((energy_accum / (frame_count * out_ch) as f32).sqrt()).clamp(0.0, 1.0);
            self.last_rms_energy = self.last_rms_energy * 0.65 + rms * 0.35;
        }
        frame_count * out_frame_bytes
    }
}

pub const DSP_FFT_BINS: usize = FFT_BAND_COUNT;

#[cfg(test)]
#[allow(clippy::unwrap_used, clippy::expect_used, clippy::indexing_slicing)]
mod tests {
    use super::*;
    use crate::autotune::AutotuneScale;

    fn encode_pcm16(samples: &[i16]) -> Vec<u8> {
        let mut bytes = Vec::with_capacity(samples.len() * 2);
        for &s in samples {
            bytes.extend_from_slice(&s.to_le_bytes());
        }
        bytes
    }

    fn decode_pcm16(bytes: &[u8]) -> Vec<i16> {
        bytes.as_chunks::<2>().0.iter().map(|&c| i16::from_le_bytes(c)).collect()
    }

    #[test]
    fn guards_zero_sample_rate_zero_channels_and_empty_buffers() {
        let mut eng = DspEngine::new(0, 0);
        eng.configure(DspConfig {
            boost_gain: f32::NAN,
            eq_bands_db: [f32::INFINITY; EQ_BAND_COUNT],
            bass_boost_db: f32::NEG_INFINITY,
            night_mode: true,
            downmix_mode: DownmixMode::Stereo,
            vocal_reduction: f32::NAN,
            autotune: AutotuneConfig { strength: f32::NAN, key_semitone: 25, scale: AutotuneScale::Major, retune_speed: f32::INFINITY },
        });
        let mut empty_out = [];
        assert_eq!(eng.process_pcm16_bytes(&[], &mut empty_out), 0);
        let mut out = [0u8; 4];
        assert_eq!(eng.process_pcm16_bytes(&[1u8], &mut out), 0);
    }

    #[test]
    fn boost_200_percent_is_bounded_by_soft_limiter() {
        let mut engine = DspEngine::new(48_000, 2);
        engine.configure(DspConfig { boost_gain: 2.0, ..Default::default() });
        let input = encode_pcm16(&[28_000, -28_000, 32_767, -32_768]);
        let mut output = vec![0u8; input.len()];
        assert_eq!(engine.process_pcm16_bytes(&input, &mut output), input.len());
        let decoded = decode_pcm16(&output);
        assert!(DspEngine::soft_limit(2.0) < 1.0);
        assert!(DspEngine::soft_limit(-2.0) > -1.0);
        assert!(decoded[0] > 28_000);
        assert!(decoded[1] < -28_000 && decoded[1] >= -32_767);
        assert!(decoded[2] > 28_000);
        assert!(decoded[3] < -28_000 && decoded[3] >= -32_767);
    }

    #[test]
    fn fft_only_populates_when_enabled() {
        let mut eng = DspEngine::new(48_000, 2);
        let tone: Vec<i16> = (0..1024).map(|n| ((2.0 * PI * 880.0 * n as f32 / 48_000.0).sin() * 20_000.0) as i16).collect();
        let raw = encode_pcm16(&tone);
        let mut out = vec![0u8; raw.len()];
        eng.process_pcm16_bytes(&raw, &mut out);
        let mut bins = [0.0_f32; DSP_FFT_BINS];
        eng.copy_fft_bins(&mut bins);
        assert!(bins.iter().all(|&b| b == 0.0));

        eng.set_fft_enabled(true);
        eng.process_pcm16_bytes(&raw, &mut out);
        eng.copy_fft_bins(&mut bins);
        assert!(bins.iter().copied().fold(0.0_f32, f32::max) > 0.1);
    }
}
