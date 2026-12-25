# Pranav Player v5.3.0

**Dual-Engine 100% Offline Native Android Cinema & Music Player** with safe, issue-free defaults out of the box and a zero-error GitHub Actions APK pipeline.

## Highlights in v5.3.0
- **Clean, Issue-Free Defaults Out of the Box:**
  - **Video Engine:** `Media3 + Rust` default (256 KiB `FastLocalDataSource`, 30s/60s RAM window, 50 ms startup, `PREVIOUS_SYNC` instant seeks, Rust 200% Audio DSP, GPU Sharpness & Clarity, MX 25%–400% zoom, Pop-Up Video) + 1-tap live switch to **Native C++ `libVLC 3.7.6`**.
  - **Visuals & Battery:** `Balanced Glass` default (smooth frosted glass & springs without continuous background AGSL shader heat or idle gyroscope drain; `Ultra 3D & Shaders` and `32-band FFT Visualizer` remain 1 tap away) + **Reset All Settings to Defaults** button in Settings.
- **Android 12–16 Widget & Quick Settings Crash Fix:** Glance Home Widgets, App Shortcuts, and `PranavQuickSettingsTile` now dispatch playback commands via Media3 `SessionToken` + `MediaController` (eliminating `BackgroundServiceStartNotAllowedException`).
- **Zero-Error GitHub Actions APK Workflow:** Dynamic `sdkmanager`, `ANDROID_NDK_HOME`, and `llvm-readelf` resolution, 4 GB R8 JVM heap (`gradle.properties`), `build_type` selector (`release` default with debug-signing fallback when no secrets are set), `cargo clippy -- -D warnings`, `aapt2` Zero-Internet proof, and 16 KB ELF + `zipalign -P 16` verification.
