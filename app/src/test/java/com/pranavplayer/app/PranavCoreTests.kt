package com.pranavplayer.app

import android.net.TestUri
import com.pranavplayer.app.core.backup.BackupWatchLogItem
import com.pranavplayer.app.core.backup.PranavBackupPayload
import com.pranavplayer.app.core.backup.PranavBackupSerializer
import com.pranavplayer.app.core.database.WatchLogEntity
import com.pranavplayer.app.core.datastore.AccentPreset
import com.pranavplayer.app.core.datastore.AspectRatioMode
import com.pranavplayer.app.core.datastore.DecoderMode
import com.pranavplayer.app.core.datastore.UserPreferences
import com.pranavplayer.app.core.datastore.VideoPlaybackEngine
import com.pranavplayer.app.core.datastore.FftVisualizerMode
import com.pranavplayer.app.core.datastore.LaunchOrientationMode
import com.pranavplayer.app.core.datastore.MusicQueueCheckpoint
import com.pranavplayer.app.core.datastore.PersistedQueueItem
import com.pranavplayer.app.core.datastore.ResumeBehavior
import com.pranavplayer.app.core.datastore.SortDirection
import com.pranavplayer.app.core.datastore.SortSpec
import com.pranavplayer.app.core.datastore.VideoFilter
import com.pranavplayer.app.core.datastore.VideoSortField
import com.pranavplayer.app.core.datastore.VisualEffectsMode
import com.pranavplayer.app.core.ui.motion.PranavMotionConfig
import com.pranavplayer.app.core.datastore.UserPreferencesRepository
import com.pranavplayer.app.core.media.FormatUtils
import com.pranavplayer.app.core.media.MediaStoreRepository
import com.pranavplayer.app.core.media.MkvClusterScanner
import com.pranavplayer.app.core.media.SmartDecoderRouter
import com.pranavplayer.app.core.media.VlcEngineMapper
import com.pranavplayer.app.core.media.VideoItem
import com.pranavplayer.app.feature.library.LibrarySorter
import com.pranavplayer.app.feature.player.PanOffset2D
import com.pranavplayer.app.feature.player.PlayerLaunchOrientation
import com.pranavplayer.app.feature.player.PlayerSeekMath
import com.pranavplayer.app.feature.player.CinemaPicturePreset
import com.pranavplayer.app.feature.player.ColorFilterState
import com.pranavplayer.app.feature.player.VideoZoomEngine
import com.pranavplayer.app.feature.player.formatPlaybackSpeed
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PranavCoreTests {

    private fun video(
        id: Long, title: String, folder: String = "Movies", w: Int = 1920, h: Int = 1080,
        hdr: String? = null, showName: String? = null, season: Int? = null, episode: Int? = null, isWatched: Boolean = false,
    ) = VideoItem(
        id = id, mediaKey = "k_$id", uri = TestUri.of("content://media/video/$id"),
        displayName = "$title.mkv", cleanTitle = title, cinemaTitle = title,
        showName = showName, season = season, episode = episode,
        bucketId = folder, folderName = folder.substringAfterLast('/'), folderPath = folder, relativePath = folder,
        durationMs = 120_000L, sizeBytes = 1_000_000L, dateAddedSec = id * 10L, dateModifiedSec = id * 10L,
        width = w, height = h, mimeType = "video/x-matroska",
        resolutionBadge = FormatUtils.deriveResolutionBadge(w, h, null), hdrBadge = hdr, isWatched = isWatched,
    )

    @Test
    fun mxZoomEngineComputesAspectBoxesAndClampsPanBounds() {
        val fit = VideoZoomEngine.computeVideoBaseSize(2400f, 1080f, 1920, 1080, 1f, AspectRatioMode.FIT)
        assertEquals(1920f, fit.widthPx, 0.5f)
        assertEquals(1080f, fit.heightPx, 0.5f)

        val fill = VideoZoomEngine.computeVideoBaseSize(2400f, 1080f, 1920, 1080, 1f, AspectRatioMode.FILL_CROP)
        assertEquals(2400f, fill.widthPx, 0.5f)
        assertEquals(1350f, fill.heightPx, 0.5f)

        val centered = VideoZoomEngine.clampPanOffset(300f, -200f, 1920f, 1080f, 0.8f, 2400f, 1080f)
        assertEquals(0f, centered.x, 0.01f)
        assertEquals(0f, centered.y, 0.01f)

        val clamped = VideoZoomEngine.clampPanOffset(9999f, -9999f, 1920f, 1080f, 2.0f, 2400f, 1080f)
        assertEquals(720f, clamped.x, 0.5f)
        assertEquals(-540f, clamped.y, 0.5f)

        val zoomOut = VideoZoomEngine.applyPinchZoomAroundCentroid(1.0f, PanOffset2D(), 0.05f, 0f, 0f, 1200f, 540f, 1920f, 1080f, 2400f, 1080f).zoom
        assertEquals(VideoZoomEngine.MIN_ZOOM_SCALE, zoomOut, 0.001f)
        val zoomIn = VideoZoomEngine.applyPinchZoomAroundCentroid(2.0f, PanOffset2D(), 5.0f, 0f, 0f, 1200f, 540f, 1920f, 1080f, 2400f, 1080f).zoom
        assertEquals(VideoZoomEngine.MAX_ZOOM_SCALE, zoomIn, 0.001f)
    }

    @Test
    fun smartOrientationOpensMoviesAndSeriesInLandscapeAndShortClipsInPortrait() {
        assertEquals(PlayerLaunchOrientation.PORTRAIT, VideoZoomEngine.resolveInitialOrientation(LaunchOrientationMode.SMART_AUTO, 20, 1920, 1080, 5 * 60_000L, false, false, false))
        assertEquals(PlayerLaunchOrientation.LANDSCAPE, VideoZoomEngine.resolveInitialOrientation(LaunchOrientationMode.SMART_AUTO, 20, 1920, 1080, 12 * 60_000L, true, false, false))
        assertEquals(PlayerLaunchOrientation.LANDSCAPE, VideoZoomEngine.resolveInitialOrientation(LaunchOrientationMode.SMART_AUTO, 20, 1920, 1080, 120 * 60_000L, false, true, true))
        assertEquals(PlayerLaunchOrientation.PORTRAIT, VideoZoomEngine.resolveInitialOrientation(LaunchOrientationMode.ALWAYS_LANDSCAPE, 20, 1080, 1920, 60 * 60_000L, true, true, true))
    }

    @Test
    fun mkvClusterScannerFindsValidClusterAndIgnoresRandomNoise() {
        val noise = ByteArray(64) { 0x11 }
        assertEquals(-1, MkvClusterScanner.findClusterHeaderIndex(noise, noise.size))

        // Insert a valid Matroska Cluster header at offset 20: 1F 43 B6 75 + VINT size 0x8F (1 byte) + Timestamp child 0xE7
        noise[20] = 0x1F; noise[21] = 0x43; noise[22] = 0xB6.toByte(); noise[23] = 0x75
        noise[24] = 0x8F.toByte()
        noise[25] = 0xE7.toByte()
        assertEquals(20, MkvClusterScanner.findClusterHeaderIndex(noise, noise.size))
        assertTrue(MkvClusterScanner.isSeekMapDegenerate(false, 7_200_000_000L, 0L, 0L))
        assertTrue(MkvClusterScanner.isSeekMapDegenerate(true, 7_200_000_000L, 0L, 0L))
        assertTrue(!MkvClusterScanner.isSeekMapDegenerate(true, 7_200_000_000L, 3_600_000_000L, 5_400_000_000L))
    }

    @Test
    fun v8CriticalFixesUnitTestsPass() {
        // Resolution sort: 360p (640x360) must rank strictly BELOW 480p (854x480)
        assertTrue(FormatUtils.resolutionRank(640, 360, "360p") < FormatUtils.resolutionRank(854, 480, "480p"))
        assertEquals(480, FormatUtils.resolutionRank(854, 480, "480p"))
        assertEquals(360, FormatUtils.resolutionRank(640, 360, "360p"))
        assertEquals(1080, FormatUtils.resolutionRank(1920, 1080, "1080p"))
        assertEquals(2160, FormatUtils.resolutionRank(3840, 2160, "4K"))

        // PranavBackupPayload includes V8 engine & AutoTune fields and round-trips cleanly
        val payload = PranavBackupPayload(
            videoPlaybackEngine = VideoPlaybackEngine.VLC_NATIVE.name,
            autotuneStrengthPercent = 65,
            autotuneKey = "A",
            autotuneScale = "MAJOR",
            autotuneRetuneSpeedPercent = 70,
        )
        val encoded = PranavBackupSerializer.encode(payload)
        val decoded = PranavBackupSerializer.decodeValidated(encoded).getOrThrow()
        assertEquals(VideoPlaybackEngine.VLC_NATIVE.name, decoded.videoPlaybackEngine)
        assertEquals(65, decoded.autotuneStrengthPercent)
        assertEquals("A", decoded.autotuneKey)
    }

    @Test
    fun v7BugFixesUnitTestsPass() {
        // Phase 2.5: Speed formatting (1.25 must NEVER show as 1.3!)
        assertEquals("1.25", formatPlaybackSpeed(1.25f))
        assertEquals("1.5", formatPlaybackSpeed(1.50f))
        assertEquals("2", formatPlaybackSpeed(2.0f))
        assertEquals("0.75", formatPlaybackSpeed(0.75f))

        // Phase 4.2: Rename preserves original extension even when new name has dots
        assertEquals("Episode 1.5.mkv", MediaStoreRepository.ensurePreservedExtension("S01E01.mkv", "Episode 1.5"))
        assertEquals("Episode 1.5.mkv", MediaStoreRepository.ensurePreservedExtension("S01E01.mkv", "Episode 1.5.MKV"))
        assertEquals("My Movie.mp4", MediaStoreRepository.ensurePreservedExtension("raw.mp4", "My Movie"))

        // Phase 5: PBKDF2-HMAC-SHA256 PIN hashing & legacy SHA-256 verification compatibility
        val salt = "0123456789abcdef0123456789abcdef"
        val pbkdf2 = UserPreferencesRepository.pbkdf2Hash("2580", salt, 1_000)
        assertTrue(pbkdf2.startsWith("pbkdf2\$1000\$"))
        assertTrue(UserPreferencesRepository.verifyPinHash("2580", salt, pbkdf2))
        assertTrue(!UserPreferencesRepository.verifyPinHash("0000", salt, pbkdf2))
        val legacy = UserPreferencesRepository.legacySha256("$salt:2580")
        assertTrue(UserPreferencesRepository.verifyPinHash("2580", salt, legacy))
    }

    @Test
    fun v7OutOfBoxDefaultsAreCleanSafeAndOptimal() {
        val defaults = UserPreferences()
        assertEquals(VideoPlaybackEngine.MEDIA3_RUST, defaults.videoPlaybackEngine)
        assertEquals(VisualEffectsMode.BALANCED, defaults.visualEffectsMode)
        assertEquals(false, defaults.gyroParallaxEnabled)
        assertEquals(FftVisualizerMode.OFF, defaults.fftVisualizerMode)
        assertEquals(LaunchOrientationMode.SMART_AUTO, defaults.launchOrientationMode)
        assertEquals(DecoderMode.AUTO, defaults.defaultDecoderMode)
        assertEquals(AspectRatioMode.FIT, defaults.defaultAspectRatio)
        assertEquals(false, defaults.exactFrameSeek)
        assertEquals(ResumeBehavior.ALWAYS_RESUME, defaults.resumeBehavior)
        assertEquals(true, defaults.smartRewindOnResume)
        assertEquals(0, defaults.autotuneStrengthPercent)
    }

    @Test
    fun dualEngineDefaultsToMedia3RustAndMapsVlcOptionsCleanly() {
        assertEquals(VideoPlaybackEngine.MEDIA3_RUST, UserPreferences().videoPlaybackEngine)
        assertEquals(2, VideoPlaybackEngine.entries.size)
        assertEquals("SURFACE_BEST_FIT", VlcEngineMapper.aspectScaleName(AspectRatioMode.FIT))
        assertEquals("SURFACE_FILL", VlcEngineMapper.aspectScaleName(AspectRatioMode.FILL_CROP))
        assertEquals("SURFACE_16_9", VlcEngineMapper.aspectScaleName(AspectRatioMode.RATIO_16_9))
        assertEquals(":start-time=125", VlcEngineMapper.startTimeOption(125_400L))
        assertNull(VlcEngineMapper.startTimeOption(500L))
    }

    @Test
    fun cinemaPicturePresetsAndSharpnessClarityStateWorkCorrectly() {
        assertTrue(!ColorFilterState().isActive)
        assertTrue(ColorFilterState(sharpness = 0.5f).isActive)
        assertTrue(ColorFilterState(clarity = 0.4f).isActive)
        assertEquals(5, CinemaPicturePreset.entries.size)
        assertTrue(!CinemaPicturePreset.ORIGINAL.filter.isActive)
        assertTrue(CinemaPicturePreset.ULTRA_SHARP.filter.sharpness > 0.5f)
        assertTrue(CinemaPicturePreset.HDR_POP.filter.clarity > 0.5f)
    }

    @Test
    fun seekMathNeverReturnsZeroOnTimeUnsetOrRapidDoubleTaps() {
        assertEquals(7_200_000L, PlayerSeekMath.resolveSafeDuration(PlayerSeekMath.TIME_UNSET, 7_200_000L))
        assertNull(PlayerSeekMath.computeScrubTargetMs(0.5f, 0L))
        assertNull(PlayerSeekMath.computeScrubTargetMs(0.5f, PlayerSeekMath.TIME_UNSET))
        assertEquals(3_600_000L, PlayerSeekMath.computeScrubTargetMs(0.5f, 7_200_000L))
        val tap1 = PlayerSeekMath.computeStepSeekTargetMs(null, 60_000L, 10_000L, PlayerSeekMath.TIME_UNSET)
        val tap2 = PlayerSeekMath.computeStepSeekTargetMs(tap1, 60_000L, 10_000L, PlayerSeekMath.TIME_UNSET)
        val tap3 = PlayerSeekMath.computeStepSeekTargetMs(tap2, 60_000L, 10_000L, 7_200_000L)
        assertEquals(70_000L, tap1); assertEquals(80_000L, tap2); assertEquals(90_000L, tap3)
    }

    @Test
    fun visualEffectsMotionConfigRespectsThermalAndReducedMotion() {
        val ultra = PranavMotionConfig(VisualEffectsMode.ULTRA_3D, gyroParallaxEnabled = true, systemReducedMotion = false, thermalThrottled = false)
        assertTrue(ultra.shadersEnabled && ultra.threeDEnabled && ultra.gyroActive)

        val warm = PranavMotionConfig(VisualEffectsMode.ULTRA_3D, gyroParallaxEnabled = true, systemReducedMotion = false, thermalThrottled = true)
        assertEquals(VisualEffectsMode.BALANCED, warm.effectiveMode)
        assertTrue(!warm.shadersEnabled && warm.threeDEnabled && !warm.gyroActive)

        val reduced = PranavMotionConfig(VisualEffectsMode.ULTRA_3D, gyroParallaxEnabled = true, systemReducedMotion = true, thermalThrottled = false)
        assertEquals(VisualEffectsMode.MINIMAL, reduced.effectiveMode)
        assertTrue(reduced.isMinimal && !reduced.threeDEnabled && !reduced.shadersEnabled)
    }

    @Test
    fun webSeriesGroupingFormatUtilsDecoderAndBackupPass() {
        val items = listOf(
            video(1, "Breaking Bad · S02E01", "Series", showName = "Breaking Bad", season = 2, episode = 1),
            video(2, "Breaking Bad · S01E01", "Series", showName = "Breaking Bad", season = 1, episode = 1, isWatched = true),
            video(3, "Breaking Bad · S01E02", "Series", showName = "Breaking Bad", season = 1, episode = 2),
            video(4, "Interstellar (2014)", "Movies", w = 3840, h = 2160, hdr = "HDR10"),
        )
        val bb = LibrarySorter.groupWebSeries(items).first()
        assertEquals("Breaking Bad", bb.showName); assertEquals(listOf(1, 2), bb.seasons); assertEquals("S01E02", bb.resumeLabel)
        assertEquals("Interstellar (2014)", LibrarySorter.applyFilterAndSort(items, VideoFilter.HDR, SortSpec(VideoSortField.RESOLUTION, SortDirection.DESC)).first().cleanTitle)
        assertEquals("02:05", FormatUtils.formatDuration(125_000L))
        assertEquals(DecoderMode.HW, SmartDecoderRouter.resolveDecoderMode(DecoderMode.AUTO, 1920, 1080, "HEVC", "AAC", 8))
        assertEquals(DecoderMode.SW, SmartDecoderRouter.resolveDecoderMode(DecoderMode.AUTO, 1920, 1080, "AV1", "AAC", 8))
        assertTrue(SmartDecoderRouter.optimalSwThreadCount() in 2..4)

        val cp = MusicQueueCheckpoint(listOf(PersistedQueueItem("k1", "content://audio/1", "Starlight", "Muse", "Black Holes", "", 240_000L)), 0, 92_450L, true, 2, 1.25f)
        assertEquals(92_450L, Json.decodeFromString<MusicQueueCheckpoint>(Json.encodeToString(cp)).positionMs)
        val payload = PranavBackupPayload(bluetoothAudioDelayMs = -180L, watchLog = listOf(BackupWatchLogItem("k1", "content://video/1", "Interstellar", "Interstellar (2014)", year = 2014, isCompleted = true)))
        assertEquals(-180L, PranavBackupSerializer.decodeValidated(PranavBackupSerializer.encode(payload)).getOrThrow().bluetoothAudioDelayMs)
        assertTrue(PranavBackupSerializer.decodeValidated("").isFailure)
        assertEquals(6, AccentPreset.entries.size); assertEquals(4, FftVisualizerMode.entries.size); assertEquals(3, ResumeBehavior.entries.size)
        assertEquals(1, listOf(WatchLogEntity("e1", "content://v/1", "Dark", "Dark · S01E01", showName = "Dark", season = 1, episode = 1, isSeries = true)).size)
    }
}
