package com.pranavplayer.app

import android.net.TestUri
import com.pranavplayer.app.core.backup.BackupMediaRemapper
import com.pranavplayer.app.core.backup.BackupRemapOutcome
import com.pranavplayer.app.core.backup.BackupWatchLogItem
import com.pranavplayer.app.core.backup.DeviceMediaCandidate
import com.pranavplayer.app.core.backup.PranavBackupPayload
import com.pranavplayer.app.core.backup.PranavBackupSerializer
import com.pranavplayer.app.core.database.VideoPlaybackStateEntity
import com.pranavplayer.app.core.database.WatchLogEntity
import com.pranavplayer.app.core.datastore.AccentPreset
import com.pranavplayer.app.core.datastore.AspectRatioMode
import com.pranavplayer.app.core.datastore.DecoderMode
import com.pranavplayer.app.core.datastore.UserPreferences
import com.pranavplayer.app.core.datastore.FftVisualizerMode
import com.pranavplayer.app.core.datastore.LaunchOrientationMode
import com.pranavplayer.app.core.datastore.MusicQueueCheckpoint
import com.pranavplayer.app.core.datastore.PersistedQueueItem
import com.pranavplayer.app.core.datastore.ReplayGainMode
import com.pranavplayer.app.core.datastore.ResumeBehavior
import com.pranavplayer.app.core.datastore.SeriesLanguagePref
import com.pranavplayer.app.core.datastore.SortDirection
import com.pranavplayer.app.core.datastore.SortSpec
import com.pranavplayer.app.core.datastore.VideoFilter
import com.pranavplayer.app.core.datastore.VideoSortField
import com.pranavplayer.app.core.datastore.VisualEffectsMode
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pranavplayer.app.core.datastore.ThemeMode
import com.pranavplayer.app.core.ui.motion.PranavMotion
import com.pranavplayer.app.core.ui.motion.PranavMotionConfig
import com.pranavplayer.app.core.ui.theme.PranavPalette
import com.pranavplayer.app.core.ui.theme.PranavSpace
import com.pranavplayer.app.core.ui.theme.buildPranavTypography
import com.pranavplayer.app.core.datastore.UserPreferencesRepository
import com.pranavplayer.app.core.media.DownloadIntegrityChecker
import com.pranavplayer.app.core.media.DownloadedLibraryHelper
import com.pranavplayer.app.core.media.DownloadedNameCleaner
import com.pranavplayer.app.core.media.FormatUtils
import com.pranavplayer.app.core.media.MediaStoreRepository
import com.pranavplayer.app.core.media.MkvClusterScanner
import com.pranavplayer.app.core.media.CrossfadeMath
import com.pranavplayer.app.core.media.InMemoryMasterKeyProvider
import com.pranavplayer.app.core.media.MusicTrack
import com.pranavplayer.app.core.media.ReplayGainEngine
import com.pranavplayer.app.core.media.SafFolderScanner
import com.pranavplayer.app.core.media.SmartPlaylistEngine
import com.pranavplayer.app.core.media.SmartPlaylistKind
import com.pranavplayer.app.core.media.StorageVolumeBrowser
import com.pranavplayer.app.core.media.SmartDecoderRouter
import com.pranavplayer.app.core.media.VaultCryptoEngine
import com.pranavplayer.app.core.media.VideoItem
import com.pranavplayer.app.feature.settings.OpenSourceLicencesCatalog
import java.io.ByteArrayInputStream
import java.io.File
import java.io.RandomAccessFile
import kotlin.io.path.createTempDirectory
import com.pranavplayer.app.feature.library.LibrarySorter
import com.pranavplayer.app.feature.library.MediaStorePruner
import com.pranavplayer.app.feature.library.VideoSubTab
import com.pranavplayer.app.feature.music.Id3UsltParser
import com.pranavplayer.app.feature.music.MusicSubTab
import com.pranavplayer.app.feature.music.letterBubbleFor
import com.pranavplayer.app.feature.player.PlaybackErrorMapper
import com.pranavplayer.app.feature.player.PlayerMoreGroup
import com.pranavplayer.app.ExternalMediaIntentHelper
import com.pranavplayer.app.core.media.ThumbnailBrightnessAnalyzer
import com.pranavplayer.app.core.media.VaultSpaceChecker
import com.pranavplayer.app.feature.player.BrightnessNormalizer
import com.pranavplayer.app.feature.player.SkipIntroResolver
import com.pranavplayer.app.feature.player.SubtitleCueLookup
import com.pranavplayer.app.feature.player.SubtitleFileMatcher
import com.pranavplayer.core.nativebridge.SubtitleCue
import com.pranavplayer.app.feature.player.SubtitleGestureMath
import com.pranavplayer.app.feature.player.VideoFormatPolicy
import com.pranavplayer.core.nativebridge.DspSettings
import com.pranavplayer.core.nativebridge.EqPreset
import com.pranavplayer.app.feature.player.KidsLockCorner
import com.pranavplayer.app.feature.player.KidsLockProgress
import com.pranavplayer.app.feature.player.PanOffset2D
import com.pranavplayer.app.feature.player.SubtitleSyncMath
import com.pranavplayer.app.feature.settings.SettingsGroup
import com.pranavplayer.app.feature.settings.SettingsSearchFilter
import com.pranavplayer.app.navigation.MainDestination
import com.pranavplayer.app.feature.player.PlayerLaunchOrientation
import com.pranavplayer.app.feature.player.PlayerSeekMath
import com.pranavplayer.app.feature.player.VideoEndAction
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

        // PranavBackupPayload includes AutoTune fields and still imports legacy backups with videoPlaybackEngine
        val payload = PranavBackupPayload(
            autotuneStrengthPercent = 65,
            autotuneKey = "A",
            autotuneScale = "MAJOR",
            autotuneRetuneSpeedPercent = 70,
        )
        val encoded = PranavBackupSerializer.encode(payload)
        val decoded = PranavBackupSerializer.decodeValidated(encoded).getOrThrow()
        assertEquals(65, decoded.autotuneStrengthPercent)
        assertEquals("A", decoded.autotuneKey)

        val legacyWithRemovedEngineField = """{"schemaVersion":3,"appVersion":"9.0.0","bluetoothAudioDelayMs":-150,"videoPlaybackEngine":"VLC_NATIVE","autotuneStrengthPercent":40}"""
        val decodedLegacyEngine = PranavBackupSerializer.decodeValidated(legacyWithRemovedEngineField).getOrThrow()
        assertEquals(-150L, decodedLegacyEngine.bluetoothAudioDelayMs)
        assertEquals(40, decodedLegacyEngine.autotuneStrengthPercent)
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
    fun v91Phase1SingleEngineFormatPolicyDecoderRouterAndErrorMapperWork() {
        // AVI, TS, M2TS, VOB, MPG, MPEG, FLV route cleanly to Media3 + NextLib (not unsupported)
        listOf("movie.avi", "clip.ts", "bd.m2ts", "dvd.vob", "old.mpg", "old.mpeg", "web.flv").forEach { name ->
            assertTrue("$name should be allowed on Media3", !VideoFormatPolicy.isUnsupportedFormat(name))
            assertTrue("$name should be recognized as legacy Media3 container", VideoFormatPolicy.isLegacyMedia3Container(name))
            assertEquals(
                DecoderMode.HW_PLUS,
                SmartDecoderRouter.resolveDecoderMode(DecoderMode.AUTO, 1920, 1080, "H.264", "AAC", 8, rawFileName = name),
            )
        }

        // WMV, ASF, RMVB, RM are flagged clearly as unsupported on Media3 (by extension or MIME type)
        listOf("clip.wmv", "stream.asf", "archive.rmvb", "old.rm").forEach { name ->
            assertTrue("$name should be unsupported", VideoFormatPolicy.isUnsupportedFormat(name))
            assertTrue(VideoFormatPolicy.unsupportedFormatReason(name).contains("Open in another app"))
        }
        assertTrue(VideoFormatPolicy.isUnsupportedFormat("noext", "video/x-ms-wmv"))
        assertTrue(VideoFormatPolicy.isUnsupportedFormat("noext", "video/x-ms-asf"))
        assertTrue(VideoFormatPolicy.isUnsupportedFormat("noext", "application/vnd.rn-realmedia-vbr"))

        // SmartDecoderRouter resolves AUTO properly for codecs & respects explicit overrides
        assertEquals(DecoderMode.HW, SmartDecoderRouter.resolveDecoderMode(DecoderMode.AUTO, 1920, 1080, "HEVC", "AAC", 8, "Movie.mkv"))
        assertEquals(DecoderMode.SW, SmartDecoderRouter.resolveDecoderMode(DecoderMode.AUTO, 1920, 1080, "AV1", "AAC", 8, "Movie.mkv"))
        assertEquals(DecoderMode.HW_PLUS, SmartDecoderRouter.resolveDecoderMode(DecoderMode.AUTO, 1920, 1080, "HEVC", "DTS", 10, "Movie.mkv"))
        assertEquals(DecoderMode.HW_PLUS, SmartDecoderRouter.resolveDecoderMode(DecoderMode.AUTO, 1920, 1080, null, null, null, "Download.mkv"))
        assertEquals(DecoderMode.HW, SmartDecoderRouter.resolveDecoderMode(DecoderMode.HW, 1920, 1080, "AV1", "DTS", 10, "Movie.avi"))
        assertEquals(DecoderMode.SW, SmartDecoderRouter.resolveDecoderMode(DecoderMode.SW, 1920, 1080, "HEVC", "AAC", 8, "Movie.mp4"))

        // PlaybackErrorMapper builds clear error states for unsupported containers & decoder failures
        val unsupported = PlaybackErrorMapper.forUnsupportedFormat("Legacy.wmv", "video/x-ms-wmv", "WMV3", "WMA")
        assertTrue(unsupported.isUnsupportedFormat)
        assertTrue(!unsupported.canTrySwDecoder)
        assertTrue(unsupported.codecSummary.contains("WMV"))

        val hwFail = PlaybackErrorMapper.forPlaybackException(4003, "ERROR_CODE_DECODING_FAILED", null, "Film.mkv", "HEVC", "AC3", DecoderMode.HW_PLUS)
        assertTrue(!hwFail.isUnsupportedFormat)
        assertTrue(hwFail.canTrySwDecoder)
        assertEquals("Decoder Failed", hwFail.title)

        val swFail = PlaybackErrorMapper.forPlaybackException(4003, "ERROR_CODE_DECODING_FAILED", null, "Film.mkv", "HEVC", "AC3", DecoderMode.SW)
        assertTrue(!swFail.canTrySwDecoder)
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
    fun visualEffectsMotionConfigRespectsThermalBatteryPauseAndReducedMotion() {
        val ultra = PranavMotionConfig(VisualEffectsMode.ULTRA_3D, gyroParallaxEnabled = true, systemReducedMotion = false, thermalThrottled = false, batterySaverActive = false, isWindowResumed = true)
        assertTrue(ultra.shadersEnabled && ultra.threeDEnabled && !ultra.gyroActive)

        val paused = ultra.copy(isWindowResumed = false)
        assertTrue(!paused.shadersEnabled)

        val batterySaver = ultra.copy(batterySaverActive = true)
        assertEquals(VisualEffectsMode.MINIMAL, batterySaver.effectiveMode)
        assertTrue(!batterySaver.shadersEnabled && !batterySaver.threeDEnabled)

        val warm = ultra.copy(thermalThrottled = true)
        assertEquals(VisualEffectsMode.MINIMAL, warm.effectiveMode)
        assertTrue(!warm.shadersEnabled && !warm.threeDEnabled && !warm.gyroActive)

        val reduced = ultra.copy(systemReducedMotion = true)
        assertEquals(VisualEffectsMode.MINIMAL, reduced.effectiveMode)
        assertTrue(reduced.isMinimal && reduced.isReduced && !reduced.threeDEnabled && !reduced.shadersEnabled)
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
        assertEquals(7, AccentPreset.entries.size); assertEquals(4, ThemeMode.entries.size); assertEquals(4, FftVisualizerMode.entries.size); assertEquals(3, ResumeBehavior.entries.size)
        assertEquals(1, listOf(WatchLogEntity("e1", "content://v/1", "Dark", "Dark · S01E01", showName = "Dark", season = 1, episode = 1, isSeries = true)).size)
    }

    @Test
    fun phase1UsltBinaryFrameParserHandlesLatin1Utf16Utf8AndMalformed() {
        // Encoding 0 (ISO-8859-1): [0, 'e','n','g', 'd','e','s','c', 0, lyrics...]
        val latin1 = byteArrayOf(0, 'e'.code.toByte(), 'n'.code.toByte(), 'g'.code.toByte()) +
            "desc".toByteArray(Charsets.ISO_8859_1) + byteArrayOf(0) +
            "Hello Café".toByteArray(Charsets.ISO_8859_1)
        assertEquals("Hello Café", Id3UsltParser.parseUsltFrame(latin1))

        // Encoding 3 (UTF-8) with empty description + Devanagari lyrics
        val utf8 = byteArrayOf(3, 'm'.code.toByte(), 'a'.code.toByte(), 'r'.code.toByte(), 0) +
            "मराठी गाणं\nLine 2".toByteArray(Charsets.UTF_8)
        assertEquals("मराठी गाणं\nLine 2", Id3UsltParser.parseUsltFrame(utf8))

        // Encoding 1 (UTF-16 with BOM)
        val utf16Desc = byteArrayOf(0xFF.toByte(), 0xFE.toByte(), 'd'.code.toByte(), 0, 0, 0)
        val utf16Body = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "Song".toByteArray(Charsets.UTF_16LE)
        val utf16 = byteArrayOf(1, 'e'.code.toByte(), 'n'.code.toByte(), 'g'.code.toByte()) + utf16Desc + utf16Body
        assertEquals("Song", Id3UsltParser.parseUsltFrame(utf16))

        // Encoding 2 (UTF-16BE) with empty description
        val utf16Be = byteArrayOf(2, 'e'.code.toByte(), 'n'.code.toByte(), 'g'.code.toByte(), 0, 0) +
            "Chorus".toByteArray(Charsets.UTF_16BE)
        assertEquals("Chorus", Id3UsltParser.parseUsltFrame(utf16Be))

        // Truncated / malformed frames return null safely
        assertNull(Id3UsltParser.parseUsltFrame(byteArrayOf()))
        assertNull(Id3UsltParser.parseUsltFrame(byteArrayOf(3, 'e'.code.toByte(), 'n'.code.toByte(), 'g'.code.toByte())))
        assertNull(Id3UsltParser.parseUsltFrame(byteArrayOf(9, 'e'.code.toByte(), 'n'.code.toByte(), 'g'.code.toByte(), 0, 'x'.code.toByte())))
    }

    @Test
    fun phase1MediaStorePrunerProtectsUnmountedSdAndLegacyLocalRows() {
        val rows = listOf(
            // Present on primary -> keep
            VideoPlaybackStateEntity("k_present", "content://media/external/video/media/1", "a.mp4", folderPath = "Movies", volumeName = "external_primary", durationMs = 10_000L),
            // Deleted on mounted primary -> prune
            VideoPlaybackStateEntity("k_deleted", "content://media/external/video/media/2", "b.mp4", folderPath = "Movies", volumeName = "external_primary", durationMs = 10_000L),
            // On removed SD card (not mounted) -> MUST keep
            VideoPlaybackStateEntity("k_sd", "content://media/external/video/media/3", "c.mp4", folderPath = "SD(1A2B-3C4D)/Movies", volumeName = "1a2b-3c4d", durationMs = 10_000L),
            // Legacy v8 row saved as folderPath="Local" with blank volumeName -> MUST keep until volume is known
            VideoPlaybackStateEntity("k_legacy", "content://media/external/video/media/4", "d.mp4", folderPath = "Local", volumeName = "", durationMs = 10_000L),
            // Non-MediaStore file URI -> never prune
            VideoPlaybackStateEntity("k_file", "file:///storage/emulated/0/e.mp4", "e.mp4", folderPath = "Movies", volumeName = "external_primary", durationMs = 10_000L),
        )
        val toPrune = MediaStorePruner.selectKeysToPrune(
            storedRows = rows,
            presentKeys = setOf("k_present"),
            mountedVolumes = setOf("external_primary"),
        )
        assertEquals(listOf("k_deleted"), toPrune)
    }

    @Test
    fun phase1RepeatFolderPlaysNextAndWrapsToFirstEvenWithAutoPlayOff() {
        // Mode 2 with next video and autoPlayNext=false -> PLAY_NEXT_NOW
        assertEquals(
            VideoEndAction.PLAY_NEXT_NOW,
            PlayerSeekMath.resolveEndAction(repeatMode = 2, hasNextVideo = true, canPlayNext = true, canPlayFirstInFolder = true, autoPlayNext = false, autoPlayDismissed = true),
        )
        // Mode 2 at last video of folder -> wraps to PLAY_FIRST_IN_FOLDER even with autoPlayNext=false
        assertEquals(
            VideoEndAction.PLAY_FIRST_IN_FOLDER,
            PlayerSeekMath.resolveEndAction(repeatMode = 2, hasNextVideo = false, canPlayNext = false, canPlayFirstInFolder = true, autoPlayNext = false, autoPlayDismissed = true),
        )
        // Mode 1 -> REPLAY_CURRENT
        assertEquals(
            VideoEndAction.REPLAY_CURRENT,
            PlayerSeekMath.resolveEndAction(repeatMode = 1, hasNextVideo = true, canPlayNext = true, canPlayFirstInFolder = true, autoPlayNext = true, autoPlayDismissed = false),
        )
        // Mode 0 with autoPlayNext=false -> NONE
        assertEquals(
            VideoEndAction.NONE,
            PlayerSeekMath.resolveEndAction(repeatMode = 0, hasNextVideo = true, canPlayNext = true, canPlayFirstInFolder = true, autoPlayNext = false, autoPlayDismissed = false),
        )
    }

    @Test
    fun phase1ExperimentalSwitchGatesHeavy3D() {
        val expOff = PranavMotionConfig(
            mode = VisualEffectsMode.ULTRA_3D,
            gyroParallaxEnabled = true,
            systemReducedMotion = false,
            thermalThrottled = false,
            experimentalFeaturesEnabled = false,
        )
        assertEquals(VisualEffectsMode.BALANCED, expOff.effectiveMode)
        assertTrue(!expOff.shadersEnabled && !expOff.gyroActive)
    }

    @Test
    fun phase1CrossDeviceBackupRemapperRemapsByMetadataAndSkipsUncertainMatches() {
        val deviceFiles = listOf(
            DeviceMediaCandidate("content://media/external/video/media/901", "content://media/external/video/media/901", "Interstellar.mkv", 4_200_000_000L, 10_140_000L, "Movies/SciFi"),
            DeviceMediaCandidate("content://media/external/video/media/902", "content://media/external/video/media/902", "Clip.mp4", 50_000_000L, 60_000L, "Camera"),
            DeviceMediaCandidate("content://media/external/video/media/903", "content://media/external/video/media/903", "Clip.mp4", 50_000_000L, 60_000L, "Downloads"),
        )

        // Remaps to new MediaStore ID 901 by metadata even though old ID was 12
        val remapped = BackupMediaRemapper.findMatch(
            backupMediaKey = "content://media/external/video/media/12",
            displayName = "Interstellar.mkv",
            sizeBytes = 4_200_000_000L,
            durationMs = 10_140_000L,
            relativePath = "Movies/SciFi",
            candidates = deviceFiles,
        )
        assertTrue(remapped is BackupRemapOutcome.Matched)
        assertEquals("content://media/external/video/media/901", (remapped as BackupRemapOutcome.Matched).candidate.mediaKey)

        // Ambiguous duplicate without matching relativePath -> skipped as Ambiguous
        val amb = BackupMediaRemapper.findMatch(
            backupMediaKey = "content://media/external/video/media/55",
            displayName = "Clip.mp4",
            sizeBytes = 50_000_000L,
            durationMs = 60_000L,
            relativePath = "OtherFolder",
            candidates = deviceFiles,
        )
        assertTrue(amb is BackupRemapOutcome.Ambiguous)

        // Same duplicate WITH relativePath="Downloads" -> uniquely resolves to 903
        val resolvedDup = BackupMediaRemapper.findMatch(
            backupMediaKey = "content://media/external/video/media/55",
            displayName = "Clip.mp4",
            sizeBytes = 50_000_000L,
            durationMs = 60_000L,
            relativePath = "Downloads",
            candidates = deviceFiles,
        )
        assertTrue(resolvedDup is BackupRemapOutcome.Matched)
        assertEquals("content://media/external/video/media/903", (resolvedDup as BackupRemapOutcome.Matched).candidate.mediaKey)

        // Missing file -> Unmatched
        val missing = BackupMediaRemapper.findMatch(
            backupMediaKey = "content://media/external/video/media/77",
            displayName = "DoesNotExist.mkv",
            sizeBytes = 1_000_000L,
            durationMs = 12_000L,
            relativePath = "Movies",
            candidates = deviceFiles,
        )
        assertTrue(missing is BackupRemapOutcome.Unmatched)

        // Old schemaVersion=1 / schemaVersion=2 backups still decode cleanly
        val legacyJson = """{"schemaVersion":2,"appVersion":"8.0.0","bluetoothAudioDelayMs":-120,"watchLog":[{"mediaKey":"k1","uri":"u1","cleanTitle":"Dune","displayTitle":"Dune (2021)"}]}"""
        val decodedLegacy = PranavBackupSerializer.decodeValidated(legacyJson).getOrThrow()
        assertEquals(2, decodedLegacy.schemaVersion)
        assertEquals(-120L, decodedLegacy.bluetoothAudioDelayMs)
    }

    @Test
    fun phase2VaultCryptoEncryptsPerFileSeeksArbitraryOffsetsAndMigratesLegacySafely() {
        val keyProvider = InMemoryMasterKeyProvider()
        val tempDir = createTempDirectory("pranav_vault_test").toFile()
        try {
            // 1. Encrypt 100 KB synthetic media payload and verify ciphertext differs from plaintext
            val plain = ByteArray(100_003) { i -> ((i * 31 + 7) and 0xFF).toByte() }
            val encFile = File(tempDir, "sample.pvault")
            val writtenLen = VaultCryptoEngine.encryptStreamToFile(ByteArrayInputStream(plain), encFile, keyProvider)
            assertEquals(plain.size.toLong(), writtenLen)
            assertTrue(VaultCryptoEngine.isEncryptedFile(encFile))
            assertEquals(plain.size.toLong(), VaultCryptoEngine.decryptedLength(encFile))
            assertTrue(!encFile.readBytes().copyOfRange(87, 87 + 64).contentEquals(plain.copyOfRange(0, 64)))

            // 2. Full streaming decryption round-trip matches byte-for-byte
            val fullDecrypted = VaultCryptoEngine.openDecryptedInputStream(encFile, keyProvider).use { it.readBytes() }
            assertTrue(plain.contentEquals(fullDecrypted))

            // 3. Random-access seek across non-16-byte-aligned offsets (Media3 seek simulation)
            RandomAccessFile(encFile, "r").use { raf ->
                val header = VaultCryptoEngine.readHeader(raf)!!
                val rawKey = keyProvider.unwrapKey(header.gcmIv, header.wrappedKey)
                val testOffsets = listOf(0L, 1L, 15L, 16L, 17L, 4099L, 65537L, 99_900L)
                for (offset in testOffsets) {
                    val sliceLen = minOf(517, plain.size - offset.toInt())
                    raf.seek(header.payloadOffset + offset)
                    val cipherChunk = ByteArray(sliceLen)
                    raf.readFully(cipherChunk)
                    val cipher = VaultCryptoEngine.createCtrCipherAtOffset(rawKey, header.baseCtrIv, offset)
                    val decChunk = cipher.update(cipherChunk)
                    val expected = plain.copyOfRange(offset.toInt(), offset.toInt() + sliceLen)
                    assertTrue("Seek mismatch at offset $offset", expected.contentEquals(decChunk))
                }
            }

            // 4. Legacy v8 plaintext migration encrypts in place and preserves exact content
            val legacyFile = File(tempDir, "legacy_v8.mp4")
            legacyFile.writeBytes(plain)
            assertTrue(!VaultCryptoEngine.isEncryptedFile(legacyFile))
            assertTrue(VaultCryptoEngine.migrateLegacyFileIfNeeded(legacyFile, keyProvider))
            assertTrue(VaultCryptoEngine.isEncryptedFile(legacyFile))
            // Second call is an idempotent no-op
            assertTrue(!VaultCryptoEngine.migrateLegacyFileIfNeeded(legacyFile, keyProvider))
            val migratedPlain = VaultCryptoEngine.openDecryptedInputStream(legacyFile, keyProvider).use { it.readBytes() }
            assertTrue(plain.contentEquals(migratedPlain))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun phase2SafScannerAndOpenSourceLicencesCatalogAreValid() {
        assertTrue(SafFolderScanner.isSubtitleFilename("Movie.2024.en.SRT"))
        assertTrue(SafFolderScanner.isSubtitleFilename("Episode.ass"))
        assertTrue(!SafFolderScanner.isSubtitleFilename("Movie.mkv"))
        assertTrue(SafFolderScanner.matchesStemForLyrics("Starlight", "Starlight.lrc"))
        assertTrue(SafFolderScanner.matchesStemForLyrics("Starlight", "starlight.en.LRC"))
        assertTrue(!SafFolderScanner.matchesStemForLyrics("Starlight", "OtherSong.lrc"))

        val nextLib = OpenSourceLicencesCatalog.entries.firstOrNull { it.id == "nextlib" }
        assertTrue(nextLib != null && nextLib.licenceName.contains("GPL v3", ignoreCase = true))
        assertTrue(OpenSourceLicencesCatalog.entries.none { it.id.contains("vlc", ignoreCase = true) })
    }

    @Test
    fun phase3DesignSystemTokensMotionAndTypographyMatchSpec() {
        // Private Cinema Palette hex values
        assertEquals(0xFF0B0E14.toInt(), PranavPalette.CinemaBackground.value.shr(32).toInt())
        assertEquals(0xFF141A24.toInt(), PranavPalette.CinemaSurface.value.shr(32).toInt())
        assertEquals(0xFF1D2533.toInt(), PranavPalette.CinemaRaised.value.shr(32).toInt())
        assertEquals(0xFFF2F4F8.toInt(), PranavPalette.CinemaText.value.shr(32).toInt())
        assertEquals(0xFF9BA5B7.toInt(), PranavPalette.CinemaMuted.value.shr(32).toInt())
        assertEquals(0xFFFFB547.toInt(), PranavPalette.CinemaAmber.value.shr(32).toInt())
        assertEquals(0xFF000000.toInt(), PranavPalette.VideoPureBlack.value.shr(32).toInt())

        // Default accent & Light/AMOLED/Material You theme options
        assertEquals(AccentPreset.AURORA_EMBER, UserPreferences().accentPreset)
        assertEquals(0xFF07080C.toInt(), PranavPalette.MidnightBackground.value.shr(32).toInt())
        assertTrue(ThemeMode.LIGHT in ThemeMode.entries && ThemeMode.AMOLED_BLACK in ThemeMode.entries && ThemeMode.DYNAMIC_DARK in ThemeMode.entries)

        // 8 dp grid & 48 dp touch target
        assertEquals(8.dp, PranavSpace.Unit)
        assertEquals(48.dp, PranavSpace.MinTouchTarget)

        // Type scale: 28, 20, 16, 14, 12 sp with tabular digits
        val typo = buildPranavTypography(FontFamily.SansSerif, FontFamily.Default)
        assertEquals(FontFamily.Default, typo.titleLarge.fontFamily)
        assertEquals(FontFamily.SansSerif, typo.bodyMedium.fontFamily)
        assertEquals(28.sp, typo.displaySmall.fontSize)
        assertEquals(20.sp, typo.titleLarge.fontSize)
        assertEquals(16.sp, typo.titleMedium.fontSize)
        assertEquals(14.sp, typo.bodyMedium.fontSize)
        assertEquals(12.sp, typo.bodySmall.fontSize)
        assertEquals("tnum", typo.labelMedium.fontFeatureSettings)

        // Phase 4 Motion tokens (all within 150-350 ms)
        assertTrue(PranavMotion.VIDEO_OPEN_MS in 150..350)
        assertTrue(PranavMotion.PLAY_PAUSE_MORPH_MS in 150..350)
        assertTrue(PranavMotion.TRACK_CHANGE_MS in 150..350)
        assertTrue(PranavMotion.FLIP_CARD_MS in 150..350)
        assertEquals(0.97f, PranavMotion.CARD_PRESS_SCALE, 0.0001f)
        // Phase 4 Player More menu groups: Picture, Sound, Playback, Tools
        assertEquals(listOf("Picture", "Sound", "Playback", "Tools"), PlayerMoreGroup.entries.map { it.title })
    }

    @Test
    fun phase4NavigationEngineFallbackGesturesMusicTabsAndSettingsSearchWork() {
        // 4 bottom destinations: Videos, Music, Playlists, More
        assertEquals(listOf("Videos", "Music", "Playlists", "More"), MainDestination.entries.map { it.label })
        // 4 video sub-tabs tailored for local folders, TV shows, downloaded movies & all videos
        assertEquals(listOf("Folders", "Shows", "Downloads", "All"), VideoSubTab.entries.map { it.label })
        // 4 music sub-tabs in spec order: Songs, Albums, Artists, Folders
        assertEquals(listOf("Songs", "Albums", "Artists", "Folders"), MusicSubTab.entries.map { it.label })
        assertEquals("A", letterBubbleFor("aurora"))
        assertEquals("#", letterBubbleFor("1917"))

        // Per-gesture toggles all default ON; one-time guide defaults false
        val p = UserPreferences()
        assertTrue(p.gestureBrightnessEnabled && p.gestureVolumeEnabled && p.gestureSeekEnabled)
        assertTrue(p.gestureDoubleTapEnabled && p.gestureHold2xEnabled && p.gesturePinchZoomEnabled)
        assertTrue(!p.playerGestureGuideShown)

        // 6 Settings groups & search matching
        assertEquals(listOf("Appearance", "Playback", "Subtitles", "Audio", "Privacy", "Advanced"), SettingsGroup.entries.map { it.title })
        assertEquals(listOf(SettingsGroup.ADVANCED), SettingsSearchFilter.matchingGroups("hyperos"))
        assertEquals(listOf(SettingsGroup.ADVANCED), SettingsSearchFilter.matchingGroups("diagnostics"))
        assertEquals(listOf(SettingsGroup.PLAYBACK), SettingsSearchFilter.matchingGroups("pinch"))
        assertEquals(SettingsGroup.entries, SettingsSearchFilter.matchingGroups(""))
    }

    @Test
    fun phase5NewFeaturesUnitTestsPass() {
        // 1. SD/USB playable media extension detection
        assertTrue(StorageVolumeBrowser.isPlayableVideo("Movie.4K.HEVC.mkv"))
        assertTrue(StorageVolumeBrowser.isPlayableAudio("Lossless.FLAC"))
        assertTrue(!StorageVolumeBrowser.isPlayableVideo("notes.txt"))

        // 2. Per-series speed, audio, subtitle & aspect serialization
        val sPref = SeriesLanguagePref(audioLang = "ja", subtitleLang = "en", playbackSpeed = 1.25f, aspectRatioMode = "FILL_CROP")
        val roundTripped = Json.decodeFromString<SeriesLanguagePref>(Json.encodeToString(sPref))
        assertEquals("ja", roundTripped.audioLang)
        assertEquals("en", roundTripped.subtitleLang)
        assertEquals(1.25f, roundTripped.playbackSpeed)
        assertEquals("FILL_CROP", roundTripped.aspectRatioMode)

        // 3. Tap-a-line subtitle sync offset calculation
        assertEquals(2_500L, SubtitleSyncMath.computeTapSyncDelayMs(currentPlaybackMs = 12_500L, displayedCueStartMs = 10_000L, currentDelayMs = 0L))
        assertEquals(-1_000L, SubtitleSyncMath.computeTapSyncDelayMs(currentPlaybackMs = 9_000L, displayedCueStartMs = 11_000L, currentDelayMs = 1_000L))

        // 4. Two-player equal-power crossfade math
        val start = CrossfadeMath.computeEqualPowerVolumes(0f)
        assertEquals(1f, start.outgoingVolume, 0.001f); assertEquals(0f, start.incomingVolume, 0.001f)
        val mid = CrossfadeMath.computeEqualPowerVolumes(0.5f)
        assertEquals(0.7071f, mid.outgoingVolume, 0.01f); assertEquals(0.7071f, mid.incomingVolume, 0.01f)
        val end = CrossfadeMath.computeEqualPowerVolumes(1f)
        assertEquals(0f, end.outgoingVolume, 0.001f); assertEquals(1f, end.incomingVolume, 0.001f)

        // 5. Smart Playlists: Recently Added, Most Played, Never Played
        val v1 = video(1, "Old Hit").copy(dateAddedSec = 100L, playCount = 7, lastPlayedAt = 5000L)
        val v2 = video(2, "Fresh Unplayed").copy(dateAddedSec = 900L, playCount = 0, lastPlayedAt = 0L)
        val v3 = video(3, "Mid").copy(dateAddedSec = 500L, playCount = 2, lastPlayedAt = 3000L)
        assertEquals("Fresh Unplayed", SmartPlaylistEngine.videosFor(SmartPlaylistKind.RECENTLY_ADDED, listOf(v1, v2, v3)).first().cleanTitle)
        assertEquals("Old Hit", SmartPlaylistEngine.videosFor(SmartPlaylistKind.MOST_PLAYED, listOf(v1, v2, v3)).first().cleanTitle)
        assertEquals(listOf("Fresh Unplayed"), SmartPlaylistEngine.videosFor(SmartPlaylistKind.NEVER_PLAYED, listOf(v1, v2, v3)).map { it.cleanTitle })

        val t1 = MusicTrack(1, "m1", TestUri.of("content://a/1"), "Hit Song", "A", "Alb", 1, TestUri.empty(), 1, "hit.flac", "Music", "Music", durationMs = 200_000L, sizeBytes = 10_000L, dateAddedSec = 100L, playCount = 12, lastPlayedAt = 9000L)
        val t2 = MusicTrack(2, "m2", TestUri.of("content://a/2"), "New Song", "B", "Alb", 2, TestUri.empty(), 2, "new.mp3", "Music", "Music", durationMs = 180_000L, sizeBytes = 5_000L, dateAddedSec = 800L, playCount = 0, lastPlayedAt = 0L)
        assertEquals("New Song", SmartPlaylistEngine.tracksFor(SmartPlaylistKind.RECENTLY_ADDED, listOf(t1, t2)).first().title)
        assertEquals("Hit Song", SmartPlaylistEngine.tracksFor(SmartPlaylistKind.MOST_PLAYED, listOf(t1, t2)).first().title)
        assertEquals(listOf("New Song"), SmartPlaylistEngine.tracksFor(SmartPlaylistKind.NEVER_PLAYED, listOf(t1, t2)).map { it.title })

        // 7. ReplayGain parsing & peak-safe volume levelling
        val rg = ReplayGainEngine.parseTagMap(
            mapOf(
                "REPLAYGAIN_TRACK_GAIN" to "-6.02 dB",
                "REPLAYGAIN_TRACK_PEAK" to "0.95",
                "REPLAYGAIN_ALBUM_GAIN" to "+3.0 dB",
                "REPLAYGAIN_ALBUM_PEAK" to "0.98",
            )
        )
        assertEquals(0.5f, ReplayGainEngine.computeLinearVolume(rg, ReplayGainMode.TRACK, 0f), 0.02f)
        // Positive album gain (+3 dB -> ~1.41x) with 0.98 peak must clamp cleanly <= 1.0f
        assertEquals(1.0f, ReplayGainEngine.computeLinearVolume(rg, ReplayGainMode.ALBUM, 0f), 0.01f)
        assertEquals(1.0f, ReplayGainEngine.computeLinearVolume(rg, ReplayGainMode.OFF, 0f), 0.001f)

        // 9. Kids Lock 4-corner clockwise state machine
        var lock = KidsLockProgress()
        lock = lock.onCornerTap(KidsLockCorner.TOP_LEFT, 1000L)
        assertEquals(1, lock.nextExpectedIndex); assertTrue(!lock.unlocked)
        lock = lock.onCornerTap(KidsLockCorner.TOP_RIGHT, 1500L)
        assertEquals(2, lock.nextExpectedIndex)
        lock = lock.onCornerTap(KidsLockCorner.BOTTOM_RIGHT, 2000L)
        assertEquals(3, lock.nextExpectedIndex)
        lock = lock.onCornerTap(KidsLockCorner.BOTTOM_LEFT, 2500L)
        assertTrue(lock.unlocked)

        // Wrong order resets cleanly
        var wrong = KidsLockProgress().onCornerTap(KidsLockCorner.TOP_LEFT, 1000L).onCornerTap(KidsLockCorner.BOTTOM_LEFT, 1200L)
        assertEquals(0, wrong.nextExpectedIndex); assertTrue(!wrong.unlocked)
    }

    @Test
    fun v91Phase3DownloadedMoviesFeaturesUnitTestsPass() {
        // 1. Clean names: strip website names, quality & release tags, show Title (Year)
        val c1 = DownloadedNameCleaner.clean("www.1TamilMV.fit - Dune Part Two (2024) 1080p WEB-DL x265 10bit DDP5.1 ESub.mkv")
        assertEquals("Dune Part Two", c1.title)
        assertEquals(2024, c1.year)
        assertEquals("Dune Part Two (2024)", c1.displayTitle)

        val c2 = DownloadedNameCleaner.clean("[Vegamovies.nl] Oppenheimer.2023.720p.BluRay.Dual.Audio.Hindi.ORG-MoviesMod.mkv")
        assertEquals("Oppenheimer", c2.title)
        assertEquals("Oppenheimer (2023)", c2.displayTitle)

        val c3 = DownloadedNameCleaner.clean("@HDHub4u_Interstellar_2014_2160p_HDR10_HEVC.mkv")
        assertEquals("Interstellar (2014)", c3.displayTitle)

        // Editable customTitle overrides cleaned title when set
        val movieWithCustom = video(10, "Interstellar (2014)", folder = "Download").copy(customTitle = "Interstellar IMAX")
        assertEquals("Interstellar IMAX", movieWithCustom.effectiveTitle(cleanTitleMode = true))
        assertEquals("Interstellar IMAX", movieWithCustom.effectiveTitle(cleanTitleMode = false))

        // 2. Unfinished / damaged download detection ("This download looks incomplete")
        assertTrue(DownloadIntegrityChecker.looksIncompleteBeforePlayback("Dune.2024.mkv.crdownload", 45_000_000L))
        assertTrue(DownloadIntegrityChecker.looksIncompleteBeforePlayback("Movie.mp4.part", 10_000_000L))
        assertTrue(DownloadIntegrityChecker.looksIncompleteBeforePlayback("Truncated.mkv", 32_000L))
        assertTrue(!DownloadIntegrityChecker.looksIncompleteBeforePlayback("Complete.mkv", 1_500_000_000L))

        val incompleteErr = PlaybackErrorMapper.forPlaybackException(
            errorCode = 3001,
            errorCodeName = "ERROR_CODE_PARSING_CONTAINER_MALFORMED",
            errorMessage = "Unexpected EOF",
            rawFileName = "Movie.2024.mkv",
            videoCodec = "HEVC",
            audioCodec = "AAC",
            currentDecoderMode = DecoderMode.HW_PLUS,
            causeClassName = "java.io.EOFException",
            fileSizeBytes = 500_000_000L,
        )
        assertTrue(incompleteErr.isIncompleteDownload)
        assertEquals(DownloadIntegrityChecker.INCOMPLETE_MESSAGE, incompleteErr.title)

        // 3. New Downloads row (newest first from Download) & Storage Cleaner (watched by size + reclaimable sum)
        val dlOld = video(1, "Old Download", folder = "Download").copy(dateAddedSec = 100L, sizeBytes = 2_000_000_000L, isWatched = true)
        val dlNew = video(2, "Fresh Download", folder = "Download").copy(dateAddedSec = 500L, sizeBytes = 1_500_000_000L, isWatched = false)
        val movBig = video(3, "Big Watched Movie", folder = "Movies").copy(dateAddedSec = 300L, sizeBytes = 4_000_000_000L, isWatched = true)
        val all = listOf(dlOld, dlNew, movBig)

        val newDownloads = DownloadedLibraryHelper.selectNewDownloads(all)
        assertEquals(listOf("Fresh Download", "Old Download"), newDownloads.map { it.cleanTitle })

        val watchedBySize = DownloadedLibraryHelper.watchedMoviesBySize(all)
        assertEquals(listOf("Big Watched Movie", "Old Download"), watchedBySize.map { it.cleanTitle })
        assertEquals(
            6_000_000_000L,
            DownloadedLibraryHelper.totalReclaimableBytes(all, setOf(dlOld.mediaKey, movBig.mediaKey)),
        )
        assertTrue(movBig.isInMovies)
        assertTrue(!dlNew.isInMovies)

        // 4. Subtitle pairing flag + backup backward compatibility with customTitle
        val paired = dlNew.copy(externalSubtitleUri = "content://com.android.externalstorage.documents/document/sub.srt")
        assertTrue(paired.hasAttachedSubtitle)
        val legacyJson = """{"schemaVersion":3,"appVersion":"9.0.0","playbackStates":[{"mediaKey":"k1","uri":"u1","displayName":"Dune.mkv","cleanTitle":"Dune","folderPath":"Download","durationMs":1000,"positionMs":500,"lastPlayedAt":10,"isWatched":false,"isFavorite":false,"audioDelayMs":0,"subtitleDelayMs":0,"playbackSpeed":1.0}]}"""
        val decoded = PranavBackupSerializer.decodeValidated(legacyJson).getOrThrow()
        assertEquals(1, decoded.playbackStates.size)
        assertNull(decoded.playbackStates.first().customTitle)
    }

    @Test
    fun v91Phase5UsefulFeaturesUnitTestsPass() {
        // 2. Sleep timer: "End of this video" overrides repeat & auto-next with SLEEP_PAUSE
        assertEquals(
            VideoEndAction.SLEEP_PAUSE,
            PlayerSeekMath.resolveEndAction(
                repeatMode = 1, hasNextVideo = true, canPlayNext = true, canPlayFirstInFolder = true,
                autoPlayNext = true, autoPlayDismissed = false, sleepAtEndOfVideo = true,
            ),
        )

        // 3. Subtitle drag-to-move & pinch-to-resize math
        assertTrue(SubtitleGestureMath.applyVerticalDrag(10f, -100f, 1000f) > 19f)
        assertEquals(SubtitleGestureMath.MIN_BOTTOM_MARGIN_PCT, SubtitleGestureMath.applyVerticalDrag(4f, 500f, 1000f), 0.01f)
        assertEquals(SubtitleGestureMath.MAX_BOTTOM_MARGIN_PCT, SubtitleGestureMath.applyVerticalDrag(60f, -500f, 1000f), 0.01f)
        assertEquals(24f, SubtitleGestureMath.applyPinchResize(20f, 1.2f), 0.01f)
        assertEquals(SubtitleGestureMath.MIN_FONT_SP, SubtitleGestureMath.applyPinchResize(14f, 0.2f), 0.01f)
        assertEquals(SubtitleGestureMath.MAX_FONT_SP, SubtitleGestureMath.applyPinchResize(32f, 3.0f), 0.01f)

        // 4. "Clear voice" preset lifts dialogue mid-band, cuts low rumble, enables Night Mode DRC, zeros bass boost
        val clearVoice = DspSettings(bassBoostDb = 8f, nightMode = false).withPreset(EqPreset.CLEAR_VOICE)
        assertTrue(clearVoice.isClearVoiceActive)
        assertTrue(clearVoice.nightMode)
        assertEquals(0f, clearVoice.bassBoostDb, 0.001f)
        assertTrue(clearVoice.eqBandsDb[5] > 4f && clearVoice.eqBandsDb[0] < 0f)

        // 5. Skip intro per-series remembered timestamp & JSON backward compatibility
        val sp = SeriesLanguagePref(audioLang = "en", introEndMs = 92_000L)
        val decodedSp = Json.decodeFromString<SeriesLanguagePref>(Json.encodeToString(sp))
        assertEquals(92_000L, decodedSp.introEndMs)
        assertTrue(SkipIntroResolver.shouldShowSkipIntroPill(true, false, 15_000L, 2_700_000L, 92_000L))
        assertTrue(!SkipIntroResolver.shouldShowSkipIntroPill(true, false, 95_000L, 2_700_000L, 92_000L))
        assertEquals(92_000L, SkipIntroResolver.computeSkipTargetMs(15_000L, 2_700_000L, 92_000L, 85))
        assertEquals(100_000L, SkipIntroResolver.computeSkipTargetMs(15_000L, 2_700_000L, null, 85))

        // 6. Horizontal seek scales with movie length & uses fine seek when dragging slowly
        val shortClipDelta = PlayerSeekMath.computeAdaptiveHorizontalSeekDeltaMs(
            dxPx = 100f, dtMs = 100L, viewWidthPx = 1000f, durationMs = 10 * 60_000L, sensitivity = 1.0f,
        )
        val longMovieDelta = PlayerSeekMath.computeAdaptiveHorizontalSeekDeltaMs(
            dxPx = 100f, dtMs = 100L, viewWidthPx = 1000f, durationMs = 150 * 60_000L, sensitivity = 1.0f,
        )
        assertTrue("Longer movie should scrub further per same swipe", longMovieDelta > shortClipDelta * 5)

        val slowFineDrag = PlayerSeekMath.computeAdaptiveHorizontalSeekDeltaMs(
            dxPx = 10f, dtMs = 100L, viewWidthPx = 1000f, durationMs = 120 * 60_000L, sensitivity = 1.0f,
        )
        val fastDrag = PlayerSeekMath.computeAdaptiveHorizontalSeekDeltaMs(
            dxPx = 100f, dtMs = 50L, viewWidthPx = 1000f, durationMs = 120 * 60_000L, sensitivity = 1.0f,
        )
        assertTrue("Slow drag should be much finer per pixel than fast drag", (fastDrag / 10) > slowFineDrag * 3)

        // 7. New swipe-down PiP & two-finger tap gestures default ON and can be disabled
        val prefs = UserPreferences()
        assertTrue(prefs.gestureSwipeDownPipEnabled && prefs.gestureTwoFingerTapPlayPauseEnabled)
    }

    @Test
    fun v95Phase2MergedBugFixesUnitTestsPass() {
        // #3: SubtitleFileMatcher matches Movie.srt, Movie.en.srt, and Subs/ in priority order
        val rankedSubs = SubtitleFileMatcher.rankSidecarCandidates(
            videoFileName = "Inception.2010.1080p.mkv",
            candidateFileNames = listOf(
                "/Download/Other.srt",
                "/Download/Subs/Inception.2010.1080p.en.srt",
                "/Download/Inception.2010.1080p.srt",
            ),
        )
        assertEquals(2, rankedSubs.size)
        assertEquals("/Download/Inception.2010.1080p.srt", rankedSubs[0])
        assertEquals("/Download/Subs/Inception.2010.1080p.en.srt", rankedSubs[1])

        // #4: Chrome intent classification for MKV as application/x-matroska & application/octet-stream
        assertEquals(false, ExternalMediaIntentHelper.classifyIncomingMedia("application/x-matroska", "Movie.mkv"))
        assertEquals(false, ExternalMediaIntentHelper.classifyIncomingMedia("application/octet-stream", "Movie.2024.mkv"))
        assertEquals(true, ExternalMediaIntentHelper.classifyIncomingMedia("application/octet-stream", "Song.flac"))
        assertNull(ExternalMediaIntentHelper.classifyIncomingMedia("application/octet-stream", "installer.apk"))

        // #8: Binary-search external subtitle lookup finds overlapping cues accurately
        val cues = SubtitleCueLookup.sortedForLookup(
            listOf(
                SubtitleCue(1, 1_000L, 4_000L, "First line"),
                SubtitleCue(2, 2_500L, 5_000L, "Overlapping speaker"),
                SubtitleCue(3, 8_000L, 10_000L, "Later line"),
            )
        )
        assertEquals("First line", SubtitleCueLookup.activeCueText(cues, 1_500L))
        assertEquals("First line\nOverlapping speaker", SubtitleCueLookup.activeCueText(cues, 3_000L))
        assertNull(SubtitleCueLookup.activeCueText(cues, 6_000L))
        assertEquals("Later line", SubtitleCueLookup.activeCueText(cues, 8_500L))

        // #13: ThumbnailBrightnessAnalyzer detects black frames & picks 15% / 25% / 35% candidate timestamps
        val blackPixels = IntArray(64) { 0xFF020202.toInt() }
        val brightPixels = IntArray(64) { 0xFF8899AA.toInt() }
        assertTrue(ThumbnailBrightnessAnalyzer.isTooDark(blackPixels))
        assertTrue(!ThumbnailBrightnessAnalyzer.isTooDark(brightPixels))
        assertEquals(listOf(15_000_000L, 25_000_000L, 35_000_000L), ThumbnailBrightnessAnalyzer.candidateTimestampsUs(100_000L))

        // #14: BrightnessNormalizer handles Xiaomi 4095 & 16383 ranges without jumping to 1.0
        assertEquals(0.5f, BrightnessNormalizer.normalize(128, 255), 0.02f)
        assertEquals(0.5f, BrightnessNormalizer.normalize(2048, 255), 0.02f)
        assertEquals(0.5f, BrightnessNormalizer.normalize(2048, 4095), 0.02f)
        assertEquals(0.5f, BrightnessNormalizer.normalize(8192, 255), 0.02f)

        // #18: VaultSpaceChecker enforces file size + 50 MB safety headroom
        assertTrue(VaultSpaceChecker.hasEnoughSpace(1_000_000_000L, 1_100_000_000L))
        assertTrue(!VaultSpaceChecker.hasEnoughSpace(1_000_000_000L, 1_010_000_000L))

        // #19: MediaStorePruner relocates moved files by (displayName + sizeBytes + durationMs) before pruning
        val oldRow = VideoPlaybackStateEntity(
            mediaKey = "content://media/external/video/media/10",
            uri = "content://media/external/video/media/10",
            displayName = "Dune.2021.mkv",
            folderPath = "Download",
            volumeName = "external_primary",
            durationMs = 9_300_000L,
            positionMs = 4_200_000L,
            sizeBytes = 3_500_000_000L,
            playCount = 2,
        )
        val movedVideo = video(99, "Dune (2021)", folder = "Movies").copy(
            mediaKey = "content://media/external/video/media/99",
            displayName = "Dune.2021.mkv",
            sizeBytes = 3_500_000_000L,
            durationMs = 9_300_400L,
        )
        val relocs = MediaStorePruner.findMovedFileRelocations(
            missingRows = listOf(oldRow),
            presentVideos = listOf(movedVideo),
            existingStoredKeys = setOf(oldRow.mediaKey),
        )
        assertEquals(1, relocs.size)
        assertEquals(movedVideo.mediaKey, relocs.first().newVideo.mediaKey)
    }

    @Test
    fun externalLaunchIntentIgnoresRecentsHistoryReplay() {
        assertTrue(
            ExternalMediaIntentHelper.shouldConsumeLaunchIntent(
                hasSavedState = false,
                alreadyConsumed = false,
                intentFlags = 0,
            )
        )
        assertTrue(
            !ExternalMediaIntentHelper.shouldConsumeLaunchIntent(
                hasSavedState = false,
                alreadyConsumed = false,
                intentFlags = android.content.Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY,
            )
        )
        assertTrue(
            !ExternalMediaIntentHelper.shouldConsumeLaunchIntent(
                hasSavedState = true,
                alreadyConsumed = false,
                intentFlags = 0,
            )
        )
        assertTrue(
            !ExternalMediaIntentHelper.shouldConsumeLaunchIntent(
                hasSavedState = false,
                alreadyConsumed = true,
                intentFlags = 0,
            )
        )
    }
}
