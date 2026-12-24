use crate::subtitle::decode_to_utf8;
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
pub struct LyricLine {
    pub timestamp_ms: i64,
    pub text: String,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
pub struct ParsedLyrics {
    pub title: Option<String>,
    pub artist: Option<String>,
    pub album: Option<String>,
    pub offset_ms: i64,
    pub is_synced: bool,
    pub lines: Vec<LyricLine>,
}

fn parse_lrc_timestamp(token: &str) -> Option<i64> {
    let normalized = token.trim().replace(':', ".");
    let mut parts = normalized.split('.');
    let mins = parts.next()?.parse::<i64>().ok()?;
    let secs = parts.next()?.parse::<i64>().ok()?;
    let frac_ms = if let Some(f) = parts.next() {
        let digits: String = f.chars().take(3).collect();
        match digits.len() {
            0 => 0,
            1 => digits.parse::<i64>().ok()? * 100,
            2 => digits.parse::<i64>().ok()? * 10,
            _ => digits.parse::<i64>().ok()?,
        }
    } else {
        0
    };
    Some((mins.saturating_mul(60).saturating_add(secs)).saturating_mul(1000).saturating_add(frac_ms))
}

pub fn parse_lrc_bytes(raw_bytes: &[u8]) -> ParsedLyrics {
    let (decoded, _) = decode_to_utf8(raw_bytes);
    parse_lrc_str(&decoded)
}

pub fn parse_lrc_str(content: &str) -> ParsedLyrics {
    let mut title = None;
    let mut artist = None;
    let mut album = None;
    let mut offset_ms: i64 = 0;
    let mut synced_lines = Vec::new();
    let mut plain_lines = Vec::new();

    for raw_line in content.replace("\r\n", "\n").lines() {
        let line = raw_line.trim();
        if line.is_empty() {
            continue;
        }
        let mut rest = line;
        let mut timestamps = Vec::new();

        while let Some(after_open) = rest.strip_prefix('[') {
            let Some((tag, remainder)) = after_open.split_once(']') else { break };
            if let Some(ts) = parse_lrc_timestamp(tag) {
                timestamps.push(ts);
            } else if let Some((k, v)) = tag.split_once(':') {
                let val = v.trim();
                match k.trim().to_ascii_lowercase().as_str() {
                    "ti" => if !val.is_empty() { title = Some(val.to_string()); },
                    "ar" => if !val.is_empty() { artist = Some(val.to_string()); },
                    "al" => if !val.is_empty() { album = Some(val.to_string()); },
                    "offset" => if let Ok(o) = val.parse::<i64>() { offset_ms = o; },
                    _ => {}
                }
            }
            rest = remainder;
        }

        let text = rest.trim();
        if !timestamps.is_empty() {
            for ts in timestamps {
                synced_lines.push(LyricLine {
                    timestamp_ms: ts,
                    text: text.to_string(),
                });
            }
        } else if !text.is_empty() && !line.starts_with('[') {
            plain_lines.push(LyricLine {
                timestamp_ms: -1,
                text: text.to_string(),
            });
        }
    }

    if !synced_lines.is_empty() {
        for l in &mut synced_lines {
            l.timestamp_ms = l.timestamp_ms.saturating_add(offset_ms).max(0);
        }
        synced_lines.sort_by_key(|l| l.timestamp_ms);
        ParsedLyrics {
            title,
            artist,
            album,
            offset_ms,
            is_synced: true,
            lines: synced_lines,
        }
    } else {
        ParsedLyrics {
            title,
            artist,
            album,
            offset_ms: 0,
            is_synced: false,
            lines: plain_lines,
        }
    }
}

#[cfg(test)]
#[allow(clippy::unwrap_used, clippy::expect_used, clippy::indexing_slicing)]
mod tests {
    use super::*;

    #[test]
    fn parses_multi_timestamp_lrc_with_devanagari() {
        let lrc = "[ti:Starlight]\n[ar:Muse]\n[offset:250]\n[00:10.50][01:02.00]मराठी गाणं 🎵\n[00:15.00]Line two\n";
        let parsed = parse_lrc_str(lrc);
        assert!(parsed.is_synced);
        assert_eq!(parsed.lines.len(), 3);
        assert_eq!(parsed.lines[0].timestamp_ms, 10_750);
    }
}
