package com.pranavplayer.app.core.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import com.pranavplayer.app.core.database.CustomThumbnailDao
import com.pranavplayer.app.core.database.CustomThumbnailEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.anilbeesetti.nextlib.mediainfo.MediaInfoBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Next-Gen Multi-Codec Thumbnail & Cached Seekbar Preview Engine:
 * - Sharp ARGB_8888 16:9 scrub previews cached in an active-video LruCache (24 MiB cap) so
 *   scrubbing back and forth across a movie feels instantaneous, then immediately evicted on close.
 * - Uses Android MediaMetadataRetriever fast keyframe lookup with NextLib FFmpeg fallback for
 *   MKV / HEVC 10-bit / AV1 / FLV videos.
 */
/** Pure JVM-testable luminance analyzer so black opening frames are skipped for thumbnails. */
object ThumbnailBrightnessAnalyzer {
    const val DARK_LUMA_THRESHOLD = 18.0

    fun averageLumaFromRgb(pixels: IntArray): Double {
        if (pixels.isEmpty()) return 0.0
        var sum = 0.0
        val step = (pixels.size / 128).coerceAtLeast(1)
        var count = 0
        var i = 0
        while (i < pixels.size) {
            val px = pixels[i]
            val r = (px shr 16) and 0xFF
            val g = (px shr 8) and 0xFF
            val b = px and 0xFF
            sum += 0.299 * r + 0.587 * g + 0.114 * b
            count++
            i += step
        }
        return if (count > 0) sum / count else 0.0
    }

    fun isTooDark(pixels: IntArray, threshold: Double = DARK_LUMA_THRESHOLD): Boolean =
        averageLumaFromRgb(pixels) < threshold

    fun candidateTimestampsUs(durationMs: Long): List<Long> {
        if (durationMs <= 0L) return listOf(5_000_000L, 15_000_000L, 0L)
        val durUs = durationMs * 1_000L
        return listOf(
            (durUs * 15L) / 100L,
            (durUs * 25L) / 100L,
            (durUs * 35L) / 100L,
        ).distinct()
    }
}

@Singleton
class ThumbnailManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val customThumbnailDao: CustomThumbnailDao,
) {
    private val customThumbDir: File
        get() = File(context.filesDir, "custom_thumbnails").apply { if (!exists()) mkdirs() }

    private var activeScrubUri: String? = null
    private val scrubFrameCache = object : LruCache<Long, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: Long, value: Bitmap): Int = value.allocationByteCount.coerceAtLeast(1)
    }

    fun observeCustomThumbnailMap(): Flow<Map<String, String>> =
        customThumbnailDao.observeAll().map { list -> list.associate { it.targetKey to it.imagePath } }

    suspend fun saveCustomThumbnailFromGallery(
        targetKey: String,
        targetType: String,
        sourceImageUri: Uri,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = context.contentResolver.openInputStream(sourceImageUri)?.use { it.readBytes() }
                ?: error("Cannot read selected image.")
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: error("Invalid image file.")
            val scaled = downscalePreservingAspect(decoded, maxWidth = 800)
            saveBitmapForTarget(targetKey, targetType, scaled)
        }
    }

    suspend fun saveCustomThumbnailBitmap(
        targetKey: String,
        targetType: String,
        bitmap: Bitmap,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val scaled = downscalePreservingAspect(bitmap, maxWidth = 800)
            saveBitmapForTarget(targetKey, targetType, scaled)
        }
    }

    suspend fun resetCustomThumbnail(targetKey: String) = withContext(Dispatchers.IO) {
        customThumbnailDao.getByKey(targetKey)?.let { runCatching { File(it.imagePath).delete() } }
        customThumbnailDao.deleteByKey(targetKey)
    }

    /**
     * Returns an instant cached frame if already scrubbed, or extracts a sharp 384×216 ARGB_8888
     * preview frame asynchronously (with NextLib FFmpeg fallback for MKV/AV1/HEVC 10-bit).
     */
    suspend fun extractSeekPreviewFrame(uri: Uri, timeMs: Long): Bitmap? = withContext(Dispatchers.IO) {
        val uriKey = uri.toString()
        if (activeScrubUri != uriKey) {
            scrubFrameCache.evictAll()
            activeScrubUri = uriKey
        }
        val bucketSec = (timeMs.coerceAtLeast(0L)) / 1_000L
        scrubFrameCache.get(bucketSec)?.let { return@withContext it }

        val clampedUs = (bucketSec * 1_000L) * 1_000L
        val mmrFrame = runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    retriever.getScaledFrameAtTime(
                        clampedUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        384,
                        216,
                    )
                } else {
                    retriever.getFrameAtTime(clampedUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        ?.let { downscalePreservingAspect(it, 384) }
                }
            } finally {
                retriever.release()
            }
        }.getOrNull()

        val resolved = mmrFrame ?: runCatching {
            val info = MediaInfoBuilder().from(context, uri).build() ?: return@runCatching null
            try {
                val bmp = invokeNextLibFrameAt(info, timeMs) ?: info.getFrame()
                bmp?.let { downscalePreservingAspect(it, 384) }
            } finally {
                info.release()
            }
        }.getOrNull()

        if (resolved != null) {
            scrubFrameCache.put(bucketSec, resolved)
        }
        resolved
    }

    /** Releases active-video seekbar preview frame cache cleanly on video close or Music activation. */
    fun clearScrubPreviewCache() {
        scrubFrameCache.evictAll()
        activeScrubUri = null
    }

    private fun invokeNextLibFrameAt(info: Any, timeMs: Long): Bitmap? {
        val cls = info.javaClass
        val method = cls.methods.firstOrNull { m ->
            (m.name == "getFrameAt" || m.name == "getFrame") &&
                m.parameterTypes.size == 1 &&
                (m.parameterTypes[0] == Long::class.javaPrimitiveType || m.parameterTypes[0] == java.lang.Long::class.java)
        } ?: return null
        return runCatching { method.invoke(info, timeMs) as? Bitmap }.getOrNull()
    }

    private suspend fun saveBitmapForTarget(targetKey: String, targetType: String, bitmap: Bitmap): String {
        customThumbnailDao.getByKey(targetKey)?.let { old -> runCatching { File(old.imagePath).delete() } }
        val file = File(customThumbDir, "thumb_${UUID.randomUUID()}.jpg")
        file.outputStream().use { out -> bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out) }
        customThumbnailDao.upsert(CustomThumbnailEntity(targetKey, targetType, file.absolutePath, System.currentTimeMillis()))
        return file.absolutePath
    }

    private fun downscalePreservingAspect(src: Bitmap, maxWidth: Int): Bitmap {
        if (src.width <= maxWidth || src.width <= 0 || src.height <= 0) return src
        val ratio = maxWidth.toFloat() / src.width.toFloat()
        val h = (src.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, maxWidth, h, true)
    }
}
