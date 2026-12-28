package com.pranavplayer.app.core.media

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import com.pranavplayer.app.core.database.VaultDao
import com.pranavplayer.app.core.database.VaultItemEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

@Immutable
data class VaultTransferProgress(
    val isTransferring: Boolean = false,
    val currentFileName: String = "",
    val completedItems: Int = 0,
    val totalItems: Int = 0,
    val bytesCopied: Long = 0L,
    val totalBytes: Long = 0L,
) {
    val progressFraction: Float
        get() = if (totalBytes > 0L) (bytesCopied.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

object VaultSpaceChecker {
    const val SAFETY_HEADROOM_BYTES: Long = 50L * 1024L * 1024L

    fun hasEnoughSpace(requiredBytes: Long, availableBytes: Long): Boolean {
        if (requiredBytes <= 0L) return availableBytes > SAFETY_HEADROOM_BYTES
        return availableBytes >= requiredBytes + SAFETY_HEADROOM_BYTES
    }

    fun missingBytes(requiredBytes: Long, availableBytes: Long): Long =
        ((requiredBytes + SAFETY_HEADROOM_BYTES) - availableBytes).coerceAtLeast(0L)
}

@Singleton
class StealthVaultManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val vaultDao: VaultDao,
) {
    private val masterKeyProvider: VaultMasterKeyProvider = AndroidKeystoreMasterKeyProvider()

    private val vaultDir: File
        get() = File(context.filesDir, VaultCryptoEngine.VAULT_DIR_NAME).apply {
            if (!exists()) mkdirs()
            val noMedia = File(this, ".nomedia")
            if (!noMedia.exists()) runCatching { noMedia.createNewFile() }
        }

    private val _transferProgress = MutableStateFlow(VaultTransferProgress())
    val transferProgress: StateFlow<VaultTransferProgress> = _transferProgress.asStateFlow()
    private val cancelRequested = AtomicBoolean(false)

    fun observeAll(): Flow<List<VaultItemEntity>> = vaultDao.observeAll()

    fun availableVaultSpaceBytes(): Long = runCatching {
        StatFs(vaultDir.absolutePath).availableBytes
    }.getOrDefault(Long.MAX_VALUE)

    fun hasEnoughFreeSpaceFor(totalBytes: Long): Boolean =
        VaultSpaceChecker.hasEnoughSpace(totalBytes, availableVaultSpaceBytes())

    fun beginTransferBatch(totalItems: Int, totalBytes: Long, firstFileName: String) {
        cancelRequested.set(false)
        _transferProgress.value = VaultTransferProgress(
            isTransferring = true,
            currentFileName = firstFileName,
            completedItems = 0,
            totalItems = totalItems,
            bytesCopied = 0L,
            totalBytes = totalBytes.coerceAtLeast(0L),
        )
        runCatching {
            ContextCompat.startForegroundService(
                context,
                Intent(context, VaultTransferService::class.java).setAction(VaultTransferService.ACTION_START),
            )
        }
    }

    fun cancelActiveTransfer() { cancelRequested.set(true) }
    fun isTransferCancelled(): Boolean = cancelRequested.get()
    fun endTransferBatch() {
        cancelRequested.set(false)
        _transferProgress.value = VaultTransferProgress()
    }

    suspend fun hideVideo(
        video: VideoItem,
        batchBaseBytes: Long = 0L,
        completedItemsBefore: Int = 0,
    ): Result<VaultItemEntity> = withContext(Dispatchers.IO) {
        runCatching {
            if (!hasEnoughFreeSpaceFor(video.sizeBytes)) {
                val needed = FormatUtils.formatFileSize(video.sizeBytes + VaultSpaceChecker.SAFETY_HEADROOM_BYTES)
                val avail = FormatUtils.formatFileSize(availableVaultSpaceBytes())
                error("Not enough free storage (need $needed, have $avail).")
            }
            val dest = File(vaultDir, "v_${UUID.randomUUID()}.pvault")
            val plaintextBytes = try {
                context.contentResolver.openInputStream(video.uri)?.use { inp ->
                    VaultCryptoEngine.encryptStreamToFile(
                        input = inp,
                        destFile = dest,
                        keyProvider = masterKeyProvider,
                        onProgress = { copied ->
                            val cur = _transferProgress.value
                            if (cur.isTransferring) {
                                _transferProgress.value = cur.copy(
                                    currentFileName = video.displayName,
                                    completedItems = completedItemsBefore,
                                    bytesCopied = batchBaseBytes + copied,
                                )
                            }
                        },
                        isCancelled = { cancelRequested.get() },
                    )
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
                sizeBytes = plaintextBytes,
                width = video.width,
                height = video.height,
            )
            entity.copy(id = vaultDao.insert(entity))
        }
    }

    suspend fun hideAudio(track: MusicTrack): Result<VaultItemEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val dest = File(vaultDir, "a_${UUID.randomUUID()}.pvault")
            val plaintextBytes = try {
                context.contentResolver.openInputStream(track.uri)?.use { inp ->
                    VaultCryptoEngine.encryptStreamToFile(inp, dest, masterKeyProvider)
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
                sizeBytes = plaintextBytes,
            )
            entity.copy(id = vaultDao.insert(entity))
        }
    }

    /**
     * Safely migrates any legacy unencrypted v8 Vault files in place to per-file AES-256-CTR + Android Keystore.
     * Uses backup staging so an interrupted migration never destroys user media.
     */
    suspend fun migrateLegacyVaultFiles(): Int = withContext(Dispatchers.IO) {
        var migrated = 0
        val dbItems = runCatching { vaultDao.getAllOnce() }.getOrDefault(emptyList())
        val trackedPaths = dbItems.mapTo(HashSet()) { it.vaultFilePath }
        dbItems.forEach { item ->
            val file = File(item.vaultFilePath)
            val ok = runCatching { VaultCryptoEngine.migrateLegacyFileIfNeeded(file, masterKeyProvider) }.getOrDefault(false)
            if (ok) migrated++
        }
        // Also encrypt any stray unencrypted files inside stealth_vault
        vaultDir.listFiles().orEmpty().forEach { f ->
            if (!f.isFile || f.name == ".nomedia" || f.name.endsWith(".tmp") || f.name.endsWith(".bak")) return@forEach
            if (f.absolutePath !in trackedPaths) {
                val ok = runCatching { VaultCryptoEngine.migrateLegacyFileIfNeeded(f, masterKeyProvider) }.getOrDefault(false)
                if (ok) migrated++
            }
        }
        migrated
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
                    VaultCryptoEngine.openDecryptedInputStream(src, masterKeyProvider).use { inp ->
                        inp.copyTo(out, 64 * 1024)
                    }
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

    /** Exports a decrypted copy of a single Vault item to a user-chosen SAF document URI without deleting it from the Vault. */
    suspend fun exportVaultItem(entity: VaultItemEntity, destUri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val src = File(entity.vaultFilePath)
            require(src.exists()) { "Vault file missing on disk." }
            context.contentResolver.openOutputStream(destUri)?.use { out ->
                VaultCryptoEngine.openDecryptedInputStream(src, masterKeyProvider).use { inp ->
                    inp.copyTo(out, 64 * 1024)
                }
            } ?: error("Could not open export destination.")
            Unit
        }
    }

    /** Exports decrypted copies of all Vault items into a user-chosen SAF directory without deleting them from the Vault. */
    suspend fun exportAllToFolder(treeUri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val root = DocumentFile.fromTreeUri(context, treeUri)
                ?: error("Could not access selected export folder.")
            require(root.canWrite()) { "Selected export folder is not writable." }
            val items = vaultDao.getAllOnce()
            var exported = 0
            for (entity in items) {
                val src = File(entity.vaultFilePath)
                if (!src.exists()) continue
                val mime = guessMime(entity.originalDisplayName, entity.mediaType == "VIDEO")
                val destDoc = root.createFile(mime, entity.originalDisplayName) ?: continue
                val ok = runCatching {
                    context.contentResolver.openOutputStream(destDoc.uri)?.use { out ->
                        VaultCryptoEngine.openDecryptedInputStream(src, masterKeyProvider).use { inp ->
                            inp.copyTo(out, 64 * 1024)
                        }
                    } ?: error("Unable to open output stream")
                }.isSuccess
                if (ok) exported++ else runCatching { destDoc.delete() }
            }
            exported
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
        VaultCryptoEngine.buildVaultUri(File(entity.vaultFilePath).name)

    fun mimeForVaultItem(entity: VaultItemEntity): String =
        guessMime(entity.originalDisplayName, entity.mediaType == "VIDEO")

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
