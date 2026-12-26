use crate::filename::parse_filename;
use chardetng::EncodingDetector;
use encoding_rs::{Encoding, UTF_16BE, UTF_16LE, UTF_8};
use regex::Regex;
use serde::{Deserialize, Serialize};
use std::collections::BTreeSet;
use std::sync::OnceLock;

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
pub struct SubtitleCue {
    pub index: u32,
    pub start_ms: i64,
    pub end_ms: i64,
    pub text: String,
    pub style: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
pub struct ParsedSubtitle {
    pub detected_encoding: String,
    pub format: String,
    pub cues: Vec<SubtitleCue>,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
pub struct SubtitleMatch {
    pub path: String,
    pub score: i32,
    pub reason: String,
}

pub fn decode_to_utf8(bytes: &[u8]) -> (String, String) {
    if let Some(rest) = bytes.strip_prefix(&[0xEF, 0xBB, 0xBF]) {
        let (cow, _, _) = UTF_8.decode(rest);
        return (cow.into_owned(), "UTF-8-BOM".to_string());
    }
    if let Some(rest) = bytes.strip_prefix(&[0xFF, 0xFE]) {
        let (cow, _, _) = UTF_16LE.decode(rest);
        return (cow.into_owned(), "UTF-16LE".to_string());
    }
    if let Some(rest) = bytes.strip_prefix(&[0xFE, 0xFF]) {
        let (cow, _, _) = UTF_16BE.decode(rest);
        return (cow.into_owned(), "UTF-16BE".to_string());
    }
    if let Ok(valid_utf8) = std::str::from_utf8(bytes) {
        return (valid_utf8.to_string(), "UTF-8".to_string());
    }
    let mut detector = EncodingDetector::new();
    detector.feed(bytes, true);
    let encoding: &'static Encoding = detector.guess(None, true);
    let (cow, _, _) = encoding.decode(bytes);
    (cow.into_owned(), encoding.name().to_string())
}

fn parse_hms_ms(ts: &str) -> Option<i64> {
    let clean = ts.trim().replace(',', ".");
    let mut it = clean.split(':');
    let p0 = it.next()?;
    let p1 = it.next()?;
    let (hours, mins, sec_part) = match it.next() {
        Some(p2) => (p0.parse::<i64>().ok()?, p1.parse::<i64>().ok()?, p2),
        None => (0, p0.parse::<i64>().ok()?, p1),
    };
    let mut sec_split = sec_part.split('.');
    let secs = sec_split.next()?.parse::<i64>().ok()?;
    let frac = sec_split.next().unwrap_or("0");
    let digits: String = frac.chars().take(3).collect();
    let ms = match digits.len() {
        0 => 0,
        1 => digits.parse::<i64>().ok()? * 100,
        2 => digits.parse::<i64>().ok()? * 10,
        _ => digits.parse::<i64>().ok()?,
    };
    Some(
        hours.saturating_mul(3_600_000)
            .saturating_add(mins.saturating_mul(60_000))
            .saturating_add(secs.saturating_mul(1_000))
            .saturating_add(ms),
    )
}

fn parse_ass_time(ts: &str) -> Option<i64> {
    let mut it = ts.trim().split(':');
    let hours = it.next()?.parse::<i64>().ok()?;
    let mins = it.next()?.parse::<i64>().ok()?;
    let sec_cs = it.next()?;
    let mut sec_split = sec_cs.split('.');
    let secs = sec_split.next()?.parse::<i64>().ok()?;
    let cs = sec_split.next().unwrap_or("0").chars().take(2).collect::<String>().parse::<i64>().ok()?;
    Some(
        hours.saturating_mul(3_600_000)
            .saturating_add(mins.saturating_mul(60_000))
            .saturating_add(secs.saturating_mul(1_000))
            .saturating_add(cs.saturating_mul(10)),
    )
}

fn ass_override_regex() -> Option<&'static Regex> {
    static RE: OnceLock<Option<Regex>> = OnceLock::new();
    RE.get_or_init(|| Regex::new(r"\{[^}]*\}").ok()).as_ref()
}

fn srt_vtt_tag_regex() -> Option<&'static Regex> {
    static RE: OnceLock<Option<Regex>> = OnceLock::new();
    RE.get_or_init(|| Regex::new(r"(?is)</?(?:i|b|u|s|font|c|v|lang|ruby|rt)\b[^>]*>").ok()).as_ref()
}

