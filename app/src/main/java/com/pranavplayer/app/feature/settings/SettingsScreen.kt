package com.pranavplayer.app.feature.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaLibraryInfo
import coil3.SingletonImageLoader
import com.pranavplayer.app.BuildConfig
import com.pranavplayer.app.PranavPlayerApp
import com.pranavplayer.app.core.database.HiddenFolderDao
import com.pranavplayer.app.core.database.HiddenFolderEntity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.TouchApp
import com.pranavplayer.app.core.backup.PranavBackupManager
import com.pranavplayer.app.core.datastore.AccentPreset
import com.pranavplayer.app.core.datastore.DecoderMode
import com.pranavplayer.app.core.datastore.VideoPlaybackEngine
import com.pranavplayer.app.core.datastore.FftVisualizerMode
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.pranavplayer.app.core.datastore.LaunchOrientationMode
import com.pranavplayer.app.core.datastore.VisualEffectsMode
import com.pranavplayer.app.core.ui.motion.pressTilt3D
import com.pranavplayer.app.core.ui.motion.rememberShaderTimeSeconds
import com.pranavplayer.app.core.ui.shaders.prismaticBorderShader
import com.pranavplayer.app.core.datastore.ResumeBehavior
import com.pranavplayer.app.core.datastore.ThemeMode
import com.pranavplayer.app.core.datastore.UserPreferences
import com.pranavplayer.app.core.datastore.UserPreferencesRepository
import com.pranavplayer.app.core.datastore.VaultSecretGesture
import com.pranavplayer.app.core.media.FormatUtils
import com.pranavplayer.app.core.ui.theme.LocalPranavColors
import com.pranavplayer.app.core.ui.theme.TabularLabelSmall
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

