package com.pranavplayer.app.core.ui.motion

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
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
import kotlin.math.abs

/**
 * Standard Card Press Spring Modifier (Phase 3):
 * Scales a pressed card cleanly to 0.97 with a spring in the draw phase (zero recompositions).
 * Respects Android's remove-animations setting.
 */
fun Modifier.pressCardScale(
    enabled: Boolean = true,
    pressedScale: Float = PranavMotion.CARD_PRESS_SCALE,
): Modifier = composed {
    val motion = LocalPranavMotionConfig.current
    if (!enabled || motion.isReduced) return@composed this

    var isPressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = PranavMotion.cardPressSpring(),
        label = "cardPressScale",
    )

    this
        .pointerInput(enabled) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                isPressed = true
                waitForUpOrCancellation()
                isPressed = false
            }
        }
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
}

/**
 * Subtle 3D Touch-Tilt Modifier — used ONLY on large poster cards (Continue Watching & Featured Albums).
 * Scales to 0.97 with a gentle ±4° tilt and soft specular highlight in draw phase.
 */
fun Modifier.pressTilt3D(
    enabled: Boolean = true,
    maxTiltDeg: Float = 4f,
    pressedScale: Float = PranavMotion.CARD_PRESS_SCALE,
): Modifier = composed {
    val motion = LocalPranavMotionConfig.current
    if (!enabled || motion.isReduced) return@composed this
    if (!motion.threeDEnabled) return@composed this.pressCardScale(enabled = true, pressedScale = pressedScale)

    var isPressed by remember { mutableStateOf(false) }
    var targetRotX by remember { mutableFloatStateOf(0f) }
    var targetRotY by remember { mutableFloatStateOf(0f) }
    var touchNormX by remember { mutableFloatStateOf(0.5f) }
    var touchNormY by remember { mutableFloatStateOf(0.5f) }
    val clampedMaxTilt = maxTiltDeg.coerceIn(1f, 8f)

    val animRotX by animateFloatAsState(if (isPressed) targetRotX else 0f, PranavMotion.spatialBouncy(), label = "tiltX")
    val animRotY by animateFloatAsState(if (isPressed) targetRotY else 0f, PranavMotion.spatialBouncy(), label = "tiltY")
    val animScale by animateFloatAsState(if (isPressed) pressedScale else 1f, PranavMotion.cardPressSpring(), label = "tiltScale")
    val sheenAlpha by animateFloatAsState(if (isPressed) 0.15f else 0f, PranavMotion.effectFast(), label = "sheenAlpha")

    this
        .pointerInput(enabled) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val w = size.width.toFloat().coerceAtLeast(1f)
                val h = size.height.toFloat().coerceAtLeast(1f)
                val nx = (down.position.x / w).coerceIn(0f, 1f)
                val ny = (down.position.y / h).coerceIn(0f, 1f)
                touchNormX = nx
                touchNormY = ny
                targetRotY = (nx - 0.5f) * 2f * clampedMaxTilt
                targetRotX = (0.5f - ny) * 2f * clampedMaxTilt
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
            cameraDistance = 16f * density
        }
        .drawWithContent {
            drawContent()
            if (sheenAlpha > 0.005f && size.width > 0f && size.height > 0f) {
                val center = Offset(size.width * touchNormX, size.height * touchNormY)
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = sheenAlpha), Color.Transparent),
                        center = center,
                        radius = size.maxDimension * 0.70f,
                    )
                )
            }
        }
}

/** Expressive 3D Coverflow perspective for horizontal carousels (respects Remove Animations & Battery Saver). */
fun Modifier.coverflow3D(
    lazyListState: LazyListState,
    itemKey: Any,
    maxRotationY: Float = 11f,
    minScale: Float = 0.93f,
): Modifier = composed {
    val motion = LocalPranavMotionConfig.current
    if (!motion.threeDEnabled || motion.isReduced || maxRotationY <= 0f) return@composed this

    this.graphicsLayer {
        val layoutInfo = lazyListState.layoutInfo
        val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == itemKey }
        if (itemInfo != null && layoutInfo.viewportSize.width > 0) {
            val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
            val itemCenter = itemInfo.offset + itemInfo.size / 2f
            val norm = ((itemCenter - viewportCenter) / (layoutInfo.viewportSize.width * 0.58f)).coerceIn(-1f, 1f)
            val absNorm = abs(norm)
            rotationY = -norm * maxRotationY
            val s = 1f - (1f - minScale) * absNorm
            scaleX = s
            scaleY = s
            alpha = 1f - 0.14f * absNorm
            cameraDistance = 16f * density
        }
    }
}

/**
 * 180-degree 3D Flip Card — flips album artwork cleanly (320 ms) to reveal Lyrics on Now Playing.
 * Respects Android's "Remove animations" setting with instant swap.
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
        animationSpec = if (motion.isReduced) snap() else PranavMotion.flipCardSpec(),
        label = "flipCard3D",
    )

    Box(
        modifier = modifier.graphicsLayer {
            rotationY = rotation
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

/** Phase 3: Gyroscope parallax is intentionally kept off (returns Offset.Zero with zero sensor usage). */
@Composable
fun rememberGyroscopeTilt(
    enabled: Boolean = false,
    maxTiltDeg: Float = 0f,
): State<Offset> = remember { mutableStateOf(Offset.Zero) }

/** Phase 3: Scroll-reveal 3D tilt removed from long lists to keep 120 Hz scrolling steady. */
fun Modifier.scrollReveal3D(enabled: Boolean = false): Modifier = this
