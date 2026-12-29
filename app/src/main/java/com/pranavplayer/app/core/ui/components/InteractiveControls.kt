package com.pranavplayer.app.core.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.pranavplayer.app.core.datastore.VaultSecretGesture
import com.pranavplayer.app.core.media.ChapterMarker
import com.pranavplayer.app.core.ui.motion.LocalPranavMotionConfig
import com.pranavplayer.app.core.ui.motion.PranavHaptics
import com.pranavplayer.app.core.ui.motion.PranavMotion
import com.pranavplayer.app.core.ui.motion.rememberWavePhase
import com.pranavplayer.app.core.ui.theme.LocalPranavColors
import com.pranavplayer.app.core.ui.theme.LocalPranavTokens
import com.pranavplayer.app.core.ui.theme.PranavShapes
import com.pranavplayer.app.core.ui.theme.PranavSpace
import com.pranavplayer.app.core.ui.theme.TabularLabelSmall
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import androidx.compose.foundation.layout.navigationBarsPadding
import com.pranavplayer.app.core.ui.shaders.liquidGlassSheen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.gestures.detectVerticalDragGestures

/**
 * Tactile Elastic Glow Button:
 * Spring-squish press (0.92f -> bouncy 1.03f -> 1f), exact touch-point shockwave glow bloom,
 * luminous hairline rim highlight on press, and crisp differentiated haptics.
 */
@Composable
fun PranavGlowButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
    shape: RoundedCornerShape = PranavShapes.Card,
    content: @Composable () -> Unit,
) {
    val view = LocalView.current
    val motion = LocalPranavMotionConfig.current
    val scope = rememberCoroutineScope()
    val scale = remember { Animatable(1f) }
    var pressed by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier
            .sizeIn(minHeight = PranavSpace.MinTouchTarget)
            .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
            .clip(shape)
            .pointerInput(enabled, motion.isReduced) {
                if (!enabled) return@pointerInput
                detectTapGestures(
                    onPress = {
                        pressed = true
                        if (!motion.isReduced) scale.animateTo(PranavMotion.CARD_PRESS_SCALE, PranavMotion.cardPressSpring())
                        val released = tryAwaitRelease()
                        pressed = false
                        if (!motion.isReduced) {
                            scope.launch { scale.animateTo(1f, PranavMotion.cardPressSpring()) }
                        }
                        if (released) {
                            PranavHaptics.primaryAction(view)
                            onClick()
                        }
                    },
                )
            },
        shape = shape,
        color = if (enabled) containerColor else containerColor.copy(alpha = 0.4f),
        contentColor = contentColor,
        border = BorderStroke(1.dp, if (pressed) accentColor.copy(alpha = 0.85f) else LocalPranavColors.current.hairlineBorder),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = PranavSpace.Sm, vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            content()
        }
    }
}