@Immutable
data class SettingsUiState(
    val preferences: UserPreferences = UserPreferences(),
    val hiddenFolders: List<HiddenFolderEntity> = emptyList(),
    val cacheBytes: Long = 0L,
    val status: String? = null,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val prefsRepo: UserPreferencesRepository,
    private val hiddenFolderDao: HiddenFolderDao,
    private val backupManager: PranavBackupManager,
) : ViewModel() {

    private val cacheFlow = MutableStateFlow(0L)
    private val statusFlow = MutableStateFlow<String?>(null)

    val uiState: StateFlow<SettingsUiState> = combine(
        prefsRepo.preferencesFlow,
        hiddenFolderDao.observeAll(),
        cacheFlow,
        statusFlow,
    ) { p, h, c, s -> SettingsUiState(p, h, c, s) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), SettingsUiState())

    init { refreshCacheSize() }

    fun refreshCacheSize() = viewModelScope.launch(Dispatchers.IO) {
        cacheFlow.value = dirSize(File(context.cacheDir, PranavPlayerApp.THUMBNAIL_CACHE_DIR))
    }

    fun quickBackup() = viewModelScope.launch {
        statusFlow.value = backupManager.quickBackupToDocuments().fold(
            onSuccess = { "Backed up to $it" },
            onFailure = { "Quick Backup failed: ${it.message}" },
        )
    }
    fun exportBackup(uri: Uri) = viewModelScope.launch {
        statusFlow.value = backupManager.exportToUri(uri).fold(
            onSuccess = { "Backup exported successfully" },
            onFailure = { "Export failed: ${it.message}" },
        )
    }
    fun restoreBackup(uri: Uri) = viewModelScope.launch {
        statusFlow.value = backupManager.restoreFromUri(uri).fold(
            onSuccess = { r -> "Restored ${r.watchLogRestored} watch log, ${r.playlistsRestored} playlists, ${r.favoritesRestored} favorites" },
            onFailure = { "Restore failed: ${it.message}" },
        )
    }
    fun setAccentPreset(p: AccentPreset) = viewModelScope.launch { prefsRepo.setAccentPreset(p) }
    fun setVisualEffectsMode(m: VisualEffectsMode) = viewModelScope.launch { prefsRepo.setVisualEffectsMode(m) }
    fun setGyroParallax(v: Boolean) = viewModelScope.launch { prefsRepo.setGyroParallaxEnabled(v) }
    fun setFftVisualizerMode(m: FftVisualizerMode) = viewModelScope.launch { prefsRepo.setFftVisualizerMode(m) }
    fun setMonthlyBackupReminder(v: Boolean) = viewModelScope.launch { prefsRepo.setMonthlyBackupReminder(v) }
    fun setExperimentalFeatures(v: Boolean) = viewModelScope.launch { prefsRepo.setExperimentalFeaturesEnabled(v) }

    fun resetToDefaults() = viewModelScope.launch {
        prefsRepo.resetPlaybackAndUiToDefaults()
        statusFlow.value = "All settings restored to clean v5.3 defaults"
    }

    fun clearCache() = viewModelScope.launch(Dispatchers.IO) {
        runCatching { SingletonImageLoader.get(context).apply { memoryCache?.clear(); diskCache?.clear() } }
        File(context.cacheDir, PranavPlayerApp.THUMBNAIL_CACHE_DIR).deleteRecursively()
        cacheFlow.value = 0L
        statusFlow.value = "Thumbnail cache cleared"
    }

    fun setTheme(m: ThemeMode) = viewModelScope.launch { prefsRepo.setThemeMode(m) }
    fun setResumeBehavior(b: ResumeBehavior) = viewModelScope.launch { prefsRepo.setResumeBehavior(b) }
    fun setSmartRewind(v: Boolean) = viewModelScope.launch { prefsRepo.setSmartRewindOnResume(v) }
    fun setExactFrameSeek(v: Boolean) = viewModelScope.launch { prefsRepo.setExactFrameSeek(v) }
    fun setLaunchOrientation(m: LaunchOrientationMode) = viewModelScope.launch { prefsRepo.setLaunchOrientationMode(m) }
    fun setMovieThresholdMin(min: Int) = viewModelScope.launch { prefsRepo.setMovieOrientationThresholdMin(min) }
    fun setSkipIntroSec(s: Int) = viewModelScope.launch { prefsRepo.setSkipIntroSeconds(s) }
    fun setThumbCacheMaxMb(mb: Int) = viewModelScope.launch {
        prefsRepo.setThumbnailCacheMaxMb(mb)
        context.getSharedPreferences(PranavPlayerApp.COIL_CACHE_PREFS, Context.MODE_PRIVATE)
            .edit().putInt(PranavPlayerApp.KEY_DISK_CAP_MB, mb).apply()
        statusFlow.value = if (mb <= 0) "Disk cache set to Unlimited (takes effect on next restart)" else "Disk cache cap set to ${mb} MB"
    }
    fun setFillCutout(v: Boolean) = viewModelScope.launch { prefsRepo.setFillAroundCutout(v) }
    fun setCleanTitleMode(v: Boolean) = viewModelScope.launch { prefsRepo.setCleanTitleMode(v) }
    fun setVideoPlaybackEngine(e: VideoPlaybackEngine) = viewModelScope.launch { prefsRepo.setVideoPlaybackEngine(e) }
    fun setDefaultDecoder(m: DecoderMode) = viewModelScope.launch { prefsRepo.setDefaultDecoder(m) }
    fun setGestureSensitivity(v: Float) = viewModelScope.launch { prefsRepo.setGestureSensitivity(v) }
    fun setDoubleTapSec(s: Int) = viewModelScope.launch { prefsRepo.setDoubleTapSeekSeconds(s) }
    fun setLongPressSpeed(s: Float) = viewModelScope.launch { prefsRepo.setLongPressSpeed(s) }
    fun setAutoPip(v: Boolean) = viewModelScope.launch { prefsRepo.setAutoEnterPip(v) }
    fun setAutoNext(v: Boolean) = viewModelScope.launch { prefsRepo.setAutoPlayNext(v) }
    fun setBtDelay(ms: Long) = viewModelScope.launch { prefsRepo.setBluetoothDelayMs(ms) }
    fun setAutoBtDelay(v: Boolean) = viewModelScope.launch { prefsRepo.setAutoApplyBluetoothDelay(v) }
    fun setJunkAudioSec(s: Int) = viewModelScope.launch { prefsRepo.setJunkAudioMinDurationSec(s) }
    fun setCrossfadeSec(s: Int) = viewModelScope.launch { prefsRepo.setMusicCrossfadeSeconds(s) }
    fun setVaultStealth(v: Boolean) = viewModelScope.launch { prefsRepo.setVaultStealthMode(v) }
    fun setVaultBio(v: Boolean) = viewModelScope.launch { prefsRepo.setVaultBiometric(v) }
    fun setVaultGesture(g: VaultSecretGesture) = viewModelScope.launch { prefsRepo.setVaultSecretGesture(g) }
    fun unhideFolder(path: String) = viewModelScope.launch { hiddenFolderDao.unhide(path); statusFlow.value = "Folder restored" }
    fun consumeStatus() { statusFlow.value = null }

    private fun dirSize(f: File): Long = if (!f.exists()) 0L else if (f.isFile) f.length() else f.listFiles()?.sumOf(::dirSize) ?: 0L
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onRescanLibrary: () -> Unit,
    onOpenVault: () -> Unit,
    onOpenHyperOsGuard: () -> Unit,
    onOpenQuickGuide: () -> Unit,
    onOpenGestureGuide: () -> Unit = {},
    onOpenStudio: () -> Unit = {},
    onOpenDiagnostics: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val prefs = state.preferences
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val snackbar = remember { SnackbarHostState() }
    var showHiddenSheet by remember { mutableStateOf(false) }
    BackHandler(enabled = showHiddenSheet) { showHiddenSheet = false }
    val exportBackupPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) viewModel.exportBackup(uri)
    }
    val restoreBackupPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.restoreBackup(uri)
    }

    LaunchedEffect(state.status) {
        state.status?.let { snackbar.showSnackbar(it); viewModel.consumeStatus() }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 1. V5 Appearance, 3D & Shaders Studio
            item(key = "appearance") {
                val previewTime by rememberShaderTimeSeconds(active = true, speed = 0.9f)
                SettingsCard("V5 Theme, 3D Effects & Shaders") {
                    // Live interactive 3D glass preview banner
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(74.dp)
                            .pressTilt3D(maxTiltDeg = 7f)
                            .clip(RoundedCornerShape(16.dp))
                            .prismaticBorderShader(16.dp, 1.5.dp, { previewTime })
                            .background(LocalPranavColors.current.accentGradient),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Column(Modifier.padding(horizontal = 16.dp)) {
                            Text("Pranav Player V5", style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
                            Text("${prefs.accentPreset.label} · ${prefs.visualEffectsMode.label} (Touch to test 3D tilt)", style = TabularLabelSmall, color = Color.White.copy(alpha = 0.9f))
                        }
                    }
                    Text("Theme Palette", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        ThemeMode.entries.forEachIndexed { idx, mode ->
                            SegmentedButton(
                                selected = prefs.themeMode == mode,
                                onClick = { viewModel.setTheme(mode) },
                                shape = SegmentedButtonDefaults.itemShape(idx, ThemeMode.entries.size),
                            ) { Text(mode.label.substringBefore(' '), maxLines = 1) }
                        }
                    }
                    Text("Accent Color", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        AccentPreset.entries.forEach { preset ->
                            FilterChip(selected = prefs.accentPreset == preset, onClick = { viewModel.setAccentPreset(preset) }, label = { Text(preset.label) })
                        }
                    }
                    ToggleRow("Clean Title Mode", "Strip 1080p/x265/ESub tags via Rust parser across Library & Player", prefs.cleanTitleMode, viewModel::setCleanTitleMode)
                    ToggleRow("Fill Around Display Cutout", "Extend landscape video into punch-hole camera cutout", prefs.fillAroundCutout, viewModel::setFillCutout)
                    HorizontalDivider(color = LocalPranavColors.current.hairlineBorder)
                    Text("3D Effects & AGSL Shaders", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(prefs.visualEffectsMode.subtitle, style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        VisualEffectsMode.entries.forEach { m ->
                            FilterChip(selected = prefs.visualEffectsMode == m, onClick = { viewModel.setVisualEffectsMode(m) }, label = { Text(m.label) })
                        }
                    }
                    ToggleRow("Gyroscope 3D Depth Parallax", "Subtle hand-tilt depth on Now Playing album art", prefs.gyroParallaxEnabled, viewModel::setGyroParallax)
                    Text("Music FFT Audio Visualizer", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        FftVisualizerMode.entries.forEach { fm ->
                            FilterChip(selected = prefs.fftVisualizerMode == fm, onClick = { viewModel.setFftVisualizerMode(fm) }, label = { Text(fm.label) })
                        }
                    }
                }
            }

            // 2. Privacy & Stealth Vault
            item(key = "vault") {
                SettingsCard("Privacy & Stealth Vault") {
                    if (!prefs.vaultStealthMode) {
                        SettingsActionRow(Icons.Rounded.Lock, "Open Hidden Vault", "Protected by Fingerprint + PIN · FLAG_SECURE active", onOpenVault)
                    } else {
                        Text(
                            "Stealth Mode ON: Hidden Vault is invisible in main tabs and Settings. Open via your secret gesture OR long-press Version ${BuildConfig.VERSION_NAME} below.",
                            style = TabularLabelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    ToggleRow("Stealth Mode", "Hide all Vault cards and Settings link", prefs.vaultStealthMode, viewModel::setVaultStealth)
                    ToggleRow("Fingerprint Unlock", "Supports side fingerprint sensor + PIN fallback", prefs.vaultBiometricEnabled, viewModel::setVaultBio)

                    Text("Active Secret Gesture: ${prefs.vaultSecretGesture.label}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(prefs.vaultSecretGesture.hint, style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        VaultSecretGesture.entries.forEach { g ->
                            FilterChip(selected = prefs.vaultSecretGesture == g, onClick = { viewModel.setVaultGesture(g) }, label = { Text(g.label) })
                        }
                    }
                }
            }

            // 3. Video Player, Decoder & Gestures
            item(key = "video_player") {
                SettingsCard("Video Player & MX/VLC Controls") {
                    Text("Default Video Playback Engine", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(prefs.videoPlaybackEngine.description, style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        VideoPlaybackEngine.entries.forEach { eng ->
                            FilterChip(
                                selected = prefs.videoPlaybackEngine == eng,
                                onClick = { viewModel.setVideoPlaybackEngine(eng) },
                                label = { Text(eng.label) },
                            )
                        }
                    }
                    HorizontalDivider(color = LocalPranavColors.current.hairlineBorder)
                    Text("Launch Orientation", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(prefs.launchOrientationMode.description, style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LaunchOrientationMode.entries.forEach { mode ->
                            FilterChip(selected = prefs.launchOrientationMode == mode, onClick = { viewModel.setLaunchOrientation(mode) }, label = { Text(mode.label) })
                        }
                    }
                    if (prefs.launchOrientationMode == LaunchOrientationMode.SMART_AUTO) {
                        Text("Movie Landscape Threshold: ${prefs.movieOrientationThresholdMin} min", style = TabularLabelSmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(15, 20, 30).forEach { m ->
                                FilterChip(selected = prefs.movieOrientationThresholdMin == m, onClick = { viewModel.setMovieThresholdMin(m) }, label = { Text("${m}m") })
                            }
                        }
                    }
                    HorizontalDivider(color = LocalPranavColors.current.hairlineBorder)
                    Text("Video Resume Behavior", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ResumeBehavior.entries.forEach { rb ->
                            FilterChip(selected = prefs.resumeBehavior == rb, onClick = { viewModel.setResumeBehavior(rb) }, label = { Text(rb.label) })
                        }
                    }
                    ToggleRow("Smart -2s Rewind on Resume", "Rewinds 2 seconds when resuming so dialogue is never clipped", prefs.smartRewindOnResume, viewModel::setSmartRewind)
                    ToggleRow("Exact Frame Seek (Slower)", "Default OFF uses VLC-style fast keyframe seek (<150ms) for 2–5 GB movies", prefs.exactFrameSeek, viewModel::setExactFrameSeek)
                    Text("Skip Intro Duration: +${prefs.skipIntroSeconds}s", style = TabularLabelSmall)
                    Slider(value = prefs.skipIntroSeconds.toFloat(), onValueChange = { viewModel.setSkipIntroSec(it.toInt()) }, valueRange = 15f..180f)
                    Text("Default Decoder Routing", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DecoderMode.entries.forEach { m ->
                            FilterChip(selected = prefs.defaultDecoderMode == m, onClick = { viewModel.setDefaultDecoder(m) }, label = { Text(m.badge) })
                        }
                    }
                    Text("Gesture Sensitivity: ${"%.1f".format(prefs.gestureSensitivity)}×", style = TabularLabelSmall)
                    Slider(value = prefs.gestureSensitivity, onValueChange = viewModel::setGestureSensitivity, valueRange = 0.5f..2.0f)

                    Text("Double-Tap Seek Step", style = TabularLabelSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(5, 10, 15, 30).forEach { s ->
                            FilterChip(selected = prefs.doubleTapSeekSeconds == s, onClick = { viewModel.setDoubleTapSec(s) }, label = { Text("${s}s") })
                        }
                    }

                    Text("Long-Press Fast-Forward Speed", style = TabularLabelSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1.5f, 2.0f, 3.0f).forEach { sp ->
                            FilterChip(selected = prefs.longPressSpeed == sp, onClick = { viewModel.setLongPressSpeed(sp) }, label = { Text("${sp}×") })
                        }
                    }

                    ToggleRow("Auto-Enter Picture-in-Picture", "Continue floating video when navigating Home", prefs.autoEnterPip, viewModel::setAutoPip)
                    ToggleRow("Auto-Play Next Episode", "5-second cancellable countdown at end of video", prefs.autoPlayNext, viewModel::setAutoNext)

                    HorizontalDivider(color = LocalPranavColors.current.hairlineBorder)
                    ToggleRow("Auto-Apply Bluetooth Audio Delay", "Detects BT A2DP/LE headsets (${prefs.bluetoothAudioDelayMs}ms)", prefs.autoApplyBluetoothDelay, viewModel::setAutoBtDelay)
                    Text("Global Bluetooth Delay Preset: ${prefs.bluetoothAudioDelayMs} ms", style = TabularLabelSmall)
                    Slider(value = prefs.bluetoothAudioDelayMs.toFloat(), onValueChange = { viewModel.setBtDelay((it.toLong() / 25L) * 25L) }, valueRange = -1000f..500f)
                }
            }

            // 4. Music Player & HyperOS Background Survival
            item(key = "music_hyperos") {
                SettingsCard("Music & HyperOS Survival") {
                    SettingsActionRow(
                        icon = Icons.Rounded.BatteryChargingFull,
                        title = "Keep Music Running on HyperOS",
                        subtitle = "Set Battery Saver to \"No restrictions\" & enable Autostart on Xiaomi / Redmi",
                        onClick = { openHyperOsBatterySettings(context) },
                    )
                    Text("Smart Junk-Audio Filter: Hide clips < ${prefs.junkAudioMinDurationSec}s", style = TabularLabelSmall)
                    Slider(value = prefs.junkAudioMinDurationSec.toFloat(), onValueChange = { viewModel.setJunkAudioSec(it.toInt()) }, valueRange = 0f..120f)
                    Text("Fade-In / Fade-Out Transition: ${if (prefs.musicCrossfadeSeconds == 0) "Off (Gapless)" else "${prefs.musicCrossfadeSeconds}s"}", style = TabularLabelSmall)
                    Slider(value = prefs.musicCrossfadeSeconds.toFloat(), onValueChange = { viewModel.setCrossfadeSec(it.toInt()) }, valueRange = 0f..12f)
                }
            }

            // 5. Library & Storage
            item(key = "library") {
                SettingsCard("Library & Storage") {
                    SettingsActionRow(Icons.Rounded.FolderOff, "Hidden Folders", "${state.hiddenFolders.size} folder(s) hidden", { showHiddenSheet = true })
                    SettingsActionRow(Icons.Rounded.Refresh, "Rescan MediaStore", "Refresh local videos & music", { onRescanLibrary(); viewModel.refreshCacheSize() })
                    SettingsActionRow(Icons.Rounded.CleaningServices, "Clear Thumbnail Cache", "Using ${FormatUtils.formatFileSize(state.cacheBytes)} / ${prefs.thumbnailCacheMaxMb} MB cap", viewModel::clearCache)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(100, 200, 400, 0).forEach { cap ->
                            FilterChip(selected = prefs.thumbnailCacheMaxMb == cap, onClick = { viewModel.setThumbCacheMaxMb(cap) }, label = { Text(if (cap == 0) "Unlimited" else "${cap} MB") })
                        }
                    }
                }
            }

            // 6. About & Rust Engine Diagnostics
            item(key = "about") {
                SettingsCard("About & Engine Diagnostics") {
                    SettingsActionRow(Icons.Rounded.Visibility, "Quick Start & Gesture Guide", "Review permissions, HyperOS guard & MX/VLC gestures", onOpenQuickGuide)
                    SettingsActionRow(Icons.Rounded.AutoFixHigh, "Offline Media Studio", "Extract M4A audio, trim clips, find duplicates & M3U import/export", onOpenStudio)
                    SettingsActionRow(Icons.Rounded.TouchApp, "Interactive Gesture & Shortcuts Guide", "Live cheat sheet matched to your current settings", onOpenGestureGuide)
                    SettingsActionRow(Icons.Rounded.Backup, "1-Tap Quick Backup", if (prefs.lastBackupAt > 0L) "Last backed up: ${((System.currentTimeMillis() - prefs.lastBackupAt) / 86_400_000L).coerceAtLeast(0L)} day(s) ago" else "Save Watch Log, playlists & settings to Documents/PranavPlayer/", viewModel::quickBackup)
                    SettingsActionRow(Icons.Rounded.Backup, "Export Backup File…", "Save a .pranavbackup file to any folder or cloud drive", { exportBackupPicker.launch("PranavPlayer_v6_Backup.pranavbackup") })
                    SettingsActionRow(Icons.Rounded.Restore, "Restore Backup File…", "Import Watch Log, playlists, EQ & AutoTune (never includes Vault media)", { restoreBackupPicker.launch(arrayOf("*/*")) })
                    ToggleRow("Monthly Backup Reminder", "Remind when last backup is older than 30 days", prefs.monthlyBackupReminder, viewModel::setMonthlyBackupReminder)
                    ToggleRow("Experimental Features (AutoTune, 3D, Studio)", "Show AutoTune Studio, Ultra 3D shaders & Offline Media Studio", prefs.experimentalFeaturesEnabled, viewModel::setExperimentalFeatures)
                    SettingsActionRow(Icons.Rounded.Refresh, "Reset All Settings to Defaults", "Restore recommended v8.0 settings (preserves Vault PIN & watch history)", viewModel::resetToDefaults)
                    SettingsActionRow(Icons.Rounded.Memory, "Rust Native Core & Offline Self-Test", "Verify DSP, FFT, Subtitle Matcher, LRC, M3U, Hasher & 0-Internet Lock", onOpenDiagnostics)
                    HorizontalDivider(color = LocalPranavColors.current.hairlineBorder)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = {},
                                onLongClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onOpenVault()
                                },
                            )
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Version", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", style = MaterialTheme.typography.labelLarge)
                    }
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Engine", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Media3 ${MediaLibraryInfo.VERSION} + libVLC 3.7.6 + Rust", style = TabularLabelSmall)
                    }
                }
            }
        }
    }

    if (showHiddenSheet) {
        ModalBottomSheet(onDismissRequest = { showHiddenSheet = false }, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Hidden Folders", style = MaterialTheme.typography.titleLarge)
                if (state.hiddenFolders.isEmpty()) Text("No hidden folders.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                else state.hiddenFolders.forEach { f ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${f.displayName} (${f.mediaType})", fontWeight = FontWeight.Medium)
                            Text(f.folderPath, style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(onClick = { viewModel.unhideFolder(f.folderPath) }) {
                            Icon(Icons.Rounded.Visibility, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Unhide")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, LocalPranavColors.current.hairlineBorder),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
private fun SettingsActionRow(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onChecked)
    }
}

private fun openHyperOsBatterySettings(context: Context) {
    val miuiAutostart = Intent().apply {
        setClassName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val appDetails = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(miuiAutostart) }.onFailure {
        runCatching { context.startActivity(appDetails) }
    }
}
