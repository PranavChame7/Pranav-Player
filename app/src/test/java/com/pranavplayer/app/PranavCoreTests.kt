package com.pranavplayer.app

import android.net.Uri
import com.pranavplayer.app.core.backup.BackupWatchLogItem
import com.pranavplayer.app.core.backup.PranavBackupPayload
import com.pranavplayer.app.core.backup.PranavBackupSerializer
import com.pranavplayer.app.core.database.WatchLogEntity
import com.pranavplayer.app.core.datastore.AccentPreset
import com.pranavplayer.app.core.datastore.DecoderMode
import com.pranavplayer.app.core.datastore.FftVisualizerMode
import com.pranavplayer.app.core.datastore.MotionIntensity
import com.pranavplayer.app.core.datastore.MusicQueueCheckpoint
import com.pranavplayer.app.core.datastore.PersistedQueueItem
import com.pranavplayer.app.core.datastore.ResumeBehavior
import com.pranavplayer.app.core.datastore.SortDirection
import com.pranavplayer.app.core.datastore.SortSpec
import com.pranavplayer.app.core.datastore.VideoFilter
import com.pranavplayer.app.core.datastore.VideoSortField
import com.pranavplayer.app.core.media.FormatUtils
import com.pranavplayer.app.core.media.SmartDecoderRouter
import com.pranavplayer.app.core.media.VideoItem
import com.pranavplayer.app.core.ui.motion.PranavMotionConfig
import com.pranavplayer.app.feature.library.LibrarySorter
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PranavCoreTests {

    private fun video(id: Long, title: String, folder: String = "Movies", w: Int = 1920, h: Int = 1080, hdr: String? = null) = VideoItem(
        id = id,
        mediaKey = "k_$id",
        uri = android.net.TestUri.EMPTY_INSTANCE,
        displayName = "$title.mkv",
        cleanTitle = title,
        cinemaTitle = title,
        bucketId = folder,
        folderName = folder.substringAfterLast('/'),
        folderPath = folder,
        relativePath = folder,
        durationMs = 120_000L,
        sizeBytes = 1_000_000L,
        dateAddedSec = id * 10L,
        dateModifiedSec = id * 10L,
        width = w,
        height = h,
        mimeType = "video/x-matroska",
        resolutionBadge = FormatUtils.deriveResolutionBadge(w, h, null),
        hdrBadge = hdr,
    )

    @Test
    fun formatUtilsFormatsDurationDeltaAndSize() {
        assertEquals("02:05", FormatUtils.formatDuration(125_000L))
        assertEquals("+00:15", FormatUtils.formatDelta(15_000L))
        assertEquals("-00:10", FormatUtils.formatDelta(-10_000L))
        assertEquals("1.0 GB", FormatUtils.formatFileSize(1024L * 1024L * 1024L))
    }

    @Test
    fun sorterFiltersHdrAndBuildsTree() {
        val items = listOf(video(1, "Alpha", "Movies/SciFi", 1280, 720), video(2, "Dune", "Movies/SciFi", 3840, 2160, "HDR10"))
        val hdrOnly = LibrarySorter.applyFilterAndSort(items, VideoFilter.HDR, SortSpec(VideoSortField.RESOLUTION, SortDirection.DESC))
        assertEquals(1, hdrOnly.size)
        assertEquals("Dune", hdrOnly.first().cleanTitle)
        val tree = LibrarySorter.buildDirectoryTree(items)
        assertEquals(2, tree.totalVideoCount)
    }

    @Test
    fun smartDecoderRouterRespectsExplicitModesAndCapsSwThreads() {
        assertEquals(DecoderMode.SW, SmartDecoderRouter.resolveDecoderMode(DecoderMode.SW, 1920, 1080, "H.264", "AAC", 8))
        assertEquals(DecoderMode.HW_PLUS, SmartDecoderRouter.resolveDecoderMode(DecoderMode.HW_PLUS, 1920, 1080, "H.264", "EAC3", 8))
        assertTrue(SmartDecoderRouter.optimalSwThreadCount() in 2..4)
    }

    @Test
    fun musicQueueCheckpointRoundTripsCleanly() {
        val cp = MusicQueueCheckpoint(
            items = listOf(PersistedQueueItem("k1", "content://audio/1", "Starlight", "Muse", "Black Holes", "", 240_000L)),
            currentIndex = 0,
            positionMs = 92_450L,
            shuffleEnabled = true,
            repeatMode = 2,
            playbackSpeed = 1.25f,
        )
        val encoded = Json.encodeToString(cp)
        val decoded = Json.decodeFromString<MusicQueueCheckpoint>(encoded)
        assertEquals(92_450L, decoded.positionMs)
        assertEquals("Starlight", decoded.items.first().title)
        assertEquals(ResumeBehavior.entries.size, 3)
    }

    @Test
    fun motionConfigRespectsSystemReducedMotion() {
        val ultra = PranavMotionConfig(MotionIntensity.ULTRA_3D, gyroParallaxEnabled = true, systemReducedMotion = false)
        assertTrue(ultra.isUltra3D && ultra.shadersEnabled && ultra.threeDEnabled && ultra.gyroActive)

        val reduced = PranavMotionConfig(MotionIntensity.ULTRA_3D, gyroParallaxEnabled = true, systemReducedMotion = true)
        assertEquals(MotionIntensity.REDUCED, reduced.effectiveIntensity)
        assertTrue(reduced.isReduced && !reduced.shadersEnabled && !reduced.gyroActive)
    }

    @Test
    fun backupPayloadRoundTripsAndRejectsCorruptOrFutureSchema() {
        val payload = PranavBackupPayload(
            bluetoothAudioDelayMs = -180L,
            watchLog = listOf(
                BackupWatchLogItem("k1", "content://video/1", "Interstellar", "Interstellar (2014)", year = 2014, isCompleted = true),
            ),
        )
        val raw = PranavBackupSerializer.encode(payload)
        val decoded = PranavBackupSerializer.decodeValidated(raw).getOrThrow()
        assertEquals(-180L, decoded.bluetoothAudioDelayMs)
        assertEquals(1, decoded.watchLog.size)

        assertTrue(PranavBackupSerializer.decodeValidated("").isFailure)
        assertTrue(PranavBackupSerializer.decodeValidated("{not valid json").isFailure)
        assertTrue(PranavBackupSerializer.decodeValidated("{\"schemaVersion\":99}").isFailure)
    }

    @Test
    fun watchLogGroupsSeriesByShowNameAndV2EnumsPresent() {
        val logs = listOf(
            WatchLogEntity("e1", "content://v/1", "Breaking Bad", "Breaking Bad · S01E01", showName = "Breaking Bad", season = 1, episode = 1, isSeries = true),
            WatchLogEntity("e2", "content://v/2", "Breaking Bad", "Breaking Bad · S01E02", showName = "Breaking Bad", season = 1, episode = 2, isSeries = true),
            WatchLogEntity("m1", "content://v/3", "Dune", "Dune (2021)", year = 2021, isSeries = false),
        )
        val seriesGroups = logs.filter { it.isSeries }.groupBy { it.showName ?: it.cleanTitle }
        assertEquals(1, seriesGroups.size)
        assertEquals(2, seriesGroups["Breaking Bad"]?.size)
        assertEquals(5, AccentPreset.entries.size)
        assertEquals(4, FftVisualizerMode.entries.size)
    }
}
