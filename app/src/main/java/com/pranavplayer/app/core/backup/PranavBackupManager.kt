package com.pranavplayer.app.core.backup

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.pranavplayer.app.core.database.AudioTagOverrideDao
import com.pranavplayer.app.core.database.AudioTagOverrideEntity
import com.pranavplayer.app.core.database.BookmarkDao
import com.pranavplayer.app.core.database.BookmarkEntity
import com.pranavplayer.app.core.database.MusicFavoriteDao
import com.pranavplayer.app.core.database.MusicFavoriteEntity
import com.pranavplayer.app.core.database.PlaybackStateDao
import com.pranavplayer.app.core.database.PlaylistDao
import com.pranavplayer.app.core.database.PlaylistEntity
import com.pranavplayer.app.core.database.PlaylistItemEntity
import com.pranavplayer.app.core.database.VideoPlaybackStateEntity
import com.pranavplayer.app.core.database.WatchLogDao
import com.pranavplayer.app.core.database.WatchLogEntity
import com.pranavplayer.app.core.datastore.UserPreferencesRepository
import com.pranavplayer.app.core.media.MediaStoreRepository
import com.pranavplayer.core.nativebridge.AutotuneKey
import com.pranavplayer.core.nativebridge.AutotuneScale
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

@Serializable
data class BackupWatchLogItem(
    val mediaKey: String,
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
    val watchedAt: Long = 0L,
    val displayName: String = "",
    val sizeBytes: Long = 0L,
    val relativePath: String = "",
)

@Serializable
data class BackupPlaybackItem(
    val mediaKey: String,
    val uri: String,
    val displayName: String,
    val cleanTitle: String,
    val folderPath: String,
    val durationMs: Long,
    val positionMs: Long,
    val lastPlayedAt: Long,
    val isWatched: Boolean,
    val isFavorite: Boolean,
    val audioDelayMs: Long,
    val subtitleDelayMs: Long,
    val playbackSpeed: Float,
    val sizeBytes: Long = 0L,
    val relativePath: String = "",
    val customTitle: String? = null,
)

@Serializable
data class BackupBookmark(
    val mediaKey: String,
    val positionMs: Long,
    val label: String,
    val createdAt: Long,
    val displayName: String = "",
    val sizeBytes: Long = 0L,
    val durationMs: Long = 0L,
    val relativePath: String = "",
)

@Serializable
data class BackupPlaylist(
    val name: String,
    val mediaType: String,
    val items: List<BackupPlaylistItem>,
)

@Serializable
data class BackupPlaylistItem(
    val mediaKey: String,
    val uri: String,
    val displayName: String,
    val artist: String? = null,
    val durationMs: Long,
    val sortOrder: Int,
    val sizeBytes: Long = 0L,
    val relativePath: String = "",
)

@Serializable
data class BackupMusicFavorite(
    val mediaKey: String,
    val uri: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val displayName: String = "",
    val sizeBytes: Long = 0L,
    val relativePath: String = "",
)

@Serializable
data class BackupTagOverride(
    val mediaKey: String,
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val year: Int? = null,
    val trackNumber: Int? = null,
    val genre: String? = null,
    val displayName: String = "",
    val sizeBytes: Long = 0L,
    val durationMs: Long = 0L,
    val relativePath: String = "",
)

@Serializable
data class PranavBackupPayload(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val appVersion: String = "10.2.0",
    val exportedAt: Long = System.currentTimeMillis(),
    val bluetoothAudioDelayMs: Long = 0L,
    val autotuneStrengthPercent: Int = 0,
    val autotuneKey: String = AutotuneKey.C.name,
    val autotuneScale: String = AutotuneScale.CHROMATIC.name,
    val autotuneRetuneSpeedPercent: Int = 65,
    val watchLog: List<BackupWatchLogItem> = emptyList(),
    val playbackStates: List<BackupPlaybackItem> = emptyList(),
    val bookmarks: List<BackupBookmark> = emptyList(),
    val playlists: List<BackupPlaylist> = emptyList(),
    val musicFavorites: List<BackupMusicFavorite> = emptyList(),
    val tagOverrides: List<BackupTagOverride> = emptyList(),
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 3
    }
}