/** Tactile Icon Button meeting 48 dp minimum touch target with spring press & light haptic. */
@Composable
fun PranavIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = PranavSpace.MinTouchTarget,
    glowColor: Color = MaterialTheme.colorScheme.primary,
    content: @Composable () -> Unit,
) {
    val view = LocalView.current
    val motion = LocalPranavMotionConfig.current
    val scope = rememberCoroutineScope()
    val scale = remember { Animatable(1f) }
    var pressed by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .sizeIn(minWidth = PranavSpace.MinTouchTarget, minHeight = PranavSpace.MinTouchTarget)
            .size(size)
            .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
            .clip(CircleShape)
            .background(if (pressed) glowColor.copy(alpha = 0.18f) else Color.Transparent)
            .pointerInput(motion.isReduced) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        if (!motion.isReduced) scale.animateTo(0.92f, PranavMotion.cardPressSpring())
                        val ok = tryAwaitRelease()
                        pressed = false
                        if (!motion.isReduced) scope.launch { scale.animateTo(1f, PranavMotion.cardPressSpring()) }
                        if (ok) {
                            PranavHaptics.lightTap(view)
                            onClick()
                        }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

/**
 * Shape-Morphing Play / Pause Button (Phase 3: exact 200 ms icon morph, respects remove-animations).
 */
@Composable
fun MorphingPlayPauseButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    buttonSize: Dp = 64.dp,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    iconColor: Color = MaterialTheme.colorScheme.onPrimary,
) {
    val view = LocalView.current
    val motion = LocalPranavMotionConfig.current
    val scope = rememberCoroutineScope()
    val morph by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = if (motion.isReduced) snap() else PranavMotion.playPauseMorphSpec(),
        label = "ppMorph",
    )
    val pressScale = remember { Animatable(1f) }
    val cornerPercent = (50f - 20f * morph).roundToInt().coerceIn(28, 50)

    Surface(
        modifier = modifier
            .sizeIn(minWidth = PranavSpace.MinTouchTarget, minHeight = PranavSpace.MinTouchTarget)
            .size(buttonSize)
            .graphicsLayer { scaleX = pressScale.value; scaleY = pressScale.value }
            .clip(RoundedCornerShape(percent = cornerPercent))
            .pointerInput(motion.isReduced) {
                detectTapGestures(
                    onPress = {
                        if (!motion.isReduced) pressScale.animateTo(0.92f, PranavMotion.cardPressSpring())
                        val ok = tryAwaitRelease()
                        if (!motion.isReduced) scope.launch { pressScale.animateTo(1f, PranavMotion.cardPressSpring()) }
                        if (ok) {
                            PranavHaptics.confirm(view)
                            onClick()
                        }
                    },
                )
            },
        shape = RoundedCornerShape(percent = cornerPercent),
        color = containerColor,
        shadowElevation = 4.dp,
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(buttonSize * 0.27f)) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas
            val m = morph.coerceIn(0f, 1f)

            // Smooth morph between Play triangle (m=0) and Pause dual vertical bars (m=1)
            val leftPath = Path().apply {
                moveTo(w * (0.18f - 0.04f * m), h * (0.10f + 0.02f * m))
                lineTo(w * (0.52f - 0.14f * m), h * (0.30f - 0.18f * m))
                lineTo(w * (0.52f - 0.14f * m), h * (0.70f + 0.18f * m))
                lineTo(w * (0.18f - 0.04f * m), h * (0.90f - 0.02f * m))
                close()
            }
            val rightPath = Path().apply {
                moveTo(w * (0.50f + 0.12f * m), h * (0.29f - 0.17f * m))
                lineTo(w * (0.88f - 0.02f * m), h * (0.50f - 0.38f * m))
                lineTo(w * (0.88f - 0.02f * m), h * (0.50f + 0.38f * m))
                lineTo(w * (0.50f + 0.12f * m), h * (0.71f + 0.17f * m))
                close()
            }
            drawPath(leftPath, color = iconColor)
            drawPath(rightPath, color = iconColor)
        }
    }
}

/**
 * Animated Heart / Favorite Burst:
 * Elastic spring pop + 8 cyan/magenta micro-sparkles bursting radially outward and fading cleanly.
 */
@Composable
fun FavoriteHeartBurstButton(
    isFavorite: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    inactiveTint: Color = Color.White,
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val heartScale = remember { Animatable(1f) }
    val burstProgress = remember { Animatable(0f) }

    Box(
        modifier = modifier
            .size(44.dp)
            .clickable {
                if (!isFavorite) {
                    PranavHaptics.confirm(view)
                    scope.launch {
                        heartScale.animateTo(1.32f, PranavMotion.spatialBouncy())
                        heartScale.animateTo(1f, PranavMotion.spatialDefault())
                    }
                    scope.launch {
                        burstProgress.snapTo(0.01f)
                        burstProgress.animateTo(1f, PranavMotion.effectDefault())
                        burstProgress.snapTo(0f)
                    }
                } else {
                    PranavHaptics.lightTap(view)
                }
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val p = burstProgress.value
            if (p <= 0.01f || p >= 0.99f) return@Canvas
            val cx = size.width / 2f
            val cy = size.height / 2f
            val maxR = size.minDimension * 0.48f
            val alpha = (1f - p).coerceIn(0f, 1f)
            val count = 8
            for (i in 0 until count) {
                val angle = (2.0 * PI * i / count).toFloat()
                val dist = maxR * (0.35f + 0.65f * p)
                val px = cx + cos(angle) * dist
                val py = cy + sin(angle) * dist
                val color = if (i % 2 == 0) Color(0xFFFFB547) else Color(0xFFFFD180)
                drawCircle(color.copy(alpha = alpha), radius = 2.6.dp.toPx() * (1f - p * 0.4f), center = Offset(px, py))
            }
        }
        Icon(
            imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = "Favorite",
            tint = if (isFavorite) MaterialTheme.colorScheme.primary else inactiveTint,
            modifier = Modifier
                .size(24.dp)
                .graphicsLayer { scaleX = heartScale.value; scaleY = heartScale.value },
        )
    }
}

