package com.pranavplayer.app.core.ui.motion

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.pranavplayer.app.core.datastore.VisualEffectsMode

@Immutable
data class PranavMotionConfig(
    val mode: VisualEffectsMode = VisualEffectsMode.BALANCED,
    val gyroParallaxEnabled: Boolean = false,
    val systemReducedMotion: Boolean = false,
    val thermalThrottled: Boolean = false,
    val batterySaverActive: Boolean = false,
    val isWindowResumed: Boolean = true,
    val experimentalFeaturesEnabled: Boolean = true,
) {
    val effectiveMode: VisualEffectsMode
        get() = when {
            systemReducedMotion -> VisualEffectsMode.MINIMAL
            batterySaverActive || thermalThrottled -> VisualEffectsMode.MINIMAL
            !experimentalFeaturesEnabled && mode == VisualEffectsMode.ULTRA_3D -> VisualEffectsMode.BALANCED
            else -> mode
        }

    val isMinimal: Boolean get() = effectiveMode == VisualEffectsMode.MINIMAL
    val isReduced: Boolean get() = systemReducedMotion || isMinimal

    /** Shaders strictly stop when hidden, paused, in battery saver, under heat, or remove-animations is on. */
    val shadersEnabled: Boolean
        get() = isWindowResumed &&
            !systemReducedMotion &&
            !batterySaverActive &&
            !thermalThrottled &&
            experimentalFeaturesEnabled &&
            effectiveMode == VisualEffectsMode.ULTRA_3D

    /** Purposeful 3D (album art carousel depth, flip artwork to lyrics, subtle poster press tilt). */
    val threeDEnabled: Boolean
        get() = !systemReducedMotion && !batterySaverActive && !thermalThrottled && effectiveMode != VisualEffectsMode.MINIMAL

    /** Phase 3: Gyroscope parallax stays off to preserve battery and steady framing. */
    val gyroActive: Boolean get() = false
}

val LocalPranavMotionConfig = staticCompositionLocalOf { PranavMotionConfig() }

/**
 * Private Cinema motion tokens tuned for 60 Hz & 120 Hz displays.
 */
object PranavMotion {
    const val VIDEO_OPEN_MS = 320
    const val PLAY_PAUSE_MORPH_MS = 200
    const val TRACK_CHANGE_MS = 320
    const val FLIP_CARD_MS = 320
    const val FAST_MS = 160
    const val CARD_PRESS_SCALE = 0.97f

    fun <T> videoOpenSpec(): TweenSpec<T> =
        tween(durationMillis = VIDEO_OPEN_MS, easing = FastOutSlowInEasing)

    fun <T> playPauseMorphSpec(): TweenSpec<T> =
        tween(durationMillis = PLAY_PAUSE_MORPH_MS, easing = FastOutSlowInEasing)

    fun <T> trackChangeSpec(): TweenSpec<T> =
        tween(durationMillis = TRACK_CHANGE_MS, easing = FastOutSlowInEasing)

    fun <T> flipCardSpec(): TweenSpec<T> =
        tween(durationMillis = FLIP_CARD_MS, easing = FastOutSlowInEasing)

    fun <T> cardPressSpring(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.78f, stiffness = 520f, visibilityThreshold = visibilityThreshold)

    fun <T> spatialDefault(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.80f, stiffness = 420f, visibilityThreshold = visibilityThreshold)

    fun <T> spatialBouncy(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.68f, stiffness = 380f, visibilityThreshold = visibilityThreshold)

    fun <T> spatialSnappy(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.82f, stiffness = 560f, visibilityThreshold = visibilityThreshold)

    fun <T> spatialGentle(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.84f, stiffness = 280f, visibilityThreshold = visibilityThreshold)

    fun <T> effectDefault(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 420f, visibilityThreshold = visibilityThreshold)

    fun <T> effectFast(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 700f, visibilityThreshold = visibilityThreshold)

    fun <T> effectSlow(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 200f, visibilityThreshold = visibilityThreshold)

    fun isSystemAnimatorDisabled(context: Context): Boolean = runCatching {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }.getOrDefault(false)

    fun isPowerSaveMode(context: Context): Boolean = runCatching {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        pm.isPowerSaveMode
    }.getOrDefault(false)

    fun isDeviceThermallyWarm(context: Context): Boolean = runCatching {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            pm.currentThermalStatus >= PowerManager.THERMAL_STATUS_MODERATE
        } else false
    }.getOrDefault(false)
}

