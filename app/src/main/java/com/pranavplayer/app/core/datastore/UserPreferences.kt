package com.pranavplayer.app.core.datastore

import androidx.compose.runtime.Immutable
import com.pranavplayer.core.nativebridge.AutotuneKey
import com.pranavplayer.core.nativebridge.AutotuneScale
import com.pranavplayer.core.nativebridge.DownmixMode
import com.pranavplayer.core.nativebridge.EqPreset
import kotlinx.serialization.Serializable

enum class VisualEffectsMode(val label: String, val subtitle: String) {
    ULTRA_3D("Ultra 3D & Shaders", "AGSL Liquid Aurora, luminous glass borders, 3D tilt, coverflow & shockwaves"),
    BALANCED("Balanced Glass", "3D touch tilt, frosted glass & expressive springs without continuous shaders"),
    MINIMAL("Battery Saver", "Minimal flat motion with zero shaders or 3D transforms"),
}

enum class AccentPreset(val label: String, val primaryArgb: Long, val secondaryArgb: Long) {
    CINEMA_AMBER("Cinema Amber", 0xFFFFB547, 0xFFFFB547),
    AURORA_EMBER("Aurora Ember", 0xFFFF7A00, 0xFFFF3D71),
    ELECTRIC_CYAN("Electric Cyan", 0xFF00E5FF, 0xFF7C4DFF),
    ROYAL_GOLD("Royal Gold", 0xFFF5B041, 0xFFFF8C42),
    EMERALD_NEON("Emerald Neon", 0xFF10B981, 0xFF06B6D4),
    PURE_PLATINUM("Pure Platinum", 0xFFF2F4F8, 0xFF9BA5B7),
    DYNAMIC("Material You", 0xFFFFB547, 0xFFFFB547),
}

enum class LaunchOrientationMode(val label: String, val description: String) {
    SMART_AUTO("Smart Auto", "Movies & Web Series open in Landscape; normal/short videos open in Portrait"),
    ALWAYS_LANDSCAPE("Always Landscape", "Open every horizontal video in Landscape"),
    ALWAYS_PORTRAIT("Always Portrait", "Always start in Portrait until rotated manually"),
}

enum class FftVisualizerMode(val label: String) {
    OFF("Off"),
    AURORA_BARS("Aurora Bars"),
    ORBITAL_RING("Orbital Ring"),
    LIQUID_WAVE("Liquid Wave"),
}

enum class ThemeMode(val label: String) {
    DEEP_OBSIDIAN("Midnight Glass"),
    AMOLED_BLACK("AMOLED"),
    LIGHT("Light"),
    DYNAMIC_DARK("Material You"),
}

enum class FolderViewMode(val label: String) {
    FLAT("Flat Folders"),
    TREE("Directory Tree"),
}

enum class VideoLayoutMode(val label: String) {
    DETAILED_LIST("Detailed List"),
    GRID("2-Column Grid"),
    COMPACT_LIST("Compact List"),
}

enum class VideoSortField(val label: String) {
    NAME("Name"),
    DATE_ADDED("Date Added"),
    DATE_MODIFIED("Date Modified"),
    SIZE("File Size"),
    DURATION("Duration"),
    RESOLUTION("Resolution"),
    PROGRESS("Watch Progress"),
}

enum class FolderSortField(val label: String) {
    NAME("Name"),
    VIDEO_COUNT("Count"),
    TOTAL_SIZE("Total Size"),
    LATEST_MODIFIED("Latest Modified"),
}

enum class SortDirection(val label: String) {
    ASC("Ascending"),
    DESC("Descending"),
}

enum class VideoFilter(val label: String) {
    ALL("All"),
    UNWATCHED("Unwatched"),
    IN_PROGRESS("In Progress"),
    UHD_HD("4K / HD"),
    HDR("HDR"),
    MOVIES("Movies (>20m)"),
}

