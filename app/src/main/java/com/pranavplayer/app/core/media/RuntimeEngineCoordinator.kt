package com.pranavplayer.app.core.media

import android.content.Context
import android.content.Intent
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

enum class ActiveMediaEngine {
    IDLE,
    VIDEO,
    MUSIC,
}

/**
 * Coordinates strict mutual exclusion between the Video Engine and Music Engine so only the
 * actively playing media pipeline consumes CPU, MediaCodec, GPU, and RAM resources:
 * - Activating Video checkpoints Music queue/position, stops & releases Music ExoPlayer/service,
 *   and pauses Music ContentObservers.
 * - Activating Music checkpoints Video resume state, closes PopupVideoService, releases Video
 *   ExoPlayer/MediaCodec/SurfaceView & seekbar preview frame caches, and pauses Video ContentObservers.
 */
@Singleton
class RuntimeEngineCoordinator @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val _activeEngine = MutableStateFlow(ActiveMediaEngine.IDLE)
    val activeEngine: StateFlow<ActiveMediaEngine> = _activeEngine.asStateFlow()

    private val onReleaseMusicEngine = AtomicReference<(() -> Unit)?>(null)
    private val onReleaseVideoEngine = AtomicReference<(() -> Unit)?>(null)

    fun registerMusicTeardown(handler: () -> Unit) {
        onReleaseMusicEngine.set(handler)
    }

    fun registerVideoTeardown(handler: () -> Unit) {
        onReleaseVideoEngine.set(handler)
    }

    /**
     * Switches exclusively to the Video Engine: checkpoints & stops Music playback + service cleanly.
     */
    fun activateVideoEngine() {
        if (_activeEngine.value != ActiveMediaEngine.VIDEO) {
            onReleaseMusicEngine.get()?.invoke()
            runCatching {
                context.startService(
                    Intent(context, PranavPlaybackService::class.java)
                        .setAction(PranavPlaybackService.ACTION_STOP_AND_RELEASE)
                )
            }
            _activeEngine.value = ActiveMediaEngine.VIDEO
        }
    }

    /**
     * Switches exclusively to the Music Engine: closes Pop-Up Video, releases Video ExoPlayer/Codecs/Preview cache.
     */
    fun activateMusicEngine() {
        if (_activeEngine.value != ActiveMediaEngine.MUSIC) {
            onReleaseVideoEngine.get()?.invoke()
            runCatching {
                context.stopService(Intent(context, PopupVideoService::class.java))
            }
            _activeEngine.value = ActiveMediaEngine.MUSIC
        }
    }

    fun markVideoIdle() {
        if (_activeEngine.value == ActiveMediaEngine.VIDEO) {
            _activeEngine.value = ActiveMediaEngine.IDLE
        }
    }

    fun markMusicIdle() {
        if (_activeEngine.value == ActiveMediaEngine.MUSIC) {
            _activeEngine.value = ActiveMediaEngine.IDLE
        }
    }
}
