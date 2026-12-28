package com.pranavplayer.app.feature.music

import android.content.ComponentName
import android.content.Context
import android.graphics.ImageDecoder
import android.os.Bundle
import androidx.media3.inspector.MetadataRetriever
import androidx.media3.extractor.metadata.id3.BinaryFrame
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.vorbis.VorbisComment
import com.pranavplayer.app.core.database.VaultItemEntity
import androidx.media3.session.SessionCommand
import kotlinx.coroutines.Job
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.palette.graphics.Palette
import com.google.common.util.concurrent.ListenableFuture
import androidx.core.content.ContextCompat
import com.pranavplayer.app.core.database.AudioPlayStatDao
import com.pranavplayer.app.core.database.AudioTagOverrideDao
import com.pranavplayer.app.core.database.AudioTagOverrideEntity
import com.pranavplayer.app.core.database.HiddenFolderDao
import com.pranavplayer.app.core.database.HiddenFolderEntity
import com.pranavplayer.app.core.database.MusicFavoriteDao
import com.pranavplayer.app.core.database.LongAudioResumeDao
import com.pranavplayer.app.core.database.LongAudioResumeEntity
import com.pranavplayer.app.core.database.MusicFavoriteEntity
import com.pranavplayer.app.core.datastore.MusicQueueCheckpoint
import com.pranavplayer.app.core.datastore.PersistedQueueItem
import com.pranavplayer.app.core.datastore.FftVisualizerMode
import com.pranavplayer.app.core.datastore.FolderViewMode
import com.pranavplayer.app.core.datastore.UserPreferences
import com.pranavplayer.app.core.datastore.UserPreferencesRepository
import com.pranavplayer.app.core.media.MediaStoreRepository
import com.pranavplayer.app.core.media.MusicFolderItem
import com.pranavplayer.app.core.media.MusicTrack
import com.pranavplayer.app.core.media.PranavPlaybackService
import com.pranavplayer.app.core.media.ScopedStorageActionResult
import com.pranavplayer.app.core.media.ActiveMediaEngine
import com.pranavplayer.app.core.media.RuntimeEngineCoordinator
import com.pranavplayer.app.core.media.SafFolderScanner
import com.pranavplayer.app.core.media.StealthVaultManager
import com.pranavplayer.app.core.media.ThumbnailManager
import com.pranavplayer.core.nativebridge.AutotuneKey
import com.pranavplayer.core.nativebridge.AutotuneScale
import com.pranavplayer.core.nativebridge.DownmixMode
import com.pranavplayer.core.nativebridge.DspSettings
import com.pranavplayer.core.nativebridge.EqPreset
import com.pranavplayer.core.nativebridge.ParsedLyrics
import com.pranavplayer.core.nativebridge.RustMediaUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

/**
 * Pure JVM-testable ID3v2 USLT (Unsynchronized Lyrics) BinaryFrame parser (Phase 1, 3.2).
 * Format: [1 byte encoding] [3 bytes ISO-639-2 language] [null-terminated description] [lyrics text]
 * Encodings: 0 = ISO-8859-1, 1 = UTF-16 (with BOM), 2 = UTF-16BE, 3 = UTF-8.
 */
