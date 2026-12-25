package com.pranavplayer.app.core.media

import android.content.Context
import android.content.Intent
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

enum class ActiveMediaEngine {
    IDLE,
    VIDEO,
    MUSIC,
}

/**
 * Coordinates strict mutual exclusion between the Video Engines (Media3 + LibVLC) and Music Engine
 * so only the actively playing media pipeline consumes CPU, MediaCodec, GPU, and RAM resources.
 */
@Singleton
class RuntimeEngineCoordinator @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val _activeEngine = MutableStateFlow(ActiveMediaEngine.IDLE)
    val activeEngine: StateFlow<ActiveMediaEngine> = _activeEngine.asStateFlow()

    private val onReleaseMusicEngine = AtomicReference<(() -> Unit)?>(null)
    private val videoTeardownHandlers = CopyOnWriteArrayList<() -> Unit>()

    fun registerMusicTeardown(handler: () -> Unit) {
        onReleaseMusicEngine.set(handler)
    }

    fun registerVideoTeardown(handler: () -> Unit) {
        videoTeardownHandlers.addIfAbsent(handler)
    }

    fun activateVideoEngine() {
        if (_activeEngine.value != ActiveMediaEngine.VIDEO) {
            onReleaseMusicEngine.get()?.invoke()
            runCatching {
                context.stopService(Intent(context, PranavPlaybackService::class.java))
            }
            _activeEngine.value = ActiveMediaEngine.VIDEO
        }
    }

    fun activateMusicEngine() {
        if (_activeEngine.value != ActiveMediaEngine.MUSIC) {
            videoTeardownHandlers.forEach { runCatching { it.invoke() } }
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
