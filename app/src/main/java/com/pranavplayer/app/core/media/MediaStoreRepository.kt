package com.pranavplayer.app.core.media

import android.app.RecoverableSecurityException
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.IntentSender
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import com.pranavplayer.core.nativebridge.ParsedFilename
import com.pranavplayer.core.nativebridge.RustMediaUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

sealed interface ScopedStorageActionResult {
    data object Success : ScopedStorageActionResult
    data class NeedsUserPermission(val intentSender: IntentSender) : ScopedStorageActionResult
    data class Error(val message: String) : ScopedStorageActionResult
}

@Singleton
class MediaStoreRepository @Inject constructor(
    private val contentResolver: ContentResolver,
) {
    private val filenameCache = ConcurrentHashMap<String, ParsedFilename>()

    fun observeVideoChanges(): Flow<Unit> = observeUri(MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
    fun observeAudioChanges(): Flow<Unit> = observeUri(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI)

    private fun observeUri(uri: Uri): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { trySend(Unit) }
        }
        contentResolver.registerContentObserver(uri, true, observer)
        trySend(Unit)
        awaitClose { contentResolver.unregisterContentObserver(observer) }
    }

    suspend fun queryAllVideos(): List<VideoItem> = withContext(Dispatchers.IO) {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else MediaStore.Video.Media.EXTERNAL_CONTENT_URI

        val projection = buildList {
            add(MediaStore.Video.Media._ID)
            add(MediaStore.Video.Media.DISPLAY_NAME)
            add(MediaStore.Video.Media.DURATION)
            add(MediaStore.Video.Media.SIZE)
            add(MediaStore.Video.Media.DATE_ADDED)
            add(MediaStore.Video.Media.DATE_MODIFIED)
            add(MediaStore.Video.Media.WIDTH)
            add(MediaStore.Video.Media.HEIGHT)
            add(MediaStore.Video.Media.MIME_TYPE)
            add(MediaStore.Video.Media.BUCKET_ID)
            add(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            @Suppress("DEPRECATION") add(MediaStore.Video.Media.DATA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Video.Media.RELATIVE_PATH)
                add(MediaStore.MediaColumns.VOLUME_NAME)
            }
        }.toTypedArray()

        val result = mutableListOf<VideoItem>()
        runCatching {
            contentResolver.query(collection, projection, null, null, "${MediaStore.Video.Media.DATE_ADDED} DESC")?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val durCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val sizeCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val addedCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                val modCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
                val wCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
                val hCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                val mimeCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
                val bIdCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_ID)
                val bNameCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                @Suppress("DEPRECATION") val dataCol = c.getColumnIndex(MediaStore.Video.Media.DATA)
                val relCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) c.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH) else -1
                val volCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) c.getColumnIndex(MediaStore.MediaColumns.VOLUME_NAME) else -1

                while (c.moveToNext()) {
                    val id = c.getLong(idCol)
                    val size = c.getLong(sizeCol)
                    if (size <= 0L) continue
                    val displayName = c.getString(nameCol).orEmpty().ifBlank { "Video_$id" }
                    val absPath = if (dataCol >= 0) c.getString(dataCol) else null
                    val rawRel = if (relCol >= 0) c.getString(relCol) else null
                    val volName = if (volCol >= 0) c.getString(volCol).orEmpty().ifBlank { "external_primary" } else "external_primary"
                    val folderPath = normalizeFolderPath(rawRel, absPath, c.getString(bNameCol), volName)
                    val folderName = c.getString(bNameCol)?.takeIf { it.isNotBlank() }
                        ?: folderPath.trimEnd('/').substringAfterLast('/').ifBlank { "Internal Storage" }
                    val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)

                    val parsed = filenameCache[displayName] ?: runCatching {
                        RustMediaUtils.parseFilename(displayName)
                    }.getOrNull()?.also {
                        if (filenameCache.size > 4000) filenameCache.clear()
                        filenameCache[displayName] = it
                    }

                    val fallbackClean = DownloadedNameCleaner.clean(displayName)
                    val cleanTitle = parsed?.cleanTitle?.takeIf { it.isNotBlank() && !it.contains("www.", true) }
                        ?.let { if (parsed.showName == null) DownloadedNameCleaner.clean(it).title.ifBlank { it } else it }
                        ?: fallbackClean.title
                    val cinemaTitle = parsed?.displayTitle?.takeIf { it.isNotBlank() && !it.contains("www.", true) }
                        ?: fallbackClean.displayTitle
                    val width = c.getInt(wCol)
                    val height = c.getInt(hCol)

                    result.add(
                        VideoItem(
                            id = id,
                            mediaKey = uri.toString(),
                            uri = uri,
                            displayName = displayName,
                            cleanTitle = cleanTitle,
                            cinemaTitle = cinemaTitle,
                            showName = parsed?.showName,
                            season = parsed?.season,
                            episode = parsed?.episode,
                            year = parsed?.year,
                            bucketId = c.getString(bIdCol) ?: folderPath.hashCode().toString(),
                            folderName = folderName,
                            folderPath = folderPath,
                            relativePath = rawRel?.trimEnd('/') ?: folderPath,
                            volumeName = volName,
                            absolutePath = absPath,
                            durationMs = c.getLong(durCol).coerceAtLeast(0L),
                            sizeBytes = size,
                            dateAddedSec = c.getLong(addedCol),
                            dateModifiedSec = c.getLong(modCol),
                            width = width,
                            height = height,
                            mimeType = c.getString(mimeCol) ?: "video/*",
                            resolutionBadge = FormatUtils.deriveResolutionBadge(width, height, parsed?.resolution),
                            hdrBadge = parsed?.hdr,
                            bitDepth = parsed?.bitDepth,
                            audioCodecBadge = parsed?.audioCodec,
                            videoCodecBadge = parsed?.videoCodec,
                        )
                    )
                }
            }
        }
        result
    }

    suspend fun findMatchingVideo(uriString: String, displayName: String, sizeBytes: Long): VideoItem? {
        val all = queryAllVideos()
        all.firstOrNull { it.mediaKey == uriString || it.uri.toString() == uriString }?.let { return it }
        val cleanName = displayName.trim()
        if (cleanName.isBlank()) return null
        val nameMatches = all.filter { it.displayName.equals(cleanName, ignoreCase = true) }
        if (nameMatches.isEmpty()) return null
        if (sizeBytes > 0L) {
            val exact = nameMatches.filter { it.sizeBytes == sizeBytes }
            if (exact.size == 1) return exact.first()
        }
        return if (nameMatches.size == 1) nameMatches.first() else nameMatches.maxByOrNull { it.dateModifiedSec }
    }

    suspend fun queryAllAudio(minDurationSec: Int = 30): List<MusicTrack> = withContext(Dispatchers.IO) {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.TRACK)
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.SIZE)
            add(MediaStore.Audio.Media.MIME_TYPE)
            add(MediaStore.Audio.Media.DATE_ADDED)
            @Suppress("DEPRECATION") add(MediaStore.Audio.Media.DATA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.RELATIVE_PATH)
                add(MediaStore.MediaColumns.VOLUME_NAME)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) add(MediaStore.Audio.Media.BITRATE)
        }.toTypedArray()

        val minMs = minDurationSec * 1000L
        val tracks = mutableListOf<MusicTrack>()
        val albumArtBase = Uri.parse("content://media/external/audio/albumart")

        runCatching {
            contentResolver.query(collection, projection, null, null, "${MediaStore.Audio.Media.TITLE} ASC")?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val trackCol = c.getColumnIndex(MediaStore.Audio.Media.TRACK)
                val nameCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val durCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val sizeCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val mimeCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val addedCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                @Suppress("DEPRECATION") val dataCol = c.getColumnIndex(MediaStore.Audio.Media.DATA)
                val relCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) c.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH) else -1
                val volCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) c.getColumnIndex(MediaStore.MediaColumns.VOLUME_NAME) else -1
                val brCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) c.getColumnIndex(MediaStore.Audio.Media.BITRATE) else -1

                while (c.moveToNext()) {
                    val dur = c.getLong(durCol).coerceAtLeast(0L)
                    val size = c.getLong(sizeCol)
                    if (size <= 0L || dur < minMs) continue

                    val absPath = if (dataCol >= 0) c.getString(dataCol) else null
                    val rawRel = if (relCol >= 0) c.getString(relCol) else null
                    val volName = if (volCol >= 0) c.getString(volCol).orEmpty().ifBlank { "external_primary" } else "external_primary"
                    val folderPath = normalizeFolderPath(rawRel, absPath, "Music", volName)
                    // Smart Junk-Audio filter: skip WhatsApp voice notes / call recordings / system alarms when filter active
                    if (minDurationSec > 0 && isJunkAudioPath(folderPath)) continue

                    val id = c.getLong(idCol)
                    val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                    val albumId = c.getLong(albumIdCol)
                    val displayName = c.getString(nameCol).orEmpty().ifBlank { "Track_$id" }
                    val title = c.getString(titleCol)?.takeIf { it.isNotBlank() && it != "<unknown>" }
                        ?: displayName.substringBeforeLast('.')
                    val artist = c.getString(artistCol)?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Unknown Artist"
                    val album = c.getString(albumCol)?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Unknown Album"
                    val bitrate = if (brCol >= 0) c.getLong(brCol).coerceAtLeast(0L) else if (dur > 0L) (size * 8_000L / dur) else 0L

                    tracks.add(
                        MusicTrack(
                            id = id,
                            mediaKey = uri.toString(),
                            uri = uri,
                            title = title,
                            artist = artist,
                            album = album,
                            albumId = albumId,
                            albumArtUri = ContentUris.withAppendedId(albumArtBase, albumId),
                            trackNumber = if (trackCol >= 0) c.getInt(trackCol).coerceAtLeast(0) else 0,
                            displayName = displayName,
                            folderName = folderPath.substringAfterLast('/').ifBlank { "Music" },
                            folderPath = folderPath,
                            volumeName = volName,
                            absolutePath = absPath,
                            durationMs = dur,
                            sizeBytes = size,
                            bitrateBps = bitrate,
                            mimeType = c.getString(mimeCol) ?: "audio/*",
                            dateAddedSec = c.getLong(addedCol),
                        )
                    )
                }
            }
        }
        tracks
    }

    suspend fun requestRename(uri: Uri, originalDisplayName: String, newDisplayName: String): ScopedStorageActionResult =
        withContext(Dispatchers.IO) {
            val sanitized = newDisplayName.trim()
            if (sanitized.isBlank()) return@withContext ScopedStorageActionResult.Error("Filename cannot be empty.")
            val finalName = ensurePreservedExtension(originalDisplayName, sanitized)
            try {
                val values = ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, finalName) }
                val rows = contentResolver.update(uri, values, null, null)
                if (rows > 0) ScopedStorageActionResult.Success
                else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    ScopedStorageActionResult.NeedsUserPermission(MediaStore.createWriteRequest(contentResolver, listOf(uri)).intentSender)
                } else ScopedStorageActionResult.Error("Rename not permitted.")
            } catch (sec: SecurityException) {
                when {
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
                        ScopedStorageActionResult.NeedsUserPermission(MediaStore.createWriteRequest(contentResolver, listOf(uri)).intentSender)
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && sec is RecoverableSecurityException ->
                        ScopedStorageActionResult.NeedsUserPermission(sec.userAction.actionIntent.intentSender)
                    else -> ScopedStorageActionResult.Error(sec.message ?: "Permission denied")
                }
            } catch (e: Exception) {
                ScopedStorageActionResult.Error(e.message ?: "Rename failed")
            }
        }

    suspend fun executeConfirmedRename(uri: Uri, newDisplayName: String): ScopedStorageActionResult =
        withContext(Dispatchers.IO) {
            runCatching {
                val values = ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, newDisplayName.trim()) }
                if (contentResolver.update(uri, values, null, null) > 0) ScopedStorageActionResult.Success
                else ScopedStorageActionResult.Error("Unable to update MediaStore filename.")
            }.getOrElse { ScopedStorageActionResult.Error(it.message ?: "Rename failed") }
        }

    /**
     * Phase 3: Moves a downloaded movie into the public `Movies/` folder via MediaStore Scoped Storage.
     * On Android 11+, returns [ScopedStorageActionResult.NeedsUserPermission] via `createWriteRequest`
     * when the file was created by another app (such as Chrome).
     */
    suspend fun requestMoveToMovies(uri: Uri): ScopedStorageActionResult = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return@withContext ScopedStorageActionResult.Error("Move to Movies requires Android 10 or newer.")
        }
        try {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${android.os.Environment.DIRECTORY_MOVIES}/")
            }
            val rows = contentResolver.update(uri, values, null, null)
            if (rows > 0) ScopedStorageActionResult.Success
            else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                ScopedStorageActionResult.NeedsUserPermission(
                    MediaStore.createWriteRequest(contentResolver, listOf(uri)).intentSender
                )
            } else {
                ScopedStorageActionResult.Error("Move to Movies not permitted.")
            }
        } catch (sec: SecurityException) {
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
                    ScopedStorageActionResult.NeedsUserPermission(
                        MediaStore.createWriteRequest(contentResolver, listOf(uri)).intentSender
                    )
                sec is RecoverableSecurityException ->
                    ScopedStorageActionResult.NeedsUserPermission(sec.userAction.actionIntent.intentSender)
                else -> ScopedStorageActionResult.Error(sec.message ?: "Permission denied")
            }
        } catch (e: Exception) {
            ScopedStorageActionResult.Error(e.message ?: "Move to Movies failed")
        }
    }

    suspend fun executeConfirmedMoveToMovies(uri: Uri): ScopedStorageActionResult = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return@withContext ScopedStorageActionResult.Error("Move to Movies requires Android 10 or newer.")
        }
        runCatching {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${android.os.Environment.DIRECTORY_MOVIES}/")
            }
            if (contentResolver.update(uri, values, null, null) > 0) ScopedStorageActionResult.Success
            else ScopedStorageActionResult.Error("Unable to move file to Movies.")
        }.getOrElse { ScopedStorageActionResult.Error(it.message ?: "Move to Movies failed") }
    }

    suspend fun requestDelete(uris: List<Uri>): ScopedStorageActionResult = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext ScopedStorageActionResult.Success
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return@withContext ScopedStorageActionResult.NeedsUserPermission(
                MediaStore.createDeleteRequest(contentResolver, uris).intentSender
            )
        }
        try {
            uris.forEach { contentResolver.delete(it, null, null) }
            ScopedStorageActionResult.Success
        } catch (sec: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && sec is RecoverableSecurityException) {
                ScopedStorageActionResult.NeedsUserPermission(sec.userAction.actionIntent.intentSender)
            } else ScopedStorageActionResult.Error(sec.message ?: "Delete permission denied")
        } catch (e: Exception) {
            ScopedStorageActionResult.Error(e.message ?: "Delete failed")
        }
    }

    private fun isJunkAudioPath(folderPath: String): Boolean {
        val lower = folderPath.lowercase()
        return lower.contains("whatsapp voice notes") ||
            lower.contains("notifications") ||
            lower.contains("alarms") ||
            lower.contains("ringtones") ||
            lower.contains("call_rec")
    }

    private fun normalizeFolderPath(
        relativePath: String?,
        absolutePath: String?,
        bucketName: String?,
        volumeName: String = "external_primary",
    ): String {
        val base = when {
            !relativePath.isNullOrBlank() -> relativePath.trim('/').ifBlank { "Root" }
            !absolutePath.isNullOrBlank() -> {
                val cleaned = File(absolutePath).parent.orEmpty()
                    .removePrefix("/storage/emulated/0/")
                    .removePrefix("/storage/emulated/0")
                    .trim('/')
                cleaned.ifBlank { bucketName ?: "Root" }
            }
            else -> bucketName?.takeIf { it.isNotBlank() } ?: "Root"
        }
        val isPrimary = volumeName.isBlank() || volumeName.equals("external_primary", ignoreCase = true)
        return if (isPrimary) base else "SD($volumeName)/$base"
    }

    companion object {
        /**
         * Phase 4.2: Always preserves the original file extension unless the new name
         * already ends with that exact extension (case-insensitive). Fixes names like `Ep 1.5`.
         */
        fun ensurePreservedExtension(originalDisplayName: String, rawNewName: String): String {
            val trimmed = rawNewName.trim()
            if (trimmed.isBlank()) return trimmed
            val dotIdx = originalDisplayName.lastIndexOf('.')
            if (dotIdx <= 0 || dotIdx == originalDisplayName.lastIndex) return trimmed
            val ext = originalDisplayName.substring(dotIdx + 1)
            val stem = if (trimmed.endsWith(".$ext", ignoreCase = true)) {
                trimmed.substring(0, trimmed.length - ext.length - 1)
            } else {
                trimmed
            }
            return "$stem.$ext"
        }
    }
}
