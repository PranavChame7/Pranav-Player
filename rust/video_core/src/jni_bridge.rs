use crate::autotune::{AutotuneConfig, AutotuneScale};
use crate::dsp::{DownmixMode, DspConfig, DspEngine, EqPreset, DSP_FFT_BINS, EQ_BAND_COUNT};
use crate::filename::parse_filename;
use crate::hasher::{compute_opensubtitles_hash_from_chunks, CHUNK_SIZE};
use crate::lyrics::parse_lrc_bytes;
use crate::playlist::{export_m3u, parse_m3u, PlaylistEntry};
use crate::subtitle::{cues_to_srt, match_local_subtitles, parse_and_transform};
use jni::objects::{JByteArray, JByteBuffer, JClass, JFloatArray, JString};
use jni::sys::{jboolean, jdouble, jfloat, jint, jlong, jstring, JNI_TRUE};
use jni::JNIEnv;
use serde::Serialize;
use std::panic::{catch_unwind, AssertUnwindSafe};

fn to_jstring(env: &JNIEnv, value: &str) -> jstring {
    env.new_string(value).map(|s| s.into_raw()).unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_pranavplayer_core_nativebridge_RustVideoCore_nativeCreateDspEngine(
    _env: JNIEnv, _class: JClass, sample_rate: jint, channels: jint,
) -> jlong {
    catch_unwind(AssertUnwindSafe(|| {
        let engine = Box::new(DspEngine::new(sample_rate.max(8_000) as u32, channels.max(1) as usize));
        Box::into_raw(engine) as jlong
    })).unwrap_or(0)
}

#[no_mangle]
pub extern "system" fn Java_com_pranavplayer_core_nativebridge_RustVideoCore_nativeDestroyDspEngine(
    _env: JNIEnv, _class: JClass, handle: jlong,
) {
    if handle == 0 { return; }
    let _ = catch_unwind(AssertUnwindSafe(|| unsafe { drop(Box::from_raw(handle as *mut DspEngine)); }));
}

#[no_mangle]
pub extern "system" fn Java_com_pranavplayer_core_nativebridge_RustVideoCore_nativeConfigureDsp(
    env: JNIEnv, _class: JClass, handle: jlong, boost_gain: jfloat, eq_bands: JFloatArray,
    bass_boost_db: jfloat, night_mode: jboolean, downmix_mode: jint, vocal_reduction: jfloat,
    autotune_strength: jfloat, autotune_key: jint, autotune_scale: jint, autotune_retune_speed: jfloat,
) {
    if handle == 0 { return; }
    let _ = catch_unwind(AssertUnwindSafe(|| {
        let mut bands = [0.0_f32; EQ_BAND_COUNT];
        if let Ok(len) = env.get_array_length(&eq_bands) {
            if len as usize >= EQ_BAND_COUNT {
                let _ = env.get_float_array_region(&eq_bands, 0, &mut bands);
            }
        }
        let engine = unsafe { &mut *(handle as *mut DspEngine) };
        engine.configure(DspConfig {
            boost_gain, eq_bands_db: bands, bass_boost_db,
            night_mode: night_mode == JNI_TRUE,
            downmix_mode: DownmixMode::from_i32(downmix_mode),
            vocal_reduction,
            autotune: AutotuneConfig {
                strength: autotune_strength,
                key_semitone: autotune_key.rem_euclid(12) as u8,
                scale: AutotuneScale::from_i32(autotune_scale),
                retune_speed: autotune_retune_speed,
            },
        });
    }));
}

#[no_mangle]
pub extern "system" fn Java_com_pranavplayer_core_nativebridge_RustVideoCore_nativeResetDsp(
    _env: JNIEnv, _class: JClass, handle: jlong,
) {
    if handle == 0 { return; }
    let _ = catch_unwind(AssertUnwindSafe(|| {
        let engine = unsafe { &mut *(handle as *mut DspEngine) };
        engine.reset_state();
    }));
}

#[no_mangle]
pub extern "system" fn Java_com_pranavplayer_core_nativebridge_RustVideoCore_nativeSetDspFftEnabled(
    _env: JNIEnv, _class: JClass, handle: jlong, enabled: jboolean,
) {
    if handle == 0 { return; }
    let _ = catch_unwind(AssertUnwindSafe(|| {
        let engine = unsafe { &mut *(handle as *mut DspEngine) };
        engine.set_fft_enabled(enabled == JNI_TRUE);
    }));
}

#[no_mangle]
pub extern "system" fn Java_com_pranavplayer_core_nativebridge_RustVideoCore_nativeGetDspFftBins(
    env: JNIEnv, _class: JClass, handle: jlong, out_bins: JFloatArray,
) -> jint {
    if handle == 0 { return 0; }
    catch_unwind(AssertUnwindSafe(|| {
        let mut buf = [0.0_f32; DSP_FFT_BINS];
        let engine = unsafe { &*(handle as *const DspEngine) };
        let count = engine.copy_fft_bins(&mut buf);
        if let Ok(len) = env.get_array_length(&out_bins) {
            let write_len = count.min(len.max(0) as usize);
            if let Some(slice) = buf.get(..write_len) {
                let _ = env.set_float_array_region(&out_bins, 0, slice);
                return write_len as jint;
            }
        }
        0
    })).unwrap_or(0)
}

#[no_mangle]
pub extern "system" fn Java_com_pranavplayer_core_nativebridge_RustVideoCore_nativeGetDspRmsEnergy(
    _env: JNIEnv, _class: JClass, handle: jlong,
) -> jfloat {
    if handle == 0 { return 0.0; }
    catch_unwind(AssertUnwindSafe(|| {
        let engine = unsafe { &*(handle as *const DspEngine) };
        engine.last_rms_energy()
    })).unwrap_or(0.0)
}

#[no_mangle]
pub extern "system" fn Java_com_pranavplayer_core_nativebridge_RustVideoCore_nativeProcessPcm16(
    env: JNIEnv, _class: JClass, handle: jlong, input_buf: JByteBuffer,
    input_offset: jint, input_bytes: jint, output_buf: JByteBuffer,
) -> jint {
    if handle == 0 || input_offset < 0 || input_bytes <= 0 { return 0; }
    catch_unwind(AssertUnwindSafe(|| {
        let in_ptr = match env.get_direct_buffer_address(&input_buf) { Ok(p) => p, Err(_) => return -1 };
        let in_cap = match env.get_direct_buffer_capacity(&input_buf) { Ok(c) => c, Err(_) => return -1 };
        let out_ptr = match env.get_direct_buffer_address(&output_buf) { Ok(p) => p, Err(_) => return -1 };
        let out_cap = match env.get_direct_buffer_capacity(&output_buf) { Ok(c) => c, Err(_) => return -1 };
        let offset = input_offset as usize;
        let len = input_bytes as usize;
        if offset.saturating_add(len) > in_cap { return -2; }
        let input_slice = unsafe { std::slice::from_raw_parts(in_ptr.add(offset), len) };
        let output_slice = unsafe { std::slice::from_raw_parts_mut(out_ptr, out_cap) };
        let engine = unsafe { &mut *(handle as *mut DspEngine) };
        engine.process_pcm16_bytes(input_slice, output_slice) as jint
    })).unwrap_or(-3)
}

#[no_mangle]
pub extern "system" fn Java_com_pranavplayer_core_nativebridge_RustVideoCore_nativeParseSubtitle(
    mut env: JNIEnv, _class: JClass, raw_bytes: JByteArray, format_hint: JString,
    shift_ms: jlong, src_fps: jdouble, dst_fps: jdouble,
) -> jstring {
    catch_unwind(AssertUnwindSafe(|| {
        let bytes = env.convert_byte_array(&raw_bytes).unwrap_or_default();
        let hint: String = env.get_string(&format_hint).map(Into::into).unwrap_or_default();
        let parsed = parse_and_transform(&bytes, &hint, shift_ms, src_fps, dst_fps);
        let json = serde_json::to_string(&parsed).unwrap_or_else(|_| "{}".to_string());
        to_jstring(&env, &json)
    })).unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_pranavplayer_core_nativebridge_RustVideoCore_nativeConvertSubtitleToSrt(
    mut env: JNIEnv, _class: JClass, raw_bytes: JByteArray, format_hint: JString,
    shift_ms: jlong, src_fps: jdouble, dst_fps: jdouble,
) -> jstring {
    catch_unwind(AssertUnwindSafe(|| {
        let bytes = env.convert_byte_array(&raw_bytes).unwrap_or_default();
        let hint: String = env.get_string(&format_hint).map(Into::into).unwrap_or_default();
        let parsed = parse_and_transform(&bytes, &hint, shift_ms, src_fps, dst_fps);
        to_jstring(&env, &cues_to_srt(&parsed.cues))
    })).unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_pranavplayer_core_nativebridge_RustVideoCore_nativeMatchSubtitles(
    mut env: JNIEnv, _class: JClass, video_path: JString, candidates_json: JString,
) -> jstring {
    catch_unwind(AssertUnwindSafe(|| {
        let vp: String = env.get_string(&video_path).map(Into::into).unwrap_or_default();
        let cjson: String = env.get_string(&candidates_json).map(Into::into).unwrap_or_default();
        let candidates: Vec<String> = serde_json::from_str(&cjson).unwrap_or_default();
        let matches = match_local_subtitles(&vp, &candidates);
        let json = serde_json::to_string(&matches).unwrap_or_else(|_| "[]".to_string());
        to_jstring(&env, &json)
    })).unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_pranavplayer_core_nativebridge_RustVideoCore_nativeParseLyrics(
    env: JNIEnv, _class: JClass, raw_bytes: JByteArray,
) -> jstring {
    catch_unwind(AssertUnwindSafe(|| {
        let bytes = env.convert_byte_array(&raw_bytes).unwrap_or_default();
        let parsed = parse_lrc_bytes(&bytes);
        let json = serde_json::to_string(&parsed).unwrap_or_else(|_| "{}".to_string());
        to_jstring(&env, &json)
    })).unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_pranavplayer_core_nativebridge_RustVideoCore_nativeParseM3u(
    mut env: JNIEnv, _class: JClass, content: JString,
) -> jstring {
    catch_unwind(AssertUnwindSafe(|| {
        let text: String = env.get_string(&content).map(Into::into).unwrap_or_default();
        let entries = parse_m3u(&text);
        let json = serde_json::to_string(&entries).unwrap_or_else(|_| "[]".to_string());
        to_jstring(&env, &json)
    })).unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_pranavplayer_core_nativebridge_RustVideoCore_nativeExportM3u(
    mut env: JNIEnv, _class: JClass, entries_json: JString,
) -> jstring {
    catch_unwind(AssertUnwindSafe(|| {
        let raw: String = env.get_string(&entries_json).map(Into::into).unwrap_or_default();
        let entries: Vec<PlaylistEntry> = serde_json::from_str(&raw).unwrap_or_default();
        to_jstring(&env, &export_m3u(&entries))
    })).unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_pranavplayer_core_nativebridge_RustVideoCore_nativeHashChunks(
    env: JNIEnv, _class: JClass, file_size: jlong, head_64k: JByteArray, tail_64k: JByteArray,
) -> jstring {
    catch_unwind(AssertUnwindSafe(|| {
        if file_size < 0 { return to_jstring(&env, ""); }
        let head = env.convert_byte_array(&head_64k).unwrap_or_default();
        let tail = env.convert_byte_array(&tail_64k).unwrap_or_default();
        let hash = compute_opensubtitles_hash_from_chunks(file_size as u64, &head, &tail).unwrap_or_default();
        to_jstring(&env, &hash)
    })).unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_pranavplayer_core_nativebridge_RustVideoCore_nativeParseFilename(
    mut env: JNIEnv, _class: JClass, filename: JString,
) -> jstring {
    catch_unwind(AssertUnwindSafe(|| {
        let name: String = env.get_string(&filename).map(Into::into).unwrap_or_default();
        let parsed = parse_filename(&name);
        let json = serde_json::to_string(&parsed).unwrap_or_else(|_| "{}".to_string());
        to_jstring(&env, &json)
    })).unwrap_or(std::ptr::null_mut())
}

#[derive(Serialize)]
struct SelfTestReport {
    core_version: &'static str,
    dsp_ok: bool,
    vocal_reduction_ok: bool,
    autotune_ok: bool,
    fft_ok: bool,
    subtitle_ok: bool,
    sub_matcher_ok: bool,
    lyrics_ok: bool,
    playlist_ok: bool,
    hasher_ok: bool,
    filename_ok: bool,
    all_passed: bool,
    summary: String,
}

#[no_mangle]
pub extern "system" fn Java_com_pranavplayer_core_nativebridge_RustVideoCore_nativeSelfTest(
    env: JNIEnv, _class: JClass,
) -> jstring {
    catch_unwind(AssertUnwindSafe(|| {
        let mut dsp = DspEngine::new(48_000, 6);
        dsp.configure(DspConfig {
            boost_gain: 2.0, eq_bands_db: EqPreset::Cinema.bands_db(),
            bass_boost_db: 4.0, night_mode: true,
            downmix_mode: DownmixMode::Stereo, vocal_reduction: 0.0, autotune: AutotuneConfig::default(),
        });
        let sample_frame: [i16; 6] = [18_000, 12_000, 15_000, 4_000, 5_000, 5_000];
        let mut in_bytes = Vec::with_capacity(12);
        for s in sample_frame { in_bytes.extend_from_slice(&s.to_le_bytes()); }
        let mut out_bytes = [0u8; 4];
        let dsp_ok = dsp.process_pcm16_bytes(&in_bytes, &mut out_bytes) == 4;

        let mut vocal_dsp = DspEngine::new(48_000, 2);
        vocal_dsp.configure(DspConfig { vocal_reduction: 1.0, ..Default::default() });
        vocal_dsp.set_fft_enabled(true);
        let mut v_in = Vec::with_capacity(512 * 4);
        for n in 0..512 {
            let s = ((2.0 * std::f32::consts::PI * 1000.0 * n as f32 / 48_000.0).sin() * 14_000.0) as i16;
            v_in.extend_from_slice(&s.to_le_bytes());
            v_in.extend_from_slice(&s.to_le_bytes());
        }
        let mut v_out = vec![0u8; v_in.len()];
        let vocal_reduction_ok = vocal_dsp.process_pcm16_bytes(&v_in, &mut v_out) == v_in.len();
        let mut bins = [0.0_f32; DSP_FFT_BINS];
        let fft_written = vocal_dsp.copy_fft_bins(&mut bins);
        let fft_ok = fft_written == DSP_FFT_BINS && bins.iter().all(|v| v.is_finite());

        let mut at_dsp = DspEngine::new(48_000, 2);
        at_dsp.configure(DspConfig {
            autotune: AutotuneConfig { strength: 0.85, key_semitone: 9, scale: AutotuneScale::Major, retune_speed: 0.9 },
            ..Default::default()
        });
        let mut at_out = vec![0u8; v_in.len()];
        let autotune_ok = at_dsp.process_pcm16_bytes(&v_in, &mut at_out) == v_in.len();

        let sub = parse_and_transform(b"1\n00:00:10,000 --> 00:00:12,000\nPranav Player\n", "srt", 500, 25.0, 25.0);
        let subtitle_ok = sub.cues.first().map(|c| c.start_ms == 10_500).unwrap_or(false);

        let matched = match_local_subtitles("/Movies/Dune.2021.mkv", &["/Movies/Subs/Dune.2021.en.srt".to_string()]);
        let sub_matcher_ok = matched.first().map(|m| m.score >= 50).unwrap_or(false);

        let lrc = parse_lrc_bytes(b"[00:05.00]Synced line\n");
        let lyrics_ok = lrc.is_synced && lrc.lines.first().map(|l| l.timestamp_ms == 5_000).unwrap_or(false);

        let m3u = parse_m3u("#EXTM3U\n#EXTINF:180,Local\n/Music/track.flac\nhttps://blocked.example/live.m3u8\n");
        let playlist_ok = m3u.len() == 1 && m3u.first().map(|e| e.url == "/Music/track.flac").unwrap_or(false);

        let zeros = vec![0u8; CHUNK_SIZE];
        let hasher_ok = compute_opensubtitles_hash_from_chunks(CHUNK_SIZE as u64, &zeros, &zeros)
            .map(|h| h == "0000000000010000").unwrap_or(false);

        let fn_parsed = parse_filename("Interstellar.2014.1080p.BluRay.x265.Dual.Audio.ESub.mkv");
        let filename_ok = fn_parsed.display_title == "Interstellar (2014)";

        let all_passed = dsp_ok && vocal_reduction_ok && autotune_ok && fft_ok && subtitle_ok && sub_matcher_ok && lyrics_ok && playlist_ok && hasher_ok && filename_ok;
        let report = SelfTestReport {
            core_version: env!("CARGO_PKG_VERSION"),
            dsp_ok, vocal_reduction_ok, autotune_ok, fft_ok, subtitle_ok, sub_matcher_ok, lyrics_ok, playlist_ok, hasher_ok, filename_ok, all_passed,
            summary: if all_passed { "All 9 Rust v5.0 native engines verified in-process.".to_string() }
            else { "One or more Rust native checks failed.".to_string() },
        };
        to_jstring(&env, &serde_json::to_string(&report).unwrap_or_else(|_| "{}".to_string()))
    })).unwrap_or(std::ptr::null_mut())
}
