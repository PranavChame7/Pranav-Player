# Pranav Player v5.0.0

**Premium 100% Offline Native Android Cinema & Music Player** built with Kotlin, Jetpack Compose, Media3 (`1.11.1`), NextLib (`1.11.1-0.19.0`), Coil 3 (`3.3.0`), Jetpack Glance (`1.2.0`), AGSL Shaders, 3D Perspective Motion, and a zero-crash Rust native engine (`rust/video_core/`).

## Highlights in v5.0.0
- **Premium V5 Visual Redesign & 3D Motion:** Midnight Glass (`#07080C`) & Pure AMOLED themes, 6 curated luxury accent gradients (*Aurora Ember*, *Electric Cyan*, *Royal Gold*, *Emerald Neon*, *Pure Platinum*, *Dynamic Wallpaper*), AGSL Liquid Aurora ambient backdrop, animated Prismatic Glass Borders, Shockwave Tap Ripples, 3D Coverflow Continue Watching & Featured Albums, 3D Touch-Tilt + Specular Sheen, 180° 3D Flip Album Art with Gyroscope Depth Parallax, and expressive spring navigation transitions — all lifecycle-gated and thermally protected.
- **Live 32-Band Rust FFT Audio Visualizer:** Real-time `Aurora Bars`, `Orbital Ring`, and `Liquid Wave` modes rendered in Compose Canvas from Rust's zero-allocation Radix-2 FFT (`0%` CPU when off or backgrounded).
- **Zero-Bug Playback Core Preserved:** Zero-rebuild live Volume Boost (`101%–200%`), 10-band EQ, Night Mode & Audio Delay; VLC-style `SeekableLocalExtractorsFactory` for Cues-less & broken-index MKVs; unified `awaitEachGesture` 48dp seekbar; raw `TextureView` MX Player 25%–400% centroid pinch-zoom; Smart Portrait/Landscape orientation; and complete `BackHandler` system-back guards.
- **100% Offline Verified & Zero-Error CI:** Strict `tools:node="remove"` Zero-Internet lock verified by `aapt2`, `cargo clippy -D warnings`, `cargo test`, `gradle testDebugUnitTest`, and 16 KB ELF (`LOAD` + `GNU_RELRO`) + `zipalign -P 16` gates.