/**
 * Live lifecycle/power/thermal-aware motion configuration.
 * Automatically halts shaders when the app is hidden, paused, in battery saver, under thermal load,
 * or when Android's "Remove animations" setting is enabled.
 */
@Composable
fun rememberPranavMotionConfig(
    context: Context,
    mode: VisualEffectsMode,
    experimentalFeaturesEnabled: Boolean,
): PranavMotionConfig {
    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember { mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    var systemReduced by remember { mutableStateOf(PranavMotion.isSystemAnimatorDisabled(context)) }
    var batterySaver by remember { mutableStateOf(PranavMotion.isPowerSaveMode(context)) }
    var thermalWarm by remember { mutableStateOf(PranavMotion.isDeviceThermallyWarm(context)) }

    DisposableEffect(context, lifecycleOwner) {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    isResumed = true
                    systemReduced = PranavMotion.isSystemAnimatorDisabled(context)
                    batterySaver = PranavMotion.isPowerSaveMode(context)
                    thermalWarm = PranavMotion.isDeviceThermallyWarm(context)
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    isResumed = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

        val powerReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == PowerManager.ACTION_POWER_SAVE_MODE_CHANGED) {
                    batterySaver = PranavMotion.isPowerSaveMode(context)
                }
            }
        }
        runCatching {
            ContextCompat.registerReceiver(
                context,
                powerReceiver,
                IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }

        val thermalListener = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pm != null) {
            PowerManager.OnThermalStatusChangedListener { status ->
                thermalWarm = status >= PowerManager.THERMAL_STATUS_MODERATE
            }.also { listener -> runCatching { pm.addThermalStatusListener(listener) } }
        } else null

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            runCatching { context.unregisterReceiver(powerReceiver) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && pm != null && thermalListener != null) {
                runCatching { pm.removeThermalStatusListener(thermalListener) }
            }
        }
    }

    return remember(mode, experimentalFeaturesEnabled, systemReduced, thermalWarm, batterySaver, isResumed) {
        PranavMotionConfig(
            mode = mode,
            gyroParallaxEnabled = false,
            systemReducedMotion = systemReduced,
            thermalThrottled = thermalWarm,
            batterySaverActive = batterySaver,
            isWindowResumed = isResumed,
            experimentalFeaturesEnabled = experimentalFeaturesEnabled,
        )
    }
}

/**
 * Lifecycle-gated frame clock advancing shader time ONLY while RESUMED and shaders are permitted.
 * Guarantees 0% idle, background, battery-saver, or thermal GPU drain.
 */
@Composable
fun rememberShaderTimeSeconds(active: Boolean = true, speed: Float = 1f): State<Float> {
    val timeState = remember { mutableFloatStateOf(0f) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val motion = LocalPranavMotionConfig.current
    val shouldTick = active && motion.shadersEnabled

    LaunchedEffect(lifecycleOwner, shouldTick, speed) {
        if (!shouldTick) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var lastNanos = 0L
            while (true) {
                withFrameNanos { frameNanos ->
                    if (lastNanos != 0L) {
                        val dtSec = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                        timeState.floatValue = (timeState.floatValue + dtSec * speed) % 628.3185f
                    }
                    lastNanos = frameNanos
                }
            }
        }
    }
    return timeState
}

@Composable
fun rememberWavePhase(active: Boolean = true, speed: Float = 2.8f): State<Float> {
    val timeState = remember { mutableFloatStateOf(0f) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val motion = LocalPranavMotionConfig.current
    val shouldTick = active && !motion.isReduced && motion.isWindowResumed

    LaunchedEffect(lifecycleOwner, shouldTick, speed) {
        if (!shouldTick) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var lastNanos = 0L
            while (true) {
                withFrameNanos { frameNanos ->
                    if (lastNanos != 0L) {
                        val dtSec = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                        timeState.floatValue = (timeState.floatValue + dtSec * speed) % 628.3185f
                    }
                    lastNanos = frameNanos
                }
            }
        }
    }
    return timeState
}

object PranavHaptics {
    fun lightTap(view: View) {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) HapticFeedbackConstants.KEYBOARD_PRESS else HapticFeedbackConstants.VIRTUAL_KEY
        view.performHapticFeedback(code)
    }
    fun primaryAction(view: View) { view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) }
    fun confirm(view: View) {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
        view.performHapticFeedback(code)
    }
    fun reject(view: View) {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS
        view.performHapticFeedback(code)
    }
    fun tick(view: View) { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
}
