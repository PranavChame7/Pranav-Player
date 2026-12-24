use std::f32::consts::PI;

pub const FFT_SIZE: usize = 256;
pub const FFT_BAND_COUNT: usize = 32;

/// Zero-allocation Radix-2 FFT spectrum analyzer with Hann windowing,
/// 32 logarithmically spaced bands, and smoothed peak decay.
pub struct FftAnalyzer {
    ring: [f32; FFT_SIZE],
    ring_pos: usize,
    samples_since_compute: usize,
    hann: [f32; FFT_SIZE],
    real: [f32; FFT_SIZE],
    imag: [f32; FFT_SIZE],
    bands: [f32; FFT_BAND_COUNT],
    band_edges: [usize; FFT_BAND_COUNT + 1],
}

impl Default for FftAnalyzer {
    fn default() -> Self {
        Self::new()
    }
}

impl FftAnalyzer {
    pub fn new() -> Self {
        let mut hann = [0.0_f32; FFT_SIZE];
        let denom = (FFT_SIZE.saturating_sub(1)).max(1) as f32;
        for (i, w) in hann.iter_mut().enumerate() {
            *w = 0.5 * (1.0 - (2.0 * PI * (i as f32) / denom).cos());
        }

        // Logarithmically spaced bin edges across [1 .. FFT_SIZE/2]
        let max_bin = FFT_SIZE / 2;
        let mut band_edges = [1usize; FFT_BAND_COUNT + 1];
        for (b, edge) in band_edges.iter_mut().enumerate() {
            let t = (b as f32) / (FFT_BAND_COUNT as f32);
            let mapped = (1.0_f32 * ((max_bin as f32).powf(t))).round() as usize;
            *edge = mapped.clamp(1, max_bin);
        }
        if let Some(last) = band_edges.last_mut() {
            *last = max_bin;
        }

        Self {
            ring: [0.0; FFT_SIZE],
            ring_pos: 0,
            samples_since_compute: 0,
            hann,
            real: [0.0; FFT_SIZE],
            imag: [0.0; FFT_SIZE],
            bands: [0.0; FFT_BAND_COUNT],
            band_edges,
        }
    }

    pub fn reset(&mut self) {
        self.ring.fill(0.0);
        self.real.fill(0.0);
        self.imag.fill(0.0);
        self.bands.fill(0.0);
        self.ring_pos = 0;
        self.samples_since_compute = 0;
    }

    #[inline]
    pub fn push_mono_sample(&mut self, sample: f32) {
        let clean = if sample.is_finite() { sample.clamp(-1.0, 1.0) } else { 0.0 };
        if let Some(slot) = self.ring.get_mut(self.ring_pos) {
            *slot = clean;
        }
        self.ring_pos = (self.ring_pos + 1) & (FFT_SIZE - 1);
        self.samples_since_compute = self.samples_since_compute.saturating_add(1);
        if self.samples_since_compute >= FFT_SIZE / 2 {
            self.samples_since_compute = 0;
            self.compute_spectrum();
        }
    }

    pub fn copy_bands_into(&self, out: &mut [f32]) -> usize {
        let n = out.len().min(FFT_BAND_COUNT);
        for (dst, src) in out.iter_mut().zip(self.bands.iter()).take(n) {
            *dst = *src;
        }
        n
    }

    pub fn bands(&self) -> &[f32; FFT_BAND_COUNT] {
        &self.bands
    }