fn clean_srt_vtt_markup(raw: &str) -> String {
    let no_ass = ass_override_regex()
        .map(|re| re.replace_all(raw, "").into_owned())
        .unwrap_or_else(|| raw.to_string());
    let no_tags = srt_vtt_tag_regex()
        .map(|re| re.replace_all(&no_ass, "").into_owned())
        .unwrap_or(no_ass);
    no_tags
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&#39;", "'")
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .trim()
        .to_string()
}

fn detect_format(text: &str, hint: &str) -> &'static str {
    let lower_hint = hint.trim().to_ascii_lowercase();
    if lower_hint == "ass" || lower_hint == "ssa" { return "ass"; }
    if lower_hint == "vtt" || lower_hint == "webvtt" { return "vtt"; }
    if lower_hint == "srt" { return "srt"; }
    let trimmed = text.trim_start();
    if trimmed.starts_with("WEBVTT") { "vtt" }
    else if text.contains("[Script Info]") || text.contains("Dialogue:") { "ass" }
    else { "srt" }
}

fn parse_srt_or_vtt(text: &str, is_vtt: bool) -> Vec<SubtitleCue> {
    let normalized = text.replace("\r\n", "\n").replace('\r', "\n");
    let mut cues = Vec::new();
    let mut next_index = 1u32;

    for block in normalized.split("\n\n") {
        let lines: Vec<&str> = block.lines().map(str::trim_end).filter(|l| !l.trim().is_empty()).collect();
        let Some(&first_line) = lines.first() else { continue };
        if is_vtt && (first_line.starts_with("WEBVTT") || first_line.starts_with("NOTE") || first_line.starts_with("STYLE")) {
            continue;
        }
        let Some(arrow_idx) = lines.iter().position(|l| l.contains("-->")) else { continue };
        let Some(&timing_line) = lines.get(arrow_idx) else { continue };
        let mut timing_parts = timing_line.split("-->");
        let Some(start_raw) = timing_parts.next() else { continue };
        let Some(end_rest) = timing_parts.next() else { continue };
        let end_raw = end_rest.split_whitespace().next().unwrap_or("");
        let (Some(start_ms), Some(end_ms)) = (parse_hms_ms(start_raw), parse_hms_ms(end_raw)) else { continue };
        let raw_body = lines.get(arrow_idx + 1..).unwrap_or(&[]).join("\n");
        let body = clean_srt_vtt_markup(&raw_body);
        if body.is_empty() { continue; }
        cues.push(SubtitleCue { index: next_index, start_ms, end_ms: end_ms.max(start_ms), text: body, style: None });
        next_index = next_index.saturating_add(1);
    }
    cues
}

fn parse_ass(text: &str) -> Vec<SubtitleCue> {
    let normalized = text.replace("\r\n", "\n").replace('\r', "\n");
    let mut cues = Vec::new();
    let mut next_index = 1u32;
    for line in normalized.lines() {
        let trimmed = line.trim_start();
        let Some(payload) = trimmed.strip_prefix("Dialogue:") else { continue };
        let fields: Vec<&str> = payload.trim_start().splitn(10, ',').collect();
        let (Some(&f_start), Some(&f_end), Some(&f_style), Some(&f_text)) =
            (fields.get(1), fields.get(2), fields.get(3), fields.get(9))
        else { continue };
        let (Some(start_ms), Some(end_ms)) = (parse_ass_time(f_start), parse_ass_time(f_end)) else { continue };
        let style = f_style.trim().to_string();
        let stripped = ass_override_regex()
            .map(|re| re.replace_all(f_text, "").into_owned())
            .unwrap_or_else(|| f_text.to_string());
        let cleaned = stripped
            .replace("\\N", "\n")
            .replace("\\n", "\n")
            .replace("\\h", " ")
            .trim()
            .to_string();
        if cleaned.is_empty() { continue; }
        cues.push(SubtitleCue {
            index: next_index,
            start_ms,
            end_ms: end_ms.max(start_ms),
            text: cleaned,
            style: if style.is_empty() { None } else { Some(style) },
        });
        next_index = next_index.saturating_add(1);
    }
    cues
}

