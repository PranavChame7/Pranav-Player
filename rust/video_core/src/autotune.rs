use std::f32::consts::PI;

const ANALYSIS_LEN: usize = 1024;
const ANALYSIS_MASK: usize = ANALYSIS_LEN - 1;
const HOP_SIZE: usize = 256;
const DELAY_LEN: usize = 2048;
const DELAY_MASK: usize = DELAY_LEN - 1;
const GRAIN_LEN: f32 = 512.0;

#[inline(always)]
fn sanitize(x: f32) -> f32 {
    if x.is_finite() { x } else { 0.0 }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum AutotuneScale {
    Chromatic = 0,
    Major = 1,
    Minor = 2,
    Pentatonic = 3,
    HarmonicMinor = 4,
}

impl AutotuneScale {
    pub fn from_i32(v: i32) -> Self {
        match v {
            1 => AutotuneScale::Major,
            2 => AutotuneScale::Minor,
            3 => AutotuneScale::Pentatonic,
            4 => AutotuneScale::HarmonicMinor,
            _ => AutotuneScale::Chromatic,
        }
    }

    pub fn intervals(self) -> &'static [u8] {
        match self {
            AutotuneScale::Chromatic => &[0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11],
            AutotuneScale::Major => &[0, 2, 4, 5, 7, 9, 11],
            AutotuneScale::Minor => &[0, 2, 3, 5, 7, 8, 10],
            AutotuneScale::Pentatonic => &[0, 2, 4, 7, 9],
            AutotuneScale::HarmonicMinor => &[0, 2, 3, 5, 7, 8, 11],
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct AutotuneConfig {
    /// Wet/dry pitch-correction strength in [0.0, 1.0]. 0.0 = completely bypassed.
    pub strength: f32,
    /// Root musical key semitone in [0, 11] (0=C, 1=C#, ..., 9=A, ..., 11=B).
    pub key_semitone: u8,
    /// Target musical scale for quantization.
    pub scale: AutotuneScale,
    /// Retune glide speed in [0.0, 1.0] (0.0 = natural slow, 1.0 = instant robotic hard-tune).
    pub retune_speed: f32,
}

impl Default for AutotuneConfig {
    fn default() -> Self {
        Self {
            strength: 0.0,
            key_semitone: 0,
            scale: AutotuneScale::Chromatic,
            retune_speed: 0.65,
        }
    }
}

/// Quantizes a continuous MIDI note number to the nearest allowed note in (key, scale)
/// and returns the signed semitone shift required.
pub fn quantize_midi_shift(midi: f32, key_semitone: u8, scale: AutotuneScale) -> f32 {
    if !midi.is_finite() {
        return 0.0;
    }
    let root = (key_semitone % 12) as f32;
    let rel = (midi - root).rem_euclid(12.0);
    let mut best_delta = 0.0_f32;
    let mut best_dist = f32::MAX;

    for &interval in scale.intervals() {
        let target = interval as f32;
        let mut d = target - rel;
        if d > 6.0 {
            d -= 12.0;
        } else if d < -6.0 {
            d += 12.0;
        }
        let dist = d.abs();
        if dist < best_dist {
            best_dist = dist;
            best_delta = d;
        }
    }
    best_delta
}

/// Zero-allocation real-time YIN pitch detector + dual-head crossfading granular pitch shifter.
/// Operates on the Mid vocal band (>180 Hz) while preserving stereo Side instruments and punchy bass.
pub struct AutotuneEngine {
    sample_rate: f32,
    config: AutotuneConfig,
    analysis_ring: [f32; ANALYSIS_LEN],
    analysis_pos: usize,
    hop_counter: usize,
    delay_ring: [f32; DELAY_LEN],
    delay_pos: usize,
    phasor: f32,
    current_ratio: f32,
    target_ratio: f32,
    last_detected_hz: f32,
    // Simple 1-pole LP (~1100 Hz) to clean pitch-tracker input
    tracker_lp_state: f32,
    tracker_lp_alpha: f32,
}

impl AutotuneEngine {
    pub fn new(sample_rate: u32) -> Self {
        let sr = (sample_rate.clamp(8_000, 384_000)) as f32;
        let rc = 1.0 / (2.0 * PI * 1100.0);
        let dt = 1.0 / sr;
        let tracker_lp_alpha = (dt / (rc + dt)).clamp(0.01, 0.99);

        Self {
            sample_rate: sr,
            config: AutotuneConfig::default(),
            analysis_ring: [0.0; ANALYSIS_LEN],
            analysis_pos: 0,
            hop_counter: 0,
            delay_ring: [0.0; DELAY_LEN],
            delay_pos: 0,
            phasor: 0.0,
            current_ratio: 1.0,
            target_ratio: 1.0,
            last_detected_hz: 0.0,
            tracker_lp_state: 0.0,
            tracker_lp_alpha,
        }
    }

    pub fn configure(&mut self, mut cfg: AutotuneConfig) {
        cfg.strength = sanitize(cfg.strength).clamp(0.0, 1.0);
        cfg.key_semitone %= 12;
        cfg.retune_speed = sanitize(cfg.retune_speed).clamp(0.0, 1.0);
        self.config = cfg;
    }

    pub fn is_active(&self) -> bool {
        self.config.strength > 0.005
    }

    pub fn last_detected_hz(&self) -> f32 {
        self.last_detected_hz
    }

    pub fn current_pitch_ratio(&self) -> f32 {
        self.current_ratio
    }

    pub fn reset(&mut self) {
        self.analysis_ring.fill(0.0);
        self.delay_ring.fill(0.0);
        self.analysis_pos = 0;
        self.hop_counter = 0;
        self.delay_pos = 0;
        self.phasor = 0.0;
        self.current_ratio = 1.0;
        self.target_ratio = 1.0;
        self.last_detected_hz = 0.0;
        self.tracker_lp_state = 0.0;
    }

    /// Processes a single vocal-band Mid sample and returns the pitch-corrected sample.
    #[inline(always)]
    pub fn process_vocal_sample(&mut self, vocal_mid: f32) -> f32 {
        let clean = sanitize(vocal_mid).clamp(-1.5, 1.5);

        // 1. Feed low-passed vocal sample to pitch tracker ring
        self.tracker_lp_state = sanitize(
            self.tracker_lp_state + self.tracker_lp_alpha * (clean - self.tracker_lp_state),
        );
        if let Some(slot) = self.analysis_ring.get_mut(self.analysis_pos) {
            *slot = self.tracker_lp_state;
        }
        self.analysis_pos = (self.analysis_pos + 1) & ANALYSIS_MASK;
        self.hop_counter = self.hop_counter.saturating_add(1);
        if self.hop_counter >= HOP_SIZE {
            self.hop_counter = 0;
            self.update_pitch_target();
        }

        // 2. Smooth pitch ratio according to Retune Speed (0 = gentle glide, 1 = instant hard-tune)
        let smooth = 0.0008 + 0.018 * self.config.retune_speed * self.config.retune_speed;
        self.current_ratio = sanitize(
            self.current_ratio + smooth * (self.target_ratio - self.current_ratio),
        ).clamp(0.75, 1.35);

        // 3. Write vocal sample into circular delay line
        if let Some(dslot) = self.delay_ring.get_mut(self.delay_pos) {
            *dslot = clean;
        }

        // 4. Advance dual-head granular pitch-shifter phasor
        let delta_phase = (1.0 - self.current_ratio) / GRAIN_LEN;
        self.phasor = (self.phasor + delta_phase).rem_euclid(1.0);
        let p_a = self.phasor;
        let p_b = (self.phasor + 0.5).rem_euclid(1.0);

        let sample_a = self.read_delay_interp(p_a * GRAIN_LEN);
        let sample_b = self.read_delay_interp(p_b * GRAIN_LEN);

        // Raised-cosine window: 0 at grain boundary (0.0 & 1.0), 1 at grain center (0.5)
        let w_a = 0.5 - 0.5 * (2.0 * PI * p_a).cos();
        let w_b = 1.0 - w_a;
        let shifted = sanitize(sample_a * w_a + sample_b * w_b);

        self.delay_pos = (self.delay_pos + 1) & DELAY_MASK;

        let wet = self.config.strength;
        sanitize(clean * (1.0 - wet) + shifted * wet)
    }

    #[inline(always)]
    fn read_delay_interp(&self, delay_samples: f32) -> f32 {
        let clamped = delay_samples.clamp(1.0, (DELAY_LEN - 4) as f32);
        let d_int = clamped.floor() as usize;
        let frac = clamped - (d_int as f32);
        let idx0 = self.delay_pos.wrapping_sub(d_int) & DELAY_MASK;
        let idx1 = idx0.wrapping_sub(1) & DELAY_MASK;
        let s0 = self.delay_ring.get(idx0).copied().unwrap_or(0.0);
        let s1 = self.delay_ring.get(idx1).copied().unwrap_or(0.0);
        s0 + frac * (s1 - s0)
    }

    fn update_pitch_target(&mut self) {
        // Compute energy gate first so silence/noise never warps ratio
        let mut energy = 0.0_f32;
        for &s in &self.analysis_ring {
            energy += s * s;
        }
        let rms = (energy / (ANALYSIS_LEN as f32)).sqrt();
        if rms < 0.012 {
            self.last_detected_hz = 0.0;
            self.target_ratio = 1.0;
            return;
        }

        // YIN Cumulative Mean Normalized Difference Function (CMNDF) across vocal F0 range (~95–850 Hz)
        // At 48 kHz with ANALYSIS_LEN=1024: max_lag=511 reaches down to ~94 Hz (deep male vocals)
        let min_lag = ((self.sample_rate / 850.0).round() as usize).clamp(16, 120);
        let max_lag = ((self.sample_rate / 85.0).round() as usize).clamp(min_lag + 8, ANALYSIS_LEN / 2 - 1);
        let window = ANALYSIS_LEN / 2;

        let mut running_sum = 0.0_f32;
        let mut best_lag = 0usize;
        let mut best_cmndf = 1.0_f32;

        // Stride by 2 samples inside difference loop for fast real-time mobile CPU efficiency
        for tau in min_lag..=max_lag {
            let mut diff_sum = 0.0_f32;
            let mut n = 0usize;
            while n < window {
                let i0 = (self.analysis_pos + n) & ANALYSIS_MASK;
                let i1 = (self.analysis_pos + n + tau) & ANALYSIS_MASK;
                let a = self.analysis_ring.get(i0).copied().unwrap_or(0.0);
                let b = self.analysis_ring.get(i1).copied().unwrap_or(0.0);
                let d = a - b;
                diff_sum += d * d;
                n += 2;
            }
            running_sum += diff_sum;
            let denom = if running_sum > 1e-9 { running_sum } else { 1e-9 };
            let cmndf = diff_sum * ((tau - min_lag + 1) as f32) / denom;
            if cmndf < best_cmndf {
                best_cmndf = cmndf;
                best_lag = tau;
            }
        }

        if best_lag > 0 && best_cmndf < 0.36 {
            let f0 = self.sample_rate / (best_lag as f32);
            if f0.is_finite() && (85.0..=900.0).contains(&f0) {
                self.last_detected_hz = f0;
                let midi = 69.0 + 12.0 * (f0 / 440.0).log2();
                let shift_semitones = quantize_midi_shift(midi, self.config.key_semitone, self.config.scale);
                let ratio = 2.0_f32.powf(shift_semitones / 12.0);
                self.target_ratio = sanitize(ratio).clamp(0.75, 1.35);
                return;
            }
        }

        // Unpitched / percussive frame: smoothly relax back toward 1.0
        self.target_ratio = 1.0;
    }
}

#[cfg(test)]
#[allow(clippy::unwrap_used, clippy::expect_used, clippy::indexing_slicing)]
mod tests {
    use super::*;

    #[test]
    fn quantizes_sharp_a4_down_to_a_major() {
        // 452 Hz is ~+0.46 semitones sharp of A4 (MIDI 69)
        let midi = 69.0 + 12.0 * (452.0_f32 / 440.0).log2();
        let shift = quantize_midi_shift(midi, 9, AutotuneScale::Major);
        assert!(shift < -0.35 && shift > -0.60, "expected downward shift to A4, got {shift}");
    }

    #[test]
    fn autotune_tracks_pitch_and_survives_hostile_nan() {
        let mut at = AutotuneEngine::new(48_000);
        at.configure(AutotuneConfig {
            strength: 1.0,
            key_semitone: 9, // Key of A
            scale: AutotuneScale::Major,
            retune_speed: 1.0,
        });
        for n in 0..2048 {
            let s = (2.0 * PI * 452.0 * (n as f32) / 48_000.0).sin() * 0.5;
            let out = at.process_vocal_sample(s);
            assert!(out.is_finite());
        }
        assert!(at.last_detected_hz() > 430.0 && at.last_detected_hz() < 475.0);
        assert!(at.current_pitch_ratio() < 1.0);

        // Verify deep male voice (~110 Hz, A2) is detected accurately below 188 Hz
        let mut low = AutotuneEngine::new(48_000);
        low.configure(AutotuneConfig { strength: 1.0, key_semitone: 9, scale: AutotuneScale::Major, retune_speed: 1.0 });
        for n in 0..3072 {
            let s = (2.0 * PI * 110.0 * (n as f32) / 48_000.0).sin() * 0.5;
            let _ = low.process_vocal_sample(s);
        }
        assert!(low.last_detected_hz() > 100.0 && low.last_detected_hz() < 120.0, "expected ~110 Hz, got {}", low.last_detected_hz());

        // Hostile NaN/Inf must stay finite
        for _ in 0..256 {
            assert!(at.process_vocal_sample(f32::NAN).is_finite());
            assert!(at.process_vocal_sample(f32::INFINITY).is_finite());
        }
    }
}
