use serde::{Deserialize, Serialize};
use std::collections::BTreeMap;

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
pub struct PlaylistEntry {
    pub title: String,
    pub url: String,
    pub group: Option<String>,
    pub logo: Option<String>,
    pub tvg_id: Option<String>,
    pub duration_secs: i64,
    pub headers: BTreeMap<String, String>,
}

fn is_remote_url(path: &str) -> bool {
    let lower = path.trim().to_ascii_lowercase();
    lower.starts_with("http://")
        || lower.starts_with("https://")
        || lower.starts_with("rtsp://")
        || lower.starts_with("rtmp://")
        || lower.starts_with("mms://")
}

fn extract_attr(line: &str, key: &str) -> Option<String> {
    let needle = format!("{key}=\"");
    let (_, after) = line.split_once(&needle)?;
    let (val, _) = after.split_once('"')?;
    let trimmed = val.trim();
    if trimmed.is_empty() { None } else { Some(trimmed.to_string()) }
}

/// Parses local `.m3u` / `.m3u8` playlists strictly offline, ignoring remote network URLs.
pub fn parse_m3u(content: &str) -> Vec<PlaylistEntry> {
    let mut entries = Vec::new();
    let mut pending_title: Option<String> = None;
    let mut pending_group: Option<String> = None;
    let mut pending_duration: i64 = -1;

    for raw_line in content.lines() {
        let line = raw_line.trim();
        if line.is_empty() || line.starts_with("#EXTM3U") { continue; }
        if let Some(rest) = line.strip_prefix("#EXTINF:") {
            let mut in_quotes = false;
            let mut comma_pos = None;
            for (i, ch) in rest.char_indices() {
                match ch {
                    '"' => in_quotes = !in_quotes,
                    ',' if !in_quotes => { comma_pos = Some(i); break; }
                    _ => {}
                }
            }
            let (meta, title_part) = match comma_pos {
                Some(idx) => (
                    rest.get(..idx).unwrap_or(rest),
                    rest.get(idx + 1..).unwrap_or("").trim(),
                ),
                None => (rest, ""),
            };
            let dur_token = meta.split_whitespace().next().unwrap_or("-1");
            pending_duration = dur_token.parse::<f64>().map(|v| v.round() as i64).unwrap_or(-1);
            pending_group = extract_attr(meta, "group-title");
            let tvg_name = extract_attr(meta, "tvg-name");
            pending_title = if !title_part.is_empty() { Some(title_part.to_string()) } else { tvg_name };
        } else if let Some(grp) = line.strip_prefix("#EXTGRP:") {
            let g = grp.trim();
            if !g.is_empty() { pending_group = Some(g.to_string()); }
        } else if line.starts_with('#') {
            continue;
        } else {
            if line.is_empty() || is_remote_url(line) {
                pending_title = None;
                pending_group = None;
                pending_duration = -1;
                continue;
            }
            let title = pending_title.take().unwrap_or_else(|| {
                line.rsplit(['/', '\\']).next().filter(|s| !s.is_empty()).unwrap_or("Local Track").to_string()
            });
            entries.push(PlaylistEntry {
                title,
                url: line.to_string(),
                group: pending_group.take(),
                logo: None,
                tvg_id: None,
                duration_secs: pending_duration,
                headers: BTreeMap::new(),
            });
            pending_duration = -1;
        }
    }
    entries
}

pub fn export_m3u(entries: &[PlaylistEntry]) -> String {
    let mut out = String::from("#EXTM3U\n");
    for e in entries {
        if is_remote_url(&e.url) || e.url.trim().is_empty() {
            continue;
        }
        out.push_str(&format!("#EXTINF:{},{}\n{}\n", e.duration_secs, e.title.replace('\n', " "), e.url.trim()));
    }
    out
}

#[cfg(test)]
#[allow(clippy::unwrap_used, clippy::expect_used, clippy::indexing_slicing)]
mod tests {
    use super::*;

    #[test]
    fn parses_local_m3u_and_ignores_remote_urls() {
        let m3u = "#EXTM3U\n#EXTINF:210,Local Song\n/storage/emulated/0/Music/song.flac\n#EXTINF:-1,Remote\nhttps://example.com/stream.m3u8\n";
        let res = parse_m3u(m3u);
        assert_eq!(res.len(), 1);
        assert_eq!(res[0].title, "Local Song");
        assert!(export_m3u(&res).contains("/storage/emulated/0/Music/song.flac"));
    }
}
