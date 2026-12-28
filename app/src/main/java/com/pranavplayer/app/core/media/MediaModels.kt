package com.pranavplayer.app.core.media

import android.net.Uri
import androidx.compose.runtime.Immutable

@Immutable
data class VideoItem(
    val id: Long,
    val mediaKey: String,
    val uri: Uri,
    val displayName: String,
    val cleanTitle: String,
    val cinemaTitle: String,
    val showName: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val year: Int? = null,
    val bucketId: String,
    val folderName: String,
    val folderPath: String,
    val relativePath: String,
    val volumeName: String = "external_primary",
    val absolutePath: String? = null,
    val durationMs: Long,
    val sizeBytes: Long,
    val dateAddedSec: Long,
    val dateModifiedSec: Long,
    val width: Int,
    val height: Int,
    val mimeType: String,
    val resolutionBadge: String? = null,
    val hdrBadge: String? = null,
    val bitDepth: Int? = null,
    val audioCodecBadge: String? = null,
    val videoCodecBadge: String? = null,
    val positionMs: Long = 0L,
    val lastPlayedAt: Long = 0L,
    val isWatched: Boolean = false,
    val isFavorite: Boolean = false,
    val dismissedFromContinueWatching: Boolean = false,
    val isVaultItem: Boolean = false,
    val customThumbnailPath: String? = null,
    val playCount: Int = 0,
    val customTitle: String? = null,
    val externalSubtitleUri: String? = null,
) {
    fun effectiveTitle(cleanTitleMode: Boolean): String =
        customTitle?.takeIf { it.isNotBlank() }
            ?: if (cleanTitleMode) cinemaTitle else displayName.substringBeforeLast('.')

    val hasAttachedSubtitle: Boolean get() = !externalSubtitleUri.isNullOrBlank()
    val isInDownloads: Boolean get() = DownloadedLibraryHelper.isDownloadFolder(folderPath, folderName)
    val isInMovies: Boolean get() = DownloadedLibraryHelper.isInMoviesFolder(folderPath, folderName)

    val progressFraction: Float
        get() = if (durationMs > 0L && positionMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    val isInProgress: Boolean
        get() = !isWatched && positionMs > 1_000L && (durationMs <= 0L || progressFraction < 0.96f)

    val isNew: Boolean
        get() = !isWatched && positionMs <= 0L && lastPlayedAt == 0L

    val episodePill: String?
        get() = when {
            season != null && episode != null -> "S%02dE%02d".format(season, episode)
            episode != null -> "EP %02d".format(episode)
            else -> null
        }

    val resolutionSortScore: Int get() = FormatUtils.resolutionRank(width, height, resolutionBadge)
    val isHdOr4k: Boolean get() = resolutionSortScore >= 720
    val isHdr: Boolean get() = !hdrBadge.isNullOrBlank()
    val isMovieLength: Boolean get() = durationMs >= 30L * 60L * 1000L
    val isSeriesEpisode: Boolean get() = !showName.isNullOrBlank() || season != null || episode != null
}

@Immutable
data class SeriesGroup(
    val showName: String,
    val episodes: List<VideoItem>,
    val seasons: List<Int>,
    val watchedCount: Int,
    val resumeEpisode: VideoItem,
    val posterUri: Uri,
    val customThumbnailPath: String? = null,
) {
    val totalEpisodes: Int get() = episodes.size
    val resumeLabel: String
        get() = resumeEpisode.episodePill ?: "EP 01"
}

@Immutable
data class FolderItem(
    val bucketId: String,
    val name: String,
    val path: String,
    val relativePath: String,
    val videoCount: Int,
    val totalSizeBytes: Long,
    val latestModifiedSec: Long,
    val unwatchedCount: Int,
    val previewUris: List<Uri>,
    val customThumbnailPath: String? = null,
)

@Immutable
data class DirectoryTreeNode(
    val path: String,
    val name: String,
    val subFolders: List<DirectoryTreeNode>,
    val directVideos: List<VideoItem>,
    val totalVideoCount: Int,
    val totalSizeBytes: Long,
    val unwatchedCount: Int,
    val previewUris: List<Uri>,
    val customThumbnailPath: String? = null,
)

@Immutable
data class MusicTrack(
    val id: Long,
    val mediaKey: String,
    val uri: Uri,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val albumArtUri: Uri,
    val trackNumber: Int = 0,
    val displayName: String,
    val folderName: String,
    val folderPath: String,
    val volumeName: String = "external_primary",
    val absolutePath: String? = null,
    val durationMs: Long,
    val sizeBytes: Long,
    val bitrateBps: Long = 0L,
    val sampleRateHz: Int = 0,
    val mimeType: String = "audio/*",
    val dateAddedSec: Long = 0L,
    val isFavorite: Boolean = false,
    val isVaultItem: Boolean = false,
    val customThumbnailPath: String? = null,
    val year: Int? = null,
    val genre: String? = null,
    val playCount: Int = 0,
    val lastPlayedAt: Long = 0L,
) {
    val qualityBadge: String
        get() {
            val ext = displayName.substringAfterLast('.', "").uppercase()
            val srKhz = if (sampleRateHz > 0) "${sampleRateHz / 1000}kHz" else null
            val kbps = if (bitrateBps > 0) "${bitrateBps / 1000} kbps" else null
            return when {
                ext in setOf("FLAC", "ALAC", "WAV") -> listOfNotNull("LOSSLESS · $ext", srKhz).joinToString(" · ")
                ext == "OPUS" -> listOfNotNull("OPUS", kbps).joinToString(" · ")
                ext.isNotBlank() -> listOfNotNull(ext, kbps).joinToString(" · ")
                else -> kbps ?: "AUDIO"
            }
        }
}

@Immutable
data class MusicFolderItem(
    val name: String,
    val path: String,
    val trackCount: Int,
    val totalSizeBytes: Long,
    val artworkUri: Uri?,
)

@Immutable
data class TrackInfo(
    val title: String?,
    val codec: String,
    val language: String?,
    val details: String,
)

@Immutable
data class DetailedMediaInfo(
    val fileName: String,
    val filePath: String,
    val fileSizeBytes: Long,
    val containerFormat: String,
    val durationMs: Long,
    val videoCodec: String,
    val width: Int,
    val height: Int,
    val frameRate: Double?,
    val videoBitrate: Long,
    val colorHdr: String,
    val audioTracks: List<TrackInfo>,
    val subtitleTracks: List<TrackInfo>,
    val openSubtitlesHash: String?,
)

@Immutable
data class ChapterMarker(
    val index: Int,
    val title: String,
    val startMs: Long,
)
