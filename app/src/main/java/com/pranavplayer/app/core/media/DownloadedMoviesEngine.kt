package com.pranavplayer.app.core.media

import androidx.compose.runtime.Immutable
import java.util.Locale

data class CleanedMovieName(
    val title: String,
    val year: Int?,
    val displayTitle: String,
)

/**
 * Pure JVM-testable cleaner for Chrome-downloaded movie filenames (Phase 3):
 * Strips website names/domains, bracketed site tags, @handles, quality badges, and release tags,
 * formatting cleanly as `Title (Year)`.
 */
object DownloadedNameCleaner {
    private val extRegex = Regex("(?i)\\.(mkv|mp4|avi|mov|wmv|flv|webm|m4v|ts|m2ts|mpg|mpeg|3gp|ogv|crdownload|part|tmp)$")
    private val leadingSiteRegex = Regex(
        "(?i)^(?:\\[[^\\]]*\\]|\\([^\\)]*(?:\\.|www|hd|movie|film|tamil|bolly|vega|yts|psa|rarbg|tgx)[^\\)]*\\)|(?:www[\\s._-])?[a-z0-9-]{2,}\\.(?:com|net|org|in|io|me|tv|cc|to|mx|nl|fit|lol|rip|site|xyz|club|pro|cam|vip|top|fun|pw|lat|life|live|best|info|buzz|world|store|movie|movies)|@[a-z0-9_.-]+|(?:1tamilmv|1tamilblasters|tamilmv|tamilblasters|vegamovies|moviesmod|hdhub4u|filmyzilla|filmywap|katmoviehd|mkvcinemas|downloadhub|bollyflix|olamovies|pahe|pagalworld|mp4moviez|9xmovies|desiremovies|skymovieshd|moviesflix|worldfree4u|extramovies|cinevood|yts|yify|rarbg|psa|tgx|galaxyrg))[\\s._\\-|–—:]*"
    )
    private val domainRegex = Regex(
        "(?i)\\b(?:www[\\s._-])?[a-z0-9-]{2,}\\.(?:com|net|org|in|io|me|tv|cc|to|mx|nl|fit|lol|rip|site|xyz|club|pro|cam|vip|top|fun|pw|lat|life|live|best|info|buzz|world|store|movie|movies)\\b"
    )
    private val bracketJunkRegex = Regex(
        "(?i)\\[[^\\]]*\\]|\\([^\\)]*(?:1080p|720p|2160p|4K|x265|x264|HEVC|ESub|Dual|Hindi|Eng|YTS|RARBG|www\\.|\\.com|\\.org|\\.in|\\.mx|\\.nl)[^\\)]*\\)"
    )
    private val seasonEpRegex = Regex("(?i)\\bS\\d{1,2}[\\s._-]*E\\d{1,3}\\b|\\b\\d{1,2}x\\d{2,3}\\b")
    private val yearRegex = Regex("\\b(19\\d{2}|20\\d{2})\\b")
    private val cutTokensRegex = Regex(
        "(?i)\\b(2160p|1440p|1080p|720p|576p|480p|360p|4K|UHD|BluRay|Blu-Ray|BDRip|BRRip|WEB-?DL|WEBRip|WEBDL|HDRip|HDTV|DVDRip|DVDScr|HDTC|HDTS|PreDVD|CAMRip|HDCAM|REMUX|x265|x264|H\\.?265|H\\.?264|HEVC|AV1|HDR10\\+?|HDR|DoVi|DV|10bit|8bit|Dual[\\s._-]?Audio|Multi[\\s._-]?Audio|ESub|ESubs|MSub|MSubs|HC|HQ|ORG|UNCUT|PROPER|REPACK|EXTENDED|UNRATED|NF|AMZN|DSNP|ATVP|HMAX|ZEE5|JIO|TrueHD|DTS|EAC3|DDP|DDP5|AC3|AAC|FLAC|6CH|YTS|YIFY|RARBG|PSA|GalaxyRG|TGx|Vegamovies|MoviesMod|HDHub4u|TamilMV|TamilBlasters|FilmyZilla|KatMovieHD|MKVCinemas|BollyFlix|Olamovies|Pahe|DownloadHub)\\b"
    )
    private val separatorRegex = Regex("[\\s._-]+")

    fun clean(rawFileName: String): CleanedMovieName {
        val rawStem = extRegex.replace(rawFileName.trim(), "")
        var cur = rawStem.trim()
        repeat(4) {
            val next = leadingSiteRegex.replace(cur, "").trim()
            if (next.isNotBlank() && next != cur) cur = next
        }
        cur = domainRegex.replace(cur, " ").replace('_', ' ')

        val seMatch = seasonEpRegex.find(cur)
        val yearMatch = yearRegex.findAll(cur).filter { it.range.first > 0 }.lastOrNull()
        val year = yearMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
        val tokenMatch = cutTokensRegex.find(cur)

        var cutAt = cur.length
        if (seMatch != null) cutAt = minOf(cutAt, seMatch.range.first)
        if (yearMatch != null && yearMatch.range.first > 1) cutAt = minOf(cutAt, yearMatch.range.first)
        if (tokenMatch != null && tokenMatch.range.first > 0) cutAt = minOf(cutAt, tokenMatch.range.first)

        val prefix = cur.substring(0, cutAt.coerceIn(0, cur.length))
        val stripped = separatorRegex.replace(bracketJunkRegex.replace(prefix, " "), " ")
            .trim { it.isWhitespace() || it in charArrayOf('(', ')', '-', '|', ':', '[', ']') }
        val title = stripped.ifBlank { separatorRegex.replace(cur, " ").trim().ifBlank { rawStem } }
        val displayTitle = if (year != null && seMatch == null) "$title ($year)" else title
        return CleanedMovieName(title = title, year = year, displayTitle = displayTitle)
    }
}

