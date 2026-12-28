package com.pranavplayer.app.core.media

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.concurrent.futures.CallbackToFutureAdapter
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.inspector.MetadataRetriever
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.vorbis.VorbisComment
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.pranavplayer.app.MainActivity
import com.pranavplayer.app.core.database.AudioPlayStatDao
import com.pranavplayer.app.core.database.HiddenFolderDao
import com.pranavplayer.app.core.database.LongAudioResumeDao
import com.pranavplayer.app.core.database.LongAudioResumeEntity
import com.pranavplayer.app.core.datastore.FftVisualizerMode
import com.pranavplayer.app.core.datastore.MusicQueueCheckpoint
import com.pranavplayer.app.core.datastore.PersistedQueueItem
import com.pranavplayer.app.core.datastore.UserPreferences
import com.pranavplayer.app.core.datastore.UserPreferencesRepository
import com.pranavplayer.app.feature.widget.WidgetStateStore
import com.pranavplayer.core.nativebridge.DownmixMode
import com.pranavplayer.core.nativebridge.DspSettings
import com.pranavplayer.core.nativebridge.RustAudioProcessor
import dagger.hilt.android.AndroidEntryPoint
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

/**
 * Pranav Player v9.0 MediaLibraryService:
 * - Android Auto browsable & searchable offline library (`MediaLibrarySession`).
 * - True gapless playback (when crossfade == 0) + real two-player equal-power crossfade (`secondaryCrossfadePlayer`).
 * - ReplayGain peak-safe volume levelling (Track / Album / Off + Pre-Amp).
 * - Service-owned Sleep Timer (5s fade), long-audio resume, play-count stats & HyperOS survival.
 */
@OptIn(UnstableApi::class)
@AndroidEntryPoint
class PranavPlaybackService : MediaLibraryService() {

    @Inject lateinit var preferencesRepository: UserPreferencesRepository
    @Inject lateinit var longAudioResumeDao: LongAudioResumeDao
    @Inject lateinit var audioPlayStatDao: AudioPlayStatDao
    @Inject lateinit var mediaStoreRepository: MediaStoreRepository
    @Inject lateinit var hiddenFolderDao: HiddenFolderDao
    @Inject lateinit var engineCoordinator: RuntimeEngineCoordinator

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaLibrarySession: MediaLibrarySession? = null
    private var exoPlayer: ExoPlayer? = null
    private var secondaryCrossfadePlayer: ExoPlayer? = null
    private var secondaryAudioProcessor: RustAudioProcessor? = null
    private var tickerJob: Job? = null
    private var crossfadeActive: Boolean = false
    private var crossfadeTargetIndex: Int = C.INDEX_UNSET
    private var crossfadeDurationMs: Long = 0L

    private var latestPrefs: UserPreferences = UserPreferences()
    private var lastDownmixMode: DownmixMode = DownmixMode.PASSTHROUGH
    private var consecutiveErrorCount: Int = 0
    private var tickCount: Int = 0
    private val replayGainCache = ConcurrentHashMap<String, ReplayGainInfo>()
    private var currentReplayGainVolume: Float = 1.0f
    private var nextReplayGainVolume: Float = 1.0f

    override fun onCreate() {
        super.onCreate()
        ensurePlaybackNotificationChannel()

        val rustProcessor = sharedAudioProcessor
        val renderersFactory = object : NextRenderersFactory(this@PranavPlaybackService) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(false)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .setAudioProcessors(arrayOf(rustProcessor))
                .build()
        }.setEnableDecoderFallback(true)

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(15_000, 40_000, 1_500, 3_000)
            .build()

