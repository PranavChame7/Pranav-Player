package com.pranavplayer.app.core.ui.motion

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2

/**
 * Interactive 3D Touch-Tilt Modifier:
 * Physically depresses the exact corner/edge touched by the user's thumb (up to ±maxTiltDeg),
 * scales smoothly to pressedScale, and glides a specular light sheen across the surface in draw phase.
 * Strictly zero recompositions on draw updates.
 */
fun Modifier.pressTilt3D(
    enabled: Boolean = true,
    maxTiltDeg: Float = 8f,
    pressedScale: Float = 0.965f,
): Modifier = composed {
    val motion = LocalPranavMotionConfig.current
    val active3D = enabled && motion.threeDEnabled
    if (!active3D) return@composed this

    var isPressed by remember { mutableStateOf(false) }
    var targetRotX by remember { mutableFloatStateOf(0f) }
    var targetRotY by remember { mutableFloatStateOf(0f) }
    var touchNormX by remember { mutableFloatStateOf(0.5f) }
    var touchNormY by remember { mutableFloatStateOf(0.5f) }

    val animRotX by animateFloatAsState(if (isPressed) targetRotX else 0f, PranavMotion.spatialBouncy(), label = "tiltX")
    val animRotY by animateFloatAsState(if (isPressed) targetRotY else 0f, PranavMotion.spatialBouncy(), label = "tiltY")
    val animScale by animateFloatAsState(if (isPressed) pressedScale else 1f, PranavMotion.spatialSnappy(), label = "tiltScale")
    val sheenAlpha by animateFloatAsState(if (isPressed) 0.16f else 0f, PranavMotion.effectFast(), label = "sheenAlpha")

    this
        .pointerInput(active3D) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val w = size.width.toFloat().coerceAtLeast(1f)
                val h = size.height.toFloat().coerceAtLeast(1f)
                val nx = (down.position.x / w).coerceIn(0f, 1f)
                val ny = (down.position.y / h).coerceIn(0f, 1f)
                touchNormX = nx
                touchNormY = ny
                targetRotY = (nx - 0.5f) * 2f * maxTiltDeg
                targetRotX = (0.5f - ny) * 2f * maxTiltDeg
                isPressed = true
                waitForUpOrCancellation()
                isPressed = false
            }
        }
        .graphicsLayer {
            rotationX = animRotX
            rotationY = animRotY
            scaleX = animScale
            scaleY = animScale
            cameraDistance = 14f * density
        }
        .drawWithContent {
            drawContent()
            if (sheenAlpha > 0.005f && size.width > 0f && size.height > 0f) {
                val center = Offset(size.width * touchNormX, size.height * touchNormY)
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = sheenAlpha), Color.Transparent),
                        center = center,
                        radius = size.maxDimension * 0.72f,
                    )
                )
            }
        }
}

/**
 * 3D Depth Coverflow Carousel Modifier for horizontal LazyRow cards (Continue Watching & Featured Albums).
 * Reads LazyListState.layoutInfo strictly inside graphicsLayer {} (draw phase) for locked 144Hz scrolling.
 */
fun Modifier.coverflow3D(
    lazyListState: LazyListState,
    itemKey: Any,
    maxRotationY: Float = 16f,
    minScale: Float = 0.90f,
): Modifier = composed {
    val motion = LocalPranavMotionConfig.current
    if (!motion.threeDEnabled) return@composed this

    this.graphicsLayer {
        val layoutInfo = lazyListState.layoutInfo
        val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == itemKey }
        if (itemInfo != null && layoutInfo.viewportSize.width > 0) {
            val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
            val itemCenter = itemInfo.offset + itemInfo.size / 2f
            val normDist = ((itemCenter - viewportCenter) / (layoutInfo.viewportSize.width * 0.55f)).coerceIn(-1f, 1f)
            val absDist = abs(normDist)
            rotationY = -normDist * maxRotationY
            val s = 1f - (1f - minScale) * absDist
            scaleX = s
            scaleY = s
            translationX = -normDist * 14f * density
            alpha = (1f - 0.14f * absDist).coerceIn(0.82f, 1f)
            cameraDistance = 14f * density
        }
    }
}

/**
 * Smooth 180-degree 3D Flip Card (used for Music Now Playing Album Art <-> Lossless Specs / Quick EQ).
 * Swaps faces cleanly at 90 degrees and counter-rotates back face by 180 degrees so content never mirrors.
 */
