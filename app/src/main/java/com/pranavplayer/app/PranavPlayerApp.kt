package com.pranavplayer.app

import android.app.Application
import android.content.ComponentCallbacks2
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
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
import coil3.video.videoFrameOption
import dagger.hilt.android.HiltAndroidApp
import io.github.anilbeesetti.nextlib.mediainfo.MediaInfoBuilder
import java.io.File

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
            // "Unlimited" cap safely bounded at 2 GiB so storage stays healthy
            2L * 1024L * 1024L * 1024L
        } else {
            diskCapMb.toLong() * 1024L * 1024L
        }

        val thumbCacheDir = File(cacheDir, THUMBNAIL_CACHE_DIR)
        return ImageLoader.Builder(context)
            .components {
                add(VideoFrameDecoder.Factory())
                add(NextLibVideoFallbackFetcher.Factory(this@PranavPlayerApp))
            }
            // Full 32-bit ARGB_8888 hardware-backed sharp thumbnails — zero color banding
            .bitmapConfig(Bitmap.Config.ARGB_8888)
            .allowHardware(true)
            .videoFrameOption(MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            .memoryCache {
                MemoryCache.Builder()
                    // Generous 20% foreground RAM cache for instant 120–144Hz scrolling across 500+ videos
                    .maxSizePercent(context, 0.20)
                    .build()
            }
            // Automatically trim UI bitmap cache down to 5% ONLY when backgrounded (HyperOS survival)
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

    /**
     * Idle & Background Smart Trimming:
     * Never degrades foreground UI; only clears UI-only bitmap caches when moved to background
     * so background music stays ultra-light and bulletproof under HyperOS 3.
     */
    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            runCatching {
                SingletonImageLoader.get(this).memoryCache?.clear()
            }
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