        val player = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(VaultAwareDataSourceFactory(this)))
            .setLoadControl(loadControl)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                cancelActiveCrossfade()
                player.setWakeMode(C.WAKE_MODE_LOCAL)
                syncWidgetSnapshot(player)
                persistQuickCheckpoint(player)
                mediaItem?.let { item ->
                    refreshReplayGainForCurrent(item)
                    if (item.mediaMetadata.title?.toString() != "Private Audio") {
                        val key = item.mediaId.ifBlank { item.localConfiguration?.uri?.toString().orEmpty() }
                        if (key.isNotBlank()) {
                            appPersistScope.launch { runCatching { audioPlayStatDao.recordPlay(key) } }
                        }
                    }
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) consecutiveErrorCount = 0
                if (!isPlaying) {
                    cancelActiveCrossfade()
                    persistQuickCheckpoint(player)
                }
                syncTickerRunning()
                syncWidgetSnapshot(player)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) consecutiveErrorCount = 0
                if (playbackState == Player.STATE_ENDED && latestPrefs.musicAutoplaySimilar) {
                    autoplaySimilarTrackInService(player)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                cancelActiveCrossfade()
                val count = player.mediaItemCount.coerceAtLeast(1)
                consecutiveErrorCount += 1
                if (consecutiveErrorCount < count && player.hasNextMediaItem()) {
                    player.seekToNextMediaItem()
                    player.prepare()
                    player.play()
                } else {
                    consecutiveErrorCount = 0
                    player.pause()
                    syncWidgetSnapshot(player)
                }
            }

            override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
                if (playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
                    cancelActiveCrossfade()
                    persistQuickCheckpoint(player)
                }
            }
        })
        applyMusicAudioOffload(player, sharedAudioProcessor.isFlatBypass())
        exoPlayer = player

        serviceScope.launch {
            preferencesRepository.preferencesFlow.collect { prefs ->
                latestPrefs = prefs
                val cur = sharedAudioProcessor.currentSettings()
                val updated = cur.copy(
                    eqBandsDb = prefs.eqBandsDb,
                    bassBoostDb = prefs.bassBoostDb,
                    nightMode = prefs.nightMode,
                    downmixMode = prefs.downmixMode,
                    autotuneStrengthPercent = if (prefs.experimentalFeaturesEnabled) prefs.autotuneStrengthPercent else 0,
                    autotuneKey = prefs.autotuneKey,
                    autotuneScale = prefs.autotuneScale,
                    autotuneRetuneSpeedPercent = prefs.autotuneRetuneSpeedPercent,
                )
                val downmixChanged = prefs.downmixMode != lastDownmixMode
                lastDownmixMode = prefs.downmixMode
                sharedAudioProcessor.updateSettings(updated)
                secondaryAudioProcessor?.updateSettings(updated)
                val fftActive = visualizerVisible && prefs.fftVisualizerMode != FftVisualizerMode.OFF
                applyMusicAudioOffload(player, sharedAudioProcessor.isFlatBypass() && !fftActive)

                player.currentMediaItem?.let { refreshReplayGainForCurrent(it) }
                if (prefs.musicCrossfadeSeconds <= 0) cancelActiveCrossfade()
                syncTickerRunning()

                if (downmixChanged && player.mediaItemCount > 0 && player.playbackState != Player.STATE_IDLE) {
                    val idx = player.currentMediaItemIndex.coerceIn(0, player.mediaItemCount - 1)
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    val shouldPlay = player.playWhenReady
                    player.stop()
                    player.seekTo(idx, pos)
                    player.prepare()
                    player.playWhenReady = shouldPlay
                }
            }
        }

        // Phase 2 (#16): Event-driven ticker starts ONLY while playing or sleep timer is armed (0% CPU when paused)
        syncTickerRunning()

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(CHANNEL_ID)
            .build()
        setMediaNotificationProvider(notificationProvider)

        val launchIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply { addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP) },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val libraryCallback = object : MediaLibrarySession.Callback {
            override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
                val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon()
                    .add(SessionCommand(COMMAND_SET_SLEEP_TIMER, Bundle.EMPTY))
                    .add(SessionCommand(COMMAND_CANCEL_SLEEP_TIMER, Bundle.EMPTY))
                    .add(SessionCommand(COMMAND_SET_VISUALIZER_VISIBLE, Bundle.EMPTY))
                    .add(SessionCommand(COMMAND_RESTORE_AND_PLAY, Bundle.EMPTY))
                    .build()
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(sessionCommands)
                    .build()
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle,
            ): ListenableFuture<SessionResult> {
                when (customCommand.customAction) {
                    COMMAND_SET_SLEEP_TIMER -> {
                        val minutes = args.getInt(EXTRA_SLEEP_MINUTES, 0)
                        _sleepTimerEndMs.value = if (minutes <= 0) 0L else System.currentTimeMillis() + minutes * 60_000L
                        exoPlayer?.volume = currentReplayGainVolume
                        syncTickerRunning()
                        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                    }
                    COMMAND_CANCEL_SLEEP_TIMER -> {
                        _sleepTimerEndMs.value = 0L
                        exoPlayer?.volume = currentReplayGainVolume
                        syncTickerRunning()
                        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                    }
                    COMMAND_SET_VISUALIZER_VISIBLE -> {
                        val vis = args.getBoolean(EXTRA_VISUALIZER_VISIBLE, false)
                        visualizerVisible = vis
                        val wantFft = vis && latestPrefs.fftVisualizerMode != FftVisualizerMode.OFF
                        sharedAudioProcessor.setFftVisualizerActive(wantFft)
                        exoPlayer?.let { p -> applyMusicAudioOffload(p, sharedAudioProcessor.isFlatBypass() && !wantFft) }
                        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                    }
                    COMMAND_RESTORE_AND_PLAY -> {
                        if (engineCoordinator.activeEngine.value == ActiveMediaEngine.VIDEO) {
                            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                        }
                        val p = exoPlayer ?: return Futures.immediateFuture(SessionResult(SessionError.ERROR_UNKNOWN))
                        if (p.mediaItemCount > 0) {
                            if (p.isPlaying) p.pause() else p.play()
                            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                        }
                        return CallbackToFutureAdapter.getFuture { completer ->
                            serviceScope.launch {
                                val restored = restoreQueueOntoPlayer(p, autoPlay = true)
                                completer.set(SessionResult(if (restored) SessionResult.RESULT_SUCCESS else SessionError.ERROR_BAD_VALUE))
                            }
                            "RestoreAndPlay"
                        }
                    }
                }
                return super.onCustomCommand(session, controller, customCommand, args)
            }

            override fun onPlaybackResumption(
                mediaSession: MediaSession,
                controller: MediaSession.ControllerInfo,
            ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> =
                CallbackToFutureAdapter.getFuture { completer ->
                    if (engineCoordinator.activeEngine.value == ActiveMediaEngine.VIDEO) {
                        completer.set(MediaSession.MediaItemsWithStartPosition(emptyList(), C.INDEX_UNSET, C.TIME_UNSET))
                        return@getFuture "VideoActiveSkipMusicResumption"
                    }
                    serviceScope.launch {
                        val cp = runCatching { preferencesRepository.loadMusicQueueCheckpoint() }.getOrNull()
                        if (cp == null || cp.items.isEmpty()) {
                            completer.set(MediaSession.MediaItemsWithStartPosition(emptyList(), C.INDEX_UNSET, C.TIME_UNSET))
                            return@launch
                        }
                        val restoredItems = checkpointToMediaItems(cp)
                        val startIdx = cp.currentIndex.coerceIn(0, restoredItems.lastIndex)
                        player.shuffleModeEnabled = cp.shuffleEnabled
                        player.repeatMode = cp.repeatMode
                        player.playbackParameters = PlaybackParameters(cp.playbackSpeed.coerceIn(0.5f, 2.0f))
                        completer.set(MediaSession.MediaItemsWithStartPosition(restoredItems, startIdx, cp.positionMs.coerceAtLeast(0L)))
                    }
                    "PranavPlaybackResumption"
                }

            // --- Android Auto / MediaLibraryService Browse & Search (Phase 5, Item 8) ---

            override fun onGetLibraryRoot(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                params: LibraryParams?,
            ): ListenableFuture<LibraryResult<MediaItem>> {
                val root = buildBrowsableNode(AUTO_ROOT, "Pranav Player", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                return Futures.immediateFuture(LibraryResult.ofItem(root, params))
            }

            override fun onGetChildren(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                parentId: String,
                page: Int,
                pageSize: Int,
                params: LibraryParams?,
            ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> =
                CallbackToFutureAdapter.getFuture { completer ->
                    serviceScope.launch(Dispatchers.IO) {
                        val items = buildAutoChildren(parentId)
                        val paged = if (pageSize > 0) items.drop(page * pageSize).take(pageSize) else items
                        completer.set(LibraryResult.ofItemList(ImmutableList.copyOf(paged), params))
                    }
                    "AutoGetChildren:$parentId"
                }

            override fun onGetItem(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                mediaId: String,
            ): ListenableFuture<LibraryResult<MediaItem>> =
                CallbackToFutureAdapter.getFuture { completer ->
                    serviceScope.launch(Dispatchers.IO) {
                        val tracks = loadVisibleTracksWithStats()
                        val match = tracks.firstOrNull { it.mediaKey == mediaId }
                        if (match != null) {
                            completer.set(LibraryResult.ofItem(trackToPlayableAutoItem(match), null))
                        } else {
                            completer.set(LibraryResult.ofError(SessionError.ERROR_BAD_VALUE))
                        }
                    }
                    "AutoGetItem:$mediaId"
                }

            override fun onSearch(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                query: String,
                params: LibraryParams?,
            ): ListenableFuture<LibraryResult<Void>> =
                CallbackToFutureAdapter.getFuture { completer ->
                    serviceScope.launch(Dispatchers.IO) {
                        val q = query.trim()
                        val count = loadVisibleTracksWithStats().count {
                            it.title.contains(q, true) || it.artist.contains(q, true) || it.album.contains(q, true)
                        }
                        session.notifySearchResultChanged(browser, query, count, params)
                        completer.set(LibraryResult.ofVoid(params))
                    }
                    "AutoSearch:$query"
                }

            override fun onGetSearchResult(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                query: String,
                page: Int,
                pageSize: Int,
                params: LibraryParams?,
            ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> =
                CallbackToFutureAdapter.getFuture { completer ->
                    serviceScope.launch(Dispatchers.IO) {
                        val q = query.trim()
                        val matches = loadVisibleTracksWithStats()
                            .filter { it.title.contains(q, true) || it.artist.contains(q, true) || it.album.contains(q, true) }
                            .map(::trackToPlayableAutoItem)
                        val paged = if (pageSize > 0) matches.drop(page * pageSize).take(pageSize) else matches
                        completer.set(LibraryResult.ofItemList(ImmutableList.copyOf(paged), params))
                    }
                    "AutoSearchResults:$query"
                }
        }

        mediaLibrarySession = MediaLibrarySession.Builder(this, player, libraryCallback)
            .setSessionActivity(launchIntent)
            .build()
    }

    /**
     * Real two-player equal-power crossfade engine (Phase 5, Item 4):
     * - When `musicCrossfadeSeconds == 0`: native Media3 gapless playback runs untouched.
     * - When `musicCrossfadeSeconds > 0`: overlaps the next queued track on a real secondary ExoPlayer
     *   using equal-power sine/cosine ramps, then hands off seamlessly to the primary session player.
     */
    private fun stepTrueTwoPlayerCrossfade(primary: ExoPlayer) {
        val cfSec = latestPrefs.musicCrossfadeSeconds
        if (cfSec <= 0 || !primary.isPlaying || primary.repeatMode == Player.REPEAT_MODE_ONE) {
            if (crossfadeActive) cancelActiveCrossfade()
            if (primary.volume != currentReplayGainVolume) primary.volume = currentReplayGainVolume
            return
        }

        val dur = primary.duration
        val pos = primary.currentPosition
        val cfMs = cfSec * 1_000L
        if (dur <= cfMs * 2L || dur == C.TIME_UNSET || pos < 0L) {
            if (primary.volume != currentReplayGainVolume) primary.volume = currentReplayGainVolume
            return
        }

        val remainingMs = dur - pos
        val nextIdx = primary.nextMediaItemIndex
        if (nextIdx == C.INDEX_UNSET || nextIdx == primary.currentMediaItemIndex) {
            if (crossfadeActive) cancelActiveCrossfade()
            if (primary.volume != currentReplayGainVolume) primary.volume = currentReplayGainVolume
            return
        }

        if (!crossfadeActive && remainingMs in 300L..cfMs) {
            val nextItem = primary.getMediaItemAt(nextIdx)
            val sec = getOrCreateSecondaryCrossfadePlayer()
            crossfadeActive = true
            crossfadeTargetIndex = nextIdx
            crossfadeDurationMs = remainingMs.coerceAtLeast(500L)
            nextReplayGainVolume = computeCachedReplayGain(nextItem)
            sec.setMediaItem(nextItem, 0L)
            sec.playbackParameters = primary.playbackParameters
            sec.volume = 0f
            sec.prepare()
            sec.play()
        }

        if (crossfadeActive) {
            val sec = secondaryCrossfadePlayer ?: return
            val elapsed = (crossfadeDurationMs - remainingMs).coerceIn(0L, crossfadeDurationMs)
            val frac = (elapsed.toFloat() / crossfadeDurationMs.toFloat()).coerceIn(0f, 1f)
            val vols = CrossfadeMath.computeEqualPowerVolumes(frac, currentReplayGainVolume, nextReplayGainVolume)
            primary.volume = vols.outgoingVolume
            sec.volume = vols.incomingVolume

            if (remainingMs <= 160L || frac >= 0.98f) {
                val handoffPos = sec.currentPosition.coerceAtLeast(0L)
                val targetIdx = crossfadeTargetIndex
                cancelActiveCrossfade()
                if (targetIdx in 0 until primary.mediaItemCount) {
                    currentReplayGainVolume = nextReplayGainVolume
                    primary.volume = currentReplayGainVolume
                    primary.seekTo(targetIdx, handoffPos)
                    primary.play()
                }
            }
        } else if (primary.volume != currentReplayGainVolume) {
            primary.volume = currentReplayGainVolume
        }
    }

    private fun syncTickerRunning() {
        val p = exoPlayer
        val needsTicker = (p != null && p.isPlaying) || _sleepTimerEndMs.value > 0L
        if (!needsTicker) {
            tickerJob?.cancel()
            tickerJob = null
            return
        }
        if (tickerJob?.isActive == true) return
        tickerJob = serviceScope.launch {
            var lastCheckpointMs = System.currentTimeMillis()
            while (true) {
                val player = exoPlayer ?: break
                val sleepEnd = _sleepTimerEndMs.value
                val playing = player.isPlaying
                if (!playing && sleepEnd <= 0L) break

                if (sleepEnd > 0L) {
                    cancelActiveCrossfade()
                    val rem = sleepEnd - System.currentTimeMillis()
                    when {
                        rem <= 0L -> {
                            player.pause()
                            player.volume = currentReplayGainVolume
                            _sleepTimerEndMs.value = 0L
                            syncWidgetSnapshot(player)
                        }
                        rem <= 5_000L -> player.volume = ((rem / 5_000f).coerceIn(0f, 1f)) * currentReplayGainVolume
                        else -> if (player.volume != currentReplayGainVolume) player.volume = currentReplayGainVolume
                    }
                } else {
                    stepTrueTwoPlayerCrossfade(player)
                }

                val now = System.currentTimeMillis()
                if (playing && now - lastCheckpointMs >= 3_000L) {
                    lastCheckpointMs = now
                    persistQuickCheckpoint(player)
                }

                val needsFastTick = crossfadeActive ||
                    (sleepEnd > 0L && (sleepEnd - now) <= 6_000L) ||
                    (playing && latestPrefs.musicCrossfadeSeconds > 0)
                delay(if (needsFastTick) 100L else 1_000L)
            }
            tickerJob = null
        }
    }

    private fun getOrCreateSecondaryCrossfadePlayer(): ExoPlayer {
        secondaryCrossfadePlayer?.let { return it }
        val secProcessor = RustAudioProcessor(sharedAudioProcessor.currentSettings()).also {
            secondaryAudioProcessor = it
        }
        val secRenderers = object : NextRenderersFactory(this@PranavPlaybackService) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink = DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(false)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .setAudioProcessors(arrayOf(secProcessor))
                .build()
        }.setEnableDecoderFallback(true)
        return ExoPlayer.Builder(this, secRenderers)
            .setMediaSourceFactory(DefaultMediaSourceFactory(VaultAwareDataSourceFactory(this)))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ false,
            )
            .build()
            .also { secondaryCrossfadePlayer = it }
    }

    private fun cancelActiveCrossfade() {
        crossfadeActive = false
        crossfadeTargetIndex = C.INDEX_UNSET
        crossfadeDurationMs = 0L
        secondaryCrossfadePlayer?.let { sec ->
            runCatching {
                sec.pause()
                sec.stop()
                sec.clearMediaItems()
            }
        }
    }

    private fun computeCachedReplayGain(item: MediaItem): Float {
        val uriStr = item.localConfiguration?.uri?.toString().orEmpty()
        val info = replayGainCache[uriStr]
        return ReplayGainEngine.computeLinearVolume(info, latestPrefs.replayGainMode, latestPrefs.replayGainPreAmpDb)
    }

    private fun refreshReplayGainForCurrent(item: MediaItem) {
        val uri = item.localConfiguration?.uri ?: return
        val uriKey = uri.toString()
        val cached = replayGainCache[uriKey]
        if (cached != null) {
            currentReplayGainVolume = ReplayGainEngine.computeLinearVolume(cached, latestPrefs.replayGainMode, latestPrefs.replayGainPreAmpDb)
            if (!crossfadeActive && _sleepTimerEndMs.value == 0L) {
                exoPlayer?.volume = currentReplayGainVolume
            }
            return
        }
        serviceScope.launch {
            val extracted = withContext(Dispatchers.IO) { extractReplayGainFromUri(uri) }
            replayGainCache[uriKey] = extracted
            if (exoPlayer?.currentMediaItem?.localConfiguration?.uri?.toString() == uriKey) {
                currentReplayGainVolume = ReplayGainEngine.computeLinearVolume(extracted, latestPrefs.replayGainMode, latestPrefs.replayGainPreAmpDb)
                if (!crossfadeActive && _sleepTimerEndMs.value == 0L) {
                    exoPlayer?.volume = currentReplayGainVolume
                }
            }
        }
    }

    private fun extractReplayGainFromUri(uri: Uri): ReplayGainInfo = runCatching {
        if (uri.scheme == VaultCryptoEngine.VAULT_URI_SCHEME) return@runCatching ReplayGainInfo()
        val tags = mutableMapOf<String, String>()
        val groups = MetadataRetriever.Builder(this, MediaItem.fromUri(uri)).build().use { it.retrieveTrackGroups().get() }
        for (g in 0 until groups.length) {
            val group = groups.get(g)
            for (t in 0 until group.length) {
                val meta = group.getFormat(t).metadata ?: continue
                for (i in 0 until meta.length()) {
                    when (val entry = meta.get(i)) {
                        is VorbisComment -> tags[entry.key] = entry.value
                        is TextInformationFrame -> {
                            if (entry.id.equals("TXXX", true) && !entry.description.isNullOrBlank()) {
                                entry.values.firstOrNull()?.let { v -> tags[entry.description!!] = v }
                            }
                        }
                    }
                }
            }
        }
        ReplayGainEngine.parseTagMap(tags)
    }.getOrDefault(ReplayGainInfo())

    private suspend fun loadVisibleTracksWithStats(): List<MusicTrack> {
        val hiddenSet = runCatching { hiddenFolderDao.observeByType("MUSIC").first().map { it.folderPath }.toSet() }.getOrDefault(emptySet())
        val statsMap = runCatching { audioPlayStatDao.getAllOnce().associateBy { it.mediaKey } }.getOrDefault(emptyMap())
        return runCatching { mediaStoreRepository.queryAllAudio(latestPrefs.junkAudioMinDurationSec) }
            .getOrDefault(emptyList())
            .filterNot { it.folderPath in hiddenSet }
            .map { t ->
                val st = statsMap[t.mediaKey]
                if (st != null) t.copy(playCount = st.playCount, lastPlayedAt = st.lastPlayedAt) else t
            }
    }

    private suspend fun buildAutoChildren(parentId: String): List<MediaItem> {
        if (parentId == AUTO_ROOT) {
            return listOf(
                buildBrowsableNode(AUTO_SONGS, "Songs", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED),
                buildBrowsableNode(AUTO_ALBUMS, "Albums", MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS),
                buildBrowsableNode(AUTO_ARTISTS, "Artists", MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS),
                buildBrowsableNode(AUTO_SMART_RECENT, "Recently Added", MediaMetadata.MEDIA_TYPE_PLAYLIST),
                buildBrowsableNode(AUTO_SMART_MOST, "Most Played", MediaMetadata.MEDIA_TYPE_PLAYLIST),
                buildBrowsableNode(AUTO_SMART_NEVER, "Never Played", MediaMetadata.MEDIA_TYPE_PLAYLIST),
            )
        }
        val tracks = loadVisibleTracksWithStats()
        return when {
            parentId == AUTO_SONGS -> tracks.map(::trackToPlayableAutoItem)
            parentId == AUTO_SMART_RECENT -> SmartPlaylistEngine.tracksFor(SmartPlaylistKind.RECENTLY_ADDED, tracks).map(::trackToPlayableAutoItem)
            parentId == AUTO_SMART_MOST -> SmartPlaylistEngine.tracksFor(SmartPlaylistKind.MOST_PLAYED, tracks).map(::trackToPlayableAutoItem)
            parentId == AUTO_SMART_NEVER -> SmartPlaylistEngine.tracksFor(SmartPlaylistKind.NEVER_PLAYED, tracks).map(::trackToPlayableAutoItem)
            parentId == AUTO_ALBUMS -> tracks.groupBy { it.album }.entries.sortedBy { it.key.lowercase() }.map { (alb, list) ->
                buildBrowsableNode("$AUTO_ALBUM_PREFIX$alb", alb, MediaMetadata.MEDIA_TYPE_ALBUM, list.firstOrNull()?.albumArtUri)
            }
            parentId == AUTO_ARTISTS -> tracks.groupBy { it.artist }.entries.sortedBy { it.key.lowercase() }.map { (art, _) ->
                buildBrowsableNode("$AUTO_ARTIST_PREFIX$art", art, MediaMetadata.MEDIA_TYPE_ARTIST)
            }
            parentId.startsWith(AUTO_ALBUM_PREFIX) -> {
                val alb = parentId.removePrefix(AUTO_ALBUM_PREFIX)
                tracks.filter { it.album == alb }.sortedBy { if (it.trackNumber > 0) it.trackNumber else Int.MAX_VALUE }.map(::trackToPlayableAutoItem)
            }
            parentId.startsWith(AUTO_ARTIST_PREFIX) -> {
                val art = parentId.removePrefix(AUTO_ARTIST_PREFIX)
                tracks.filter { it.artist == art }.map(::trackToPlayableAutoItem)
            }
            else -> emptyList()
        }
    }

    private fun buildBrowsableNode(id: String, title: String, mediaType: Int, artworkUri: Uri? = null): MediaItem =
        MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setMediaType(mediaType)
                    .setArtworkUri(artworkUri)
                    .build()
            )
            .build()

    private fun trackToPlayableAutoItem(track: MusicTrack): MediaItem =
        MediaItem.Builder()
            .setMediaId(track.mediaKey)
            .setUri(track.uri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setAlbumTitle(track.album)
                    .setArtworkUri(track.albumArtUri)
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                    .build()
            )
            .build()

    private fun checkpointToMediaItems(cp: MusicQueueCheckpoint): List<MediaItem> = cp.items.map { item ->
        val meta = if (item.isVaultItem) {
            MediaMetadata.Builder().setTitle("Private Audio").setArtist("Pranav Player").build()
        } else {
            MediaMetadata.Builder()
                .setTitle(item.title)
                .setArtist(item.artist)
                .setAlbumTitle(item.album)
                .setArtworkUri(item.albumArtUri.takeIf { it.isNotBlank() }?.let(Uri::parse))
                .build()
        }
        MediaItem.Builder()
            .setMediaId(item.mediaKey)
            .setUri(Uri.parse(item.uri))
            .setMediaMetadata(meta)
            .build()
    }

    private suspend fun restoreQueueOntoPlayer(player: ExoPlayer, autoPlay: Boolean): Boolean {
        val cp = runCatching { preferencesRepository.loadMusicQueueCheckpoint() }.getOrNull() ?: return false
        if (cp.items.isEmpty()) return false
        val items = checkpointToMediaItems(cp)
        val idx = cp.currentIndex.coerceIn(0, items.lastIndex)
        player.setMediaItems(items, idx, cp.positionMs.coerceAtLeast(0L))
        player.shuffleModeEnabled = cp.shuffleEnabled
        player.repeatMode = cp.repeatMode
        player.playbackParameters = PlaybackParameters(cp.playbackSpeed.coerceIn(0.5f, 2.0f))
        player.prepare()
        if (autoPlay) player.play()
        syncWidgetSnapshot(player)
        return true
    }

    private fun autoplaySimilarTrackInService(player: ExoPlayer) {
        val curItem = player.currentMediaItem ?: return
        val curKey = curItem.mediaId
        val curArtist = curItem.mediaMetadata.artist?.toString().orEmpty()
        serviceScope.launch {
            val existingKeys = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }.toHashSet()
            val all = loadVisibleTracksWithStats()
            val pool = all.filter { it.mediaKey !in existingKeys }.ifEmpty { all.filter { it.mediaKey != curKey } }
            val candidates = pool.filter { curArtist.isNotBlank() && it.artist.equals(curArtist, ignoreCase = true) }.ifEmpty { pool }
            val next = candidates.randomOrNull() ?: return@launch
            val mi = trackToPlayableAutoItem(next)
            val newIndex = player.mediaItemCount
            player.addMediaItem(mi)
            player.seekTo(newIndex, 0L)
            player.prepare()
            player.play()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_AND_RELEASE -> {
                cancelActiveCrossfade()
                exoPlayer?.let { p ->
                    persistQuickCheckpoint(p)
                    p.pause()
                    p.clearMediaItems()
                    syncWidgetSnapshot(p)
                }
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_PLAY_PAUSE -> {
                if (engineCoordinator.activeEngine.value == ActiveMediaEngine.VIDEO) {
                    return START_NOT_STICKY
                }
                exoPlayer?.let { p ->
                    if (p.isPlaying) p.pause() else if (p.mediaItemCount > 0) p.play()
                    syncWidgetSnapshot(p)
                }
                return START_STICKY
            }
            ACTION_NEXT_TRACK -> {
                exoPlayer?.let { p -> if (p.hasNextMediaItem()) p.seekToNextMediaItem(); syncWidgetSnapshot(p) }
                return START_STICKY
            }
            ACTION_PREV_TRACK -> {
                exoPlayer?.let { p -> if (p.hasPreviousMediaItem()) p.seekToPreviousMediaItem(); syncWidgetSnapshot(p) }
                return START_STICKY
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = mediaLibrarySession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaLibrarySession?.player
        if (player != null) persistQuickCheckpoint(player)
        val isActivelyPlaying = player != null &&
            player.playWhenReady &&
            player.mediaItemCount > 0 &&
            player.playbackState != Player.STATE_ENDED &&
            player.playbackState != Player.STATE_IDLE
        if (!isActivelyPlaying) stopSelf()
    }

    override fun onDestroy() {
        tickerJob?.cancel()
        tickerJob = null
        cancelActiveCrossfade()
        secondaryCrossfadePlayer?.release()
        secondaryCrossfadePlayer = null
        secondaryAudioProcessor = null
        exoPlayer?.let { persistQuickCheckpoint(it) }
        mediaLibrarySession?.run {
            player.release()
            release()
        }
        mediaLibrarySession = null
        exoPlayer = null
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun persistQuickCheckpoint(player: Player) {
        if (player.mediaItemCount <= 0) return
        val items = (0 until player.mediaItemCount).mapNotNull { idx ->
            val mi = player.getMediaItemAt(idx)
            val uri = mi.localConfiguration?.uri?.toString() ?: return@mapNotNull null
            val md = mi.mediaMetadata
            PersistedQueueItem(
                mediaKey = mi.mediaId.ifBlank { uri },
                uri = uri,
                title = md.title?.toString().orEmpty().ifBlank { "Track" },
                artist = md.artist?.toString().orEmpty().ifBlank { "Unknown Artist" },
                album = md.albumTitle?.toString().orEmpty(),
                albumArtUri = md.artworkUri?.toString().orEmpty(),
                durationMs = if (idx == player.currentMediaItemIndex) player.duration.coerceAtLeast(0L) else 0L,
                isVaultItem = md.title?.toString() == "Private Audio",
            )
        }
        if (items.isEmpty()) return
        val curIdx = player.currentMediaItemIndex.coerceIn(0, items.lastIndex)
        val curPos = player.currentPosition.coerceAtLeast(0L)
        val curDur = player.duration.coerceAtLeast(0L)
        val curItem = items[curIdx]
        val checkpoint = MusicQueueCheckpoint(
            items = items,
            currentIndex = curIdx,
            positionMs = curPos,
            shuffleEnabled = player.shuffleModeEnabled,
            repeatMode = player.repeatMode,
            playbackSpeed = player.playbackParameters.speed,
            updatedAt = System.currentTimeMillis(),
        )
        val prefsRef = preferencesRepository
        val longDaoRef = longAudioResumeDao
        appPersistScope.launch {
            runCatching { prefsRef.saveMusicQueueCheckpoint(checkpoint) }
            if (!curItem.isVaultItem && curDur >= LONG_AUDIO_THRESHOLD_MS) {
                runCatching {
                    longDaoRef.upsert(
                        LongAudioResumeEntity(curItem.mediaKey, curItem.uri, curItem.title, curDur, curPos, System.currentTimeMillis())
                    )
                }
            }
        }
    }

    private fun ensurePlaybackNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(CHANNEL_ID, "Pranav Media Playback", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Keeps music and Android Auto playback running reliably offline."
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun applyMusicAudioOffload(player: ExoPlayer, bypassActive: Boolean) {
        val mode = if (bypassActive) {
            TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
        } else {
            TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED
        }
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setAudioOffloadPreferences(
                TrackSelectionParameters.AudioOffloadPreferences.Builder()
                    .setAudioOffloadMode(mode)
                    .setIsGaplessSupportRequired(true)
                    .build()
            )
            .build()
    }

    private fun syncWidgetSnapshot(player: Player) {
        val md = player.currentMediaItem?.mediaMetadata
        val title = md?.title?.toString()?.takeIf { it.isNotBlank() } ?: "Pranav Player"
        val artist = md?.artist?.toString()?.takeIf { it.isNotBlank() } ?: "100% Offline Music"
        val playing = player.isPlaying
        val appCtx = applicationContext
        appPersistScope.launch { WidgetStateStore.update(appCtx, title, artist, playing) }
    }

    companion object {
        const val CHANNEL_ID = "pranav_media_playback_channel"
        const val ACTION_STOP_AND_RELEASE = "com.pranavplayer.action.STOP_AND_RELEASE"
        const val ACTION_TOGGLE_PLAY_PAUSE = "com.pranavplayer.action.TOGGLE_PLAY_PAUSE"
        const val ACTION_NEXT_TRACK = "com.pranavplayer.action.NEXT_TRACK"
        const val ACTION_PREV_TRACK = "com.pranavplayer.action.PREV_TRACK"

        const val COMMAND_SET_SLEEP_TIMER = "com.pranavplayer.cmd.SET_SLEEP_TIMER"
        const val COMMAND_CANCEL_SLEEP_TIMER = "com.pranavplayer.cmd.CANCEL_SLEEP_TIMER"
        const val COMMAND_SET_VISUALIZER_VISIBLE = "com.pranavplayer.cmd.SET_VISUALIZER_VISIBLE"
        const val COMMAND_RESTORE_AND_PLAY = "com.pranavplayer.cmd.RESTORE_AND_PLAY"
        const val EXTRA_SLEEP_MINUTES = "sleep_minutes"
        const val EXTRA_VISUALIZER_VISIBLE = "visualizer_visible"

        const val AUTO_ROOT = "pranav_auto_root"
        const val AUTO_SONGS = "pranav_auto_songs"
        const val AUTO_ALBUMS = "pranav_auto_albums"
        const val AUTO_ARTISTS = "pranav_auto_artists"
        const val AUTO_SMART_RECENT = "pranav_auto_smart_recent"
        const val AUTO_SMART_MOST = "pranav_auto_smart_most"
        const val AUTO_SMART_NEVER = "pranav_auto_smart_never"
        const val AUTO_ALBUM_PREFIX = "pranav_auto_album:"
        const val AUTO_ARTIST_PREFIX = "pranav_auto_artist:"

        private const val LONG_AUDIO_THRESHOLD_MS = 15L * 60L * 1000L
        private val appPersistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        private val _sleepTimerEndMs = MutableStateFlow(0L)
        val sleepTimerEndMs: StateFlow<Long> = _sleepTimerEndMs.asStateFlow()

        @Volatile
        private var visualizerVisible: Boolean = false

        val sharedAudioProcessor: RustAudioProcessor = RustAudioProcessor(DspSettings())
    }
}
