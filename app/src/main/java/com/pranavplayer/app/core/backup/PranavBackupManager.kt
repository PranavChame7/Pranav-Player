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
)

@Serializable
data class BackupBookmark(val mediaKey: String, val positionMs: Long, val label: String, val createdAt: Long)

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
)

@Serializable
data class BackupMusicFavorite(
    val mediaKey: String,
    val uri: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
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
)

@Serializable
data class PranavBackupPayload(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val appVersion: String = "2.0.0",
    val exportedAt: Long = System.currentTimeMillis(),
    val bluetoothAudioDelayMs: Long = 0L,
    val watchLog: List<BackupWatchLogItem> = emptyList(),
    val playbackStates: List<BackupPlaybackItem> = emptyList(),
    val bookmarks: List<BackupBookmark> = emptyList(),
    val playlists: List<BackupPlaylist> = emptyList(),
    val musicFavorites: List<BackupMusicFavorite> = emptyList(),
    val tagOverrides: List<BackupTagOverride> = emptyList(),
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 2
    }
}

data class BackupRestoreResult(
    val watchLogRestored: Int,
    val playbackRestored: Int,
    val playlistsRestored: Int,
    val favoritesRestored: Int,
)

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
) {
    suspend fun buildSnapshot(): PranavBackupPayload = withContext(Dispatchers.IO) {
        val prefs = prefsRepo.preferencesFlow.first()
        val playlists = playlistDao.getAllPlaylistsOnce()
        val allItems = playlistDao.getAllItemsOnce().groupBy { it.playlistId }

        PranavBackupPayload(
            bluetoothAudioDelayMs = prefs.bluetoothAudioDelayMs,
            watchLog = watchLogDao.getAllOnce().map {
                BackupWatchLogItem(
                    it.mediaKey, it.uri, it.cleanTitle, it.displayTitle, it.showName,
                    it.season, it.episode, it.year, it.isSeries, it.durationMs,
                    it.positionMs, it.completionPercent, it.isCompleted, it.watchedAt,
                )
            },
            playbackStates = playbackStateDao.getAllOnce().filterNot { it.mediaKey.startsWith("vault_") }.map {
                BackupPlaybackItem(
                    it.mediaKey, it.uri, it.displayName, it.cleanTitle, it.folderPath,
                    it.durationMs, it.positionMs, it.lastPlayedAt, it.isWatched,
                    it.isFavorite, it.audioDelayMs, it.subtitleDelayMs, it.playbackSpeed,
                )
            },
            bookmarks = bookmarkDao.getAllOnce().filterNot { it.mediaKey.startsWith("vault_") }.map {
                BackupBookmark(it.mediaKey, it.positionMs, it.label, it.createdAt)
            },
            playlists = playlists.map { pl ->
                BackupPlaylist(
                    name = pl.name,
                    mediaType = pl.mediaType,
                    items = allItems[pl.id].orEmpty().map { item ->
                        BackupPlaylistItem(item.mediaKey, item.uri, item.displayName, item.artist, item.durationMs, item.sortOrder)
                    },
                )
            },
            musicFavorites = musicFavoriteDao.getAllOnce().map {
                BackupMusicFavorite(it.mediaKey, it.uri, it.title, it.artist, it.album, it.durationMs)
            },
            tagOverrides = audioTagOverrideDao.getAllOnce().map {
                BackupTagOverride(it.mediaKey, it.title, it.artist, it.album, it.year, it.trackNumber, it.genre)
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
                context.contentResolver.openOutputStream(uri)?.use { it.write(encoded.toByteArray(Charsets.UTF_8)) }
                    ?: error("Could not open backup output stream")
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

            payload.watchLog.forEach { w ->
                watchLogDao.upsert(
                    WatchLogEntity(
                        w.mediaKey, w.uri, w.cleanTitle, w.displayTitle, w.showName,
                        w.season, w.episode, w.year, w.isSeries, w.durationMs,
                        w.positionMs, w.completionPercent, w.isCompleted, w.watchedAt,
                    )
                )
            }
            payload.playbackStates.forEach { p ->
                playbackStateDao.upsert(
                    VideoPlaybackStateEntity(
                        mediaKey = p.mediaKey, uri = p.uri, displayName = p.displayName,
                        cleanTitle = p.cleanTitle, folderPath = p.folderPath, durationMs = p.durationMs,
                        positionMs = p.positionMs, lastPlayedAt = p.lastPlayedAt, isWatched = p.isWatched,
                        isFavorite = p.isFavorite, audioDelayMs = p.audioDelayMs,
                        subtitleDelayMs = p.subtitleDelayMs, playbackSpeed = p.playbackSpeed,
                    )
                )
            }
            payload.bookmarks.forEach { b ->
                bookmarkDao.insert(BookmarkEntity(mediaKey = b.mediaKey, positionMs = b.positionMs, label = b.label, createdAt = b.createdAt))
            }
            val existingPlaylistNames = playlistDao.getAllPlaylistsOnce().map { it.name.lowercase() to it.mediaType }.toSet()
            var plCount = 0
            payload.playlists.forEach { pl ->
                if ((pl.name.lowercase() to pl.mediaType) !in existingPlaylistNames) {
                    val id = playlistDao.insertPlaylist(PlaylistEntity(name = pl.name, mediaType = pl.mediaType))
                    pl.items.forEach { item ->
                        playlistDao.insertItem(
                            PlaylistItemEntity(
                                playlistId = id, mediaKey = item.mediaKey, uri = item.uri,
                                displayName = item.displayName, artist = item.artist,
                                durationMs = item.durationMs, sortOrder = item.sortOrder,
                            )
                        )
                    }
                    plCount++
                }
            }
            payload.musicFavorites.forEach { f ->
                musicFavoriteDao.upsert(MusicFavoriteEntity(f.mediaKey, f.uri, f.title, f.artist, f.album, f.durationMs))
            }
            payload.tagOverrides.forEach { t ->
                audioTagOverrideDao.upsert(
                    AudioTagOverrideEntity(t.mediaKey, t.title, t.artist, t.album, t.year, t.trackNumber, t.genre)
                )
            }
            BackupRestoreResult(
                watchLogRestored = payload.watchLog.size,
                playbackRestored = payload.playbackStates.size,
                playlistsRestored = plCount,
                favoritesRestored = payload.musicFavorites.size,
            )
        }
    }
}