pub fn shift_cues(cues: &mut [SubtitleCue], offset_ms: i64) {
    if offset_ms == 0 { return; }
    for cue in cues.iter_mut() {
        cue.start_ms = cue.start_ms.saturating_add(offset_ms).max(0);
        cue.end_ms = cue.end_ms.saturating_add(offset_ms).max(cue.start_ms);
    }
}

pub fn convert_fps(cues: &mut [SubtitleCue], source_fps: f64, target_fps: f64) {
    if !source_fps.is_finite() || !target_fps.is_finite() || source_fps <= 0.0 || target_fps <= 0.0 || (source_fps - target_fps).abs() < 1e-6 {
        return;
    }
    let ratio = source_fps / target_fps;
    for cue in cues.iter_mut() {
        cue.start_ms = ((cue.start_ms as f64) * ratio).round().max(0.0) as i64;
        cue.end_ms = ((cue.end_ms as f64) * ratio).round().max(cue.start_ms as f64) as i64;
    }
}

pub fn parse_and_transform(
    raw_bytes: &[u8],
    format_hint: &str,
    shift_ms: i64,
    source_fps: f64,
    target_fps: f64,
) -> ParsedSubtitle {
    let (decoded, encoding) = decode_to_utf8(raw_bytes);
    let format = detect_format(&decoded, format_hint);
    let mut cues = match format {
        "ass" => parse_ass(&decoded),
        "vtt" => parse_srt_or_vtt(&decoded, true),
        _ => parse_srt_or_vtt(&decoded, false),
    };
    convert_fps(&mut cues, source_fps, target_fps);
    shift_cues(&mut cues, shift_ms);
    ParsedSubtitle { detected_encoding: encoding, format: format.to_string(), cues }
}

fn format_srt_timestamp(ms: i64) -> String {
    let clamped = ms.max(0);
    let hours = clamped / 3_600_000;
    let mins = (clamped % 3_600_000) / 60_000;
    let secs = (clamped % 60_000) / 1_000;
    let millis = clamped % 1_000;
    format!("{hours:02}:{mins:02}:{secs:02},{millis:03}")
}

pub fn cues_to_srt(cues: &[SubtitleCue]) -> String {
    let mut out = String::with_capacity(cues.len().saturating_mul(64));
    for (idx, cue) in cues.iter().enumerate() {
        out.push_str(&(idx + 1).to_string());
        out.push('\n');
        out.push_str(&format_srt_timestamp(cue.start_ms));
        out.push_str(" --> ");
        out.push_str(&format_srt_timestamp(cue.end_ms));
        out.push('\n');
        out.push_str(&cue.text);
        out.push_str("\n\n");
    }
    out
}

fn stem_and_dir(path: &str) -> (&str, &str) {
    let normalized = path.trim();
    let (dir, file) = match normalized.rsplit_once(['/', '\\']) {
        Some((d, f)) => (d, f),
        None => ("", normalized),
    };
    let stem = match file.rsplit_once('.') {
        Some((s, _)) => s,
        None => file,
    };
    (dir, stem)
}

fn tokenize(s: &str) -> BTreeSet<String> {
    s.to_lowercase()
        .split(|c: char| !c.is_alphanumeric())
        .filter(|t| t.len() >= 2)
        .map(String::from)
        .collect()
}

