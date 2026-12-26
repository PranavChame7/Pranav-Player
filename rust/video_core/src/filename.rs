use regex::Regex;
use serde::{Deserialize, Serialize};
use std::sync::OnceLock;

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
pub struct ParsedFilename {
    pub raw_filename: String,
    pub clean_title: String,
    pub display_title: String,
    pub show_name: Option<String>,
    pub season: Option<u32>,
    pub episode: Option<u32>,
    pub year: Option<u32>,
    pub resolution: Option<String>,
    pub hdr: Option<String>,
    pub bit_depth: Option<u8>,
    pub audio_codec: Option<String>,
    pub video_codec: Option<String>,
}

struct FilenamePatterns {
    ext: Option<Regex>,
    bracketed: Option<Regex>,
    season_ep: Option<Regex>,
    anime_ep: Option<Regex>,
    year: Option<Regex>,
    resolution: Option<Regex>,
    hdr: Option<Regex>,
    bit_depth: Option<Regex>,
    audio: Option<Regex>,
    video: Option<Regex>,
    cut_tokens: Option<Regex>,
    spaces: Option<Regex>,
}

fn patterns() -> &'static FilenamePatterns {
    static PATS: OnceLock<FilenamePatterns> = OnceLock::new();
    PATS.get_or_init(|| FilenamePatterns {
        ext: Regex::new(r"(?i)\.(mkv|mp4|avi|mov|wmv|flv|webm|m4v|ts|m2ts|mpg|mpeg|3gp|ogv)$").ok(),
        bracketed: Regex::new(r"\[[^\]]*\]|\([^)]*(?:1080p|720p|2160p|4K|x265|x264|HEVC|ESub|Dual|Hindi|Eng)[^)]*\)").ok(),
        season_ep: Regex::new(r"(?i)\bS(\d{1,2})[\s._-]*E(\d{1,3})\b|\b(\d{1,2})x(\d{2,3})\b").ok(),
        anime_ep: Regex::new(r"\s-\s(\d{2,3})(?:\s|v\d|$)").ok(),
        year: Regex::new(r"\b(19\d{2}|20\d{2})\b").ok(),
        resolution: Regex::new(r"(?i)\b(4K|2160p|1440p|1080p|720p|576p|480p)\b").ok(),
        hdr: Regex::new(r"(?i)\b(DoVi|Dolby[\s._-]?Vision|DV|HDR10\+|HDR10|HLG|HDR)\b").ok(),
        bit_depth: Regex::new(r"(?i)\b(8|10|12)[\s._-]?bit\b").ok(),
        audio: Regex::new(r"(?i)\b(TrueHD(?:[\s._-]?Atmos)?|DTS[\s._-]?HD[\s._-]?MA|DTS[\s._-]?X|DTS|EAC3|E-AC-3|DDP\d\.\d|DD\+|AC3|DD5\.1|FLAC|ALAC|Opus|AAC|MP3|PCM|Atmos)\b").ok(),
        video: Regex::new(r"(?i)\b(AV1|HEVC|H\.?265|x265|H\.?264|x264|AVC|VP9|VP8|MPEG-?2)\b").ok(),
        cut_tokens: Regex::new(r"(?i)\b(2160p|1440p|1080p|720p|480p|4K|UHD|BluRay|BDRip|BRRip|WEB-?DL|WEBRip|HDTV|DVDRip|REMUX|x265|x264|H\.?265|H\.?264|HEVC|AV1|HDR10\+?|HDR|DoVi|DV|10bit|8bit|Dual[\s._-]?Audio|ESub|ESubs|MSub|HC|PROPER|REPACK|EXTENDED|UNRATED|TrueHD|DTS|EAC3|DDP|AC3|AAC|FLAC)\b").ok(),
        spaces: Regex::new(r"[\s._-]+").ok(),
    })
}

fn normalize_resolution(raw: &str) -> String {
    match raw.to_ascii_lowercase().as_str() {
        "2160p" | "4k" => "4K".to_string(),
        other => other.to_string(),
    }
}