object Id3UsltParser {
    fun parseUsltFrame(data: ByteArray): String? {
        if (data.size < 5) return null
        val encoding = data[0].toInt() and 0xFF
        val descStart = 4 // skip encoding byte + 3 language bytes
        val isUtf16 = encoding == 1 || encoding == 2
        var textStart = -1
        if (isUtf16) {
            var i = descStart
            while (i + 1 < data.size) {
                if (data[i].toInt() == 0 && data[i + 1].toInt() == 0) {
                    textStart = i + 2
                    break
                }
                i += 2
            }
        } else {
            for (i in descStart until data.size) {
                if (data[i].toInt() == 0) {
                    textStart = i + 1
                    break
                }
            }
        }
        if (textStart !in 0 until data.size) return null
        val payload = data.copyOfRange(textStart, data.size)
        val charset = when (encoding) {
            0 -> Charsets.ISO_8859_1
            1 -> Charsets.UTF_16
            2 -> Charsets.UTF_16BE
            3 -> Charsets.UTF_8
            else -> return null
        }
        return runCatching {
            String(payload, charset).trim('\u0000', '\uFEFF', ' ', '\r', '\n')
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }
}

@Immutable
data class MusicPlayerUiState(
    val hasPermission: Boolean = false,
    val preferences: UserPreferences = UserPreferences(),
    val tracks: List<MusicTrack> = emptyList(),
    val folders: List<MusicFolderItem> = emptyList(),
    val favorites: List<MusicTrack> = emptyList(),
    val currentTrack: MusicTrack? = null,
    val queue: List<MusicTrack> = emptyList(),
    val currentQueueIndex: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val playbackSpeed: Float = 1.0f,
    val dspSettings: DspSettings = DspSettings(),
    val eqPreset: EqPreset = EqPreset.FLAT,
    val lyrics: ParsedLyrics = ParsedLyrics(),
    val ambientPrimary: Color = Color(0xFF1D4ED8),
    val ambientSecondary: Color = Color(0xFF0F766E),
    val sleepTimerEndMs: Long = 0L,
    val audioEnergy: Float = 0f,
    val fftBins: List<Float> = emptyList(),
)

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class MusicControllerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mediaStoreRepository: MediaStoreRepository,
    private val musicFavoriteDao: MusicFavoriteDao,
    private val hiddenFolderDao: HiddenFolderDao,
    private val prefsRepo: UserPreferencesRepository,
    private val stealthVaultManager: StealthVaultManager,
    private val longAudioResumeDao: LongAudioResumeDao,
    private val audioTagOverrideDao: AudioTagOverrideDao,
    private val audioPlayStatDao: AudioPlayStatDao,
    private val thumbnailManager: ThumbnailManager,
    private val engineCoordinator: RuntimeEngineCoordinator,
) : ViewModel() {

    private val hasPermFlow = MutableStateFlow(false)
    private val refreshFlow = MutableStateFlow(0L)
    private val queueFlow = MutableStateFlow<List<MusicTrack>>(emptyList())
    private val currentTrackFlow = MutableStateFlow<MusicTrack?>(null)
    private val currentIndexFlow = MutableStateFlow(-1)
    private val isPlayingFlow = MutableStateFlow(false)
    private val positionFlow = MutableStateFlow(0L)
    private val durationFlow = MutableStateFlow(0L)
    private val shuffleFlow = MutableStateFlow(false)
    private val repeatFlow = MutableStateFlow(Player.REPEAT_MODE_OFF)
    private val speedFlow = MutableStateFlow(1.0f)
    private val dspFlow = MutableStateFlow(DspSettings())
    private val presetFlow = MutableStateFlow(EqPreset.FLAT)
    private val lyricsFlow = MutableStateFlow(ParsedLyrics())
    private val ambientColorsFlow = MutableStateFlow(Color(0xFF1D4ED8) to Color(0xFF0F766E))
    private val audioEnergyFlow = MutableStateFlow(0f)
    private val fftBinsFlow = MutableStateFlow<List<Float>>(List(32) { 0f })
    private val visualizerVisibleFlow = MutableStateFlow(false)

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 12)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var pendingControllerAction: ((MediaController) -> Unit)? = null
    private var isConnectingController: Boolean = false
    private var lyricsJob: Job? = null
    @Volatile
    private var hasLoadedAudioOnce: Boolean = false

    @Volatile
    private var lastLoadedAudio: List<MusicTrack> = emptyList()

    private val rawAudioFlow = combine(
        hasPermFlow,
        refreshFlow,
        prefsRepo.preferencesFlow,
        engineCoordinator.activeEngine,
    ) { g, _, p, engine -> Triple(g, p.junkAudioMinDurationSec, engine == ActiveMediaEngine.VIDEO) }
        .flatMapLatest { (granted, minSec, pausedForVideo) ->
            when {
                !granted -> flowOf(emptyList())
                pausedForVideo && hasLoadedAudioOnce -> flowOf(lastLoadedAudio) // Pause Music ContentObserver only after initial load
                else -> mediaStoreRepository.observeAudioChanges().debounce(150L).mapLatest {
                    mediaStoreRepository.queryAllAudio(minDurationSec = minSec).also { lastLoadedAudio = it; hasLoadedAudioOnce = true }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(15_000L), emptyList())

    private val metaOverridesFlow = combine(
        audioTagOverrideDao.observeAll(),
        audioPlayStatDao.observeAll(),
    ) { tags, stats -> tags.associateBy { it.mediaKey } to stats.associateBy { it.mediaKey } }

    private val libraryFlow = combine(
        rawAudioFlow,
        musicFavoriteDao.observeKeys(),
        hiddenFolderDao.observeByType("MUSIC"),
        prefsRepo.preferencesFlow,
        metaOverridesFlow,
    ) { tracks, favKeys, hidden, prefs, (tagMap, statMap) ->
        val favSet = favKeys.toSet()
        val hiddenSet = hidden.map { it.folderPath }.toSet()
        val visible = tracks.filterNot { it.folderPath in hiddenSet }.map { t ->
            val ov = tagMap[t.mediaKey]
            val st = statMap[t.mediaKey]
            t.copy(
                title = ov?.title?.takeIf { it.isNotBlank() } ?: t.title,
                artist = ov?.artist?.takeIf { it.isNotBlank() } ?: t.artist,
                album = ov?.album?.takeIf { it.isNotBlank() } ?: t.album,
                year = ov?.year ?: t.year,
                trackNumber = ov?.trackNumber ?: t.trackNumber,
                genre = ov?.genre ?: t.genre,
                customThumbnailPath = ov?.customCoverPath ?: t.customThumbnailPath,
                isFavorite = t.mediaKey in favSet,
                playCount = st?.playCount ?: 0,
                lastPlayedAt = st?.lastPlayedAt ?: 0L,
            )
        }
        val folders = visible.groupBy { it.folderPath }.mapNotNull { (path, list) ->
            val head = list.firstOrNull() ?: return@mapNotNull null
            MusicFolderItem(head.folderName, path, list.size, list.sumOf { it.sizeBytes }, head.albumArtUri)
        }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
        Triple(visible, folders, prefs)
    }

    private val playbackCoreFlow = combine(
        currentTrackFlow,
        queueFlow,
        currentIndexFlow,
        isPlayingFlow,
        combine(positionFlow, durationFlow) { p, d -> p to d },
    ) { cur, q, idx, playing, (pos, dur) ->
        PlaybackCore(cur, q, idx, playing, pos, dur)
    }

    private val tuningFlow = combine(
        combine(shuffleFlow, repeatFlow, speedFlow) { sh, rp, sp -> Triple(sh, rp, sp) },
        combine(dspFlow, presetFlow) { d, pr -> d to pr },
        lyricsFlow,
        ambientColorsFlow,
        combine(PranavPlaybackService.sleepTimerEndMs, audioEnergyFlow) { sl, en -> sl to en },
    ) { (sh, rp, sp), (dsp, preset), lyr, amb, (sleep, energy) ->
        PlaybackTuning(sh, rp, sp, dsp, preset, lyr, amb.first, amb.second, sleep, energy)
    }

    val uiState: StateFlow<MusicPlayerUiState> = combine(
        hasPermFlow,
        libraryFlow,
        playbackCoreFlow,
        tuningFlow,
        fftBinsFlow,
    ) { hasPerm, (tracks, folders, prefs), core, tune, fftBins ->
        MusicPlayerUiState(
            hasPermission = hasPerm,
            preferences = prefs,
            tracks = tracks,
            folders = folders,
            favorites = tracks.filter { it.isFavorite },
            currentTrack = core.currentTrack,
            queue = core.queue,
            currentQueueIndex = core.index,
            isPlaying = core.isPlaying,
            positionMs = core.posMs,
            durationMs = core.durMs,
            shuffleEnabled = tune.shuffle,
            repeatMode = tune.repeat,
            playbackSpeed = tune.speed,
            dspSettings = tune.dsp,
            eqPreset = tune.preset,
            lyrics = tune.lyrics,
            ambientPrimary = tune.ambientPrimary,
            ambientSecondary = tune.ambientSecondary,
            sleepTimerEndMs = tune.sleepEndMs,
            audioEnergy = tune.audioEnergy,
            fftBins = fftBins,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(15_000L), MusicPlayerUiState())

    init {
        engineCoordinator.registerMusicTeardown {
            viewModelScope.launch(Dispatchers.Main.immediate) {
                runCatching {
                    val ctrl = mediaController?.takeIf { it.isConnected }
                    val pos = ctrl?.currentPosition?.coerceAtLeast(0L) ?: positionFlow.value
                    persistMusicCheckpoint(pos)
                    ctrl?.pause()
                    ctrl?.clearMediaItems()
                    isPlayingFlow.value = false
                }
            }
        }
        restoreSavedQueueForMiniPlayer()
        connectToPlaybackService()
        viewModelScope.launch {
            prefsRepo.preferencesFlow.collect { prefs ->
                val cur = dspFlow.value
                val synced = cur.copy(
                    eqBandsDb = prefs.eqBandsDb,
                    bassBoostDb = prefs.bassBoostDb,
                    nightMode = prefs.nightMode,
                    downmixMode = prefs.downmixMode,
                    autotuneStrengthPercent = if (prefs.experimentalFeaturesEnabled) prefs.autotuneStrengthPercent else 0,
                    autotuneKey = prefs.autotuneKey,
                    autotuneScale = prefs.autotuneScale,
                    autotuneRetuneSpeedPercent = prefs.autotuneRetuneSpeedPercent,
                )
                dspFlow.value = synced
                presetFlow.value = prefs.eqPreset
                PranavPlaybackService.sharedAudioProcessor.updateSettings(synced)
            }
        }
        // Phase 2 (#16): Poll position/FFT ONLY while music is actively playing (0% CPU when paused)
        viewModelScope.launch {
            isPlayingFlow.collect { playing ->
                if (!playing) {
                    audioEnergyFlow.value = 0f
                    return@collect
                }
                while (isPlayingFlow.value) {
                    val ctrl = mediaController?.takeIf { it.isConnected }
                    if (ctrl != null) runCatching {
                        val pos = ctrl.currentPosition.coerceAtLeast(0L)
                        val dur = ctrl.duration.coerceAtLeast(0L)
                        positionFlow.value = pos
                        if (dur > 0L) durationFlow.value = dur
                        val wantFft = ctrl.isPlaying && visualizerVisibleFlow.value && uiState.value.preferences.fftVisualizerMode != FftVisualizerMode.OFF
                        audioEnergyFlow.value = if (ctrl.isPlaying) {
                            PranavPlaybackService.sharedAudioProcessor.latestAudioEnergy()
                        } else 0f
                        if (wantFft) {
                            fftBinsFlow.value = PranavPlaybackService.sharedAudioProcessor.latestFftBins().toList()
                        }
                    }
                    delay(250L)
                }
            }
        }
    }

    private fun withConnectedController(action: (MediaController) -> Unit) {
        val ctrl = mediaController?.takeIf { it.isConnected }
        if (ctrl != null) {
            runCatching { action(ctrl) }
        } else {
            pendingControllerAction = action
            connectToPlaybackService()
        }
    }

    private fun connectToPlaybackService() {
        val existing = mediaController
        if (existing != null && existing.isConnected) {
            pendingControllerAction?.let { act ->
                pendingControllerAction = null
                runCatching { act(existing) }
            }
            return
        }
        if (isConnectingController) return
        isConnectingController = true
        controllerFuture?.let { runCatching { MediaController.releaseFuture(it) } }
        val token = SessionToken(context, ComponentName(context, PranavPlaybackService::class.java))
        val future = MediaController.Builder(context, token)
            .setListener(object : MediaController.Listener {
                override fun onDisconnected(controller: MediaController) {
                    if (mediaController === controller) {
                        mediaController = null
                        isPlayingFlow.value = false
                    }
                }
            })
            .buildAsync()
        controllerFuture = future
        future.addListener({
            isConnectingController = false
            runCatching {
                val ctrl = future.get()
                mediaController = ctrl
                syncFromController(ctrl)
                ctrl.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(playing: Boolean) {
                        isPlayingFlow.value = playing
                        if (!playing) persistMusicCheckpoint(ctrl.currentPosition.coerceAtLeast(0L))
                    }
                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        syncFromController(ctrl)
                    }
                    override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
                        speedFlow.value = playbackParameters.speed
                    }
                    override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) { shuffleFlow.value = shuffleModeEnabled }
                    override fun onRepeatModeChanged(repeatMode: Int) { repeatFlow.value = repeatMode }
                })
                pendingControllerAction?.let { act ->
                    pendingControllerAction = null
                    runCatching { act(ctrl) }
                }
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun syncFromController(ctrl: MediaController) {
        isPlayingFlow.value = ctrl.isPlaying
        shuffleFlow.value = ctrl.shuffleModeEnabled
        repeatFlow.value = ctrl.repeatMode
        speedFlow.value = ctrl.playbackParameters.speed.coerceIn(0.5f, 2.0f)
        positionFlow.value = ctrl.currentPosition.coerceAtLeast(0L)
        if (ctrl.duration > 0L) durationFlow.value = ctrl.duration
        if (ctrl.mediaItemCount > 0) {
            val libraryByKey = lastLoadedAudio.associateBy { it.mediaKey }
            val existingByKey = queueFlow.value.associateBy { it.mediaKey }
            val syncedQueue = (0 until ctrl.mediaItemCount).map { i ->
                val mi = ctrl.getMediaItemAt(i)
                val key = mi.mediaId.ifBlank { mi.localConfiguration?.uri?.toString().orEmpty() }
                libraryByKey[key] ?: existingByKey[key] ?: MusicTrack(
                    id = key.hashCode().toLong(),
                    mediaKey = key,
                    uri = mi.localConfiguration?.uri ?: Uri.EMPTY,
                    title = mi.mediaMetadata.title?.toString().orEmpty().ifBlank { "Track" },
                    artist = mi.mediaMetadata.artist?.toString().orEmpty().ifBlank { "Unknown Artist" },
                    album = mi.mediaMetadata.albumTitle?.toString().orEmpty(),
                    albumId = -1L,
                    albumArtUri = mi.mediaMetadata.artworkUri ?: Uri.EMPTY,
                    displayName = mi.mediaMetadata.title?.toString().orEmpty().ifBlank { "Track" },
                    folderName = "Music",
                    folderPath = "Music",
                    durationMs = if (i == ctrl.currentMediaItemIndex) ctrl.duration.coerceAtLeast(0L) else 0L,
                    sizeBytes = 0L,
                    isVaultItem = mi.mediaMetadata.title?.toString() == "Private Audio",
                )
            }
            val idx = ctrl.currentMediaItemIndex.coerceIn(0, syncedQueue.lastIndex)
            val prevKey = currentTrackFlow.value?.mediaKey
            queueFlow.value = syncedQueue
            currentIndexFlow.value = idx
            val curTrack = syncedQueue[idx]
            currentTrackFlow.value = curTrack
            if (curTrack.mediaKey != prevKey) {
                loadLyricsAndAmbientColors(curTrack)
            }
        }
    }

    fun onPermissionChanged(granted: Boolean) {
        if (hasPermFlow.value != granted) {
            hasPermFlow.value = granted
            if (granted) refresh()
        }
    }

    fun refresh() { refreshFlow.value = System.currentTimeMillis() }

    fun playTracks(tracks: List<MusicTrack>, startIndex: Int = 0, shuffle: Boolean = false) {
        if (tracks.isEmpty()) return
        engineCoordinator.activateMusicEngine()
        val safeIdx = startIndex.coerceIn(0, tracks.lastIndex)
        val target = tracks[safeIdx]
        queueFlow.value = tracks
        currentIndexFlow.value = safeIdx
        currentTrackFlow.value = target
        loadLyricsAndAmbientColors(target)

        viewModelScope.launch {
            val resumeMs = if (target.durationMs >= LONG_AUDIO_THRESHOLD_MS) {
                longAudioResumeDao.getByKey(target.mediaKey)?.positionMs?.coerceIn(0L, (target.durationMs - 5_000L).coerceAtLeast(0L)) ?: 0L
            } else 0L
            val mediaItems = tracks.map(::toMediaItem)
            withConnectedController { ctrl ->
                ctrl.setMediaItems(mediaItems, safeIdx, resumeMs)
                ctrl.shuffleModeEnabled = shuffle
                ctrl.prepare()
                ctrl.play()
                persistMusicCheckpoint(resumeMs)
            }
        }
    }

    private fun restoreSavedQueueForMiniPlayer() = viewModelScope.launch(Dispatchers.IO) {
        val cp = prefsRepo.loadMusicQueueCheckpoint() ?: return@launch
        if (cp.items.isEmpty() || currentTrackFlow.value != null) return@launch
        val restored = cp.items.mapIndexed { idx, it ->
            MusicTrack(
                id = idx.toLong(),
                mediaKey = it.mediaKey,
                uri = Uri.parse(it.uri),
                title = it.title,
                artist = it.artist,
                album = it.album,
                albumId = -1L,
                albumArtUri = it.albumArtUri.takeIf { s -> s.isNotBlank() }?.let(Uri::parse) ?: Uri.EMPTY,
                displayName = it.title,
                folderName = "Music",
                folderPath = "Music",
                durationMs = it.durationMs,
                sizeBytes = 0L,
                isVaultItem = it.isVaultItem,
            )
        }
        val idx = cp.currentIndex.coerceIn(0, restored.lastIndex)
        queueFlow.value = restored
        currentIndexFlow.value = idx
        currentTrackFlow.value = restored[idx]
        positionFlow.value = cp.positionMs
        durationFlow.value = restored[idx].durationMs
        shuffleFlow.value = cp.shuffleEnabled
        repeatFlow.value = cp.repeatMode
        speedFlow.value = cp.playbackSpeed
        loadLyricsAndAmbientColors(restored[idx])
    }

    private fun persistMusicCheckpoint(posMs: Long) {
        val q = queueFlow.value
        val idx = currentIndexFlow.value
        val cur = currentTrackFlow.value ?: return
        if (q.isEmpty() || idx !in q.indices) return
        val cp = MusicQueueCheckpoint(
            items = q.map {
                PersistedQueueItem(
                    mediaKey = it.mediaKey,
                    uri = it.uri.toString(),
                    title = it.title,
                    artist = it.artist,
                    album = it.album,
                    albumArtUri = it.albumArtUri.toString(),
                    durationMs = it.durationMs,
                    isVaultItem = it.isVaultItem,
                )
            },
            currentIndex = idx,
            positionMs = posMs.coerceAtLeast(0L),
            shuffleEnabled = shuffleFlow.value,
            repeatMode = repeatFlow.value,
            playbackSpeed = speedFlow.value,
            updatedAt = System.currentTimeMillis(),
        )
        viewModelScope.launch(Dispatchers.IO) {
            prefsRepo.saveMusicQueueCheckpoint(cp)
            val dur = durationFlow.value.coerceAtLeast(cur.durationMs)
            if (!cur.isVaultItem && dur >= LONG_AUDIO_THRESHOLD_MS) {
                longAudioResumeDao.upsert(
                    LongAudioResumeEntity(cur.mediaKey, cur.uri.toString(), cur.title, dur, posMs.coerceAtLeast(0L), System.currentTimeMillis())
                )
            }
        }
    }

    private fun syncMusicOffload(dsp: DspSettings, forceDisableForFft: Boolean = false) {
        val ctrl = mediaController?.takeIf { it.isConnected } ?: return
        val fftNeedsPcm = forceDisableForFft || (visualizerVisibleFlow.value && uiState.value.preferences.fftVisualizerMode != FftVisualizerMode.OFF)
        val mode = if (dsp.isFlatBypass && !fftNeedsPcm) {
            TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
        } else {
            TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED
        }
        ctrl.trackSelectionParameters = ctrl.trackSelectionParameters.buildUpon()
            .setAudioOffloadPreferences(
                TrackSelectionParameters.AudioOffloadPreferences.Builder()
                    .setAudioOffloadMode(mode)
                    .setIsGaplessSupportRequired(true)
                    .build()
            )
            .build()
    }

    companion object {
        private const val LONG_AUDIO_THRESHOLD_MS = 15L * 60L * 1000L // 15 minutes
    }

    fun playVideoAsAudio(uri: String, title: String, startPositionMs: Long, isVaultItem: Boolean = false) {
        engineCoordinator.activateMusicEngine()
        val syntheticTrack = MusicTrack(
            id = uri.hashCode().toLong(),
            mediaKey = uri,
            uri = Uri.parse(uri),
            title = if (isVaultItem) "Private Audio" else title,
            artist = if (isVaultItem) "Pranav Vault" else "Video Audio",
            album = "Background Playback",
            albumId = -1L,
            albumArtUri = Uri.EMPTY,
            displayName = title,
            folderName = "Video",
            folderPath = "Video",
            durationMs = 0L,
            sizeBytes = 0L,
            isVaultItem = isVaultItem,
        )
        queueFlow.value = listOf(syntheticTrack)
        currentIndexFlow.value = 0
        currentTrackFlow.value = syntheticTrack
        withConnectedController { ctrl ->
            ctrl.setMediaItem(toMediaItem(syntheticTrack), startPositionMs.coerceAtLeast(0L))
            ctrl.prepare()
            ctrl.play()
        }
    }

    fun addPlayNext(track: MusicTrack) {
        withConnectedController { ctrl ->
            val cur = queueFlow.value.toMutableList()
            val insertAt = (ctrl.currentMediaItemIndex + 1).coerceIn(0, minOf(cur.size, ctrl.mediaItemCount))
            cur.add(insertAt, track)
            queueFlow.value = cur
            ctrl.addMediaItem(insertAt, toMediaItem(track))
            viewModelScope.launch { _messages.emit("Queued \"${track.title}\" next") }
        }
    }

    fun removeQueueItem(index: Int) {
        val ctrl = mediaController?.takeIf { it.isConnected } ?: return
        val cur = queueFlow.value.toMutableList()
        if (index !in cur.indices || index >= ctrl.mediaItemCount) return
        cur.removeAt(index)
        queueFlow.value = cur
        runCatching { ctrl.removeMediaItem(index) }
    }

    fun moveQueueItem(from: Int, to: Int) {
        val ctrl = mediaController?.takeIf { it.isConnected } ?: return
        val cur = queueFlow.value.toMutableList()
        if (from !in cur.indices || to !in cur.indices || from == to || from >= ctrl.mediaItemCount || to >= ctrl.mediaItemCount) return
        val item = cur.removeAt(from)
        cur.add(to, item)
        queueFlow.value = cur
        runCatching { ctrl.moveMediaItem(from, to) }
    }

    fun jumpToQueueIndex(index: Int) {
        val ctrl = mediaController?.takeIf { it.isConnected } ?: return
        if (index in queueFlow.value.indices && index < ctrl.mediaItemCount) {
            runCatching {
                ctrl.seekTo(index, 0L)
                ctrl.play()
            }
        }
    }

    fun togglePlayPause() {
        withConnectedController { ctrl ->
        if (ctrl.mediaItemCount == 0 && queueFlow.value.isNotEmpty()) {
            val idx = currentIndexFlow.value.coerceIn(0, queueFlow.value.lastIndex)
            ctrl.setMediaItems(queueFlow.value.map(::toMediaItem), idx, positionFlow.value.coerceAtLeast(0L))
            ctrl.shuffleModeEnabled = shuffleFlow.value
            ctrl.repeatMode = repeatFlow.value
            ctrl.playbackParameters = PlaybackParameters(speedFlow.value)
            ctrl.prepare()
            ctrl.play()
            return@withConnectedController
        }
        if (ctrl.isPlaying) {
            ctrl.pause()
            engineCoordinator.markMusicIdle()
        } else {
            engineCoordinator.activateMusicEngine()
            ctrl.play()
        }
        }
    }

    fun skipNext() { mediaController?.seekToNextMediaItem() }
    fun skipPrevious() { mediaController?.seekToPreviousMediaItem() }
    fun seekTo(ms: Long) { mediaController?.seekTo(ms.coerceAtLeast(0L)) }

    fun toggleShuffle() {
        val ctrl = mediaController ?: return
        ctrl.shuffleModeEnabled = !ctrl.shuffleModeEnabled
    }

    fun cycleRepeat() {
        val ctrl = mediaController ?: return
        ctrl.repeatMode = when (ctrl.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        speedFlow.value = clamped
        mediaController?.playbackParameters = PlaybackParameters(clamped)
    }

    fun updateDsp(updated: DspSettings, preset: EqPreset) {
        dspFlow.value = updated
        presetFlow.value = preset
        PranavPlaybackService.sharedAudioProcessor.updateSettings(updated)
        syncMusicOffload(updated)
        viewModelScope.launch {
            prefsRepo.setDsp(preset, updated.eqBandsDb, updated.bassBoostDb, updated.nightMode, updated.downmixMode)
        }
    }

    fun setVisualizerVisible(visible: Boolean) {
        visualizerVisibleFlow.value = visible
        val args = Bundle().apply { putBoolean(PranavPlaybackService.EXTRA_VISUALIZER_VISIBLE, visible) }
        mediaController?.takeIf { it.isConnected }?.sendCustomCommand(
            SessionCommand(PranavPlaybackService.COMMAND_SET_VISUALIZER_VISIBLE, Bundle.EMPTY),
            args,
        )
        if (!visible) {
            PranavPlaybackService.sharedAudioProcessor.setFftVisualizerActive(false)
            fftBinsFlow.value = List(32) { 0f }
        }
    }

    fun cycleFftVisualizerMode() = viewModelScope.launch {
        val modes = FftVisualizerMode.entries
        val cur = uiState.value.preferences.fftVisualizerMode
        val next = modes[(modes.indexOf(cur) + 1) % modes.size]
        prefsRepo.setFftVisualizerMode(next)
    }

    fun updateAutotune(
        strengthPercent: Int = dspFlow.value.autotuneStrengthPercent,
        key: AutotuneKey = dspFlow.value.autotuneKey,
        scale: AutotuneScale = dspFlow.value.autotuneScale,
        retuneSpeedPercent: Int = dspFlow.value.autotuneRetuneSpeedPercent,
    ) {
        val updated = dspFlow.value.copy(
            autotuneStrengthPercent = strengthPercent.coerceIn(0, 100),
            autotuneKey = key,
            autotuneScale = scale,
            autotuneRetuneSpeedPercent = retuneSpeedPercent.coerceIn(0, 100),
        )
        dspFlow.value = updated
        PranavPlaybackService.sharedAudioProcessor.updateSettings(updated)
        syncMusicOffload(updated)
        viewModelScope.launch {
            prefsRepo.setAutotune(updated.autotuneStrengthPercent, updated.autotuneKey, updated.autotuneScale, updated.autotuneRetuneSpeedPercent)
        }
    }

    fun setVocalReductionPercent(percent: Int) {
        val updated = dspFlow.value.copy(vocalReductionPercent = percent.coerceIn(0, 100))
        dspFlow.value = updated
        PranavPlaybackService.sharedAudioProcessor.updateSettings(updated)
        syncMusicOffload(updated)
    }

    fun setSleepTimerMinutes(minutes: Int) {
        withConnectedController { ctrl ->
            if (minutes <= 0) {
                ctrl.sendCustomCommand(SessionCommand(PranavPlaybackService.COMMAND_CANCEL_SLEEP_TIMER, Bundle.EMPTY), Bundle.EMPTY)
            } else {
                val args = Bundle().apply { putInt(PranavPlaybackService.EXTRA_SLEEP_MINUTES, minutes) }
                ctrl.sendCustomCommand(SessionCommand(PranavPlaybackService.COMMAND_SET_SLEEP_TIMER, Bundle.EMPTY), args)
            }
        }
        viewModelScope.launch { _messages.emit(if (minutes <= 0) "Sleep timer cancelled" else "Sleep timer set for ${minutes}m") }
    }

    fun toggleFavorite(track: MusicTrack) = viewModelScope.launch {
        if (track.isFavorite) musicFavoriteDao.remove(track.mediaKey)
        else musicFavoriteDao.upsert(MusicFavoriteEntity(track.mediaKey, track.uri.toString(), track.title, track.artist, track.album, track.durationMs))
    }

    fun toggleMusicFolderViewMode() = viewModelScope.launch {
        val next = if (uiState.value.preferences.musicFolderViewMode == FolderViewMode.FLAT) FolderViewMode.TREE else FolderViewMode.FLAT
        prefsRepo.setMusicFolderViewMode(next)
    }

    fun hideMusicFolder(folder: MusicFolderItem) = viewModelScope.launch {
        hiddenFolderDao.hide(HiddenFolderEntity(folder.path, folder.name, mediaType = "MUSIC"))
        _messages.emit("Hidden music folder \"${folder.name}\"")
    }

    fun saveAudioTagOverride(
        track: MusicTrack,
        title: String,
        artist: String,
        album: String,
        year: Int?,
        trackNumber: Int?,
        genre: String?,
        newCoverUri: Uri?,
    ) = viewModelScope.launch(Dispatchers.IO) {
        val coverPath = if (newCoverUri != null) {
            thumbnailManager.saveCustomThumbnailFromGallery("audio_cover_${track.mediaKey}", "ALBUM", newCoverUri).getOrNull()
        } else {
            audioTagOverrideDao.getByKey(track.mediaKey)?.customCoverPath ?: track.customThumbnailPath
        }
        // Best-effort MediaStore metadata update (falls back silently to Room override on Scoped Storage restrictions)
        runCatching {
            val cv = android.content.ContentValues().apply {
                put(MediaStore.Audio.Media.TITLE, title)
                put(MediaStore.Audio.Media.ARTIST, artist)
                put(MediaStore.Audio.Media.ALBUM, album)
                if (year != null) put(MediaStore.Audio.Media.YEAR, year)
                if (trackNumber != null) put(MediaStore.Audio.Media.TRACK, trackNumber)
            }
            context.contentResolver.update(track.uri, cv, null, null)
        }
        audioTagOverrideDao.upsert(
            AudioTagOverrideEntity(
                mediaKey = track.mediaKey,
                title = title,
                artist = artist,
                album = album,
                year = year,
                trackNumber = trackNumber,
                genre = genre,
                customCoverPath = coverPath,
                updatedAt = System.currentTimeMillis(),
            )
        )
        _messages.emit("Saved tags for \"$title\"")
    }

    fun resetAudioTagOverride(mediaKey: String) = viewModelScope.launch(Dispatchers.IO) {
        audioTagOverrideDao.deleteByKey(mediaKey)
        thumbnailManager.resetCustomThumbnail("audio_cover_$mediaKey")
        _messages.emit("Tag overrides cleared")
    }

    private var pendingAudioVaultMove: Pair<MusicTrack, VaultItemEntity>? = null
    private val audioVaultLock = Any()

    private suspend fun purgeAudioReferences(mediaKey: String) {
        musicFavoriteDao.remove(mediaKey)
        longAudioResumeDao.deleteByKey(mediaKey)
    }

    fun hideTrackToVault(track: MusicTrack, onNeedsDeleteIntent: (android.content.IntentSender) -> Unit) = viewModelScope.launch(Dispatchers.IO) {
        val entity = stealthVaultManager.hideAudio(track).getOrNull()
        if (entity == null) {
            _messages.emit("Could not move \"${track.title}\" to Stealth Vault")
            return@launch
        }
        when (val del = mediaStoreRepository.requestDelete(listOf(track.uri))) {
            is ScopedStorageActionResult.NeedsUserPermission -> {
                val previous = synchronized(audioVaultLock) {
                    val prev = pendingAudioVaultMove
                    pendingAudioVaultMove = track to entity
                    prev
                }
                if (previous != null) {
                    stealthVaultManager.deletePermanently(previous.second)
                }
                _messages.emit("Confirm removing public copy to finish moving to Vault.")
                withContext(Dispatchers.Main) { onNeedsDeleteIntent(del.intentSender) }
            }
            is ScopedStorageActionResult.Success -> {
                purgeAudioReferences(track.mediaKey)
                refresh()
                _messages.emit("Moved \"${track.title}\" to Stealth Vault")
            }
            is ScopedStorageActionResult.Error -> {
                stealthVaultManager.deletePermanently(entity)
                _messages.emit("Move to Vault cancelled (${del.message})")
            }
        }
    }

    fun onPendingAudioVaultDeleteResult(approved: Boolean) = viewModelScope.launch(Dispatchers.IO) {
        val staged = synchronized(audioVaultLock) {
            val cur = pendingAudioVaultMove
            pendingAudioVaultMove = null
            cur
        } ?: return@launch
        val (track, entity) = staged
        if (approved) {
            purgeAudioReferences(track.mediaKey)
            refresh()
            _messages.emit("Moved \"${track.title}\" to Stealth Vault")
        } else {
            stealthVaultManager.deletePermanently(entity)
            _messages.emit("Move to Vault cancelled — original track kept")
        }
    }

    fun grantLyricsFolder(treeUri: Uri) = viewModelScope.launch(Dispatchers.IO) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(treeUri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        prefsRepo.addLyricsFolderUri(treeUri.toString())
        _messages.emit("Lyrics folder granted: ${SafFolderScanner.friendlyFolderLabel(context, treeUri.toString())}")
        currentTrackFlow.value?.let { loadLyricsAndAmbientColors(it) }
    }

    fun importLyricsFile(uri: Uri) = viewModelScope.launch(Dispatchers.IO) {
        val result = runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { inp ->
                val raw = inp.readBytes()
                require(raw.isNotEmpty()) { "Lyrics file is empty." }
                require(raw.size <= 2 * 1024 * 1024) { "Lyrics file is too large (max 2 MB)." }
                raw
            } ?: error("Could not open selected lyrics file.")
            val parsed = RustMediaUtils.parseLyrics(bytes)
            require(parsed.lines.isNotEmpty()) { "No readable lyrics found in file." }
            parsed
        }
        result.fold(
            onSuccess = { parsed ->
                lyricsFlow.value = parsed
                _messages.emit("Loaded ${parsed.lines.size} lyric line(s)")
            },
            onFailure = { err ->
                _messages.emit("Could not import lyrics: ${err.message ?: "invalid file"}")
            },
        )
    }

    private fun autoplaySimilarTrack() {
        val cur = currentTrackFlow.value ?: return
        val all = uiState.value.tracks
        val candidates = all.filter { it.mediaKey != cur.mediaKey && (it.folderPath == cur.folderPath || it.artist == cur.artist) }
            .ifEmpty { all.filter { it.mediaKey != cur.mediaKey } }
        val next = candidates.randomOrNull() ?: return
        playTracks(listOf(next), 0)
    }

    private fun loadLyricsAndAmbientColors(track: MusicTrack) {
        lyricsJob?.cancel()
        lyricsJob = viewModelScope.launch(Dispatchers.IO) {
            // 1. Look for matching .lrc sidecar file next to track, then read real ID3 USLT / Vorbis LYRICS tags
            var parsed = ParsedLyrics()
            if (!track.absolutePath.isNullOrBlank()) {
                val f = File(track.absolutePath)
                val lrc = File(f.parentFile, "${f.nameWithoutExtension}.lrc")
                if (lrc.exists() && lrc.canRead()) {
                    runCatching { parsed = RustMediaUtils.parseLyrics(lrc.readBytes()) }
                }
            }
            if (parsed.lines.isEmpty()) {
                val grantedLyricsFolders = uiState.value.preferences.lyricsFolderUris
                if (grantedLyricsFolders.isNotEmpty()) {
                    val safUri = SafFolderScanner.findLyricsInGrantedFolders(context, grantedLyricsFolders, track.displayName, track.title)
                    if (safUri != null) {
                        runCatching {
                            context.contentResolver.openInputStream(safUri)?.use { inp ->
                                parsed = RustMediaUtils.parseLyrics(inp.readBytes())
                            }
                        }
                    }
                }
            }
            if (parsed.lines.isEmpty() && track.uri != Uri.EMPTY) {
                val embedded = extractEmbeddedLyrics(track.uri)
                if (!embedded.isNullOrBlank()) {
                    runCatching { parsed = RustMediaUtils.parseLyrics(embedded.toByteArray(Charsets.UTF_8)) }
                }
            }
            lyricsFlow.value = parsed

            // 2. Extract dominant + vibrant colors for ultra-lightweight Adreno 619 ambient Canvas gradient
            val paletteColors = if (track.albumArtUri == Uri.EMPTY) (Color(0xFF1D4ED8) to Color(0xFF0F766E)) else runCatching {
                val bmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, track.albumArtUri)) { dec, _, _ ->
                        dec.setTargetSize(96, 96)
                        dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    }
                } else {
                    @Suppress("DEPRECATION")
                    MediaStore.Images.Media.getBitmap(context.contentResolver, track.albumArtUri)
                }
                val p = Palette.from(bmp).maximumColorCount(8).generate()
                val c1 = Color(p.getVibrantColor(p.getDominantColor(0xFF1E3A8A.toInt())))
                val c2 = Color(p.getDarkVibrantColor(p.getMutedColor(0xFF0F766E.toInt())))
                c1 to c2
            }.getOrDefault(Color(0xFF1D4ED8) to Color(0xFF0F766E))
            ambientColorsFlow.value = paletteColors
        }
    }

    private fun extractEmbeddedLyrics(uri: Uri): String? = runCatching {
        val trackGroups = MetadataRetriever.Builder(context, MediaItem.fromUri(uri)).build().use { it.retrieveTrackGroups().get() }
        for (g in 0 until trackGroups.length) {
            val group = trackGroups.get(g)
            for (t in 0 until group.length) {
                val meta = group.getFormat(t).metadata ?: continue
                for (i in 0 until meta.length()) {
                    when (val entry = meta.get(i)) {
                        is VorbisComment -> {
                            if (entry.key.equals("LYRICS", true) || entry.key.equals("UNSYNCEDLYRICS", true)) {
                                if (entry.value.isNotBlank()) return entry.value
                            }
                        }
                        is BinaryFrame -> {
                            if (entry.id.equals("USLT", ignoreCase = true)) {
                                val parsed = Id3UsltParser.parseUsltFrame(entry.data)
                                if (!parsed.isNullOrBlank()) return parsed
                            }
                        }
                        is TextInformationFrame -> {
                            if (entry.id.equals("USLT", true) || entry.id.equals("SYLT", true)) {
                                val text = entry.values.firstOrNull()?.takeIf { it.isNotBlank() }
                                if (text != null) return text
                            }
                        }
                    }
                }
            }
        }
        null
    }.getOrNull()

    private fun toMediaItem(track: MusicTrack): MediaItem {
        // Mask metadata on lock screen & Bluetooth AVRCP when playing vaulted audio
        val meta = if (track.isVaultItem) {
            MediaMetadata.Builder().setTitle("Private Audio").setArtist("Pranav Player").build()
        } else {
            MediaMetadata.Builder()
                .setTitle(track.title)
                .setArtist(track.artist)
                .setAlbumTitle(track.album)
                .setArtworkUri(track.albumArtUri)
                .build()
        }
        return MediaItem.Builder().setMediaId(track.mediaKey).setUri(track.uri).setMediaMetadata(meta).build()
    }

    override fun onCleared() {
        controllerFuture?.let { MediaController.releaseFuture(it) }
        super.onCleared()
    }

    private data class PlaybackCore(
        val currentTrack: MusicTrack?,
        val queue: List<MusicTrack>,
        val index: Int,
        val isPlaying: Boolean,
        val posMs: Long,
        val durMs: Long,
    )

    private data class PlaybackTuning(
        val shuffle: Boolean,
        val repeat: Int,
        val speed: Float,
        val dsp: DspSettings,
        val preset: EqPreset,
        val lyrics: ParsedLyrics,
        val ambientPrimary: Color,
        val ambientSecondary: Color,
        val sleepEndMs: Long,
        val audioEnergy: Float,
    )
}
