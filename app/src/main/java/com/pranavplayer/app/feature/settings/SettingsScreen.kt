package com.pranavplayer.app.feature.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pranavplayer.app.feature.player.AllFilesAccessHelper
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaLibraryInfo
import coil3.SingletonImageLoader
import com.pranavplayer.app.BuildConfig
import com.pranavplayer.app.PranavPlayerApp
import com.pranavplayer.app.R
import com.pranavplayer.app.core.backup.PranavBackupManager
import com.pranavplayer.app.core.database.HiddenFolderDao
import com.pranavplayer.app.core.database.HiddenFolderEntity
import com.pranavplayer.app.core.datastore.AccentPreset
import com.pranavplayer.app.core.datastore.DecoderMode
import com.pranavplayer.app.core.datastore.FftVisualizerMode
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.pranavplayer.app.core.datastore.LaunchOrientationMode
import com.pranavplayer.app.core.datastore.ReplayGainMode
import com.pranavplayer.app.core.datastore.ResumeBehavior
import com.pranavplayer.app.core.datastore.SubtitleAppearance
import com.pranavplayer.app.core.datastore.ThemeMode
import com.pranavplayer.app.core.datastore.UserPreferences
import com.pranavplayer.app.core.datastore.UserPreferencesRepository
import com.pranavplayer.app.core.datastore.VaultSecretGesture
import com.pranavplayer.app.core.datastore.VisualEffectsMode
import com.pranavplayer.app.core.media.FormatUtils
import com.pranavplayer.app.core.media.SafFolderScanner
import com.pranavplayer.app.core.ui.components.EmptyStateView
import com.pranavplayer.app.core.ui.theme.LocalPranavColors
import com.pranavplayer.app.core.ui.theme.PranavShapes
import com.pranavplayer.app.core.ui.theme.PranavSpace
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

/** Canonical 6 Settings groups required in Phase 4 (Section 6). */
enum class SettingsGroup(val title: String, val titleRes: Int, val searchKeywords: String) {
    APPEARANCE("Appearance", R.string.settings_group_appearance, "theme dark light amoled material you accent color clean title cutout motion visual effects"),
    PLAYBACK("Playback", R.string.settings_group_playback, "orientation resume rewind exact seek skip intro decoder pip autoplay gesture brightness volume seek double tap hold 2x pinch zoom swipe down two finger tap sensitivity guide"),
    SUBTITLES("Subtitles", R.string.settings_group_subtitles, "subtitle folder saf font size opacity position color bold ass override"),
    AUDIO("Audio", R.string.settings_group_audio, "bluetooth delay junk audio filter fade transition crossfade gapless replaygain volume levelling lyrics folder visualizer fft"),
    PRIVACY("Privacy", R.string.settings_group_privacy, "vault stealth biometric fingerprint pin gesture hidden folders"),
    ADVANCED("Advanced", R.string.settings_group_advanced, "diagnostics hyperos background battery backup export restore cache rescan experimental autotune studio reset licences version engine"),
}

