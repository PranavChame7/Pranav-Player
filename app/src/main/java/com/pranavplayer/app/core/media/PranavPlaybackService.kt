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
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.pranavplayer.app.MainActivity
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
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Hardened HyperOS 3 / Android 16 MediaSessionService (v7.0):
 * - Owns Sleep Timer (with 5s fade-out), crossfade ramp, long-audio (>15m) resume saves,
 *   and autoplay-similar so everything continues working even after the UI is swiped from Recents.
 * - Watches UserPreferences live to update RustAudioProcessor, Audio Offload, and downmix channel count.
 * - Uses an application-level persistence scope so checkpoints survive `onDestroy()`.
 * - Guards `onPlayerError` against infinite skip loops when all tracks fail under Repeat All.
 */
@OptIn(UnstableApi::class)
@AndroidEntryPoint
class PranavPlaybackService : MediaSessionService() {

    @Inject
    lateinit var preferencesRepository: UserPreferencesRepository

    @Inject
    lateinit var longAudioResumeDao: LongAudioResumeDao

    @Inject
    lateinit var mediaStoreRepository: MediaStoreRepository

    @Inject
    lateinit var hiddenFolderDao: HiddenFolderDao

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaSession: MediaSession? = null
    private var exoPlayer: ExoPlayer? = null
    private var latestPrefs: UserPreferences = UserPreferences()
    private var lastDownmixMode: DownmixMode = DownmixMode.PASSTHROUGH
    private var consecutiveErrorCount: Int = 0
    private var tickCount: Int = 0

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
                player.setWakeMode(C.WAKE_MODE_LOCAL)
                syncWidgetSnapshot(player)
                persistQuickCheckpoint(player)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) consecutiveErrorCount = 0
                if (!isPlaying) persistQuickCheckpoint(player)
                syncWidgetSnapshot(player)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) consecutiveErrorCount = 0
                if (playbackState == Player.STATE_ENDED && latestPrefs.musicAutoplaySimilar) {
                    autoplaySimilarTrackInService(player)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                // Phase 3.4: Prevent infinite skip loops if every track fails with Repeat All enabled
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
                    persistQuickCheckpoint(player)
                }
            }
        })
        applyMusicAudioOffload(player, sharedAudioProcessor.isFlatBypass())
        exoPlayer = player

        // Phase 3.3: Continuously observe preferences in Service so EQ, AutoTune, offload & downmix apply live
        serviceScope.launch {
            preferencesRepository.preferencesFlow.collect { prefs ->
                latestPrefs = prefs
                val cur = sharedAudioProcessor.currentSettings()
                val updated = cur.copy(
                    eqBandsDb = prefs.eqBandsDb,
                    bassBoostDb = prefs.bassBoostDb,
                    nightMode = prefs.nightMode,
                    downmixMode = prefs.downmixMode,
                    autotuneStrengthPercent = prefs.autotuneStrengthPercent,
                    autotuneKey = prefs.autotuneKey,
                    autotuneScale = prefs.autotuneScale,
                    autotuneRetuneSpeedPercent = prefs.autotuneRetuneSpeedPercent,
                )
                val downmixChanged = prefs.downmixMode != lastDownmixMode
                lastDownmixMode = prefs.downmixMode
                sharedAudioProcessor.updateSettings(updated)
                val fftActive = visualizerVisible && prefs.fftVisualizerMode != FftVisualizerMode.OFF
                applyMusicAudioOffload(player, sharedAudioProcessor.isFlatBypass() && !fftActive)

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

        // Phase 1.4: Service-owned ticker for Sleep Timer (with 5s fade), crossfade ramp & long-audio resume
        serviceScope.launch {
            while (true) {
                val p = exoPlayer
                if (p != null) {
                    val sleepEnd = _sleepTimerEndMs.value
                    if (sleepEnd > 0L) {
                        val rem = sleepEnd - System.currentTimeMillis()
                        when {
                            rem <= 0L -> {
                                p.pause()
                                p.volume = 1f
                                _sleepTimerEndMs.value = 0L
                                syncWidgetSnapshot(p)
                            }
                            rem <= 5_000L -> p.volume = (rem / 5_000f).coerceIn(0f, 1f)
                        }
                    } else {
                        val cfSec = latestPrefs.musicCrossfadeSeconds
                        val dur = p.duration.coerceAtLeast(0L)
                        val pos = p.currentPosition.coerceAtLeast(0L)
                        if (cfSec > 0 && dur > cfSec * 2_000L && p.isPlaying) {
                            val cfMs = cfSec * 1_000L
                            val vol = when {
                                pos < cfMs -> (pos.toFloat() / cfMs).coerceIn(0.15f, 1f)
                                dur - pos < cfMs -> ((dur - pos).toFloat() / cfMs).coerceIn(0.15f, 1f)
                                else -> 1f
                            }
                            p.volume = vol
                        } else if (p.volume != 1f) {
                            p.volume = 1f
                        }
                    }

                    if (p.isPlaying && ++tickCount % 12 == 0) {
                        persistQuickCheckpoint(p)
                    }
                }
                delay(250L)
            }
        }

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(CHANNEL_ID)
            .build()
        setMediaNotificationProvider(notificationProvider)

        val launchIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val callback = object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
            ): MediaSession.ConnectionResult {
                val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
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
                        exoPlayer?.volume = 1f
                        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                    }
                    COMMAND_CANCEL_SLEEP_TIMER -> {
                        _sleepTimerEndMs.value = 0L
                        exoPlayer?.volume = 1f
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
            ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                return CallbackToFutureAdapter.getFuture { completer ->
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
                        completer.set(
                            MediaSession.MediaItemsWithStartPosition(
                                restoredItems,
                                startIdx,
                                cp.positionMs.coerceAtLeast(0L),
                            )
                        )
                    }
                    "PranavPlaybackResumption"
                }
            }
        }

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(launchIntent)
            .setCallback(callback)
            .build()
    }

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
            val hiddenSet = runCatching { hiddenFolderDao.observeByType("MUSIC").first().map { it.folderPath }.toSet() }.getOrDefault(emptySet())
            val existingKeys = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }.toHashSet()
            val all = runCatching { mediaStoreRepository.queryAllAudio(latestPrefs.junkAudioMinDurationSec) }
                .getOrDefault(emptyList())
                .filterNot { it.folderPath in hiddenSet }
            val pool = all.filter { it.mediaKey !in existingKeys }.ifEmpty { all.filter { it.mediaKey != curKey } }
            val candidates = pool.filter { curArtist.isNotBlank() && it.artist.equals(curArtist, ignoreCase = true) }.ifEmpty { pool }
            val next = candidates.randomOrNull() ?: return@launch
            val meta = MediaMetadata.Builder()
                .setTitle(next.title)
                .setArtist(next.artist)
                .setAlbumTitle(next.album)
                .setArtworkUri(next.albumArtUri)
                .build()
            val mi = MediaItem.Builder().setMediaId(next.mediaKey).setUri(next.uri).setMediaMetadata(meta).build()
            // Append to existing queue instead of wiping it!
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

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player != null) persistQuickCheckpoint(player)
        val isActivelyPlaying = player != null &&
            player.playWhenReady &&
            player.mediaItemCount > 0 &&
            player.playbackState != Player.STATE_ENDED &&
            player.playbackState != Player.STATE_IDLE
        if (!isActivelyPlaying) stopSelf()
    }

    override fun onDestroy() {
        exoPlayer?.let { persistQuickCheckpoint(it) }
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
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
        // Phase 3.4: Use application-level IO scope so persistence completes even during onDestroy()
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
                    description = "Keeps music and background audio playing reliably on HyperOS and Android."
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
        appPersistScope.launch {
            WidgetStateStore.update(appCtx, title, artist, playing)
        }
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

        private const val LONG_AUDIO_THRESHOLD_MS = 15L * 60L * 1000L
        private val appPersistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        private val _sleepTimerEndMs = MutableStateFlow(0L)
        val sleepTimerEndMs: StateFlow<Long> = _sleepTimerEndMs.asStateFlow()

        @Volatile
        private var visualizerVisible: Boolean = false

        val sharedAudioProcessor: RustAudioProcessor = RustAudioProcessor(DspSettings())
    }
}
