package com.pranavplayer.app.core.ui.motion

import android.content.Context
import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.pranavplayer.app.core.datastore.MotionIntensity

@Immutable
data class PranavMotionConfig(
    val intensity: MotionIntensity = MotionIntensity.ULTRA_3D,
    val gyroParallaxEnabled: Boolean = true,
    val systemReducedMotion: Boolean = false,
) {
    val effectiveIntensity: MotionIntensity
        get() = if (systemReducedMotion) MotionIntensity.REDUCED else intensity

    val isUltra3D: Boolean get() = effectiveIntensity == MotionIntensity.ULTRA_3D
    val isReduced: Boolean get() = effectiveIntensity == MotionIntensity.REDUCED
    val shadersEnabled: Boolean get() = isUltra3D
    val threeDEnabled: Boolean get() = isUltra3D
    val gyroActive: Boolean get() = isUltra3D && gyroParallaxEnabled
}

val LocalPranavMotionConfig = staticCompositionLocalOf { PranavMotionConfig() }

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }

val LocalAnimatedVisibilityScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/**
 * Material 3 Expressive physics-driven spring tokens.
 * - Spatial springs feature subtle organic overshoot for movement, scaling, 3D tilts, shape morphs & sheets.
 * - Effect springs are critically damped (zero overshoot) for colors, glows, alpha fades & backdrops.
 */
object PranavMotion {
    fun <T> spatialDefault(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.72f, stiffness = 420f, visibilityThreshold = visibilityThreshold)

    fun <T> spatialBouncy(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.58f, stiffness = 360f, visibilityThreshold = visibilityThreshold)

    fun <T> spatialSnappy(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.78f, stiffness = 560f, visibilityThreshold = visibilityThreshold)

    fun <T> spatialGentle(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.80f, stiffness = 260f, visibilityThreshold = visibilityThreshold)

    fun <T> effectDefault(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 420f, visibilityThreshold = visibilityThreshold)

    fun <T> effectFast(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 700f, visibilityThreshold = visibilityThreshold)

    fun <T> effectSlow(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 200f, visibilityThreshold = visibilityThreshold)

    fun isSystemAnimatorDisabled(context: Context): Boolean = runCatching {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }.getOrDefault(false)
}

/**
 * Lifecycle-gated frame clock advancing shader time ONLY while the composable is RESUMED and active.
 * Guarantees 0% idle & background GPU drain on Redmi 15 5G / Adreno 619 when screen turns off or
 * background music plays.
 */
@Composable
fun rememberShaderTimeSeconds(active: Boolean = true, speed: Float = 1f): State<Float> {
    val timeState = remember { mutableFloatStateOf(0f) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val motionConfig = LocalPranavMotionConfig.current
    val shouldTick = active && !motionConfig.isReduced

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

/** Differentiated tactile haptics tuned for Redmi / Android 16 linear motors. */
object PranavHaptics {
    fun lightTap(view: View) {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            HapticFeedbackConstants.KEYBOARD_PRESS
        } else HapticFeedbackConstants.VIRTUAL_KEY
        view.performHapticFeedback(code)
    }

    fun primaryAction(view: View) {
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }

    fun confirm(view: View) {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CONFIRM
        } else HapticFeedbackConstants.VIRTUAL_KEY
        view.performHapticFeedback(code)
    }

    fun reject(view: View) {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.REJECT
        } else HapticFeedbackConstants.LONG_PRESS
        view.performHapticFeedback(code)
    }

    fun tick(view: View) {
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }
}