fn normalize_hdr(raw: &str) -> String {
    let lower = raw.to_ascii_lowercase();
    if lower.contains("dovi") || lower.contains("vision") || lower == "dv" { "Dolby Vision".to_string() }
    else if lower == "hdr10+" { "HDR10+".to_string() }
    else if lower == "hdr10" { "HDR10".to_string() }
    else if lower == "hlg" { "HLG".to_string() }
    else { "HDR".to_string() }
}

fn normalize_audio(raw: &str) -> String {
    let lower = raw.to_ascii_lowercase();
    if lower.contains("truehd") && lower.contains("atmos") { "TrueHD Atmos".to_string() }
    else if lower.contains("truehd") { "TrueHD".to_string() }
    else if lower.contains("dts") && lower.contains("ma") { "DTS-HD MA".to_string() }
    else if lower.contains("dts") && lower.contains('x') { "DTS:X".to_string() }
    else if lower.starts_with("dts") { "DTS".to_string() }
    else if lower.starts_with("ddp") || lower.contains("eac3") || lower.contains("e-ac-3") || lower == "dd+" { "EAC3".to_string() }
    else if lower.starts_with("ac3") || lower.starts_with("dd5") { "AC3".to_string() }
    else if lower == "flac" { "FLAC".to_string() }
    else if lower == "alac" { "ALAC".to_string() }
    else if lower == "opus" { "Opus".to_string() }
    else if lower == "aac" { "AAC".to_string() }
    else if lower == "mp3" { "MP3".to_string() }
    else if lower == "pcm" { "PCM".to_string() }
    else { "Atmos".to_string() }
}

fn normalize_video(raw: &str) -> String {
    let lower = raw.to_ascii_lowercase();
    if lower == "av1" { "AV1".to_string() }
    else if lower.contains("265") || lower == "hevc" { "HEVC".to_string() }
    else if lower.contains("264") || lower == "avc" { "H.264".to_string() }
    else if lower == "vp9" { "VP9".to_string() }
    else if lower == "vp8" { "VP8".to_string() }
    else { raw.to_ascii_uppercase() }
}

fn safe_prefix(s: &str, byte_end: usize) -> &str {
    let mut end = byte_end.min(s.len());
    while end > 0 && !s.is_char_boundary(end) {
        end -= 1;
    }
    s.get(..end).unwrap_or(s)
}