/**
 * Fluid Sliding Liquid-Spring Segmented Pill (Video | Music hardware deck switcher).
 */
@Composable
fun <T> LiquidSegmentedPill(
    items: List<T>,
    selectedItem: T,
    labelOf: (T) -> String,
    iconOf: (T) -> ImageVector,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val selectedIdx = items.indexOf(selectedItem).coerceAtLeast(0)
    val animatedIndex by animateFloatAsState(selectedIdx.toFloat(), PranavMotion.spatialBouncy(), label = "pillSlide")
    val colors = LocalPranavColors.current

    val tokens = LocalPranavTokens.current
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(PranavShapes.Pill)
            .liquidGlassSheen(cornerRadius = 20.dp, isLight = tokens.isLightTheme),
        shape = PranavShapes.Pill,
        color = colors.glassCardFill,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, colors.glassHighlightBorder),
        shadowElevation = 4.dp,
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(4.dp)) {
            val segmentWidth = maxWidth / items.size.coerceAtLeast(1)
            val density = LocalDensity.current
            val offsetXPx = with(density) { (segmentWidth * animatedIndex).roundToPx() }

            // V10 MX + iPhone Liquid Glass glowing Aurora Ember sliding capsule
            Surface(
                modifier = Modifier
                    .offset { IntOffset(offsetXPx, 0) }
                    .width(segmentWidth)
                    .fillMaxHeight(),
                shape = RoundedCornerShape(16.dp),
                color = Color.Transparent,
                border = BorderStroke(1.dp, colors.glassHighlightBorder),
                shadowElevation = 6.dp,
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(colors.accentGradient)
                )
            }

            val isCompact4 = items.size >= 4
            val showIcon = !isCompact4 || maxWidth >= 340.dp
            Row(Modifier.fillMaxSize()) {
                items.forEachIndexed { idx, item ->
                    val isSelected = idx == selectedIdx
                    val iconScale by animateFloatAsState(if (isSelected) 1.08f else 0.95f, PranavMotion.spatialBouncy(), label = "segIcon")
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                if (!isSelected) {
                                    PranavHaptics.lightTap(view)
                                    onSelect(item)
                                }
                            }
                            .padding(horizontal = if (isCompact4) 3.dp else 6.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (showIcon) {
                            Icon(
                                imageVector = iconOf(item),
                                contentDescription = null,
                                tint = if (isSelected) colors.onAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(if (isCompact4) 14.dp else 17.dp)
                                    .graphicsLayer { scaleX = iconScale; scaleY = iconScale },
                            )
                            Spacer(Modifier.width(if (isCompact4) 3.dp else 6.dp))
                        }
                        Text(
                            text = labelOf(item),
                            style = if (isCompact4) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                            color = if (isSelected) colors.onAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Expressive Apple Music / Material 3 Wavy Audio Seekbar:
 * Smooth animated sine wave along played portion (ripples while playing, flattens cleanly when paused)
 * with a glowing magnetic thumb that expands smoothly on drag.
 */
@Composable
fun WavyAudioSeekbar(
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val safeDur = durationMs.coerceAtLeast(1L)
    val fraction = if (isDragging) dragFraction else (positionMs.toFloat() / safeDur).coerceIn(0f, 1f)

    val waveAmp by animateFloatAsState(if (isPlaying && !isDragging) 3.2f else 0f, PranavMotion.effectDefault(), label = "waveAmp")
    val thumbRadius by animateDpAsState(if (isDragging) 9.dp else 6.dp, PranavMotion.spatialBouncy(), label = "thumbR")
    val shaderTime by rememberWavePhase(active = isPlaying && !isDragging, speed = 3.2f)
    val colors = LocalPranavColors.current

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(32.dp)
            .pointerInput(safeDur) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    PranavHaptics.lightTap(view)
                    onSeek((frac * safeDur).toLong())
                }
            }
            .pointerInput(safeDur) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        dragFraction = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        PranavHaptics.tick(view)
                    },
                    onDragEnd = {
                        onSeek((dragFraction * safeDur).toLong())
                        isDragging = false
                    },
                    onDragCancel = { isDragging = false },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        dragFraction = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    },
                )
            },
    ) {
        val w = size.width
        val cy = size.height / 2f
        if (w <= 0f) return@Canvas
        val activeX = w * fraction

        // Inactive track
        drawLine(
            color = Color.White.copy(alpha = 0.24f),
            start = Offset(activeX, cy),
            end = Offset(w, cy),
            strokeWidth = 3.dp.toPx(),
            cap = StrokeCap.Round,
        )

        // Active wavy glowing line
        val ampPx = waveAmp.dp.toPx()
        val path = Path().apply {
            val steps = (activeX / 4f).toInt().coerceIn(2, 160)
            for (i in 0..steps) {
                val x = activeX * (i.toFloat() / steps)
                val y = cy + sin(x * 0.085f - shaderTime) * ampPx
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
        }
        drawPath(
            path = path,
            brush = colors.accentGradient,
            style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round),
        )

        // Glowing magnetic thumb
        val tr = thumbRadius.toPx()
        drawCircle(colors.accentCyan.copy(alpha = if (isDragging) 0.42f else 0.20f), radius = tr * 1.9f, center = Offset(activeX, cy))
        drawCircle(Color.White, radius = tr, center = Offset(activeX, cy))
    }
}

