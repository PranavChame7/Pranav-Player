package com.pranavplayer.app.core.media

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.storage.StorageManager
import androidx.compose.runtime.Immutable
import androidx.documentfile.provider.DocumentFile
import java.util.Locale

@Immutable
data class StorageDriveInfo(
    val id: String,
    val label: String,
    val isRemovable: Boolean,
    val isPrimary: Boolean,
    val state: String,
    val volumeName: String,
)

@Immutable
data class ExternalDocEntry(
    val name: String,
    val uri: Uri,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val isVideo: Boolean,
    val isAudio: Boolean,
)

/**
 * Discovers Internal Storage, SD cards, and USB OTG drives via [StorageManager]
 * and browses user-granted SAF document trees without `MANAGE_EXTERNAL_STORAGE` (Phase 5, Item 1).
 */
object StorageVolumeBrowser {
    private val videoExts = setOf("mp4", "mkv", "avi", "mov", "webm", "m4v", "ts", "m2ts", "flv", "wmv", "3gp", "mpg", "mpeg")
    private val audioExts = setOf("mp3", "flac", "wav", "m4a", "aac", "ogg", "opus", "alac", "wma")

    fun isPlayableVideo(name: String): Boolean = name.substringAfterLast('.', "").lowercase(Locale.ROOT) in videoExts
    fun isPlayableAudio(name: String): Boolean = name.substringAfterLast('.', "").lowercase(Locale.ROOT) in audioExts

    fun listStorageDrives(context: Context): List<StorageDriveInfo> {
        val sm = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager ?: return emptyList()
        return runCatching {
            sm.storageVolumes.mapIndexed { idx, vol ->
                val desc = runCatching { vol.getDescription(context) }.getOrNull().orEmpty().ifBlank {
                    if (vol.isPrimary) "Internal Storage" else if (vol.isRemovable) "SD / USB Drive" else "Storage $idx"
                }
                val volName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    vol.mediaStoreVolumeName ?: (vol.uuid?.lowercase(Locale.ROOT) ?: if (vol.isPrimary) "external_primary" else "vol_$idx")
                } else {
                    vol.uuid?.lowercase(Locale.ROOT) ?: if (vol.isPrimary) "external_primary" else "vol_$idx"
                }
                StorageDriveInfo(
                    id = vol.uuid ?: "vol_$idx",
                    label = desc,
                    isRemovable = vol.isRemovable,
                    isPrimary = vol.isPrimary,
                    state = vol.state,
                    volumeName = volName,
                )
            }
        }.getOrDefault(emptyList())
    }

    fun listTreeChildren(context: Context, treeOrDocUri: Uri, isTreeRoot: Boolean = true): List<ExternalDocEntry> {
        val dir = runCatching {
            if (isTreeRoot) DocumentFile.fromTreeUri(context, treeOrDocUri)
            else DocumentFile.fromSingleUri(context, treeOrDocUri) ?: DocumentFile.fromTreeUri(context, treeOrDocUri)
        }.getOrNull() ?: return emptyList()
        if (!dir.exists() || !dir.isDirectory) return emptyList()

        return runCatching {
            dir.listFiles().mapNotNull { doc ->
                val name = doc.name ?: return@mapNotNull null
                if (name.startsWith(".")) return@mapNotNull null
                val isDir = doc.isDirectory
                val isVid = !isDir && isPlayableVideo(name)
                val isAud = !isDir && isPlayableAudio(name)
                if (!isDir && !isVid && !isAud) return@mapNotNull null
                ExternalDocEntry(
                    name = name,
                    uri = doc.uri,
                    isDirectory = isDir,
                    sizeBytes = if (isDir) 0L else doc.length().coerceAtLeast(0L),
                    isVideo = isVid,
                    isAudio = isAud,
                )
            }.sortedWith(compareByDescending<ExternalDocEntry> { it.isDirectory }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.name })
        }.getOrDefault(emptyList())
    }
}