object SettingsSearchFilter {
    fun matchingGroups(query: String): List<SettingsGroup> {
        val q = query.trim().lowercase()
        if (q.isBlank()) return SettingsGroup.entries
        return SettingsGroup.entries.filter { grp ->
            grp.title.lowercase().contains(q) || grp.searchKeywords.contains(q)
        }
    }
}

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
    private val skippedRestoreFlow = MutableStateFlow<List<String>>(emptyList())
    val skippedRestoreItems: StateFlow<List<String>> = skippedRestoreFlow

    val uiState: StateFlow<SettingsUiState> = combine(
        prefsRepo.preferencesFlow,
        hiddenFolderDao.observeAll(),
        cacheFlow,
        statusFlow,
    ) { p, h, c, s -> SettingsUiState(p, h, c, s) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), SettingsUiState())

    init { refreshCacheSize() }

    fun dismissSkippedRestore() { skippedRestoreFlow.value = emptyList() }
    fun consumeStatus() { statusFlow.value = null }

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
            onSuccess = { r ->
                skippedRestoreFlow.value = r.skippedItems
                val base = "Restored ${r.playbackRestored} history, ${r.watchLogRestored} watch log, ${r.playlistsRestored} playlists, ${r.favoritesRestored} favorites"
                if (r.skippedCount > 0) "$base (${r.skippedCount} uncertain/missing skipped)" else base
            },
            onFailure = { "Restore failed: ${it.message}" },
        )
    }

    fun resetToDefaults() = viewModelScope.launch {
        prefsRepo.resetPlaybackAndUiToDefaults()
        statusFlow.value = "Settings restored to defaults"
    }

    fun clearCache() = viewModelScope.launch(Dispatchers.IO) {
        runCatching { SingletonImageLoader.get(context).apply { memoryCache?.clear(); diskCache?.clear() } }
        File(context.cacheDir, PranavPlayerApp.THUMBNAIL_CACHE_DIR).deleteRecursively()
        cacheFlow.value = 0L
        statusFlow.value = "Thumbnail cache cleared"
    }

    fun setTheme(m: ThemeMode) = viewModelScope.launch { prefsRepo.setThemeMode(m) }
    fun setAccentPreset(p: AccentPreset) = viewModelScope.launch { prefsRepo.setAccentPreset(p) }
    fun setVisualEffectsMode(m: VisualEffectsMode) = viewModelScope.launch { prefsRepo.setVisualEffectsMode(m) }
    fun setFillCutout(v: Boolean) = viewModelScope.launch { prefsRepo.setFillAroundCutout(v) }
    fun setCleanTitleMode(v: Boolean) = viewModelScope.launch { prefsRepo.setCleanTitleMode(v) }

    fun setLaunchOrientation(m: LaunchOrientationMode) = viewModelScope.launch { prefsRepo.setLaunchOrientationMode(m) }
    fun setMovieThresholdMin(min: Int) = viewModelScope.launch { prefsRepo.setMovieOrientationThresholdMin(min) }
    fun setResumeBehavior(b: ResumeBehavior) = viewModelScope.launch { prefsRepo.setResumeBehavior(b) }
    fun setSmartRewind(v: Boolean) = viewModelScope.launch { prefsRepo.setSmartRewindOnResume(v) }
    fun setExactFrameSeek(v: Boolean) = viewModelScope.launch { prefsRepo.setExactFrameSeek(v) }
    fun setSkipIntroSec(s: Int) = viewModelScope.launch { prefsRepo.setSkipIntroSeconds(s) }
    fun setDefaultDecoder(m: DecoderMode) = viewModelScope.launch { prefsRepo.setDefaultDecoder(m) }
    fun setAutoPip(v: Boolean) = viewModelScope.launch { prefsRepo.setAutoEnterPip(v) }
    fun setAutoNext(v: Boolean) = viewModelScope.launch { prefsRepo.setAutoPlayNext(v) }

    fun setGestureSensitivity(v: Float) = viewModelScope.launch { prefsRepo.setGestureSensitivity(v) }
    fun setGestureBrightness(v: Boolean) = viewModelScope.launch { prefsRepo.setGestureBrightnessEnabled(v) }
    fun setGestureVolume(v: Boolean) = viewModelScope.launch { prefsRepo.setGestureVolumeEnabled(v) }
    fun setGestureSeek(v: Boolean) = viewModelScope.launch { prefsRepo.setGestureSeekEnabled(v) }
    fun setGestureDoubleTap(v: Boolean) = viewModelScope.launch { prefsRepo.setGestureDoubleTapEnabled(v) }
    fun setGestureHold2x(v: Boolean) = viewModelScope.launch { prefsRepo.setGestureHold2xEnabled(v) }
    fun setGesturePinchZoom(v: Boolean) = viewModelScope.launch { prefsRepo.setGesturePinchZoomEnabled(v) }
    fun setGestureSwipeDownPip(v: Boolean) = viewModelScope.launch { prefsRepo.setGestureSwipeDownPipEnabled(v) }
    fun setGestureTwoFingerTapPlayPause(v: Boolean) = viewModelScope.launch { prefsRepo.setGestureTwoFingerTapPlayPauseEnabled(v) }
    fun resetGestureGuide() = viewModelScope.launch {
        prefsRepo.setPlayerGestureGuideShown(false)
        statusFlow.value = "Gesture guide will show on next video"
    }
    fun setDoubleTapSec(s: Int) = viewModelScope.launch { prefsRepo.setDoubleTapSeekSeconds(s) }
    fun setLongPressSpeed(s: Float) = viewModelScope.launch { prefsRepo.setLongPressSpeed(s) }

    fun setSubtitleAppearance(style: SubtitleAppearance) = viewModelScope.launch { prefsRepo.setSubtitleAppearance(style) }
    fun addSubtitleFolder(uri: Uri) = viewModelScope.launch {
        runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        prefsRepo.addSubtitleFolderUri(uri.toString())
        statusFlow.value = "Subtitles folder granted"
    }
    fun removeSubtitleFolder(uriStr: String) = viewModelScope.launch {
        prefsRepo.removeSubtitleFolderUri(uriStr)
        statusFlow.value = "Subtitles folder removed"
    }

    fun setBtDelay(ms: Long) = viewModelScope.launch { prefsRepo.setBluetoothDelayMs(ms) }
    fun setAutoBtDelay(v: Boolean) = viewModelScope.launch { prefsRepo.setAutoApplyBluetoothDelay(v) }
    fun setJunkAudioSec(s: Int) = viewModelScope.launch { prefsRepo.setJunkAudioMinDurationSec(s) }
    fun setCrossfadeSec(s: Int) = viewModelScope.launch { prefsRepo.setMusicCrossfadeSeconds(s) }
    fun setReplayGainMode(m: ReplayGainMode) = viewModelScope.launch { prefsRepo.setReplayGainMode(m) }
    fun setReplayGainPreAmpDb(db: Float) = viewModelScope.launch { prefsRepo.setReplayGainPreAmpDb(db) }
    fun setFftVisualizerMode(m: FftVisualizerMode) = viewModelScope.launch { prefsRepo.setFftVisualizerMode(m) }
    fun addLyricsFolder(uri: Uri) = viewModelScope.launch {
        runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        prefsRepo.addLyricsFolderUri(uri.toString())
        statusFlow.value = "Lyrics folder granted"
    }
    fun removeLyricsFolder(uriStr: String) = viewModelScope.launch {
        prefsRepo.removeLyricsFolderUri(uriStr)
        statusFlow.value = "Lyrics folder removed"
    }

    fun setVaultStealth(v: Boolean) = viewModelScope.launch { prefsRepo.setVaultStealthMode(v) }
    fun setVaultBio(v: Boolean) = viewModelScope.launch { prefsRepo.setVaultBiometric(v) }
    fun setVaultGesture(g: VaultSecretGesture) = viewModelScope.launch { prefsRepo.setVaultSecretGesture(g) }
    fun unhideFolder(path: String) = viewModelScope.launch { hiddenFolderDao.unhide(path); statusFlow.value = "Folder restored" }

    fun setMonthlyBackupReminder(v: Boolean) = viewModelScope.launch { prefsRepo.setMonthlyBackupReminder(v) }
    fun setExperimentalFeatures(v: Boolean) = viewModelScope.launch { prefsRepo.setExperimentalFeaturesEnabled(v) }
    fun setThumbCacheMaxMb(mb: Int) = viewModelScope.launch {
        prefsRepo.setThumbnailCacheMaxMb(mb)
        context.getSharedPreferences(PranavPlayerApp.COIL_CACHE_PREFS, Context.MODE_PRIVATE)
            .edit().putInt(PranavPlayerApp.KEY_DISK_CAP_MB, mb).apply()
        statusFlow.value = if (mb <= 0) "Disk cache set to Unlimited" else "Disk cache cap set to ${mb} MB"
    }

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
    onOpenLicences: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val skippedRestoreItems by viewModel.skippedRestoreItems.collectAsStateWithLifecycle()
    val prefs = state.preferences
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHapticFeedback.current
    val snackbar = remember { SnackbarHostState() }
    var searchQuery by remember { mutableStateOf("") }
    var showHiddenSheet by remember { mutableStateOf(false) }
    var allFilesGranted by remember { mutableStateOf(AllFilesAccessHelper.isGranted()) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                allFilesGranted = AllFilesAccessHelper.isGranted()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = showHiddenSheet) { showHiddenSheet = false }

    val exportBackupPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) viewModel.exportBackup(uri)
    }
    val restoreBackupPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.restoreBackup(uri)
    }
    val subFolderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) viewModel.addSubtitleFolder(uri)
    }
    val lyricsFolderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) viewModel.addLyricsFolder(uri)
    }

    LaunchedEffect(state.status) {
        state.status?.let { snackbar.showSnackbar(it); viewModel.consumeStatus() }
    }

    val visibleGroups = remember(searchQuery) { SettingsSearchFilter.matchingGroups(searchQuery) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back)) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            // Settings Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(stringResource(R.string.settings_search_hint)) },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) { Icon(Icons.Rounded.Close, "Clear search") }
                    }
                },
                singleLine = true,
                shape = PranavShapes.Card,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
            )

            if (visibleGroups.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Rounded.Search,
                    title = "No Matching Settings",
                    subtitle = "No setting group matched \"$searchQuery\".",
                    actionLabel = "Clear Search",
                    onAction = { searchQuery = "" },
                )
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // 1. Appearance
                    if (SettingsGroup.APPEARANCE in visibleGroups) {
                        item(key = SettingsGroup.APPEARANCE.name) {
                            SettingsCard(stringResource(SettingsGroup.APPEARANCE.titleRes)) {
                                Text(stringResource(R.string.theme_palette_label), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    ThemeMode.entries.forEach { mode ->
                                        FilterChip(selected = prefs.themeMode == mode, onClick = { viewModel.setTheme(mode) }, label = { Text(mode.label, maxLines = 1) })
                                    }
                                }
                                Text(stringResource(R.string.theme_accent_label), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    AccentPreset.entries.forEach { preset ->
                                        FilterChip(selected = prefs.accentPreset == preset, onClick = { viewModel.setAccentPreset(preset) }, label = { Text(preset.label) })
                                    }
                                }
                                ToggleRow("Clean Title Mode", "Strip 1080p/x265/ESub tags across Library & Player", prefs.cleanTitleMode, viewModel::setCleanTitleMode)
                                ToggleRow("Fill Around Display Cutout", "Extend landscape video into camera cutout", prefs.fillAroundCutout, viewModel::setFillCutout)
                                Text("Visual Motion", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                val availableEffects = remember(prefs.experimentalFeaturesEnabled) {
                                    if (prefs.experimentalFeaturesEnabled) VisualEffectsMode.entries
                                    else VisualEffectsMode.entries.filter { it != VisualEffectsMode.ULTRA_3D }
                                }
                                val shownMode = if (!prefs.experimentalFeaturesEnabled && prefs.visualEffectsMode == VisualEffectsMode.ULTRA_3D) VisualEffectsMode.BALANCED else prefs.visualEffectsMode
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    availableEffects.forEach { m ->
                                        FilterChip(selected = shownMode == m, onClick = { viewModel.setVisualEffectsMode(m) }, label = { Text(m.label) })
                                    }
                                }
                            }
                        }
                    }

                    // 2. Playback (including individual gesture toggles + one-time guide reset)
                    if (SettingsGroup.PLAYBACK in visibleGroups) {
                        item(key = SettingsGroup.PLAYBACK.name) {
                            SettingsCard(stringResource(SettingsGroup.PLAYBACK.titleRes)) {
                                Text("Launch Orientation", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    LaunchOrientationMode.entries.forEach { mode ->
                                        FilterChip(selected = prefs.launchOrientationMode == mode, onClick = { viewModel.setLaunchOrientation(mode) }, label = { Text(mode.label) })
                                    }
                                }
                                if (prefs.launchOrientationMode == LaunchOrientationMode.SMART_AUTO) {
                                    Text("Movie Landscape Threshold: ${prefs.movieOrientationThresholdMin} min", style = TabularLabelSmall)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf(15, 20, 30).forEach { m -> FilterChip(selected = prefs.movieOrientationThresholdMin == m, onClick = { viewModel.setMovieThresholdMin(m) }, label = { Text("${m}m") }) }
                                    }
                                }
                                Text("Resume Behavior", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    ResumeBehavior.entries.forEach { rb -> FilterChip(selected = prefs.resumeBehavior == rb, onClick = { viewModel.setResumeBehavior(rb) }, label = { Text(rb.label) }) }
                                }
                                ToggleRow("Smart -2s Rewind on Resume", "Prevents clipped dialogue when resuming", prefs.smartRewindOnResume, viewModel::setSmartRewind)
                                ToggleRow("Exact Frame Seek", "Slower than keyframe seek on large 4K files", prefs.exactFrameSeek, viewModel::setExactFrameSeek)
                                ToggleRow("Auto-Enter Picture-in-Picture", "Continue floating video when leaving app", prefs.autoEnterPip, viewModel::setAutoPip)
                                ToggleRow("Auto-Play Next Episode", "5-second countdown at end of video", prefs.autoPlayNext, viewModel::setAutoNext)
                                Text("Skip Intro: +${prefs.skipIntroSeconds}s", style = TabularLabelSmall)
                                Slider(value = prefs.skipIntroSeconds.toFloat(), onValueChange = { viewModel.setSkipIntroSec(it.toInt()) }, valueRange = 15f..180f)
                                Text("Default Decoder", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    DecoderMode.entries.forEach { m -> FilterChip(selected = prefs.defaultDecoderMode == m, onClick = { viewModel.setDefaultDecoder(m) }, label = { Text(m.badge) }) }
                                }

                                HorizontalDivider(color = LocalPranavColors.current.hairlineBorder)
                                Text("Player Gestures (Turn Each On or Off)", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                ToggleRow("Left Brightness Swipe", "Vertical swipe on left edge adjusts brightness", prefs.gestureBrightnessEnabled, viewModel::setGestureBrightness)
                                ToggleRow("Right Volume Swipe", "Vertical swipe on right edge adjusts volume", prefs.gestureVolumeEnabled, viewModel::setGestureVolume)
                                ToggleRow("Horizontal Seek Swipe", "Swipe horizontally to scrub with preview", prefs.gestureSeekEnabled, viewModel::setGestureSeek)
                                ToggleRow("Double-Tap Skip", "Double-tap left or right to skip ±${prefs.doubleTapSeekSeconds}s", prefs.gestureDoubleTapEnabled, viewModel::setGestureDoubleTap)
                                ToggleRow("Hold for 2× Speed", "Press & hold video for temporary fast-forward", prefs.gestureHold2xEnabled, viewModel::setGestureHold2x)
                                ToggleRow("Pinch to Zoom", "Pinch & pan video 25%–400%", prefs.gesturePinchZoomEnabled, viewModel::setGesturePinchZoom)
                                ToggleRow("Swipe Down Center for PiP", "Swipe down in the middle of the video to enter PiP", prefs.gestureSwipeDownPipEnabled, viewModel::setGestureSwipeDownPip)
                                ToggleRow("Two-Finger Tap Play / Pause", "Tap anywhere with two fingers to play or pause", prefs.gestureTwoFingerTapPlayPauseEnabled, viewModel::setGestureTwoFingerTapPlayPause)

                                Text("Double-Tap Step", style = TabularLabelSmall)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(5, 10, 15, 30).forEach { s -> FilterChip(selected = prefs.doubleTapSeekSeconds == s, onClick = { viewModel.setDoubleTapSec(s) }, label = { Text("${s}s") }) }
                                }
                                Text("Hold Speed", style = TabularLabelSmall)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(1.5f, 2.0f, 3.0f).forEach { sp -> FilterChip(selected = prefs.longPressSpeed == sp, onClick = { viewModel.setLongPressSpeed(sp) }, label = { Text("${sp}×") }) }
                                }
                                Text("Gesture Sensitivity: ${"%.1f".format(prefs.gestureSensitivity)}×", style = TabularLabelSmall)
                                Slider(value = prefs.gestureSensitivity, onValueChange = viewModel::setGestureSensitivity, valueRange = 0.5f..2.0f)
                                SettingsActionRow(Icons.Rounded.TouchApp, "Show One-Time Gesture Guide Again", "Display gesture overlay next time a video opens", viewModel::resetGestureGuide)
                            }
                        }
                    }

                    // 3. Subtitles
                    if (SettingsGroup.SUBTITLES in visibleGroups) {
                        item(key = SettingsGroup.SUBTITLES.name) {
                            val sub = prefs.subtitleAppearance
                            SettingsCard(stringResource(SettingsGroup.SUBTITLES.titleRes)) {
                                if (AllFilesAccessHelper.isSupported()) {
                                    ToggleRow(
                                        title = stringResource(R.string.all_files_access_title),
                                        subtitle = stringResource(R.string.all_files_access_subtitle),
                                        checked = allFilesGranted,
                                        onChecked = { AllFilesAccessHelper.openAllFilesSettings(context) },
                                    )
                                    HorizontalDivider(color = LocalPranavColors.current.hairlineBorder)
                                }
                                SettingsActionRow(
                                    Icons.Rounded.Visibility,
                                    stringResource(R.string.subtitles_grant_subfolder),
                                    if (prefs.subtitleFolderUris.isEmpty()) "Grant a subfolder for automatic .srt/.ass matching" else "${prefs.subtitleFolderUris.size} folder(s) granted · Tap to add",
                                    { subFolderPicker.launch(null) },
                                )
                                prefs.subtitleFolderUris.forEach { uriStr ->
                                    Row(Modifier.fillMaxWidth().padding(start = 36.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(SafFolderScanner.friendlyFolderLabel(context, uriStr), style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                                        TextButton(onClick = { viewModel.removeSubtitleFolder(uriStr) }) { Text("Remove") }
                                    }
                                }
                                HorizontalDivider(color = LocalPranavColors.current.hairlineBorder)
                                Text(stringResource(R.string.subtitle_style_preview), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(82.dp)
                                        .clip(PranavShapes.Thumbnail)
                                        .background(Brush.horizontalGradient(listOf(Color(0xFF1E293B), Color(0xFF334155), Color(0xFF1E293B)))),
                                    contentAlignment = Alignment.BottomCenter,
                                ) {
                                    Surface(
                                        modifier = Modifier.padding(bottom = (sub.bottomMarginPercent * 0.45f).dp, start = 12.dp, end = 12.dp),
                                        shape = PranavShapes.Thumbnail,
                                        color = Color.Black.copy(alpha = sub.backgroundAlpha),
                                    ) {
                                        Text(
                                            text = "Private cinema subtitles look crisp.",
                                            style = TextStyle(
                                                color = Color(sub.textColorArgb),
                                                fontSize = (sub.fontSizeSp * 0.80f).sp,
                                                fontWeight = if (sub.bold) FontWeight.Bold else FontWeight.Medium,
                                                fontStyle = if (sub.italic) FontStyle.Italic else FontStyle.Normal,
                                                shadow = Shadow(color = Color.Black, offset = Offset(1.5f, 1.5f), blurRadius = 3f),
                                            ),
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                                Text("Font Size: ${sub.fontSizeSp.toInt()} sp", style = TabularLabelSmall)
                                Slider(value = sub.fontSizeSp, onValueChange = { viewModel.setSubtitleAppearance(sub.copy(fontSizeSp = it)) }, valueRange = 14f..32f)
                                Text("Background Opacity: ${(sub.backgroundAlpha * 100).toInt()}%", style = TabularLabelSmall)
                                Slider(value = sub.backgroundAlpha, onValueChange = { viewModel.setSubtitleAppearance(sub.copy(backgroundAlpha = it)) }, valueRange = 0f..0.95f)
                                Text("Bottom Margin: ${sub.bottomMarginPercent.toInt()}%", style = TabularLabelSmall)
                                Slider(value = sub.bottomMarginPercent, onValueChange = { viewModel.setSubtitleAppearance(sub.copy(bottomMarginPercent = it)) }, valueRange = 2f..24f)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(selected = sub.textColorArgb == 0xFFFFFFFF, onClick = { viewModel.setSubtitleAppearance(sub.copy(textColorArgb = 0xFFFFFFFF)) }, label = { Text("White") })
                                    FilterChip(selected = sub.textColorArgb == 0xFFFDE047, onClick = { viewModel.setSubtitleAppearance(sub.copy(textColorArgb = 0xFFFDE047)) }, label = { Text("Yellow") })
                                    FilterChip(selected = sub.bold, onClick = { viewModel.setSubtitleAppearance(sub.copy(bold = !sub.bold)) }, label = { Text("Bold") })
                                    FilterChip(selected = sub.overrideAssStyles, onClick = { viewModel.setSubtitleAppearance(sub.copy(overrideAssStyles = !sub.overrideAssStyles)) }, label = { Text("Override ASS") })
                                }
                            }
                        }
                    }

                    // 4. Audio
                    if (SettingsGroup.AUDIO in visibleGroups) {
                        item(key = SettingsGroup.AUDIO.name) {
                            SettingsCard(stringResource(SettingsGroup.AUDIO.titleRes)) {
                                ToggleRow("Auto-Apply Bluetooth Audio Delay", "Detects BT headsets (${prefs.bluetoothAudioDelayMs} ms)", prefs.autoApplyBluetoothDelay, viewModel::setAutoBtDelay)
                                Text("Bluetooth Delay Preset: ${prefs.bluetoothAudioDelayMs} ms", style = TabularLabelSmall)
                                Slider(value = prefs.bluetoothAudioDelayMs.toFloat(), onValueChange = { viewModel.setBtDelay((it.toLong() / 25L) * 25L) }, valueRange = -1000f..500f)
                                HorizontalDivider(color = LocalPranavColors.current.hairlineBorder)
                                Text("Hide Short Audio Clips: < ${prefs.junkAudioMinDurationSec}s", style = TabularLabelSmall)
                                Slider(value = prefs.junkAudioMinDurationSec.toFloat(), onValueChange = { viewModel.setJunkAudioSec(it.toInt()) }, valueRange = 0f..120f)
                                Text("${stringResource(R.string.feature_crossfade)}: ${if (prefs.musicCrossfadeSeconds == 0) "Off (Gapless)" else "${prefs.musicCrossfadeSeconds}s"}", style = TabularLabelSmall)
                                Slider(value = prefs.musicCrossfadeSeconds.toFloat(), onValueChange = { viewModel.setCrossfadeSec(it.toInt()) }, valueRange = 0f..12f)
                                HorizontalDivider(color = LocalPranavColors.current.hairlineBorder)
                                Text(stringResource(R.string.feature_replay_gain), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ReplayGainMode.entries.forEach { mode ->
                                        FilterChip(selected = prefs.replayGainMode == mode, onClick = { viewModel.setReplayGainMode(mode) }, label = { Text(mode.label) })
                                    }
                                }
                                if (prefs.replayGainMode != ReplayGainMode.OFF) {
                                    Text("ReplayGain Pre-Amp: %+.1f dB".format(prefs.replayGainPreAmpDb), style = TabularLabelSmall)
                                    Slider(value = prefs.replayGainPreAmpDb, onValueChange = { viewModel.setReplayGainPreAmpDb((it * 2f).toInt() / 2f) }, valueRange = -12f..12f)
                                }
                                Text("Music Visualizer", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FftVisualizerMode.entries.forEach { fm ->
                                        FilterChip(selected = prefs.fftVisualizerMode == fm, onClick = { viewModel.setFftVisualizerMode(fm) }, label = { Text(fm.label) })
                                    }
                                }
                                SettingsActionRow(
                                    Icons.Rounded.Visibility,
                                    "Lyrics Folder Access (SAF)",
                                    if (prefs.lyricsFolderUris.isEmpty()) "Grant a folder for automatic .lrc lyrics" else "${prefs.lyricsFolderUris.size} folder(s) granted · Tap to add",
                                    { lyricsFolderPicker.launch(null) },
                                )
                                prefs.lyricsFolderUris.forEach { uriStr ->
                                    Row(Modifier.fillMaxWidth().padding(start = 36.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(SafFolderScanner.friendlyFolderLabel(context, uriStr), style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                                        TextButton(onClick = { viewModel.removeLyricsFolder(uriStr) }) { Text("Remove") }
                                    }
                                }
                            }
                        }
                    }

                    // 5. Privacy
                    if (SettingsGroup.PRIVACY in visibleGroups) {
                        item(key = SettingsGroup.PRIVACY.name) {
                            SettingsCard(stringResource(SettingsGroup.PRIVACY.titleRes)) {
                                if (!prefs.vaultStealthMode) {
                                    SettingsActionRow(Icons.Rounded.Lock, "Open Hidden Vault", "AES-256 Keystore encrypted · PIN & Biometric", onOpenVault)
                                } else {
                                    Text(
                                        "Stealth Mode ON: Open Vault via your secret gesture or long-press Version below.",
                                        style = TabularLabelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                ToggleRow("Stealth Mode", "Hide Vault entry points from More & Settings", prefs.vaultStealthMode, viewModel::setVaultStealth)
                                ToggleRow("Fingerprint Unlock", "Allow biometric unlock alongside PIN", prefs.vaultBiometricEnabled, viewModel::setVaultBio)
                                Text("Vault Secret Gesture", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    VaultSecretGesture.entries.forEach { g ->
                                        FilterChip(selected = prefs.vaultSecretGesture == g, onClick = { viewModel.setVaultGesture(g) }, label = { Text(g.label) })
                                    }
                                }
                                HorizontalDivider(color = LocalPranavColors.current.hairlineBorder)
                                SettingsActionRow(Icons.Rounded.FolderOff, "Hidden Folders", "${state.hiddenFolders.size} folder(s) hidden", { showHiddenSheet = true })
                            }
                        }
                    }

                    // 6. Advanced (Diagnostics & HyperOS help live here per Phase 4)
                    if (SettingsGroup.ADVANCED in visibleGroups) {
                        item(key = SettingsGroup.ADVANCED.name) {
                            SettingsCard(stringResource(SettingsGroup.ADVANCED.titleRes)) {
                                SettingsActionRow(Icons.Rounded.Memory, "Diagnostics & Rust Self-Test", "Verify offline lock, DSP, subtitle parser & crash logs", onOpenDiagnostics)
                                SettingsActionRow(Icons.Rounded.Security, "HyperOS / Background Playback Help", "4-step battery & autostart guide", onOpenHyperOsGuard)
                                SettingsActionRow(Icons.Rounded.Description, stringResource(R.string.licences_title), "NextLib (GPL v3), Media3 & Rust", onOpenLicences)
                                SettingsActionRow(Icons.Rounded.Visibility, "Quick Start Onboarding", "Review app overview and media permission", onOpenQuickGuide)
                                SettingsActionRow(Icons.Rounded.TouchApp, "Gesture Cheat Sheet", "All current player & music gestures", onOpenGestureGuide)
                                HorizontalDivider(color = LocalPranavColors.current.hairlineBorder)
                                SettingsActionRow(Icons.Rounded.Backup, "1-Tap Quick Backup", if (prefs.lastBackupAt > 0L) "Last backup: ${((System.currentTimeMillis() - prefs.lastBackupAt) / 86_400_000L).coerceAtLeast(0L)} day(s) ago" else "Save history, playlists & settings to Documents/PranavPlayer/", viewModel::quickBackup)
                                SettingsActionRow(Icons.Rounded.Backup, "Export Backup File…", "Save .pranavbackup anywhere", { exportBackupPicker.launch("PranavPlayer_Backup.pranavbackup") })
                                SettingsActionRow(Icons.Rounded.Restore, "Restore Backup File…", "Remaps files safely across devices (excludes Vault)", { restoreBackupPicker.launch(arrayOf("*/*")) })
                                ToggleRow("Monthly Backup Reminder", "Remind when last backup is older than 30 days", prefs.monthlyBackupReminder, viewModel::setMonthlyBackupReminder)
                                HorizontalDivider(color = LocalPranavColors.current.hairlineBorder)
                                SettingsActionRow(Icons.Rounded.Refresh, "Rescan Media Library", "Refresh local videos & music", { onRescanLibrary(); viewModel.refreshCacheSize() })
                                SettingsActionRow(Icons.Rounded.CleaningServices, "Clear Thumbnail Cache", "Using ${FormatUtils.formatFileSize(state.cacheBytes)} / ${prefs.thumbnailCacheMaxMb} MB cap", viewModel::clearCache)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(100, 200, 400, 0).forEach { cap ->
                                        FilterChip(selected = prefs.thumbnailCacheMaxMb == cap, onClick = { viewModel.setThumbCacheMaxMb(cap) }, label = { Text(if (cap == 0) "Unlimited" else "$cap MB") })
                                    }
                                }
                                HorizontalDivider(color = LocalPranavColors.current.hairlineBorder)
                                ToggleRow("Experimental Features", "Show AutoTune, Offline Studio, Stats for Nerds & heavy shaders", prefs.experimentalFeaturesEnabled, viewModel::setExperimentalFeatures)
                                if (prefs.experimentalFeaturesEnabled) {
                                    SettingsActionRow(Icons.Rounded.AutoFixHigh, "Offline Media Studio", "Extract M4A audio, trim clips, duplicate finder & M3U", onOpenStudio)
                                }
                                SettingsActionRow(Icons.Rounded.Refresh, "Reset All Settings to Defaults", "Preserves Vault PIN & watch history", viewModel::resetToDefaults)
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
                                        .padding(vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text("Version", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", style = MaterialTheme.typography.labelLarge)
                                }
                                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Engine", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("Media3 ${MediaLibraryInfo.VERSION} + NextLib + Rust", style = TabularLabelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (skippedRestoreItems.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = viewModel::dismissSkippedRestore,
            title = { Text("Skipped Backup Items (${skippedRestoreItems.size})") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "These items could not be matched uniquely on this device and were skipped:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    skippedRestoreItems.take(50).forEach { name -> Text("• $name", style = TabularLabelSmall) }
                    if (skippedRestoreItems.size > 50) Text("…and ${skippedRestoreItems.size - 50} more", style = TabularLabelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = { TextButton(onClick = viewModel::dismissSkippedRestore) { Text("OK") } },
        )
    }

    if (showHiddenSheet) {
        ModalBottomSheet(onDismissRequest = { showHiddenSheet = false }, shape = PranavShapes.Sheet, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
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
        shape = PranavShapes.Card,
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
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = PranavSpace.MinTouchTarget).clickable(onClick = onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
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
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = PranavSpace.MinTouchTarget).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onChecked)
    }
}