/**
 * Glowing Interactive Video Seekbar:
 * Thickens smoothly on touch, renders cyan-violet glowing fill + MKV chapter notches with haptic pop on crossing.
 */
@Composable
fun GlowingVideoSeekbar(
    positionMs: Long,
    durationMs: Long,
    chapters: List<ChapterMarker>,
    onScrubStart: (Long) -> Unit,
    onScrubMove: (Long) -> Unit,
    onScrubEnd: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    var isDragging by remember { mutableStateOf(false) }
    var dragTargetMs by remember { mutableLongStateOf(0L) }
    var lastChapterIdx by remember { mutableIntStateOf(-1) }

    val latestDuration by rememberUpdatedState(durationMs)
    val latestChapters by rememberUpdatedState(chapters)
    val latestOnStart by rememberUpdatedState(onScrubStart)
    val latestOnMove by rememberUpdatedState(onScrubMove)
    val latestOnEnd by rememberUpdatedState(onScrubEnd)

    val hasValidDuration = durationMs > 0L
    val safeDur = durationMs.coerceAtLeast(1L)
    val displayedMs = if (isDragging) dragTargetMs else positionMs
    val frac = if (hasValidDuration) (displayedMs.toFloat() / safeDur).coerceIn(0f, 1f) else 0f

    val trackThickness by animateDpAsState(if (isDragging) 7.dp else 4.dp, PranavMotion.spatialSnappy(), label = "vidTrack")
    val thumbRadius by animateDpAsState(if (isDragging) 9.5.dp else 6.5.dp, PranavMotion.spatialBouncy(), label = "vidThumb")
    val accent = MaterialTheme.colorScheme.primary
    val accentGradient = LocalPranavColors.current.accentGradient

    fun checkChapterHaptic(ms: Long) {
        val chs = latestChapters
        if (chs.isEmpty()) return
        val idx = chs.indexOfLast { it.startMs <= ms }
        if (idx != lastChapterIdx && lastChapterIdx != -1) {
            PranavHaptics.tick(view)
        }
        lastChapterIdx = idx
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val dur = latestDuration
                    val initialTarget = com.pranavplayer.app.feature.player.PlayerSeekMath.computeScrubTargetMs(
                        fraction = down.position.x / size.width.coerceAtLeast(1),
                        safeDurationMs = dur,
                    ) ?: return@awaitEachGesture
                    down.consume()

                    isDragging = true
                    dragTargetMs = initialTarget
                    lastChapterIdx = latestChapters.indexOfLast { it.startMs <= initialTarget }
                    PranavHaptics.lightTap(view)
                    latestOnStart(initialTarget)

                    var currentTarget = initialTarget
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                        if (change == null || !change.pressed) {
                            break
                        }
                        change.consume()
                        val movedTarget = com.pranavplayer.app.feature.player.PlayerSeekMath.computeScrubTargetMs(
                            fraction = change.position.x / size.width.coerceAtLeast(1),
                            safeDurationMs = latestDuration,
                        )
                        if (movedTarget != null) {
                            currentTarget = movedTarget
                            dragTargetMs = movedTarget
                            checkChapterHaptic(movedTarget)
                            latestOnMove(movedTarget)
                        }
                    }

                    isDragging = false
                    latestOnEnd(currentTarget)
                }
            },
    ) {
        val w = size.width
        val cy = size.height / 2f
        if (w <= 0f) return@Canvas
        val activeX = w * frac
        val strokePx = trackThickness.toPx()

        drawRoundRect(
            color = Color.White.copy(alpha = 0.28f),
            topLeft = Offset(0f, cy - strokePx / 2f),
            size = Size(w, strokePx),
            cornerRadius = CornerRadius(strokePx, strokePx),
        )
        if (activeX > 1f) {
            drawRoundRect(
                brush = accentGradient,
                topLeft = Offset(0f, cy - strokePx / 2f),
                size = Size(activeX, strokePx),
                cornerRadius = CornerRadius(strokePx, strokePx),
            )
        }
        if (hasValidDuration) {
            chapters.forEach { ch ->
                val cx = w * (ch.startMs.toFloat() / safeDur).coerceIn(0f, 1f)
                drawCircle(Color.White.copy(alpha = 0.85f), radius = if (isDragging) 3.5.dp.toPx() else 2.5.dp.toPx(), center = Offset(cx, cy))
            }
        }
        val tr = thumbRadius.toPx()
        drawCircle(
            accent.copy(alpha = if (isDragging) 0.42f else 0.24f),
            radius = tr * (if (isDragging) 1.85f else 1.45f),
            center = Offset(activeX, cy),
        )
        drawCircle(Color.White, radius = tr, center = Offset(activeX, cy))
    }
}

