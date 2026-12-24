package com.pranavplayer.app.core.datastore

import androidx.compose.runtime.Immutable
import com.pranavplayer.core.nativebridge.DownmixMode
import com.pranavplayer.core.nativebridge.EqPreset
import kotlinx.serialization.Serializable

enum class MotionIntensity(val label: String, val subtitle: String) {
    ULTRA_3D("Ultra 3D & Shaders", "3D perspective tilt, gyroscope depth, AGSL shaders & tactile glow"),
    SMOOTH_CLASSIC("Smooth Classic", "Expressive springs & shared transitions without 3D/shaders"),
    REDUCED("Reduced Motion", "Minimal animation respecting Android animator scale"),
}

enum class AccentPreset(val label: String, val primaryArgb: Long, val secondaryArgb: Long) {
    CYAN_VIOLET("Pranav Cyan-Violet", 0xFF00E5FF, 0xFF7C4DFF),
    CRIMSON_CINEMA("Crimson Cinema", 0xFFF43F5E, 0xFFFB7185),
    EMERALD_PULSE("Emerald Pulse", 0xFF10B981, 0xFF34D399),
    AMBER_GOLD("Amber Gold", 0xFFF59E0B, 0xFFFBBF24),
    WALLPAPER("Wallpaper Accent", 0xFF38BDF8, 0xFF818CF8),
}

enum class FftVisualizerMode(val label: String) {
    OFF("Off"),
    AURORA_BARS("Aurora Bars"),
    ORBITAL_RING("3D Orbital Ring"),
    LIQUID_WAVE("Liquid Wave"),
}

enum class ThemeMode(val label: String) {
    DEEP_OBSIDIAN("Deep Obsidian"),
    AMOLED_BLACK("AMOLED Black"),
    DYNAMIC_DARK("Dynamic Color"),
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
    MOVIES("Movies (>30m)"),
}

enum class DecoderMode(val badge: String, val label: String) {
    AUTO("AUTO", "Smart Auto (HW/HW+/SW)"),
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

@Serializable
@Immutable
data class SortSpec(
    val field: VideoSortField = VideoSortField.DATE_ADDED,
    val direction: SortDirection = SortDirection.DESC,
)

@Serializable
@Immutable
data class SubtitleAppearance(
    val fontSizeSp: Float = 19f,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val textColorArgb: Long = 0xFFFFFFFF,
    val outlineColorArgb: Long = 0xFF000000,
    val backgroundAlpha: Float = 0.45f,
    val bottomMarginPercent: Float = 8f,
    val overrideAssStyles: Boolean = false,
)

@Serializable
data class PersistedQueueItem(
    val mediaKey: String,
    val uri: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumArtUri: String,
    val durationMs: Long,
    val isVaultItem: Boolean = false,
)

@Serializable
data class MusicQueueCheckpoint(
    val items: List<PersistedQueueItem> = emptyList(),
    val currentIndex: Int = 0,
    val positionMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = 0,
    val playbackSpeed: Float = 1.0f,
    val updatedAt: Long = 0L,
)

@Immutable
data class UserPreferences(
    // Appearance & Display
    val themeMode: ThemeMode = ThemeMode.DEEP_OBSIDIAN,
    val dynamicColor: Boolean = false,
    val fillAroundCutout: Boolean = false,
    val cleanTitleMode: Boolean = true,
    val onboardingCompleted: Boolean = false,
    val cardAmbientGlow: Boolean = true,
    val motionIntensity: MotionIntensity = MotionIntensity.ULTRA_3D,
    val gyroParallaxEnabled: Boolean = true,
    val thumbnailCacheMaxMb: Int = 200,
    val accentPreset: AccentPreset = AccentPreset.CYAN_VIOLET,
    val hudOpacity: Float = 0.85f,
    val cornerRoundnessDp: Int = 18,
    val fftVisualizerMode: FftVisualizerMode = FftVisualizerMode.AURORA_BARS,
    val lastBackupAt: Long = 0L,
    val monthlyBackupReminder: Boolean = true,

    // Library & Sorting
    val folderViewMode: FolderViewMode = FolderViewMode.FLAT,
    val musicFolderViewMode: FolderViewMode = FolderViewMode.FLAT,
    val videoLayoutMode: VideoLayoutMode = VideoLayoutMode.DETAILED_LIST,
    val videoSort: SortSpec = SortSpec(),
    val folderSortField: FolderSortField = FolderSortField.NAME,
    val folderSortDirection: SortDirection = SortDirection.ASC,
    val activeFilter: VideoFilter = VideoFilter.ALL,
    val perFolderSortOverrides: Map<String, SortSpec> = emptyMap(),

    // Stealth Vault Security
    val vaultPinHash: String = "",
    val vaultPinSalt: String = "",
    val vaultBiometricEnabled: Boolean = true,
    val vaultStealthMode: Boolean = false,
    val vaultSecretGesture: VaultSecretGesture = VaultSecretGesture.LONG_PRESS_HEADER,

    // Exact Resume & Video Player Defaults
    val resumeBehavior: ResumeBehavior = ResumeBehavior.ALWAYS_RESUME,
    val smartRewindOnResume: Boolean = true,
    val defaultDecoderMode: DecoderMode = DecoderMode.AUTO,
    val defaultAspectRatio: AspectRatioMode = AspectRatioMode.FIT,
    val gestureSensitivity: Float = 1.0f,
    val doubleTapSeekSeconds: Int = 10,
    val longPressSpeed: Float = 2.0f,
    val autoEnterPip: Boolean = true,
    val autoPlayNext: Boolean = true,
    val lockHardwareVolumeWhenLocked: Boolean = false,
    val bluetoothAudioDelayMs: Long = -180L,
    val autoApplyBluetoothDelay: Boolean = true,
    val subtitleAppearance: SubtitleAppearance = SubtitleAppearance(),
    val popupWidthDp: Int = 260,

    // Shared Rust Audio DSP
    val eqPreset: EqPreset = EqPreset.FLAT,
    val eqBandsDb: List<Float> = EqPreset.FLAT.bandsDb,
    val bassBoostDb: Float = 0f,
    val nightMode: Boolean = false,
    val downmixMode: DownmixMode = DownmixMode.PASSTHROUGH,

    // Music Player
    val junkAudioMinDurationSec: Int = 30,
    val musicCrossfadeSeconds: Int = 0,
    val musicAutoplaySimilar: Boolean = true,
) {
    val hasVaultPin: Boolean
        get() = vaultPinHash.isNotBlank() && vaultPinSalt.isNotBlank()

    fun sortForFolder(folderPath: String): SortSpec =
        perFolderSortOverrides[folderPath] ?: videoSort
}