@Composable
fun FlipCard3D(
    flipped: Boolean,
    modifier: Modifier = Modifier,
    gyroTilt: Offset = Offset.Zero,
    front: @Composable () -> Unit,
    back: @Composable () -> Unit,
) {
    val motion = LocalPranavMotionConfig.current
    val targetAngle = if (flipped) 180f else 0f
    val rotation by animateFloatAsState(
        targetValue = targetAngle,
        animationSpec = if (motion.isMinimal) PranavMotion.effectFast() else PranavMotion.spatialGentle(),
        label = "flipCard3D",
    )

    Box(
        modifier = modifier.graphicsLayer {
            rotationY = rotation + (if (motion.gyroActive) gyroTilt.x else 0f)
            rotationX = if (motion.gyroActive) gyroTilt.y else 0f
            cameraDistance = 16f * density
        },
    ) {
        if (rotation <= 90f) {
            front()
        } else {
            Box(modifier = Modifier.graphicsLayer { rotationY = 180f }) {
                back()
            }
        }
    }
}

/**
 * Lifecycle-aware low-rate Gyroscope / Rotation Vector 3D parallax state.
 * Registers Sensor.TYPE_ROTATION_VECTOR ONLY while RESUMED and enabled, with exponential low-pass
 * smoothing clamped cleanly to ±maxTiltDeg. Zero sensor leaks on pause/background/dispose.
 */
@Composable
fun rememberGyroscopeTilt(
    enabled: Boolean = true,
    maxTiltDeg: Float = 7.5f,
): State<Offset> {
    val tiltState = remember { mutableStateOf(Offset.Zero) }
    val motion = LocalPranavMotionConfig.current
    val shouldRun = enabled && motion.gyroActive
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(context, lifecycleOwner, shouldRun, maxTiltDeg) {
        if (!shouldRun) {
            tiltState.value = Offset.Zero
            return@DisposableEffect onDispose {}
        }
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (sensorManager == null || sensor == null) {
            return@DisposableEffect onDispose {}
        }

        val rotMatrix = FloatArray(9)
        var basePitch: Float? = null
        var baseRoll: Float? = null
        var smoothX = 0f
        var smoothY = 0f

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.values.size < 3 || event.values.any { !it.isFinite() }) return
                runCatching { SensorManager.getRotationMatrixFromVector(rotMatrix, event.values) }.onFailure { return }
                val pitch = asin((-rotMatrix[7]).coerceIn(-1f, 1f))
                val roll = atan2(rotMatrix[6], rotMatrix[8])
                if (!pitch.isFinite() || !roll.isFinite()) return
                if (basePitch == null || baseRoll == null) {
                    basePitch = pitch
                    baseRoll = roll
                }
                val dRollDeg = Math.toDegrees((roll - (baseRoll ?: roll)).toDouble()).toFloat()
                val dPitchDeg = Math.toDegrees((pitch - (basePitch ?: pitch)).toDouble()).toFloat()
                val targetX = (dRollDeg * 0.45f).coerceIn(-maxTiltDeg, maxTiltDeg)
                val targetY = (-dPitchDeg * 0.45f).coerceIn(-maxTiltDeg, maxTiltDeg)
                // Low-pass filter for buttery-smooth gyro parallax without hand jitter
                smoothX += (targetX - smoothX) * 0.12f
                smoothY += (targetY - smoothY) * 0.12f
                if (smoothX.isFinite() && smoothY.isFinite()) tiltState.value = Offset(smoothX, smoothY)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        var registered = false
        fun register() {
            if (!registered) {
                basePitch = null
                baseRoll = null
                sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
                registered = true
            }
        }
        fun unregister() {
            if (registered) {
                sensorManager.unregisterListener(listener)
                registered = false
            }
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> register()
                Lifecycle.Event.ON_PAUSE -> unregister()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) register()

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            unregister()
        }
    }

    return tiltState
}

/**
 * Fast, non-blocking 3D Perspective Scroll Entrance micro-reveal.
 * Animates rotationX (8deg -> 0deg), scale (0.94f -> 1f), and alpha (0f -> 1f) in draw phase.
 */
fun Modifier.scrollReveal3D(enabled: Boolean = true): Modifier = composed {
    val motion = LocalPranavMotionConfig.current
    if (!enabled || !motion.threeDEnabled) return@composed this

    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, animationSpec = PranavMotion.spatialSnappy())
    }
    this.graphicsLayer {
        val p = progress.value
        val inv = 1f - p
        rotationX = 8f * inv
        val s = 0.94f + 0.06f * p
        scaleX = s
        scaleY = s
        alpha = p.coerceIn(0f, 1f)
        cameraDistance = 14f * density
    }
}