/**
 * Stealth Hidden Vault Unlock Header Title:
 * Pressing & holding "Pranav Player" for 1.5s fills a futuristic cyan-to-violet glowing progress
 * ring around the Pranav Player monogram, firing a confirm haptic + reveal into Stealth Vault.
 */
@Composable
fun VaultHeaderUnlockTitle(
    activeGesture: VaultSecretGesture,
    onUnlockVault: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val holdProgress = remember { Animatable(0f) }
    var tapCount by remember { mutableIntStateOf(0) }
    var lastTapMs by remember { mutableLongStateOf(0L) }
    val colors = LocalPranavColors.current

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .pointerInput(activeGesture) {
                detectTapGestures(
                    onPress = {
                        if (activeGesture == VaultSecretGesture.LONG_PRESS_HEADER) {
                            val job = scope.launch {
                                holdProgress.snapTo(0f)
                                val steps = 30
                                for (i in 1..steps) {
                                    delay(50L)
                                    holdProgress.snapTo(i.toFloat() / steps)
                                }
                                PranavHaptics.confirm(view)
                                holdProgress.snapTo(0f)
                                onUnlockVault()
                            }
                            tryAwaitRelease()
                            job.cancel()
                            scope.launch { holdProgress.animateTo(0f, PranavMotion.effectFast()) }
                        }
                    },
                    onTap = {
                        if (activeGesture == VaultSecretGesture.TRIPLE_TAP_HEADER) {
                            val now = System.currentTimeMillis()
                            tapCount = if (now - lastTapMs < 600L) tapCount + 1 else 1
                            lastTapMs = now
                            if (tapCount >= 3) {
                                tapCount = 0
                                PranavHaptics.confirm(view)
                                onUnlockVault()
                            }
                        }
                    },
                )
            }
            .padding(vertical = 4.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier.size(34.dp),
            shape = RoundedCornerShape(11.dp),
            color = Color.Transparent,
            border = BorderStroke(1.dp, colors.glassHighlightBorder),
            shadowElevation = 6.dp,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.accentGradient),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val p = holdProgress.value
                    if (p > 0.01f) {
                        drawArc(
                            color = Color.White,
                            startAngle = -90f,
                            sweepAngle = 360f * p,
                            useCenter = false,
                            style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = colors.onAccent,
                    modifier = Modifier.size(21.dp),
                )
            }
        }
        Spacer(Modifier.width(9.dp))
        Text(
            text = "Pranav Player",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * MX Player Upgraded Gesture HUD Components:
 * 1. Curved translucent double-tap seek arc + animated triple-chevron ripple + cumulative badge.
 */
@Composable
fun DoubleTapArcRipple(
    isRight: Boolean,
    cumulativeSeconds: Int,
    modifier: Modifier = Modifier,
) {
    val colors = LocalPranavColors.current
    val pulse = remember { Animatable(0f) }
    LaunchedEffect(cumulativeSeconds) {
        pulse.snapTo(0f)
        pulse.animateTo(1f, PranavMotion.spatialBouncy())
    }

    Box(
        modifier = modifier
            .fillMaxHeight(0.65f)
            .width(136.dp)
            .graphicsLayer {
                val s = 0.90f + 0.10f * pulse.value
                scaleX = s
                scaleY = s
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val radius = size.height * 0.62f
            val center = if (isRight) Offset(size.width * 1.15f, size.height / 2f) else Offset(-size.width * 0.15f, size.height / 2f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(colors.accentCyan.copy(alpha = 0.28f), Color.Black.copy(alpha = 0.50f), Color.Transparent),
                    center = center,
                    radius = radius,
                ),
                radius = radius,
                center = center,
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (isRight) "» » »" else "« « «",
                style = MaterialTheme.typography.titleMedium,
                color = colors.accentCyan,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = if (isRight) "+${cumulativeSeconds}s" else "-${cumulativeSeconds}s",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/**
 * 2. V10.2 MX + VLC + iPhone Liquid Glass Vertical Segmented Tick-Meter Capsule:
 * Renders 18 precision frosted ticks for Brightness (0–100%) and Volume/200% Rust Boost (Aurora Ember glow >100%).
 * Optionally accepts direct vertical drag input when pinned on the player HUD edges.
 */
@Composable
fun LiquidLevelCapsule(
    isVolume: Boolean,
    percent: Int,
    modifier: Modifier = Modifier,
    onDragPercent: ((Float) -> Unit)? = null,
) {
    val colors = LocalPranavColors.current
    val isBoost = isVolume && percent > 100
    val maxVal = if (isVolume) 200f else 100f
    val clampedPct = percent.coerceIn(0, maxVal.toInt())
    val fillFrac by animateFloatAsState((clampedPct / maxVal).coerceIn(0f, 1f), PranavMotion.effectFast(), label = "liquidFill")
    val latestPct by rememberUpdatedState(clampedPct.toFloat())
    val latestOnDrag by rememberUpdatedState(onDragPercent)

    val dragMod = if (onDragPercent != null) {
        Modifier.pointerInput(isVolume) {
            var running = latestPct
            detectVerticalDragGestures(
                onDragStart = { running = latestPct },
                onVerticalDrag = { change, dragAmount ->
                    change.consume()
                    val deltaPct = (-dragAmount / 160f) * maxVal
                    running = (running + deltaPct).coerceIn(0f, maxVal)
                    latestOnDrag?.invoke(running)
                },
            )
        }
    } else {
        Modifier
    }

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .liquidGlassSheen(cornerRadius = 24.dp, isLight = false)
            .then(dragMod),
        shape = RoundedCornerShape(24.dp),
        color = Color(0x9E0A0D14),
        border = if (isBoost) {
            BorderStroke(1.2.dp, colors.accentCyan.copy(alpha = 0.85f))
        } else {
            BorderStroke(1.dp, colors.glassHighlightBorder)
        },
        shadowElevation = 8.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = if (isVolume) Icons.Rounded.VolumeUp else Icons.Rounded.Brightness6,
                contentDescription = if (isVolume) "Volume $clampedPct percent" else "Brightness $clampedPct percent",
                tint = if (isBoost) colors.accentCyan else Color.White,
                modifier = Modifier.size(18.dp),
            )
            Canvas(
                modifier = Modifier
                    .width(16.dp)
                    .height(112.dp),
            ) {
                val ticks = 18
                val gap = size.height / ticks.toFloat()
                val barH = (gap * 0.44f).coerceAtLeast(1.8.dp.toPx())
                val filledTicks = (fillFrac * ticks).toInt()
                val boostStartTick = if (isVolume) ticks / 2 else ticks
                for (i in 0 until ticks) {
                    val y = size.height - (i + 1) * gap + (gap - barH) / 2f
                    val isLit = i < filledTicks
                    val tickColor = when {
                        !isLit -> Color.White.copy(alpha = 0.20f)
                        isVolume && i >= boostStartTick -> colors.accentCyan
                        else -> Color.White.copy(alpha = 0.94f)
                    }
                    val tickW = if (isLit && (i == filledTicks - 1)) size.width else size.width * 0.82f
                    val left = (size.width - tickW) / 2f
                    drawRoundRect(
                        color = tickColor,
                        topLeft = Offset(left, y),
                        size = Size(tickW, barH),
                        cornerRadius = CornerRadius(barH, barH),
                    )
                }
            }
            Text(
                text = "$clampedPct%",
                style = TabularLabelSmall,
                fontWeight = FontWeight.Bold,
                color = if (isBoost) colors.accentCyan else Color.White,
                maxLines = 1,
            )
        }
    }
}

/** 3. Elastic drop-down 2.0x Fast-Forward pill with animated chevrons. */
@Composable
fun FastForwardDropPill(
    visible: Boolean,
    speed: Float,
    modifier: Modifier = Modifier,
) {
    val colors = LocalPranavColors.current
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(PranavMotion.spatialBouncy()) { -it } + fadeIn(),
        exit = slideOutVertically(PranavMotion.effectFast()) { -it } + fadeOut(),
        modifier = modifier,
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color.Black.copy(alpha = 0.82f),
            border = BorderStroke(1.dp, colors.accentCyan.copy(alpha = 0.7f)),
            shadowElevation = 8.dp,
        ) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.FastForward, null, tint = colors.accentCyan, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("${speed}× Fast Forward »»", style = MaterialTheme.typography.labelLarge, color = Color.White)
            }
        }
    }
}

