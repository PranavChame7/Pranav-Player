# Pranav Player v4.2.0

**Ultra-Optimized 100% Offline Native Android Cinema & Music Player** built with Kotlin, Jetpack Compose, Media3 (`1.11.1`), NextLib (`1.11.1-0.19.0`), Coil 3 (`3.3.0`), Jetpack Glance (`1.2.0`), and a zero-crash Rust native engine (`rust/video_core/`).

## Highlights in v4.2.0
- **System Back Button Navigation Guard:** Pressing the Android system Back button or edge-back gesture NEVER abruptly closes the app—it cleanly closes active sheets/search/selection, steps out of nested folder trees and tabs, returns from Music to Video, and requires a 2-second double-back confirmation on the Cinema root.
- **True MX Player Pinch-to-Zoom & Aspect Engine:** Dedicated raw `TextureView` with synchronous `onRelease` detach, exact aspect box sizing, and a single unified `awaitEachGesture` controller (`25%–400%` centroid pinch zoom, clamped pan, haptic detents, floating zoom percentage pill, and `Reset 100%` chip).
- **Smart Launch Orientation:** Movies & Web Series open automatically in Landscape; normal/short `16:9` clips and vertical videos start cleanly in Portrait.
- **Symmetrical Landscape Cinema UI & Lean Architecture:** Removed AGSL shaders, 3D card/gyro bloat, and `SharedTransitionLayout` overhead for cool sustained 120–144Hz fluidity on Redmi 15 5G.
- **Zero-Error CI & 100% Offline Verified:** Strict `cargo clippy -D warnings`, `aapt2` zero-`INTERNET` proof, and 16 KB ELF (`LOAD` + `GNU_RELRO`) + `zipalign -P 16` verification.
