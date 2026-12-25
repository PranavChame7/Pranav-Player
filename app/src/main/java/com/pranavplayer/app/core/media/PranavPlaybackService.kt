package com.pranavplayer.app.core.media

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.annotation.OptIn
import androidx.concurrent.futures.CallbackToFutureAdapter
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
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
import com.google.common.util.concurrent.ListenableFuture
import com.pranavplayer.app.MainActivity
import com.pranavplayer.app.core.datastore.MusicQueueCheckpoint
import com.pranavplayer.app.core.datastore.PersistedQueueItem
import com.pranavplayer.app.core.datastore.UserPreferencesRepository
import com.pranavplayer.app.feature.widget.WidgetStateStore
import com.pranavplayer.core.nativebridge.DspSettings
import com.pranavplayer.core.nativebridge.RustAudioProcessor
import dagger.hilt.android.AndroidEntryPoint
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * HyperOS 3 / Android 16 hardened MediaSessionService:
 * - foregroundServiceType="mediaPlayback" + dynamic WAKE_MODE_LOCAL / WAKE_MODE_NETWORK
 * - Never kills active audio playback when swiped away in Recent Apps (onTaskRemoved fix)
 * - Full MediaSession.Callback.onPlaybackResumption() for Bluetooth/lockscreen cold-start resume
 * - Shares zero-GC RustAudioProcessor (10-band EQ, 200% boost, Night Mode, Sing vocal reduction)
 */
@OptIn(UnstableApi::class)
@AndroidEntryPoint
class PranavPlaybackService : MediaSessionService() {

    @Inject
    lateinit var preferencesRepository: UserPreferencesRepository

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaSession: MediaSession? = null
    private var exoPlayer: ExoPlayer? = null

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
                if (!isPlaying) persistQuickCheckpoint(player)
                syncWidgetSnapshot(player)
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                if (player.hasNextMediaItem()) {
                    player.seekToNextMediaItem()
                    player.prepare()
                    player.play()
                } else {
                    player.pause()
                    syncWidgetSnapshot(player)
                }
            }

            override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
                // Immediately save checkpoint on transient/permanent audio focus loss
                if (playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
                    persistQuickCheckpoint(player)
                }
            }
        })
        applyMusicAudioOffload(player, sharedAudioProcessor.isFlatBypass())
        exoPlayer = player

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
                        val restoredItems = cp.items.map { item ->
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

    /**
     * Critical HyperOS 3 / Redmi survival guard:
     * When swiped out of Recent Apps, keep background music & foreground notification running
     * if playback is active; only stop the service when paused or ended.
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player != null) {
            persistQuickCheckpoint(player)
        }
        val isActivelyPlaying = player != null &&
            player.playWhenReady &&
            player.mediaItemCount > 0 &&
            player.playbackState != Player.STATE_ENDED &&
            player.playbackState != Player.STATE_IDLE
        if (!isActivelyPlaying) {
            stopSelf()
        }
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

    private fun syncWidgetSnapshot(player: Player) {
        val md = player.currentMediaItem?.mediaMetadata
        val title = md?.title?.toString().orEmpty().ifBlank { "Pranav Player" }
        val artist = md?.artist?.toString().orEmpty().ifBlank { "100% Offline Music" }
        val isPlaying = player.isPlaying
        serviceScope.launch(Dispatchers.IO) {
            WidgetStateStore.update(this@PranavPlaybackService, title, artist, isPlaying)
        }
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
        val checkpoint = MusicQueueCheckpoint(
            items = items,
            currentIndex = player.currentMediaItemIndex.coerceIn(0, items.lastIndex),
            positionMs = player.currentPosition.coerceAtLeast(0L),
            shuffleEnabled = player.shuffleModeEnabled,
            repeatMode = player.repeatMode,
            playbackSpeed = player.playbackParameters.speed,
            updatedAt = System.currentTimeMillis(),
        )
        serviceScope.launch(Dispatchers.IO) {
            runCatching { preferencesRepository.saveMusicQueueCheckpoint(checkpoint) }
        }
    }

    private fun ensurePlaybackNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val existing = nm.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Pranav Media Playback",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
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

    companion object {
        const val CHANNEL_ID = "pranav_media_playback_channel"
        const val ACTION_STOP_AND_RELEASE = "com.pranavplayer.action.STOP_AND_RELEASE_MUSIC"
        const val ACTION_TOGGLE_PLAY_PAUSE = "com.pranavplayer.action.TOGGLE_PLAY_PAUSE_MUSIC"
        const val ACTION_NEXT_TRACK = "com.pranavplayer.action.NEXT_TRACK_MUSIC"
        const val ACTION_PREV_TRACK = "com.pranavplayer.action.PREV_TRACK_MUSIC"
        val sharedAudioProcessor: RustAudioProcessor = RustAudioProcessor(DspSettings())
    }
}