data class BackupRestoreResult(
    val watchLogRestored: Int,
    val playbackRestored: Int,
    val playlistsRestored: Int,
    val favoritesRestored: Int,
    val skippedCount: Int = 0,
    val skippedItems: List<String> = emptyList(),
)

data class DeviceMediaCandidate(
    val mediaKey: String,
    val uri: String,
    val displayName: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val relativePath: String,
    val folderPath: String = "",
    val volumeName: String = "",
    val title: String = "",
)

sealed interface BackupRemapOutcome {
    data class Matched(val candidate: DeviceMediaCandidate) : BackupRemapOutcome
    data object Unmatched : BackupRemapOutcome
    data object Ambiguous : BackupRemapOutcome
}

/**
 * Pure JVM-testable cross-device media remapper (Phase 1, 3.8).
 * Remaps backed-up MediaStore IDs onto the current device's MediaStore files by
 * (displayName, sizeBytes, durationMs, relativePath), skipping uncertain/ambiguous matches.
 */
object BackupMediaRemapper {
    private fun normPath(path: String): String =
        path.trim().replace('\\', '/').trim('/').lowercase(Locale.ROOT)

    private fun normName(name: String): String = name.trim().lowercase(Locale.ROOT)

    private fun durationClose(a: Long, b: Long): Boolean =
        a > 0L && b > 0L && abs(a - b) <= 1_500L

    fun findMatch(
        backupMediaKey: String,
        displayName: String,
        sizeBytes: Long,
        durationMs: Long,
        relativePath: String,
        candidates: List<DeviceMediaCandidate>,
    ): BackupRemapOutcome {
        if (candidates.isEmpty()) return BackupRemapOutcome.Unmatched

        // 1. Same device / unchanged MediaStore ID: verify metadata does not contradict if present
        val direct = candidates.firstOrNull { it.mediaKey == backupMediaKey }
        if (direct != null) {
            val nameOk = displayName.isBlank() ||
                normName(direct.displayName) == normName(displayName) ||
                normName(direct.displayName.substringBeforeLast('.')) == normName(displayName) ||
                (direct.title.isNotBlank() && normName(direct.title) == normName(displayName))
            val sizeOk = sizeBytes <= 0L || direct.sizeBytes <= 0L || direct.sizeBytes == sizeBytes
            val durOk = durationMs <= 0L || direct.durationMs <= 0L || durationClose(direct.durationMs, durationMs)
            if (nameOk && sizeOk && durOk) {
                return BackupRemapOutcome.Matched(direct)
            }
        }

        val targetName = normName(displayName)
        if (targetName.isBlank()) return BackupRemapOutcome.Unmatched

        val nameMatches = candidates.filter {
            normName(it.displayName) == targetName ||
                normName(it.displayName.substringBeforeLast('.')) == targetName ||
                (it.title.isNotBlank() && normName(it.title) == targetName)
        }
        if (nameMatches.isEmpty()) return BackupRemapOutcome.Unmatched

        val targetRel = normPath(relativePath)

        // Filter out candidates that explicitly contradict known size or duration
        val compatible = nameMatches.filter { c ->
            val sizeOk = sizeBytes <= 0L || c.sizeBytes <= 0L || c.sizeBytes == sizeBytes
            val durOk = durationMs <= 0L || c.durationMs <= 0L || durationClose(c.durationMs, durationMs)
            sizeOk && durOk
        }
        if (compatible.isEmpty()) return BackupRemapOutcome.Unmatched

        // 2. Strongest cross-device fingerprint: displayName + size + duration + relativePath
        if (sizeBytes > 0L && durationMs > 0L && targetRel.isNotBlank()) {
            val full = compatible.filter {
                it.sizeBytes == sizeBytes && durationClose(it.durationMs, durationMs) && normPath(it.relativePath) == targetRel
            }
            if (full.size == 1) return BackupRemapOutcome.Matched(full.first())
            if (full.size > 1) return BackupRemapOutcome.Ambiguous
        }

        // 3. Exact displayName + size + duration (file moved to another folder on the new phone)
        if (sizeBytes > 0L && durationMs > 0L) {
            val bySizeDur = compatible.filter { it.sizeBytes == sizeBytes && durationClose(it.durationMs, durationMs) }
            if (bySizeDur.size == 1) return BackupRemapOutcome.Matched(bySizeDur.first())
            if (bySizeDur.size > 1) return BackupRemapOutcome.Ambiguous
        }

        // 4. RelativePath disambiguation when size or duration is absent (legacy v1/v2 backups)
        if (targetRel.isNotBlank()) {
            val byRel = compatible.filter { normPath(it.relativePath) == targetRel }
            if (byRel.size == 1) return BackupRemapOutcome.Matched(byRel.first())
            if (byRel.size > 1) return BackupRemapOutcome.Ambiguous
        }

        // 5. Unique match by name + size OR name + duration
        if (sizeBytes > 0L) {
            val bySize = compatible.filter { it.sizeBytes == sizeBytes }
            if (bySize.size == 1) return BackupRemapOutcome.Matched(bySize.first())
            if (bySize.size > 1) return BackupRemapOutcome.Ambiguous
        }
        if (durationMs > 0L) {
            val byDur = compatible.filter { durationClose(it.durationMs, durationMs) }
            if (byDur.size == 1) return BackupRemapOutcome.Matched(byDur.first())
            if (byDur.size > 1) return BackupRemapOutcome.Ambiguous
        }

        return if (compatible.size > 1) BackupRemapOutcome.Ambiguous else BackupRemapOutcome.Unmatched
    }
}