    fn compute_spectrum(&mut self) {
        // Fill windowed input ordered from oldest to newest
        for i in 0..FFT_SIZE {
            let idx = (self.ring_pos + i) & (FFT_SIZE - 1);
            let s = self.ring.get(idx).copied().unwrap_or(0.0);
            let w = self.hann.get(i).copied().unwrap_or(1.0);
            if let Some(r) = self.real.get_mut(i) {
                *r = s * w;
            }
            if let Some(im) = self.imag.get_mut(i) {
                *im = 0.0;
            }
        }

        // Bit-reversal permutation
        let mut j = 0usize;
        for i in 1..FFT_SIZE {
            let mut bit = FFT_SIZE >> 1;
            while (j & bit) != 0 {
                j ^= bit;
                bit >>= 1;
            }
            j ^= bit;
            if i < j {
                self.real.swap(i, j);
                self.imag.swap(i, j);
            }
        }

        // Iterative Cooley-Tukey Radix-2 FFT
        let mut len = 2usize;
        while len <= FFT_SIZE {
            let half = len / 2;
            let angle = -2.0 * PI / (len as f32);
            let wlen_r = angle.cos();
            let wlen_i = angle.sin();

            let mut i = 0usize;
            while i < FFT_SIZE {
                let mut wr = 1.0_f32;
                let mut wi = 0.0_f32;
                for k in 0..half {
                    let idx1 = i + k;
                    let idx2 = idx1 + half;
                    let u_r = self.real.get(idx1).copied().unwrap_or(0.0);
                    let u_i = self.imag.get(idx1).copied().unwrap_or(0.0);
                    let v_r0 = self.real.get(idx2).copied().unwrap_or(0.0);
                    let v_i0 = self.imag.get(idx2).copied().unwrap_or(0.0);

                    let t_r = wr * v_r0 - wi * v_i0;
                    let t_i = wr * v_i0 + wi * v_r0;

                    if let Some(r1) = self.real.get_mut(idx1) { *r1 = u_r + t_r; }
                    if let Some(i1) = self.imag.get_mut(idx1) { *i1 = u_i + t_i; }
                    if let Some(r2) = self.real.get_mut(idx2) { *r2 = u_r - t_r; }
                    if let Some(i2) = self.imag.get_mut(idx2) { *i2 = u_i - t_i; }

                    let next_wr = wr * wlen_r - wi * wlen_i;
                    let next_wi = wr * wlen_i + wi * wlen_r;
                    wr = next_wr;
                    wi = next_wi;
                }
                i += len;
            }
            len <<= 1;
        }

        // Aggregate 32 logarithmic bands with fast attack + smooth peak decay
        let norm = 2.0 / (FFT_SIZE as f32);
        for b in 0..FFT_BAND_COUNT {
            let start = self.band_edges.get(b).copied().unwrap_or(1);
            let end = self.band_edges.get(b + 1).copied().unwrap_or(start + 1).max(start + 1).min(FFT_SIZE / 2);
            let mut sum_mag = 0.0_f32;
            let mut count = 0usize;
            for bin in start..end {
                let re = self.real.get(bin).copied().unwrap_or(0.0);
                let im = self.imag.get(bin).copied().unwrap_or(0.0);
                let mag = (re * re + im * im).sqrt() * norm;
                if mag.is_finite() {
                    sum_mag += mag;
                }
                count += 1;
            }
            let avg = if count > 0 { sum_mag / (count as f32) } else { 0.0 };
            // Perceptual dB-like compression to [0.0, 1.0]
            let scaled = (1.0 + avg * 18.0).ln() / 3.0_f32;
            let target = if scaled.is_finite() { scaled.clamp(0.0, 1.0) } else { 0.0 };
            if let Some(prev) = self.bands.get_mut(b) {
                *prev = if target >= *prev {
                    *prev * 0.35 + target * 0.65
                } else {
                    *prev * 0.82 + target * 0.18
                };
            }
        }
    }
}

#[cfg(test)]
#[allow(clippy::unwrap_used, clippy::expect_used, clippy::indexing_slicing)]
mod tests {
    use super::*;

    #[test]
    fn fft_detects_sine_energy_and_handles_nan() {
        let mut fft = FftAnalyzer::new();
        for n in 0..512 {
            let s = (2.0 * PI * 1000.0 * (n as f32) / 48_000.0).sin();
            fft.push_mono_sample(s);
        }
        let peak = fft.bands().iter().copied().fold(0.0_f32, f32::max);
        assert!(peak > 0.15 && peak <= 1.0);

        // Hostile NaN/Inf input must stay finite
        for _ in 0..256 {
            fft.push_mono_sample(f32::NAN);
            fft.push_mono_sample(f32::INFINITY);
        }
        assert!(fft.bands().iter().all(|v| v.is_finite() && *v >= 0.0 && *v <= 1.0));
    }
}
