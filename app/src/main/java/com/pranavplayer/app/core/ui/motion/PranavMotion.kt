package com.pranavplayer.app.core.ui.motion

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle

object PranavMotion {
    fun <T> spatialDefault(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.78f, stiffness = 440f, visibilityThreshold = visibilityThreshold)
    fun <T> spatialBouncy(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.64f, stiffness = 380f, visibilityThreshold = visibilityThreshold)
    fun <T> spatialSnappy(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.82f, stiffness = 560f, visibilityThreshold = visibilityThreshold)
    fun <T> spatialGentle(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = 0.84f, stiffness = 280f, visibilityThreshold = visibilityThreshold)
    fun <T> effectDefault(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 420f, visibilityThreshold = visibilityThreshold)
    fun <T> effectFast(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 700f, visibilityThreshold = visibilityThreshold)
    fun <T> effectSlow(visibilityThreshold: T? = null): SpringSpec<T> =
        spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 220f, visibilityThreshold = visibilityThreshold)
}

@Composable
fun rememberWavePhase(active: Boolean = true, speed: Float = 2.8f): State<Float> {
    val phase = remember { mutableFloatStateOf(0f) }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, active, speed) {
        if (!active) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var lastNanos = 0L
            while (true) {
                withFrameNanos { frameNanos ->
                    if (lastNanos != 0L) {
                        val dtSec = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                        phase.floatValue = (phase.floatValue + dtSec * speed) % 628.3185f
                    }
                    lastNanos = frameNanos
                }
            }
        }
    }
    return phase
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
