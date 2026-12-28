package com.pranavplayer.app.core.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "video_playback_state")
data class VideoPlaybackStateEntity(
    @PrimaryKey val mediaKey: String,
    val uri: String,
    val displayName: String,
    val cleanTitle: String = "",
    val showName: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val year: Int? = null,
    val folderPath: String,
    val volumeName: String = "",
    val durationMs: Long,
    val positionMs: Long = 0L,
    val lastPlayedAt: Long = 0L,
    val isWatched: Boolean = false,
    val isFavorite: Boolean = false,
    val dismissedFromContinueWatching: Boolean = false,
    val width: Int = 0,
    val height: Int = 0,
    val sizeBytes: Long = 0L,
    val audioDelayMs: Long = 0L,
    val subtitleDelayMs: Long = 0L,
    val aspectRatioMode: String? = null,
    val decoderMode: String? = null,
    val audioTrackLang: String? = null,
    val subtitleTrackLang: String? = null,
    val externalSubtitleUri: String? = null,
    val playbackSpeed: Float = 1.0f,
    val zoomScale: Float = 1.0f,
    val playCount: Int = 0,
    val customTitle: String? = null,
)

@Entity(tableName = "watch_log")
data class WatchLogEntity(
    @PrimaryKey val mediaKey: String,
    val uri: String,
    val cleanTitle: String,
    val displayTitle: String,
    val showName: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val year: Int? = null,
    val isSeries: Boolean = false,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val completionPercent: Int = 0,
    val isCompleted: Boolean = false,
    val watchedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "video_bookmarks", indices = [Index(value = ["mediaKey"])])
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val mediaKey: String,
    val positionMs: Long,
    val label: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "hidden_folders")
data class HiddenFolderEntity(
    @PrimaryKey val folderPath: String,
    val displayName: String,
    val mediaType: String = "VIDEO",
    val hiddenAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val mediaType: String = "VIDEO",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "playlist_items",
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["playlistId", "sortOrder"])],
)
data class PlaylistItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val playlistId: Long,
    val mediaKey: String,
    val uri: String,
    val displayName: String,
    val artist: String? = null,
    val durationMs: Long,
    val sortOrder: Int,
    val addedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "vault_items", indices = [Index(value = ["mediaType"]), Index(value = ["vaultGroup"])])
data class VaultItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val mediaType: String,
    val originalUri: String,
    val originalDisplayName: String,
    val originalRelativePath: String,
    val vaultGroup: String,
    val vaultFilePath: String,
    val artist: String? = null,
    val album: String? = null,
    val durationMs: Long,
    val sizeBytes: Long,
    val width: Int = 0,
    val height: Int = 0,
    val lockedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "music_favorites")
data class MusicFavoriteEntity(
    @PrimaryKey val mediaKey: String,
    val uri: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val favoritedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "recent_searches")
data class RecentSearchEntity(
    @PrimaryKey val query: String,
    val searchedAt: Long = System.currentTimeMillis(),
)

/** Custom user-picked or captured frame thumbnails for Videos, Folders, Playlists, and Albums. */
@Entity(tableName = "custom_thumbnails", indices = [Index(value = ["targetType"])])
data class CustomThumbnailEntity(
    @PrimaryKey val targetKey: String,
    val targetType: String, // VIDEO, FOLDER, PLAYLIST, ALBUM
    val imagePath: String,
    val updatedAt: Long = System.currentTimeMillis(),
)

/** Individual per-track exact resume memory for long audio (>15 min: podcasts, audiobooks, lectures, DJ sets). */
@Entity(tableName = "long_audio_resume")
data class LongAudioResumeEntity(
    @PrimaryKey val mediaKey: String,
    val uri: String,
    val title: String,
    val durationMs: Long,
    val positionMs: Long,
    val updatedAt: Long = System.currentTimeMillis(),
)

/** Offline Audio Tag & Cover Editor overrides (fallback when MediaStore write is restricted). */
@Entity(tableName = "audio_tag_overrides")
data class AudioTagOverrideEntity(
    @PrimaryKey val mediaKey: String,
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val year: Int? = null,
    val trackNumber: Int? = null,
    val genre: String? = null,
    val customCoverPath: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
)

/** Per-track music play count & last-played timestamp powering Smart Playlists (Phase 5). */
@Entity(tableName = "audio_play_stats")
data class AudioPlayStatEntity(
    @PrimaryKey val mediaKey: String,
    val playCount: Int = 0,
    val lastPlayedAt: Long = 0L,
)
