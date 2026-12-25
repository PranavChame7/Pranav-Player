package com.pranavplayer.app.core.ui.motion

import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.pranavplayer.app.core.datastore.VisualEffectsMode

@Immutable
data class PranavMotionConfig(
    val mode: VisualEffectsMode = VisualEffectsMode.BALANCED,
    val gyroParallaxEnabled: Boolean = false,
    val systemReducedMotion: Boolean = false,
    val thermalThrottled: Boolean = false,
) {
    val effectiveMode: VisualEffectsMode
        get() = when {
            systemReducedMotion -> VisualEffectsMode.MINIMAL
            thermalThrottled && mode == VisualEffectsMode.ULTRA_3D -> VisualEffectsMode.BALANCED
            else -> mode
        }

    val isMinimal: Boolean get() = effectiveMode == VisualEffectsMode.MINIMAL
    val isReduced: Boolean get() = isMinimal
    val shadersEnabled: Boolean get() = effectiveMode == VisualEffectsMode.ULTRA_3D
    val threeDEnabled: Boolean get() = effectiveMode != VisualEffectsMode.MINIMAL
    val gyroActive: Boolean get() = effectiveMode == VisualEffectsMode.ULTRA_3D && gyroParallaxEnabled
}

val LocalPranavMotionConfig = staticCompositionLocalOf { PranavMotionConfig() }

/**
 * V5 Expressive physics-driven spring tokens tuned for 120–144Hz panels.
 */
object PranavMotion {
    fun <T> spatialDefault(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.76f, stiffness = 420f, visibilityThreshold = visibilityThreshold)

    fun <T> spatialBouncy(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.60f, stiffness = 360f, visibilityThreshold = visibilityThreshold)

    fun <T> spatialSnappy(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.80f, stiffness = 560f, visibilityThreshold = visibilityThreshold)

    fun <T> spatialGentle(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.82f, stiffness = 260f, visibilityThreshold = visibilityThreshold)

    fun <T> effectDefault(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 420f, visibilityThreshold = visibilityThreshold)

    fun <T> effectFast(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 700f, visibilityThreshold = visibilityThreshold)

    fun <T> effectSlow(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 200f, visibilityThreshold = visibilityThreshold)

    fun isSystemAnimatorDisabled(context: Context): Boolean = runCatching {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }.getOrDefault(false)

    fun isDeviceThermallyWarm(context: Context): Boolean = runCatching {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        val powerSave = pm.isPowerSaveMode
        val hot = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            pm.currentThermalStatus >= PowerManager.THERMAL_STATUS_MODERATE
        } else false
        powerSave || hot
    }.getOrDefault(false)
}

/**
 * Lifecycle-gated frame clock advancing shader time ONLY while RESUMED and effects are enabled.
 * Guarantees 0% idle & background GPU drain.
 */
@Composable
fun rememberShaderTimeSeconds(active: Boolean = true, speed: Float = 1f): State<Float> {
    val timeState = remember { mutableFloatStateOf(0f) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val motion = LocalPranavMotionConfig.current
    val shouldTick = active && !motion.isMinimal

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
fun rememberWavePhase(active: Boolean = true, speed: Float = 2.8f): State<Float> =
    rememberShaderTimeSeconds(active = active, speed = speed)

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
