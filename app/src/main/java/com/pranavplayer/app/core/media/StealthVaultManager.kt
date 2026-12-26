package com.pranavplayer.app.core.media

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.pranavplayer.app.core.database.VaultDao
import com.pranavplayer.app.core.database.VaultItemEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class StealthVaultManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val vaultDao: VaultDao,
) {
    private val vaultDir: File
        get() = File(context.filesDir, "stealth_vault").apply {
            if (!exists()) mkdirs()
            val noMedia = File(this, ".nomedia")
            if (!noMedia.exists()) runCatching { noMedia.createNewFile() }
        }

    fun observeAll(): Flow<List<VaultItemEntity>> = vaultDao.observeAll()

    suspend fun hideVideo(video: VideoItem): Result<VaultItemEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val ext = video.displayName.substringAfterLast('.', "mp4")
            val dest = File(vaultDir, "v_${UUID.randomUUID()}.$ext")
            try {
                context.contentResolver.openInputStream(video.uri)?.use { inp ->
                    dest.outputStream().use { out -> inp.copyTo(out, 64 * 1024) }
                } ?: error("Cannot read video stream for vault transfer.")
            } catch (t: Throwable) {
                runCatching { dest.delete() }
                throw t
            }
            val entity = VaultItemEntity(
                mediaType = "VIDEO",
                originalUri = video.uri.toString(),
                originalDisplayName = video.displayName,
                originalRelativePath = video.relativePath,
                vaultGroup = video.folderName,
                vaultFilePath = dest.absolutePath,
                durationMs = video.durationMs,
                sizeBytes = dest.length(),
                width = video.width,
                height = video.height,
            )
            entity.copy(id = vaultDao.insert(entity))
        }
    }

    suspend fun hideAudio(track: MusicTrack): Result<VaultItemEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val ext = track.displayName.substringAfterLast('.', "mp3")
            val dest = File(vaultDir, "a_${UUID.randomUUID()}.$ext")
            try {
                context.contentResolver.openInputStream(track.uri)?.use { inp ->
                    dest.outputStream().use { out -> inp.copyTo(out, 64 * 1024) }
                } ?: error("Cannot read audio stream for vault transfer.")
            } catch (t: Throwable) {
                runCatching { dest.delete() }
                throw t
            }
            val entity = VaultItemEntity(
                mediaType = "AUDIO",
                originalUri = track.uri.toString(),
                originalDisplayName = track.displayName,
                originalRelativePath = track.folderPath,
                vaultGroup = track.folderName,
                vaultFilePath = dest.absolutePath,
                artist = track.artist,
                album = track.album,
                durationMs = track.durationMs,
                sizeBytes = dest.length(),
            )
            entity.copy(id = vaultDao.insert(entity))
        }
    }

    suspend fun unhideAndRestore(entity: VaultItemEntity): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val src = File(entity.vaultFilePath)
            require(src.exists()) { "Vault file missing on disk." }
            val isVideo = entity.mediaType == "VIDEO"
            val defaultDir = if (isVideo) "${Environment.DIRECTORY_MOVIES}/PranavPlayer/" else "${Environment.DIRECTORY_MUSIC}/PranavPlayer/"
            val relPath = sanitizeScopedRelativePath(entity.originalRelativePath, isVideo, defaultDir)

            val collection = if (isVideo) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                else MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            }

            fun makeValues(path: String) = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, entity.originalDisplayName)
                put(MediaStore.MediaColumns.MIME_TYPE, guessMime(entity.originalDisplayName, isVideo))
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, path)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }

            // Try sanitized original folder first; automatically fall back to Movies/PranavPlayer/ or Music/PranavPlayer/ if OEM Scoped Storage rejects it
            val inserted = runCatching { context.contentResolver.insert(collection, makeValues(relPath)) }.getOrNull()
                ?: context.contentResolver.insert(collection, makeValues(defaultDir))
                ?: error("Failed to restore MediaStore item.")

            try {
                context.contentResolver.openOutputStream(inserted)?.use { out ->
                    src.inputStream().use { inp -> inp.copyTo(out, 64 * 1024) }
                } ?: error("Failed to write restored file.")
            } catch (t: Throwable) {
                runCatching { context.contentResolver.delete(inserted, null, null) }
                throw t
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.update(inserted, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            }
            src.delete()
            vaultDao.deleteById(entity.id)
            inserted
        }
    }

    suspend fun unhideFolderGroup(group: String): Int {
        val items = vaultDao.getByGroup(group)
        var restored = 0
        items.forEach { if (unhideAndRestore(it).isSuccess) restored++ }
        return restored
    }

    suspend fun deletePermanently(entity: VaultItemEntity) = withContext(Dispatchers.IO) {
        runCatching { File(entity.vaultFilePath).delete() }
        vaultDao.deleteById(entity.id)
    }

    fun uriForVaultItem(entity: VaultItemEntity): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(entity.vaultFilePath))

    private fun sanitizeScopedRelativePath(raw: String, isVideo: Boolean, fallback: String): String {
        val cleaned = raw
            .replace(Regex("^/storage/emulated/\\d+/"), "")
            .trim()
            .trimStart('/')
        if (cleaned.isBlank() || cleaned.equals("Root", ignoreCase = true)) return fallback
        val topDir = cleaned.substringBefore('/')
        val allowed = if (isVideo) {
            setOf(Environment.DIRECTORY_MOVIES, Environment.DIRECTORY_DCIM, Environment.DIRECTORY_DOWNLOADS)
        } else {
            val audiobooksDir = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Environment.DIRECTORY_AUDIOBOOKS else "Audiobooks"
            setOf(Environment.DIRECTORY_MUSIC, Environment.DIRECTORY_DOWNLOADS, Environment.DIRECTORY_PODCASTS, audiobooksDir)
        }
        return if (allowed.any { it.equals(topDir, ignoreCase = true) }) {
            if (cleaned.endsWith("/")) cleaned else "$cleaned/"
        } else {
            fallback
        }
    }

    private fun guessMime(name: String, isVideo: Boolean): String = when (name.substringAfterLast('.', "").lowercase()) {
        "mkv" -> "video/x-matroska"
        "webm" -> if (isVideo) "video/webm" else "audio/webm"
        "mp4", "m4v" -> "video/mp4"
        "flac" -> "audio/flac"
        "opus" -> "audio/opus"
        "m4a" -> "audio/mp4"
        "wav" -> "audio/wav"
        "mp3" -> "audio/mpeg"
        else -> if (isVideo) "video/mp4" else "audio/mpeg"
    }
}