enum class DecoderMode(val badge: String, val label: String) {
    AUTO("AUTO", "Smart Auto (HW First)"),
    HW("HW", "Hardware (MediaCodec)"),
    HW_PLUS("HW+", "HW Video + FFmpeg Audio"),
    SW("SW", "Software (FFmpeg / dav1d)"),
}

enum class AspectRatioMode(val label: String) {
    FIT("Fit"),
    FILL_CROP("Fill / Crop"),
    RATIO_16_9("16:9"),
    RATIO_4_3("4:3"),
    STRETCH("Stretch"),
    ORIGINAL("100% Original"),
}

enum class VaultSecretGesture(val label: String, val hint: String) {
    LONG_PRESS_HEADER("Long-press Title (1.5s)", "Press & hold \"Pranav Player\" at the top of Home for 1.5 seconds."),
    TWO_FINGER_PINCH_OUT("Two-finger Pinch-Out", "Spread two fingers apart on the Folders tab."),
    TRIPLE_TAP_HEADER("Triple-tap Header", "Tap the empty header area 3 times quickly."),
}

enum class ResumeBehavior(val label: String) {
    ALWAYS_RESUME("Always Resume"),
    ASK_BEFORE_RESUMING("Ask Before Resuming"),
    START_OVER("Start Over"),
}

enum class ReplayGainMode(val label: String) {
    OFF("Off"),
    TRACK("Track"),
    ALBUM("Album"),
}

@Serializable @Immutable data class SortSpec(val field: VideoSortField = VideoSortField.DATE_ADDED, val direction: SortDirection = SortDirection.DESC)
@Serializable @Immutable data class SeriesLanguagePref(
    val audioLang: String? = null,
    val subtitleLang: String? = null,
    val playbackSpeed: Float? = null,
    val aspectRatioMode: String? = null,
    val introEndMs: Long? = null,
)

@Serializable
@Immutable
data class SubtitleAppearance(
    val fontSizeSp: Float = 19f,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val textColorArgb: Long = 0xFFFFFFFF,
    val outlineColorArgb: Long = 0xFF000000,
    val backgroundAlpha: Float = 0.80f,
    val bottomMarginPercent: Float = 8f,
    val overrideAssStyles: Boolean = false,
)

@Serializable
data class PersistedQueueItem(
    val mediaKey: String, val uri: String, val title: String, val artist: String,
    val album: String, val albumArtUri: String, val durationMs: Long, val isVaultItem: Boolean = false,
)

@Serializable
data class MusicQueueCheckpoint(
    val items: List<PersistedQueueItem> = emptyList(), val currentIndex: Int = 0, val positionMs: Long = 0L,
    val shuffleEnabled: Boolean = false, val repeatMode: Int = 0, val playbackSpeed: Float = 1.0f, val updatedAt: Long = 0L,
)

