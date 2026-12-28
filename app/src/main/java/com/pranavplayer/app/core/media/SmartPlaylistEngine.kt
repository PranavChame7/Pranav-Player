package com.pranavplayer.app.core.media

enum class SmartPlaylistKind(val id: String, val label: String, val subtitle: String) {
    RECENTLY_ADDED("smart_recent", "Recently Added", "Newest videos & tracks on your device"),
    MOST_PLAYED("smart_most_played", "Most Played", "Your top replayed favorites"),
    NEVER_PLAYED("smart_never_played", "Never Played", "Fresh unplayed items waiting for you"),
}

/**
 * Pure JVM-testable Smart Playlist generator (Phase 5, Item 5).
 */
object SmartPlaylistEngine {
    fun videosFor(kind: SmartPlaylistKind, allVideos: List<VideoItem>, limit: Int = 50): List<VideoItem> = when (kind) {
        SmartPlaylistKind.RECENTLY_ADDED -> allVideos.sortedByDescending { it.dateAddedSec }.take(limit)
        SmartPlaylistKind.MOST_PLAYED -> allVideos
            .filter { it.playCount > 0 || it.lastPlayedAt > 0L }
            .sortedWith(compareByDescending<VideoItem> { it.playCount }.thenByDescending { it.lastPlayedAt })
            .take(limit)
        SmartPlaylistKind.NEVER_PLAYED -> allVideos
            .filter { it.playCount == 0 && it.lastPlayedAt == 0L && !it.isWatched && it.positionMs <= 0L }
            .sortedByDescending { it.dateAddedSec }
            .take(limit)
    }

    fun tracksFor(kind: SmartPlaylistKind, allTracks: List<MusicTrack>, limit: Int = 100): List<MusicTrack> = when (kind) {
        SmartPlaylistKind.RECENTLY_ADDED -> allTracks.sortedByDescending { it.dateAddedSec }.take(limit)
        SmartPlaylistKind.MOST_PLAYED -> allTracks
            .filter { it.playCount > 0 }
            .sortedWith(compareByDescending<MusicTrack> { it.playCount }.thenByDescending { it.lastPlayedAt })
            .take(limit)
        SmartPlaylistKind.NEVER_PLAYED -> allTracks
            .filter { it.playCount == 0 && it.lastPlayedAt == 0L }
            .sortedByDescending { it.dateAddedSec }
            .take(limit)
    }
}