pub fn parse_filename(filename: &str) -> ParsedFilename {
    let p = patterns();
    let trimmed = filename.trim();
    let raw_stem = p.ext.as_ref().map(|r| r.replace(trimmed, "").into_owned()).unwrap_or_else(|| trimmed.to_string());
    // Replace underscores with spaces so regex word boundaries (\b) match names like Movie_Name_2020_1080p
    let stem = raw_stem.replace('_', " ");

    let resolution = p.resolution.as_ref().and_then(|r| r.find(&stem)).map(|m| normalize_resolution(m.as_str()));
    let hdr = p.hdr.as_ref().and_then(|r| r.find(&stem)).map(|m| normalize_hdr(m.as_str()));
    let bit_depth = p.bit_depth.as_ref().and_then(|r| r.captures(&stem)).and_then(|c| c.get(1)).and_then(|m| m.as_str().parse::<u8>().ok());
    let audio_codec = p.audio.as_ref().and_then(|r| r.find(&stem)).map(|m| normalize_audio(m.as_str()));
    let video_codec = p.video.as_ref().and_then(|r| r.find(&stem)).map(|m| normalize_video(m.as_str()));

    let mut season = None;
    let mut episode = None;
    let mut show_cut_index: Option<usize> = None;

    if let Some(caps) = p.season_ep.as_ref().and_then(|r| r.captures(&stem)) {
        if let (Some(s), Some(e)) = (caps.get(1), caps.get(2)) {
            season = s.as_str().parse::<u32>().ok();
            episode = e.as_str().parse::<u32>().ok();
        } else if let (Some(s), Some(e)) = (caps.get(3), caps.get(4)) {
            season = s.as_str().parse::<u32>().ok();
            episode = e.as_str().parse::<u32>().ok();
        }
        show_cut_index = caps.get(0).map(|m| m.start());
    } else if let Some(caps) = p.anime_ep.as_ref().and_then(|r| r.captures(&stem)) {
        episode = caps.get(1).and_then(|m| m.as_str().parse::<u32>().ok());
        show_cut_index = caps.get(0).map(|m| m.start());
    }

    // Use the last year match that is NOT at the start of the filename (handles '1917 (2019)' & 'Blade Runner 2049 (2017)')
    let year_match = p.year.as_ref().and_then(|r| r.find_iter(&stem).filter(|m| m.start() > 0).last());
    let year = year_match.and_then(|m| m.as_str().parse::<u32>().ok());

    let mut cut_at = stem.len();
    if let Some(idx) = show_cut_index { cut_at = cut_at.min(idx); }
    if let Some(ym) = year_match { if ym.start() > 1 { cut_at = cut_at.min(ym.start()); } }
    if let Some(tok) = p.cut_tokens.as_ref().and_then(|r| r.find(&stem)) { if tok.start() > 0 { cut_at = cut_at.min(tok.start()); } }

    let raw_prefix = safe_prefix(&stem, cut_at);
    let no_brackets = p.bracketed.as_ref().map(|r| r.replace_all(raw_prefix, " ").into_owned()).unwrap_or_else(|| raw_prefix.to_string());
    let cleaned = p.spaces.as_ref()
        .map(|r| r.replace_all(&no_brackets, " ").into_owned())
        .unwrap_or(no_brackets)
        .trim_matches(|c: char| c.is_whitespace() || c == '(' || c == ')' || c == '-')
        .to_string();

    let clean_title = if cleaned.is_empty() {
        p.spaces.as_ref().map(|r| r.replace_all(&stem, " ").trim().to_string()).unwrap_or_else(|| stem.trim().to_string())
    } else {
        cleaned
    };

    let show_name = if season.is_some() || episode.is_some() { Some(clean_title.clone()) } else { None };
    let display_title = match (season, episode, year) {
        (Some(s), Some(e), _) => format!("{clean_title} · S{s:02}E{e:02}"),
        (None, Some(e), _) => format!("{clean_title} · EP {e:02}"),
        (_, _, Some(y)) => format!("{clean_title} ({y})"),
        _ => clean_title.clone(),
    };

    ParsedFilename {
        raw_filename: filename.to_string(),
        clean_title,
        display_title,
        show_name,
        season,
        episode,
        year,
        resolution,
        hdr,
        bit_depth,
        audio_codec,
        video_codec,
    }
}

#[cfg(test)]
#[allow(clippy::unwrap_used, clippy::expect_used, clippy::indexing_slicing)]
mod tests {
    use super::*;

    #[test]
    fn preserves_year_inside_movie_titles() {
        let br = parse_filename("Blade.Runner.2049.(2017).1080p.BluRay.x265.mkv");
        assert_eq!(br.clean_title, "Blade Runner 2049");
        assert_eq!(br.year, Some(2017));

        let m1917 = parse_filename("1917 (2019) 2160p HDR10.mkv");
        assert_eq!(m1917.clean_title, "1917");
        assert_eq!(m1917.year, Some(2019));
    }

    #[test]
    fn strips_dual_audio_esub_and_formats_cinema_title() {
        let res = parse_filename("Interstellar.2014.1080p.BluRay.x265.10bit.Dual.Audio.ESub-PSA.mkv");
        assert_eq!(res.clean_title, "Interstellar");
        assert_eq!(res.display_title, "Interstellar (2014)");
        assert_eq!(res.year, Some(2014));
        assert_eq!(res.resolution.as_deref(), Some("1080p"));
        assert_eq!(res.bit_depth, Some(10));
    }

    #[test]
    fn handles_devanagari_emoji_and_empty_names_without_panic() {
        let m = parse_filename("सैराट_2016_🔥_1080p_HEVC.mkv");
        assert!(m.clean_title.contains("सैराट"));
        assert_eq!(m.year, Some(2016));
        assert_eq!(m.resolution.as_deref(), Some("1080p"));
        let u = parse_filename("Movie_Name_2020_1080p_x265.mkv");
        assert_eq!(u.clean_title, "Movie Name");
        assert_eq!(u.year, Some(2020));
        assert_eq!(u.resolution.as_deref(), Some("1080p"));
        let empty = parse_filename("");
        assert_eq!(empty.clean_title, "");
    }
}