/** 4. Dynamic Pinch-to-Zoom percentage pill with instant reset. */
@Composable
fun ZoomMagneticPill(
    visible: Boolean,
    zoomPercent: Int,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalPranavColors.current
    AnimatedVisibility(
        visible = visible,
        enter = scaleIn(PranavMotion.spatialBouncy()) + fadeIn(),
        exit = scaleOut(PranavMotion.effectFast()) + fadeOut(),
        modifier = modifier,
    ) {
        Surface(
            modifier = Modifier.clip(RoundedCornerShape(18.dp)).clickable(onClick = onReset),
            shape = RoundedCornerShape(18.dp),
            color = Color.Black.copy(alpha = 0.80f),
            border = BorderStroke(1.dp, colors.accentCyan.copy(alpha = 0.5f)),
        ) {
            Text(
                text = "Zoom $zoomPercent% · Tap to Reset",
                style = TabularLabelSmall,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            )
        }
    }
}


/**
 * Modern Frosted Glass Circular Icon Button with spring press squish, specular rim border,
 * and active accent glow — used across Video Player HUD & Music Now Playing.
 */
/**
 * Frosted Glass Circular Icon Button — strictly for Video Player HUD & Artwork Overlays.
 * Meets 48 dp minimum touch target.
 */
@Composable
fun ModernGlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    size: Dp = PranavSpace.MinTouchTarget,
    iconSize: Dp = 22.dp,
    activeTint: Color = MaterialTheme.colorScheme.primary,
) {
    val view = LocalView.current
    val motion = LocalPranavMotionConfig.current
    val tokens = LocalPranavTokens.current
    val colors = LocalPranavColors.current
    val scope = rememberCoroutineScope()
    val scale = remember { Animatable(1f) }
    val activeBrush = Brush.linearGradient(
        listOf(activeTint.copy(alpha = 0.34f), colors.accentViolet.copy(alpha = 0.26f))
    )

    Box(
        modifier = modifier
            .sizeIn(minWidth = PranavSpace.MinTouchTarget, minHeight = PranavSpace.MinTouchTarget)
            .size(size)
            .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
            .clip(CircleShape)
            .then(
                if (active) Modifier.background(activeBrush)
                else Modifier.background(tokens.overlayGlassFill)
            )
            .liquidGlassSheen(cornerRadius = size / 2f, isLight = false)
            .then(
                if (active) Modifier.border(1.2.dp, activeTint.copy(alpha = 0.85f), CircleShape)
                else Modifier.border(1.dp, colors.glassHighlightBorder, CircleShape)
            )
            .pointerInput(motion.isReduced) {
                detectTapGestures(
                    onPress = {
                        if (!motion.isReduced) scope.launch { scale.animateTo(0.92f, PranavMotion.cardPressSpring()) }
                        val released = tryAwaitRelease()
                        if (!motion.isReduced) scope.launch { scale.animateTo(1f, PranavMotion.cardPressSpring()) }
                        if (released) {
                            PranavHaptics.lightTap(view)
                            onClick()
                        }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (active) activeTint else tokens.overlayText,
            modifier = Modifier.size(iconSize),
        )
    }
}

/**
 * Frosted Glass Pill Action Button — strictly for Video Player HUD & Artwork Overlays.
 */
@Composable
fun ModernGlassPillButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    active: Boolean = false,
    activeTint: Color = MaterialTheme.colorScheme.primary,
) {
    val view = LocalView.current
    val motion = LocalPranavMotionConfig.current
    val tokens = LocalPranavTokens.current
    val colors = LocalPranavColors.current
    val scope = rememberCoroutineScope()
    val scale = remember { Animatable(1f) }
    val activeBrush = Brush.horizontalGradient(
        listOf(activeTint.copy(alpha = 0.38f), colors.accentViolet.copy(alpha = 0.28f))
    )

    Row(
        modifier = modifier
            .sizeIn(minHeight = 40.dp)
            .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
            .clip(PranavShapes.Pill)
            .then(
                if (active) Modifier.background(activeBrush)
                else Modifier.background(tokens.overlayGlassFill)
            )
            .liquidGlassSheen(cornerRadius = 20.dp, isLight = false)
            .then(
                if (active) Modifier.border(1.2.dp, activeTint.copy(alpha = 0.88f), PranavShapes.Pill)
                else Modifier.border(1.dp, colors.glassHighlightBorder, PranavShapes.Pill)
            )
            .pointerInput(motion.isReduced) {
                detectTapGestures(
                    onPress = {
                        if (!motion.isReduced) scope.launch { scale.animateTo(PranavMotion.CARD_PRESS_SCALE, PranavMotion.cardPressSpring()) }
                        val released = tryAwaitRelease()
                        if (!motion.isReduced) scope.launch { scale.animateTo(1f, PranavMotion.cardPressSpring()) }
                        if (released) {
                            PranavHaptics.lightTap(view)
                            onClick()
                        }
                    },
                )
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) activeTint else tokens.overlayText,
                modifier = Modifier.size(16.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = tokens.overlayText,
            maxLines = 1,
        )
    }
}


/**
 * Floating iPhone-Style Liquid Glass Bottom Navigation Dock:
 * Frosted translucent pill with top-lit specular glass border, spring-animated glowing active capsule,
 * and 48 dp accessible touch targets.
 */
@Composable
fun <T> FloatingGlassNavigationBar(
    items: List<T>,
    selectedItem: T,
    labelOf: @Composable (T) -> String,
    iconOf: (T) -> ImageVector,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val colors = LocalPranavColors.current
    val tokens = LocalPranavTokens.current
    val selectedIdx = items.indexOf(selectedItem).coerceAtLeast(0)
    val animatedIndex by animateFloatAsState(selectedIdx.toFloat(), PranavMotion.spatialBouncy(), label = "dockSlide")

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(PranavShapes.FloatingDock)
                .liquidGlassSheen(cornerRadius = 28.dp, isLight = tokens.isLightTheme),
            shape = PranavShapes.FloatingDock,
            color = colors.glassElevatedFill,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, colors.glassHighlightBorder),
            shadowElevation = 14.dp,
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                val segmentWidth = maxWidth / items.size.coerceAtLeast(1)
                val density = LocalDensity.current
                val offsetXPx = with(density) { (segmentWidth * animatedIndex).roundToPx() }

                // Sliding frosted luminous active capsule
                Surface(
                    modifier = Modifier
                        .offset { IntOffset(offsetXPx, 0) }
                        .width(segmentWidth)
                        .fillMaxHeight(),
                    shape = RoundedCornerShape(22.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, colors.glassHighlightBorder),
                ) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        colors.accentCyan.copy(alpha = 0.26f),
                                        colors.accentViolet.copy(alpha = 0.22f),
                                    )
                                )
                            )
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.42f))
                    )
                }

                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    items.forEachIndexed { idx, item ->
                        val isSelected = idx == selectedIdx
                        val iconScale by animateFloatAsState(
                            if (isSelected) 1.14f else 0.96f,
                            PranavMotion.spatialBouncy(),
                            label = "dockIconScale",
                        )
                        val lbl = labelOf(item)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(22.dp))
                                .clickable {
                                    if (!isSelected) {
                                        PranavHaptics.lightTap(view)
                                        onSelect(item)
                                    }
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = iconOf(item),
                                contentDescription = lbl,
                                tint = if (isSelected) colors.accentCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(22.dp)
                                    .graphicsLayer { scaleX = iconScale; scaleY = iconScale },
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = lbl,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}