pub fn match_local_subtitles(video_path: &str, candidate_paths: &[String]) -> Vec<SubtitleMatch> {
    let (video_dir, video_stem) = stem_and_dir(video_path);
    let video_stem_lower = video_stem.to_lowercase();
    let video_parsed = parse_filename(video_stem);
    let video_tokens = tokenize(&video_parsed.clean_title);

    let mut matches: Vec<SubtitleMatch> = candidate_paths
        .iter()
        .filter_map(|cand| {
            let (cand_dir, cand_stem) = stem_and_dir(cand);
            let cand_stem_lower = cand_stem.to_lowercase();
            let cand_parsed = parse_filename(cand_stem);
            let cand_tokens = tokenize(&cand_parsed.clean_title);

            let mut score = 0i32;
            let mut reasons = Vec::new();

            if cand_stem_lower == video_stem_lower {
                score += 100;
                reasons.push("exact stem");
            } else if cand_stem_lower.starts_with(&video_stem_lower) {
                score += 80;
                reasons.push("stem+lang");
            }

            if !video_dir.is_empty() {
                if cand_dir.eq_ignore_ascii_case(video_dir) {
                    score += 30;
                    reasons.push("same folder");
                } else {
                    let sub_a = format!("{video_dir}/subs");
                    let sub_b = format!("{video_dir}/subtitles");
                    let lower_cd = cand_dir.to_ascii_lowercase();
                    if lower_cd.starts_with(&sub_a.to_ascii_lowercase()) || lower_cd.starts_with(&sub_b.to_ascii_lowercase()) {
                        score += 22;
                        reasons.push("Subs subfolder");
                    } else if lower_cd.contains("download") {
                        score += 5;
                    }
                }
            }

            if video_parsed.season.is_some() && video_parsed.season == cand_parsed.season && video_parsed.episode == cand_parsed.episode {
                score += 45;
                reasons.push("S/E match");
            } else if video_parsed.season.is_some() && cand_parsed.season.is_some() && (video_parsed.season != cand_parsed.season || video_parsed.episode != cand_parsed.episode) {
                score -= 50;
            }

            let mut has_content_match = cand_stem_lower == video_stem_lower
                || cand_stem_lower.starts_with(&video_stem_lower)
                || (video_parsed.season.is_some()
                    && video_parsed.season == cand_parsed.season
                    && video_parsed.episode == cand_parsed.episode);

            if !video_tokens.is_empty() && !cand_tokens.is_empty() {
                let overlap = video_tokens.intersection(&cand_tokens).count() as i32;
                let union = video_tokens.union(&cand_tokens).count().max(1) as i32;
                let jaccard = (overlap * 50) / union;
                score += jaccard;
                if overlap > 0 {
                    has_content_match = true;
                    if reasons.is_empty() {
                        reasons.push("title overlap");
                    }
                }
            }

            if has_content_match && score >= 45 {
                Some(SubtitleMatch {
                    path: cand.clone(),
                    score,
                    reason: if reasons.is_empty() { "fuzzy match".to_string() } else { reasons.join(" · ") },
                })
            } else {
                None
            }
        })
        .collect();

    matches.sort_by(|a, b| b.score.cmp(&a.score).then_with(|| a.path.cmp(&b.path)));
    matches
}

#[cfg(test)]
#[allow(clippy::unwrap_used, clippy::expect_used, clippy::indexing_slicing)]
mod tests {
    use super::*;

    #[test]
    fn parses_vtt_ass_and_hostile_empty_bytes() {
        let vtt = b"WEBVTT\n\n00:01:40.000 --> 00:01:44.000\nHello VTT\n";
        let parsed = parse_and_transform(vtt, "vtt", 500, 25.0, 23.976);
        assert_eq!(parsed.cues.len(), 1);
        assert_eq!(parsed.cues[0].start_ms, 104_771);

        let empty = parse_and_transform(&[], "", 0, 0.0, 0.0);
        assert!(empty.cues.is_empty());

        let garbage = parse_and_transform(&[0xFF, 0xFE, 0x00, 0xD8, 0x41], "srt", 0, f64::NAN, f64::INFINITY);
        assert!(garbage.cues.is_empty());
    }

    #[test]
    fn fuzzy_matcher_ranks_exact_and_subs_folder_highest() {
        let video = "/storage/emulated/0/Movies/Interstellar.2014.1080p.mkv";
        let cands = vec![
            "/storage/emulated/0/Download/Random.Movie.srt".to_string(),
            "/storage/emulated/0/Movies/Subs/Interstellar.2014.1080p.en.srt".to_string(),
            "/storage/emulated/0/Movies/Interstellar.2014.1080p.srt".to_string(),
        ];
        let ranked = match_local_subtitles(video, &cands);
        assert_eq!(ranked.len(), 2);
        assert_eq!(ranked[0].path, "/storage/emulated/0/Movies/Interstellar.2014.1080p.srt");
        assert!(ranked[0].score > ranked[1].score);
    }
}