object PranavBackupSerializer {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }

    fun encode(payload: PranavBackupPayload): String = json.encodeToString(payload)

    fun decodeValidated(raw: String): Result<PranavBackupPayload> = runCatching {
        require(raw.isNotBlank()) { "Backup file is empty." }
        val parsed = json.decodeFromString<PranavBackupPayload>(raw)
        require(parsed.schemaVersion in 1..PranavBackupPayload.CURRENT_SCHEMA_VERSION) {
            "Unsupported backup schema version: ${parsed.schemaVersion}"
        }
        parsed
    }
}

/**
 * 1-Tap Quick Backup & SAF Export/Restore engine.
 * Strictly excludes Stealth Vault items, PIN hashes, and vault media files.
 */
@Singleton
class PranavBackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val playbackStateDao: PlaybackStateDao,
    private val watchLogDao: WatchLogDao,
    private val bookmarkDao: BookmarkDao,
    private val playlistDao: PlaylistDao,
    private val musicFavoriteDao: MusicFavoriteDao,
    private val audioTagOverrideDao: AudioTagOverrideDao,
    private val prefsRepo: UserPreferencesRepository,
    private val mediaStoreRepository: MediaStoreRepository,
) {
    suspend fun buildSnapshot(): PranavBackupPayload = withContext(Dispatchers.IO) {
        val prefs = prefsRepo.preferencesFlow.first()
        val playlists = playlistDao.getAllPlaylistsOnce()
        val allItems = playlistDao.getAllItemsOnce().groupBy { it.playlistId }
        val videosByKey = runCatching { mediaStoreRepository.queryAllVideos().associateBy { it.mediaKey } }.getOrDefault(emptyMap())
        val audioByKey = runCatching { mediaStoreRepository.queryAllAudio(minDurationSec = 0).associateBy { it.mediaKey } }.getOrDefault(emptyMap())
        val statesByKey = playbackStateDao.getAllOnce().associateBy { it.mediaKey }

        PranavBackupPayload(
            bluetoothAudioDelayMs = prefs.bluetoothAudioDelayMs,
            autotuneStrengthPercent = prefs.autotuneStrengthPercent,
            autotuneKey = prefs.autotuneKey.name,
            autotuneScale = prefs.autotuneScale.name,
            autotuneRetuneSpeedPercent = prefs.autotuneRetuneSpeedPercent,
            watchLog = watchLogDao.getAllOnce().map { w ->
                val v = videosByKey[w.mediaKey]
                val st = statesByKey[w.mediaKey]
                BackupWatchLogItem(
                    mediaKey = w.mediaKey,
                    uri = w.uri,
                    cleanTitle = w.cleanTitle,
                    displayTitle = w.displayTitle,
                    showName = w.showName,
                    season = w.season,
                    episode = w.episode,
                    year = w.year,
                    isSeries = w.isSeries,
                    durationMs = w.durationMs.takeIf { it > 0L } ?: v?.durationMs ?: 0L,
                    positionMs = w.positionMs,
                    completionPercent = w.completionPercent,
                    isCompleted = w.isCompleted,
                    watchedAt = w.watchedAt,
                    displayName = v?.displayName ?: st?.displayName.orEmpty(),
                    sizeBytes = v?.sizeBytes ?: st?.sizeBytes ?: 0L,
                    relativePath = v?.relativePath ?: st?.folderPath.orEmpty(),
                )
            },
            playbackStates = statesByKey.values.filterNot { it.mediaKey.startsWith("vault_") }.map { st ->
                val v = videosByKey[st.mediaKey]
                BackupPlaybackItem(
                    mediaKey = st.mediaKey,
                    uri = st.uri,
                    displayName = v?.displayName ?: st.displayName,
                    cleanTitle = st.cleanTitle,
                    folderPath = v?.folderPath ?: st.folderPath,
                    durationMs = st.durationMs.takeIf { it > 0L } ?: v?.durationMs ?: 0L,
                    positionMs = st.positionMs,
                    lastPlayedAt = st.lastPlayedAt,
                    isWatched = st.isWatched,
                    isFavorite = st.isFavorite,
                    audioDelayMs = st.audioDelayMs,
                    subtitleDelayMs = st.subtitleDelayMs,
                    playbackSpeed = st.playbackSpeed,
                    sizeBytes = v?.sizeBytes ?: st.sizeBytes,
                    relativePath = v?.relativePath ?: st.folderPath,
                    customTitle = st.customTitle,
                )
            },
            bookmarks = bookmarkDao.getAllOnce().filterNot { it.mediaKey.startsWith("vault_") }.map { b ->
                val v = videosByKey[b.mediaKey]
                val st = statesByKey[b.mediaKey]
                BackupBookmark(
                    mediaKey = b.mediaKey,
                    positionMs = b.positionMs,
                    label = b.label,
                    createdAt = b.createdAt,
                    displayName = v?.displayName ?: st?.displayName.orEmpty(),
                    sizeBytes = v?.sizeBytes ?: st?.sizeBytes ?: 0L,
                    durationMs = v?.durationMs ?: st?.durationMs ?: 0L,
                    relativePath = v?.relativePath ?: st?.folderPath.orEmpty(),
                )
            },
            playlists = playlists.map { pl ->
                BackupPlaylist(
                    name = pl.name,
                    mediaType = pl.mediaType,
                    items = allItems[pl.id].orEmpty().map { item ->
                        val v = videosByKey[item.mediaKey]
                        val a = audioByKey[item.mediaKey]
                        val st = statesByKey[item.mediaKey]
                        BackupPlaylistItem(
                            mediaKey = item.mediaKey,
                            uri = item.uri,
                            displayName = v?.displayName ?: a?.displayName ?: st?.displayName ?: item.displayName,
                            artist = item.artist,
                            durationMs = item.durationMs.takeIf { it > 0L } ?: v?.durationMs ?: a?.durationMs ?: 0L,
                            sortOrder = item.sortOrder,
                            sizeBytes = v?.sizeBytes ?: a?.sizeBytes ?: st?.sizeBytes ?: 0L,
                            relativePath = v?.relativePath ?: a?.folderPath ?: st?.folderPath.orEmpty(),
                        )
                    },
                )
            },
            musicFavorites = musicFavoriteDao.getAllOnce().map { f ->
                val a = audioByKey[f.mediaKey]
                BackupMusicFavorite(
                    mediaKey = f.mediaKey,
                    uri = f.uri,
                    title = f.title,
                    artist = f.artist,
                    album = f.album,
                    durationMs = f.durationMs.takeIf { it > 0L } ?: a?.durationMs ?: 0L,
                    displayName = a?.displayName ?: f.title,
                    sizeBytes = a?.sizeBytes ?: 0L,
                    relativePath = a?.folderPath.orEmpty(),
                )
            },
            tagOverrides = audioTagOverrideDao.getAllOnce().map { t ->
                val a = audioByKey[t.mediaKey]
                BackupTagOverride(
                    mediaKey = t.mediaKey,
                    title = t.title,
                    artist = t.artist,
                    album = t.album,
                    year = t.year,
                    trackNumber = t.trackNumber,
                    genre = t.genre,
                    displayName = a?.displayName.orEmpty(),
                    sizeBytes = a?.sizeBytes ?: 0L,
                    durationMs = a?.durationMs ?: 0L,
                    relativePath = a?.folderPath.orEmpty(),
                )
            },
        )
    }

    /** 1-Tap Quick Backup directly into Documents/PranavPlayer/PranavPlayer_Backup_YYYYMMDD.pranavbackup. */
    suspend fun quickBackupToDocuments(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val encoded = PranavBackupSerializer.encode(buildSnapshot())
            val stamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())
            val fileName = "PranavPlayer_Backup_${stamp}.pranavbackup"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOCUMENTS}/PranavPlayer")
                }
                val uri = context.contentResolver.insert(MediaStore.Files.getContentUri("external"), values)
                    ?: error("Could not create backup file in Documents/PranavPlayer")
                try {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(encoded.toByteArray(Charsets.UTF_8)) }
                        ?: error("Could not open backup output stream")
                } catch (t: Throwable) {
                    runCatching { context.contentResolver.delete(uri, null, null) }
                    throw t
                }
            } else {
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "PranavPlayer")
                dir.mkdirs()
                File(dir, fileName).writeText(encoded, Charsets.UTF_8)
            }
            prefsRepo.setLastBackupAt(System.currentTimeMillis())
            "Documents/PranavPlayer/$fileName"
        }
    }

    suspend fun exportToUri(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val encoded = PranavBackupSerializer.encode(buildSnapshot())
            context.contentResolver.openOutputStream(uri)?.use { it.write(encoded.toByteArray(Charsets.UTF_8)) }
                ?: error("Unable to open destination stream")
            prefsRepo.setLastBackupAt(System.currentTimeMillis())
        }
    }

    suspend fun restoreFromUri(uri: Uri): Result<BackupRestoreResult> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                ?: error("Unable to read backup file")
            val payload = PranavBackupSerializer.decodeValidated(raw).getOrThrow()

            val videoCandidates = runCatching { mediaStoreRepository.queryAllVideos() }.getOrDefault(emptyList()).map { v ->
                DeviceMediaCandidate(
                    mediaKey = v.mediaKey,
                    uri = v.uri.toString(),
                    displayName = v.displayName,
                    sizeBytes = v.sizeBytes,
                    durationMs = v.durationMs,
                    relativePath = v.relativePath,
                    folderPath = v.folderPath,
                    volumeName = v.volumeName,
                    title = v.cleanTitle,
                )
            }
            val audioCandidates = runCatching { mediaStoreRepository.queryAllAudio(minDurationSec = 0) }.getOrDefault(emptyList()).map { a ->
                DeviceMediaCandidate(
                    mediaKey = a.mediaKey,
                    uri = a.uri.toString(),
                    displayName = a.displayName,
                    sizeBytes = a.sizeBytes,
                    durationMs = a.durationMs,
                    relativePath = a.folderPath,
                    folderPath = a.folderPath,
                    volumeName = a.volumeName,
                    title = a.title,
                )
            }

            val skipped = linkedSetOf<String>()
            val remappedVideoByOldKey = mutableMapOf<String, DeviceMediaCandidate>()

            var restoredPlaybackCount = 0
            payload.playbackStates.forEach { p ->
                val outcome = BackupMediaRemapper.findMatch(
                    backupMediaKey = p.mediaKey,
                    displayName = p.displayName,
                    sizeBytes = p.sizeBytes,
                    durationMs = p.durationMs,
                    relativePath = p.relativePath.ifBlank { p.folderPath },
                    candidates = videoCandidates,
                )
                val target = (outcome as? BackupRemapOutcome.Matched)?.candidate
                if (target == null) {
                    skipped.add(p.displayName.ifBlank { p.cleanTitle })
                    return@forEach
                }
                remappedVideoByOldKey[p.mediaKey] = target
                val existing = playbackStateDao.getByKey(target.mediaKey)
                if (existing == null) {
                    playbackStateDao.upsert(
                        VideoPlaybackStateEntity(
                            mediaKey = target.mediaKey,
                            uri = target.uri,
                            displayName = target.displayName,
                            cleanTitle = p.cleanTitle,
                            folderPath = target.folderPath.ifBlank { p.folderPath },
                            volumeName = target.volumeName,
                            durationMs = target.durationMs.takeIf { it > 0L } ?: p.durationMs,
                            positionMs = p.positionMs,
                            lastPlayedAt = p.lastPlayedAt,
                            isWatched = p.isWatched,
                            isFavorite = p.isFavorite,
                            sizeBytes = target.sizeBytes,
                            audioDelayMs = p.audioDelayMs,
                            subtitleDelayMs = p.subtitleDelayMs,
                            playbackSpeed = p.playbackSpeed,
                            customTitle = p.customTitle,
                        )
                    )
                    restoredPlaybackCount++
                } else {
                    val incomingIsNewer = p.lastPlayedAt > existing.lastPlayedAt
                    playbackStateDao.upsert(
                        existing.copy(
                            uri = target.uri,
                            folderPath = target.folderPath.ifBlank { existing.folderPath },
                            volumeName = target.volumeName.ifBlank { existing.volumeName },
                            positionMs = if (incomingIsNewer) p.positionMs else existing.positionMs,
                            lastPlayedAt = maxOf(existing.lastPlayedAt, p.lastPlayedAt),
                            isWatched = existing.isWatched || (incomingIsNewer && p.isWatched),
                            isFavorite = existing.isFavorite || p.isFavorite,
                            audioDelayMs = if (incomingIsNewer) p.audioDelayMs else existing.audioDelayMs,
                            subtitleDelayMs = if (incomingIsNewer) p.subtitleDelayMs else existing.subtitleDelayMs,
                            playbackSpeed = if (incomingIsNewer) p.playbackSpeed else existing.playbackSpeed,
                            customTitle = existing.customTitle ?: p.customTitle,
                        )
                    )
                    if (incomingIsNewer) restoredPlaybackCount++
                }
            }

            var watchLogRestored = 0
            payload.watchLog.forEach { w ->
                val target = remappedVideoByOldKey[w.mediaKey] ?: (
                    BackupMediaRemapper.findMatch(
                        backupMediaKey = w.mediaKey,
                        displayName = w.displayName.ifBlank { w.cleanTitle },
                        sizeBytes = w.sizeBytes,
                        durationMs = w.durationMs,
                        relativePath = w.relativePath,
                        candidates = videoCandidates,
                    ) as? BackupRemapOutcome.Matched
                )?.candidate
                if (target == null) {
                    skipped.add(w.displayTitle.ifBlank { w.cleanTitle })
                    return@forEach
                }
                watchLogDao.upsert(
                    WatchLogEntity(
                        target.mediaKey, target.uri, w.cleanTitle, w.displayTitle, w.showName,
                        w.season, w.episode, w.year, w.isSeries,
                        target.durationMs.takeIf { it > 0L } ?: w.durationMs,
                        w.positionMs, w.completionPercent, w.isCompleted, w.watchedAt,
                    )
                )
                watchLogRestored++
            }

            payload.bookmarks.forEach { b ->
                val target = remappedVideoByOldKey[b.mediaKey] ?: (
                    BackupMediaRemapper.findMatch(
                        backupMediaKey = b.mediaKey,
                        displayName = b.displayName,
                        sizeBytes = b.sizeBytes,
                        durationMs = b.durationMs,
                        relativePath = b.relativePath,
                        candidates = videoCandidates,
                    ) as? BackupRemapOutcome.Matched
                )?.candidate
                if (target == null) {
                    skipped.add("Bookmark: ${b.label}")
                    return@forEach
                }
                if (bookmarkDao.countMatching(target.mediaKey, b.positionMs, b.label) == 0) {
                    bookmarkDao.insert(BookmarkEntity(mediaKey = target.mediaKey, positionMs = b.positionMs, label = b.label, createdAt = b.createdAt))
                }
            }

            val existingPlaylistNames = playlistDao.getAllPlaylistsOnce().map { it.name.lowercase() to it.mediaType }.toSet()
            var plCount = 0
            payload.playlists.forEach { pl ->
                if ((pl.name.lowercase() to pl.mediaType) !in existingPlaylistNames) {
                    val pool = if (pl.mediaType.equals("MUSIC", ignoreCase = true) || pl.mediaType.equals("AUDIO", ignoreCase = true)) {
                        audioCandidates
                    } else {
                        videoCandidates
                    }
                    val matchedItems = pl.items.mapNotNull { item ->
                        val target = (if (pool === videoCandidates) remappedVideoByOldKey[item.mediaKey] else null) ?: (
                            BackupMediaRemapper.findMatch(
                                backupMediaKey = item.mediaKey,
                                displayName = item.displayName,
                                sizeBytes = item.sizeBytes,
                                durationMs = item.durationMs,
                                relativePath = item.relativePath,
                                candidates = pool,
                            ) as? BackupRemapOutcome.Matched
                        )?.candidate
                        if (target == null) {
                            skipped.add("${pl.name}: ${item.displayName}")
                            null
                        } else {
                            item to target
                        }
                    }
                    if (matchedItems.isNotEmpty()) {
                        val id = playlistDao.insertPlaylist(PlaylistEntity(name = pl.name, mediaType = pl.mediaType))
                        matchedItems.forEachIndexed { idx, (item, target) ->
                            playlistDao.insertItem(
                                PlaylistItemEntity(
                                    playlistId = id,
                                    mediaKey = target.mediaKey,
                                    uri = target.uri,
                                    displayName = item.displayName,
                                    artist = item.artist,
                                    durationMs = target.durationMs.takeIf { it > 0L } ?: item.durationMs,
                                    sortOrder = idx,
                                )
                            )
                        }
                        plCount++
                    }
                }
            }

            var favoritesRestored = 0
            payload.musicFavorites.forEach { f ->
                val target = (
                    BackupMediaRemapper.findMatch(
                        backupMediaKey = f.mediaKey,
                        displayName = f.displayName.ifBlank { f.title },
                        sizeBytes = f.sizeBytes,
                        durationMs = f.durationMs,
                        relativePath = f.relativePath,
                        candidates = audioCandidates,
                    ) as? BackupRemapOutcome.Matched
                )?.candidate
                if (target == null) {
                    skipped.add(f.title.ifBlank { f.displayName })
                    return@forEach
                }
                musicFavoriteDao.upsert(
                    MusicFavoriteEntity(
                        mediaKey = target.mediaKey,
                        uri = target.uri,
                        title = f.title,
                        artist = f.artist,
                        album = f.album,
                        durationMs = target.durationMs.takeIf { it > 0L } ?: f.durationMs,
                    )
                )
                favoritesRestored++
            }

            payload.tagOverrides.forEach { t ->
                val target = (
                    BackupMediaRemapper.findMatch(
                        backupMediaKey = t.mediaKey,
                        displayName = t.displayName.ifBlank { t.title.orEmpty() },
                        sizeBytes = t.sizeBytes,
                        durationMs = t.durationMs,
                        relativePath = t.relativePath,
                        candidates = audioCandidates,
                    ) as? BackupRemapOutcome.Matched
                )?.candidate
                if (target == null) {
                    skipped.add(t.displayName.ifBlank { t.title ?: t.mediaKey })
                    return@forEach
                }
                audioTagOverrideDao.upsert(
                    AudioTagOverrideEntity(target.mediaKey, t.title, t.artist, t.album, t.year, t.trackNumber, t.genre)
                )
            }

            prefsRepo.setBluetoothDelayMs(payload.bluetoothAudioDelayMs)
            val atKey = runCatching { AutotuneKey.valueOf(payload.autotuneKey) }.getOrDefault(AutotuneKey.C)
            val atScale = runCatching { AutotuneScale.valueOf(payload.autotuneScale) }.getOrDefault(AutotuneScale.CHROMATIC)
            prefsRepo.setAutotune(payload.autotuneStrengthPercent, atKey, atScale, payload.autotuneRetuneSpeedPercent)
            BackupRestoreResult(
                watchLogRestored = watchLogRestored,
                playbackRestored = restoredPlaybackCount,
                playlistsRestored = plCount,
                favoritesRestored = favoritesRestored,
                skippedCount = skipped.size,
                skippedItems = skipped.toList(),
            )
        }
    }
}