/**
 * Pure JVM-testable detector for incomplete Chrome downloads & truncated/damaged containers (Phase 3).
 * Ensures users see "This download looks incomplete" instead of a cryptic codec error.
 */
object DownloadIntegrityChecker {
    private val partialExtensions = setOf("crdownload", "part", "tmp", "download", "incomplete")
    const val MIN_VALID_VIDEO_BYTES: Long = 128L * 1024L // 128 KiB
    const val INCOMPLETE_MESSAGE = "This download looks incomplete"

    fun looksIncompleteBeforePlayback(fileName: String, sizeBytes: Long): Boolean {
        val ext = fileName.substringAfterLast('.', "").trim().lowercase(Locale.ROOT)
        if (ext in partialExtensions) return true
        if (sizeBytes in 1L until MIN_VALID_VIDEO_BYTES) return true
        return false
    }

    fun isIncompletePlaybackError(
        errorCode: Int,
        errorCodeName: String,
        errorMessage: String?,
        causeClassName: String? = null,
        rawFileName: String = "",
        sizeBytes: Long = 0L,
    ): Boolean {
        if (looksIncompleteBeforePlayback(rawFileName, sizeBytes)) return true
        // Media3 container parsing & premature-EOF error codes
        if (errorCode in setOf(2008, 3001, 3003)) return true
        val combined = listOfNotNull(errorCodeName, errorMessage, causeClassName).joinToString(" ").lowercase(Locale.ROOT)
        return combined.contains("eofexception") ||
            combined.contains("premature") ||
            combined.contains("truncated") ||
            combined.contains("container_malformed") ||
            combined.contains("parsing_container_unsupported") ||
            combined.contains("unrecognizedinputformat") ||
            combined.contains("read_position_out_of_range") ||
            combined.contains("moov") ||
            combined.contains("end of input")
    }
}

@Immutable
data class CleanerDuplicateGroup(
    val hash: String,
    val sizeBytes: Long,
    val videos: List<VideoItem>,
) {
    val reclaimableBytes: Long get() = sizeBytes * (videos.size - 1).coerceAtLeast(0)
}

/**
 * Pure JVM-testable helpers for Home "New Downloads" row and Storage Cleaner (Phase 3).
 */
object DownloadedLibraryHelper {
    fun isDownloadFolder(folderPath: String, folderName: String): Boolean {
        val fp = folderPath.trim().lowercase(Locale.ROOT)
        val fn = folderName.trim().lowercase(Locale.ROOT)
        return fp == "download" || fp == "downloads" ||
            fp.startsWith("download/") || fp.startsWith("downloads/") ||
            fp.endsWith("/download") || fp.endsWith("/downloads") ||
            fn == "download" || fn == "downloads"
    }

    /** Newest first from Download folder (unwatched prioritized, includes recent downloads). */
    fun selectNewDownloads(videos: List<VideoItem>, limit: Int = 15): List<VideoItem> {
        val fromDownloads = videos
            .filter { !it.isVaultItem && isDownloadFolder(it.folderPath, it.folderName) }
            .sortedWith(compareByDescending<VideoItem> { it.dateAddedSec }.thenByDescending { it.dateModifiedSec })
        if (fromDownloads.isNotEmpty()) return fromDownloads.take(limit)
        return videos
            .filter { !it.isVaultItem && it.isNew }
            .sortedWith(compareByDescending<VideoItem> { it.dateAddedSec }.thenByDescending { it.dateModifiedSec })
            .take(limit)
    }

    /** Watched videos sorted largest-first for Storage Cleaner. */
    fun watchedMoviesBySize(videos: List<VideoItem>): List<VideoItem> =
        videos.filter { !it.isVaultItem && it.isWatched }
            .sortedByDescending { it.sizeBytes }

    fun totalReclaimableBytes(videos: List<VideoItem>, selectedKeys: Set<String>): Long =
        videos.filter { it.mediaKey in selectedKeys }.sumOf { it.sizeBytes.coerceAtLeast(0L) }

    fun isInMoviesFolder(folderPath: String, folderName: String): Boolean {
        val fp = folderPath.trim().lowercase(Locale.ROOT)
        val fn = folderName.trim().lowercase(Locale.ROOT)
        return fp == "movies" || fp.startsWith("movies/") || fn == "movies"
    }
}
