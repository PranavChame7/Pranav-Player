package com.pranavplayer.app

import android.app.Application
import android.content.ComponentCallbacks2
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.asImage
import coil3.decode.DataSource
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.memory.MemoryCache
import coil3.memoryCacheMaxSizePercentWhileInBackground
import coil3.request.Options
import coil3.request.allowHardware
import coil3.request.bitmapConfig
import coil3.request.crossfade
import coil3.video.VideoFrameDecoder
import com.pranavplayer.app.core.media.ThumbnailBrightnessAnalyzer
import dagger.hilt.android.HiltAndroidApp
import io.github.anilbeesetti.nextlib.mediainfo.MediaInfoBuilder
import java.io.File
import java.security.MessageDigest

@HiltAndroidApp
class PranavPlayerApp : Application(), SingletonImageLoader.Factory {

    override fun onCreate() {
        super.onCreate()
        com.pranavplayer.app.core.diagnostics.LocalCrashRecorder.install(this)
    }

    @OptIn(ExperimentalCoilApi::class)
    override fun newImageLoader(context: PlatformContext): ImageLoader {
        val prefs = getSharedPreferences(COIL_CACHE_PREFS, MODE_PRIVATE)
        val diskCapMb = prefs.getInt(KEY_DISK_CAP_MB, DEFAULT_DISK_CAP_MB)
        val maxDiskBytes = if (diskCapMb <= 0) {
            2L * 1024L * 1024L * 1024L
        } else {
            diskCapMb.toLong() * 1024L * 1024L
        }

        val thumbCacheDir = File(cacheDir, THUMBNAIL_CACHE_DIR)
        return ImageLoader.Builder(context)
            .components {
                add(SmartVideoThumbnailFetcher.Factory(this@PranavPlayerApp))
                add(VideoFrameDecoder.Factory())
                add(NextLibVideoFallbackFetcher.Factory(this@PranavPlayerApp))
            }
            .bitmapConfig(Bitmap.Config.ARGB_8888)
            .allowHardware(true)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.20)
                    .build()
            }
            .memoryCacheMaxSizePercentWhileInBackground(0.05)
            .diskCache {
                DiskCache.Builder()
                    .directory(thumbCacheDir)
                    .maxSizeBytes(maxDiskBytes)
                    .build()
            }
            .crossfade(true)
            .build()
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            runCatching {
                SingletonImageLoader.get(this).memoryCache?.clear()
            }
        }
    }

    private class SmartVideoThumbnailFetcher(
        private val appContext: Application,
        private val req: SmartVideoThumbRequest,
    ) : Fetcher {
        override suspend fun fetch(): FetchResult? {
            val cacheDir = File(appContext.cacheDir, THUMBNAIL_CACHE_DIR).apply { if (!exists()) mkdirs() }
            val cacheKey = sha1("${req.uri}|${req.durationMs}")
            val cachedFile = File(cacheDir, "svt_$cacheKey.jpg")
            if (cachedFile.exists() && cachedFile.length() > 0L) {
                val bmp = BitmapFactory.decodeFile(cachedFile.absolutePath)
                if (bmp != null) {
                    return ImageFetchResult(bmp.asImage(), isSampled = true, dataSource = DataSource.DISK)
                }
            }

            val bestBitmap = extractNonBlackFrame(appContext, req.uri, req.durationMs) ?: return null
            runCatching {
                val tmp = File(cacheDir, "svt_$cacheKey.tmp")
                tmp.outputStream().use { out -> bestBitmap.compress(Bitmap.CompressFormat.JPEG, 86, out) }
                if (!tmp.renameTo(cachedFile)) {
                    tmp.copyTo(cachedFile, overwrite = true)
                    tmp.delete()
                }
            }
            return ImageFetchResult(bestBitmap.asImage(), isSampled = true, dataSource = DataSource.DISK)
        }

        private fun extractNonBlackFrame(context: Application, uri: Uri, knownDurationMs: Long): Bitmap? {
            var bestFrame: Bitmap? = null
            var bestLuma = -1.0

            val mmr = MediaMetadataRetriever()
            try {
                mmr.setDataSource(context, uri)
                val durMs = knownDurationMs.takeIf { it > 0L }
                    ?: mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                    ?: 0L
                val targets = ThumbnailBrightnessAnalyzer.candidateTimestampsUs(durMs)
                for (us in targets) {
                    val frame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                        mmr.getScaledFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 480, 270)
                    } else {
                        mmr.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    } ?: continue
                    val luma = measureBitmapLuma(frame)
                    if (luma > bestLuma) {
                        bestLuma = luma
                        bestFrame = frame
                    }
                    if (luma >= ThumbnailBrightnessAnalyzer.DARK_LUMA_THRESHOLD) {
                        return frame
                    }
                }
            } catch (_: Throwable) {
                // Fall through to NextLib
            } finally {
                runCatching { mmr.release() }
            }

            if (bestFrame != null && bestLuma >= ThumbnailBrightnessAnalyzer.DARK_LUMA_THRESHOLD) {
                return bestFrame
            }

            val nextLibFrame = runCatching {
                val info = MediaInfoBuilder().from(context, uri).build() ?: return@runCatching null
                try {
                    info.getFrame()
                } finally {
                    info.release()
                }
            }.getOrNull()

            return nextLibFrame ?: bestFrame
        }

        private fun measureBitmapLuma(bitmap: Bitmap): Double {
            val sampleW = bitmap.width.coerceAtMost(64).coerceAtLeast(1)
            val sampleH = bitmap.height.coerceAtMost(36).coerceAtLeast(1)
            val scaled = if (bitmap.width > 64 || bitmap.height > 36) {
                Bitmap.createScaledBitmap(bitmap, sampleW, sampleH, false)
            } else bitmap
            val pixels = IntArray(scaled.width * scaled.height)
            scaled.getPixels(pixels, 0, scaled.width, 0, 0, scaled.width, scaled.height)
            if (scaled !== bitmap) scaled.recycle()
            return ThumbnailBrightnessAnalyzer.averageLumaFromRgb(pixels)
        }

        private fun sha1(input: String): String =
            MessageDigest.getInstance("SHA-1")
                .digest(input.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }

        class Factory(private val appContext: Application) : Fetcher.Factory<SmartVideoThumbRequest> {
            override fun create(
                data: SmartVideoThumbRequest,
                options: Options,
                imageLoader: ImageLoader,
            ): Fetcher = SmartVideoThumbnailFetcher(appContext, data)
        }
    }

    private class NextLibVideoFallbackFetcher(
        private val appContext: Application,
        private val uri: Uri,
    ) : Fetcher {
        override suspend fun fetch(): FetchResult? {
            val bitmap = runCatching {
                val info = MediaInfoBuilder().from(appContext, uri).build() ?: return null
                try {
                    info.getFrame()
                } finally {
                    info.release()
                }
            }.getOrNull() ?: return null
            return ImageFetchResult(
                image = bitmap.asImage(),
                isSampled = true,
                dataSource = DataSource.DISK,
            )
        }

        class Factory(private val appContext: Application) : Fetcher.Factory<NextLibFallbackRequest> {
            override fun create(
                data: NextLibFallbackRequest,
                options: Options,
                imageLoader: ImageLoader,
            ): Fetcher = NextLibVideoFallbackFetcher(appContext, data.uri)
        }
    }

    companion object {
        const val THUMBNAIL_CACHE_DIR = "pranav_thumbnails"
        const val COIL_CACHE_PREFS = "pranav_coil_cache_prefs"
        const val KEY_DISK_CAP_MB = "disk_cache_cap_mb"
        const val DEFAULT_DISK_CAP_MB = 200
    }
}

data class NextLibFallbackRequest(val uri: Uri)
data class SmartVideoThumbRequest(val uri: Uri, val durationMs: Long = 0L)
