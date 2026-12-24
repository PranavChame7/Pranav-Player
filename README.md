# Pranav Player v2.0.0

**100% Offline Native Android Video & Music Player** built with Kotlin, Jetpack Compose, Media3 (`1.11.1`), NextLib (`1.11.1-0.19.0`), Coil 3 (`3.7.0`), Jetpack Glance (`1.2.0`), and a zero-crash Rust native engine (`rust/video_core/`).

## Strict Offline Guarantee
- **Zero Network Permissions:** `INTERNET`, `ACCESS_NETWORK_STATE`, and `ACCESS_WIFI_STATE` are explicitly stripped via `tools:node="remove"` and verified on every CI APK with `aapt2 dump permissions`.
- **Zero Network Dependencies:** No OkHttp, no HLS/DASH/RTSP/RTMP streaming modules, no analytics, no telemetry.
- **Local-Only `ACTION_VIEW`:** Handles strictly `content://` and `file://` video and audio files.

## Architecture (3 Lean Modules)
- `rust/video_core/` — Zero-crash Rust crate (`opt-level = 3`, `lto = "fat"`, `panic = "unwind"`, Clippy bans on `unwrap`/`expect`/`panic`/`indexing_slicing`) compiled with 16 KB ELF page alignment (`arm64-v8a`, `armeabi-v7a`, `x86_64`). Provides Audio DSP (10-band EQ, 200% boost + soft limiter, Night Mode DRC, Mid-Side Sing vocal cut, 5.1/7.1 downmix), 32-band Radix-2 FFT visualizer, encoding-aware subtitle parser + fuzzy local subtitle matcher, `.lrc` lyrics parser, local `.m3u` parser/exporter, 64-bit head/tail duplicate hasher, and clean title filename parser.
- `:core:native` — Pure `DirectByteBuffer` JNI bridge, Media3 `RustAudioProcessor` (with hardware audio offload fast-path), and bidirectional A/V delay sink.
- `:app` — Dual-section Video & Music player, Watch Log (clean titles only), MX + VLC gestures & floating Pop-Up video, Stealth Hidden Vault, Offline Media Studio (`media3-transformer`), 1-Tap Quick Backup, Jetpack Glance 4×1 & 4×2 Widgets, App Shortcuts, and HyperOS Quick Settings Tile.

## Redmi 15 5G / HyperOS 3 Tuning
- Strict Video ↔ Music mutual exclusion via `RuntimeEngineCoordinator`.
- Hardware Audio Offload fast-path when DSP is flat & visualizer is hidden.
- `PranavPlaybackService` `onTaskRemoved()` guard + `onPlaybackResumption()` cold-start restore + built-in HyperOS Background Guard wizard.
- Curated `baseline-prof.txt` + `ProfileInstaller` + `ReportDrawnWhen`.

## GitHub Release Signing Secrets
Configure these repository secrets in GitHub Settings → Secrets and variables → Actions (or a git-ignored local `keystore.properties`):
- `KEYSTORE_BASE64`: Base64-encoded `.jks`/`.keystore` file
- `KEYSTORE_PASSWORD`: Keystore password
- `KEY_ALIAS`: Signing key alias
- `KEY_PASSWORD`: Signing key password