@Immutable
data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.DEEP_OBSIDIAN,
    val dynamicColor: Boolean = false,
    val accentPreset: AccentPreset = AccentPreset.AURORA_EMBER,
    val visualEffectsMode: VisualEffectsMode = VisualEffectsMode.BALANCED,
    val gyroParallaxEnabled: Boolean = false,
    val fillAroundCutout: Boolean = true,
    val cleanTitleMode: Boolean = true,
    val onboardingCompleted: Boolean = false,
    val thumbnailCacheMaxMb: Int = 200,
    val fftVisualizerMode: FftVisualizerMode = FftVisualizerMode.OFF,
    val lastBackupAt: Long = 0L,
    val monthlyBackupReminder: Boolean = true,
    val experimentalFeaturesEnabled: Boolean = false,

    val folderViewMode: FolderViewMode = FolderViewMode.FLAT,
    val musicFolderViewMode: FolderViewMode = FolderViewMode.FLAT,
    val videoLayoutMode: VideoLayoutMode = VideoLayoutMode.DETAILED_LIST,
    val videoSort: SortSpec = SortSpec(),
    val folderSortField: FolderSortField = FolderSortField.NAME,
    val folderSortDirection: SortDirection = SortDirection.ASC,
    val activeFilter: VideoFilter = VideoFilter.ALL,
    val perFolderSortOverrides: Map<String, SortSpec> = emptyMap(),
    val seriesLanguagePrefs: Map<String, SeriesLanguagePref> = emptyMap(),

    val vaultPinHash: String = "",
    val vaultPinSalt: String = "",
    val vaultFailedAttempts: Int = 0,
    val vaultLockoutUntilMs: Long = 0L,
    val vaultBiometricEnabled: Boolean = true,
    val vaultStealthMode: Boolean = false,
    val vaultSecretGesture: VaultSecretGesture = VaultSecretGesture.LONG_PRESS_HEADER,

    val launchOrientationMode: LaunchOrientationMode = LaunchOrientationMode.SMART_AUTO,
    val movieOrientationThresholdMin: Int = 20,
    val resumeBehavior: ResumeBehavior = ResumeBehavior.ALWAYS_RESUME,
    val smartRewindOnResume: Boolean = true,
    val exactFrameSeek: Boolean = false,
    val skipIntroSeconds: Int = 85,
    val defaultDecoderMode: DecoderMode = DecoderMode.AUTO,
    val defaultAspectRatio: AspectRatioMode = AspectRatioMode.FIT,
    val gestureSensitivity: Float = 1.0f,
    val gestureBrightnessEnabled: Boolean = true,
    val gestureVolumeEnabled: Boolean = true,
    val gestureSeekEnabled: Boolean = true,
    val gestureDoubleTapEnabled: Boolean = true,
    val gestureHold2xEnabled: Boolean = true,
    val gesturePinchZoomEnabled: Boolean = true,
    val gestureSwipeDownPipEnabled: Boolean = true,
    val gestureTwoFingerTapPlayPauseEnabled: Boolean = true,
    val playerGestureGuideShown: Boolean = false,
    val doubleTapSeekSeconds: Int = 10,
    val longPressSpeed: Float = 2.0f,
    val autoEnterPip: Boolean = true,
    val autoPlayNext: Boolean = true,
    val lockHardwareVolumeWhenLocked: Boolean = false,
    val bluetoothAudioDelayMs: Long = -180L,
    val autoApplyBluetoothDelay: Boolean = true,
    val subtitleAppearance: SubtitleAppearance = SubtitleAppearance(),
    val popupWidthDp: Int = 260,

    val eqPreset: EqPreset = EqPreset.FLAT,
    val eqBandsDb: List<Float> = EqPreset.FLAT.bandsDb,
    val bassBoostDb: Float = 0f,
    val nightMode: Boolean = false,
    val downmixMode: DownmixMode = DownmixMode.PASSTHROUGH,
    val autotuneStrengthPercent: Int = 0,
    val autotuneKey: AutotuneKey = AutotuneKey.C,
    val autotuneScale: AutotuneScale = AutotuneScale.CHROMATIC,
    val autotuneRetuneSpeedPercent: Int = 65,

    val junkAudioMinDurationSec: Int = 30,
    val musicCrossfadeSeconds: Int = 0,
    val musicAutoplaySimilar: Boolean = false,
    val replayGainMode: ReplayGainMode = ReplayGainMode.TRACK,
    val replayGainPreAmpDb: Float = 0f,
    val subtitleFolderUris: List<String> = emptyList(),
    val lyricsFolderUris: List<String> = emptyList(),
    val externalStorageFolderUris: List<String> = emptyList(),
) {
    val hasVaultPin: Boolean get() = vaultPinHash.isNotBlank() && vaultPinSalt.isNotBlank()
    fun sortForFolder(folderPath: String): SortSpec = perFolderSortOverrides[folderPath] ?: videoSort
    fun languagePrefForSeries(showName: String?): SeriesLanguagePref? =
        showName?.takeIf { it.isNotBlank() }?.let { seriesLanguagePrefs[it.lowercase()] }
}
