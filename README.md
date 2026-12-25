# Pranav Player v5.3.3

**Dual-Engine 100% Offline Native Android Cinema & Music Player** built with Kotlin, Jetpack Compose, Media3 (`1.11.1`), NextLib (`1.11.1-0.19.0`), Native C++ `libVLC` (`3.7.6`), Coil 3 (`3.3.0`), Jetpack Glance (`1.2.0`), and a zero-crash Rust native DSP engine (`rust/video_core 5.3.3`).

## Highlights in v5.3.3
- **Real-Time Rust Music AutoTune Studio (`autotune.rs`, `MusicScreens.kt`):** Zero-allocation YIN vocal pitch tracker + dual-head raised-cosine granular pitch shifter running natively in Rust on the Mid vocal band (preserving stereo instruments and sub-180 Hz bass), with 12 Musical Keys (`C..B`), 5 Scales (`Chromatic`, `Major`, `Minor`, `Pentatonic`, `Harmonic Minor`), Strength (`0–100%`), Retune Speed (`Natural Glide` → `Hard T-Pain`), and 0% idle CPU when off.
- **Zero-Crash Verified Release Pipeline (`AGP 8.10.1` + `WorkManager 2.11.0` + `proguard-android.txt`):** Eliminated both `WorkManagerInitializer` and `VideoPlayerScreen` `VerifyError` crashes, fixed the OpenGL ES `#version 100` leading-newline shader bug in `CinemaEnhanceEffect.kt`, fixed scrollable EQ bottom-sheet clipping in `MusicScreens.kt`, and fixed `UserPreferencesRepository` `BALANCED` visual-effects default.
- **Dual Video Engine & Instant Seeking:** Fast Media3 + Rust default (256 KiB `FastLocalDataSource`, 30s/60s RAM cache, `PREVIOUS_SYNC` instant seeks, GPU Sharpness & Clarity, MX 25%–400% zoom, Pop-Up Video) + 1-tap live switch to Native C++ `libVLC 3.7.6`.
- **100% Offline Hard-Locked & 16 KB ELF Ready:** Zero `INTERNET` / `ACCESS_NETWORK_STATE` / `ACCESS_WIFI_STATE` permissions enforced by `aapt2` CI gate, strict `cargo clippy --all-targets -- -D warnings`, and 16 KB ELF + `zipalign -P 16` verification.
