package com.pranavplayer.app.feature.player

import android.app.Activity
import android.content.Context
import android.view.View
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.pranavplayer.app.core.datastore.SubtitleAppearance
import com.pranavplayer.app.core.datastore.UserPreferences
import com.pranavplayer.app.core.ui.motion.PranavHaptics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

private enum class UnifiedGestureState { IDLE, ZOOM_PAN, BRIGHTNESS, VOLUME, SEEK, LONG_PRESS, SWIPE_DOWN_PIP }

/**
 * Combined Phase 2 (#2, #14) + Phase 5 (#3, #6, #7) unified Video Player gesture layer.
 */
@Composable
internal fun VideoPlayerGestureLayer(
    gestureKey: Any?,
    isLocked: Boolean,
    isVaultItem: Boolean,
    subAdjustMode: Boolean,
    liveSubAppearance: SubtitleAppearance,
    prefs: UserPreferences,
    baseSize: VideoBoxSize,
    viewW: Float,
    viewH: Float,
    fillDetentScale: Float,
    zoomScale: Float,
    panOffset: PanOffset2D,
    virtualVolume200: Float,
    activity: Activity?,
    context: Context,
    hostView: View,
    haptics: HapticFeedback,
    scope: CoroutineScope,
    getPositionMs: () -> Long,
    getSafeDurationMs: () -> Long,
    onSingleTap: () -> Unit,
    onDoubleTapSeek: (deltaMs: Long, isRight: Boolean) -> Unit,
    onTwoFingerTapPlayPause: () -> Unit,
    onSwipeDownPip: () -> Unit,
    onSubtitleAdjusted: (SubtitleAppearance) -> Unit,
    onLongPressBoostChanged: (active: Boolean) -> Unit,
    onScrubStartOrUpdate: (targetMs: Long, deltaMs: Long) -> Unit,
    onScrubCommit: (targetMs: Long) -> Unit,
    onScrubCancel: () -> Unit,
    onVolumePercentChanged: (Float) -> Unit,
    onBrightnessHud: (percent: Int) -> Unit,
    onClearLevelHud: () -> Unit,
    onZoomPanChanged: (zoom: Float, pan: PanOffset2D) -> Unit,
    onZoomPanFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val edgeMarginPx = with(density) { 24.dp.toPx() }
    val touchSlopPx = with(density) { 10.dp.toPx() }
    val swipePipThresholdPx = with(density) { 64.dp.toPx() }
    var lastTapTimeMs by remember { mutableLongStateOf(0L) }
    var lastTapX by remember { mutableFloatStateOf(0f) }
    var pendingSingleTapJob by remember { mutableStateOf<Job?>(null) }

    val latestZoom by rememberUpdatedState(zoomScale)
    val latestPan by rememberUpdatedState(panOffset)
    val latestVolume by rememberUpdatedState(virtualVolume200)
    val latestSubApp by rememberUpdatedState(liveSubAppearance)
    val latestGetPos by rememberUpdatedState(getPositionMs)
    val latestGetDur by rememberUpdatedState(getSafeDurationMs)
    val latestSingleTap by rememberUpdatedState(onSingleTap)
    val latestDoubleTap by rememberUpdatedState(onDoubleTapSeek)
    val latestTwoFingerTap by rememberUpdatedState(onTwoFingerTapPlayPause)
    val latestSwipeDownPip by rememberUpdatedState(onSwipeDownPip)
    val latestSubAdjusted by rememberUpdatedState(onSubtitleAdjusted)
    val latestLongPress by rememberUpdatedState(onLongPressBoostChanged)
    val latestScrubUpdate by rememberUpdatedState(onScrubStartOrUpdate)
    val latestScrubCommit by rememberUpdatedState(onScrubCommit)
    val latestScrubCancel by rememberUpdatedState(onScrubCancel)
    val latestVolumeChange by rememberUpdatedState(onVolumePercentChanged)
    val latestBrightnessHud by rememberUpdatedState(onBrightnessHud)
    val latestClearLevelHud by rememberUpdatedState(onClearLevelHud)
    val latestZoomPan by rememberUpdatedState(onZoomPanChanged)
    val latestZoomFinish by rememberUpdatedState(onZoomPanFinished)

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(
                gestureKey, isLocked, isVaultItem, subAdjustMode, prefs.gestureSensitivity, prefs.doubleTapSeekSeconds, prefs.longPressSpeed,
                prefs.gestureBrightnessEnabled, prefs.gestureVolumeEnabled, prefs.gestureSeekEnabled,
                prefs.gestureDoubleTapEnabled, prefs.gestureHold2xEnabled, prefs.gesturePinchZoomEnabled,
                prefs.gestureSwipeDownPipEnabled, prefs.gestureTwoFingerTapPlayPauseEnabled,
                baseSize, viewW, viewH, fillDetentScale,
            ) {
                if (subAdjustMode && !isLocked) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val cur = latestSubApp
                        val nextFont = SubtitleGestureMath.applyPinchResize(cur.fontSizeSp, zoom)
                        val nextMargin = SubtitleGestureMath.applyVerticalDrag(cur.bottomMarginPercent, pan.y, viewH)
                        latestSubAdjusted(cur.copy(fontSizeSp = nextFont, bottomMarginPercent = nextMargin))
                    }
                    return@pointerInput
                }
                awaitEachGesture {
                    val firstDown = awaitFirstDown(requireUnconsumed = false)
                    val downPos = firstDown.position
                    val downTime = System.currentTimeMillis()
                    var state = UnifiedGestureState.IDLE
                    var totalDragX = 0f
                    var totalDragY = 0f
                    var seekStartPos = latestGetPos()
                    var seekAccumMs = 0L
                    var boostActiveHere = false
                    var sawTwoFingers = false
                    var twoFingerStartMs = 0L
                    var twoFingerAccumZoom = 1f
                    var twoFingerAccumMovePx = 0f
                    var pipTriggeredThisGesture = false

                    val longPressJob = if (!isLocked && prefs.gestureHold2xEnabled) {
                        scope.launch {
                            delay(420L)
                            if (state == UnifiedGestureState.IDLE && !sawTwoFingers) {
                                state = UnifiedGestureState.LONG_PRESS
                                boostActiveHere = true
                                latestLongPress(true)
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                        }
                    } else null

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressedPointers = event.changes.filter { it.pressed }
                            val pressedCount = pressedPointers.size

                            if (pressedCount == 0) {
                                longPressJob?.cancel()
                                val now = System.currentTimeMillis()
                                val isTwoFingerTap = sawTwoFingers &&
                                    !isLocked &&
                                    prefs.gestureTwoFingerTapPlayPauseEnabled &&
                                    (now - twoFingerStartMs) < 320L &&
                                    twoFingerAccumMovePx < touchSlopPx * 2.5f &&
                                    abs(twoFingerAccumZoom - 1f) < 0.08f
                                if (isTwoFingerTap) {
                                    PranavHaptics.tick(hostView)
                                    latestTwoFingerTap()
                                    break
                                }
                                when (state) {
                                    UnifiedGestureState.LONG_PRESS -> {
                                        boostActiveHere = false
                                        latestLongPress(false)
                                    }
                                    UnifiedGestureState.SEEK -> {
                                        val safeDur = latestGetDur()
                                        if (safeDur > 0L) latestScrubCommit((seekStartPos + seekAccumMs).coerceIn(0L, safeDur))
                                        else latestScrubCancel()
                                    }
                                    UnifiedGestureState.SWIPE_DOWN_PIP -> {
                                        if (!pipTriggeredThisGesture && totalDragY >= swipePipThresholdPx && !isVaultItem) {
                                            pipTriggeredThisGesture = true
                                            PranavHaptics.tick(hostView)
                                            latestSwipeDownPip()
                                        }
                                    }
                                    UnifiedGestureState.ZOOM_PAN -> latestZoomFinish()
                                    UnifiedGestureState.IDLE -> {
                                        if (!sawTwoFingers && now - downTime < 280L) {
                                            val isDoubleTap = !isLocked && prefs.gestureDoubleTapEnabled &&
                                                (now - lastTapTimeMs) < 280L && abs(downPos.x - lastTapX) < size.width * 0.35f
                                            if (isDoubleTap) {
                                                pendingSingleTapJob?.cancel()
                                                lastTapTimeMs = 0L
                                                val isRight = downPos.x > size.width / 2f
                                                val delta = (if (isRight) prefs.doubleTapSeekSeconds else -prefs.doubleTapSeekSeconds) * 1000L
                                                latestDoubleTap(delta, isRight)
                                            } else {
                                                lastTapTimeMs = now
                                                lastTapX = downPos.x
                                                pendingSingleTapJob?.cancel()
                                                pendingSingleTapJob = scope.launch {
                                                    delay(if (isLocked || !prefs.gestureDoubleTapEnabled) 0L else 240L)
                                                    latestSingleTap()
                                                }
                                            }
                                        }
                                    }
                                    else -> Unit
                                }
                                break
                            }

                            if (isLocked) continue

                            if (pressedCount >= 2) {
                                longPressJob?.cancel()
                                if (!sawTwoFingers) {
                                    sawTwoFingers = true
                                    twoFingerStartMs = System.currentTimeMillis()
                                }
                                if (state == UnifiedGestureState.LONG_PRESS || boostActiveHere) {
                                    boostActiveHere = false
                                    latestLongPress(false)
                                }
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                twoFingerAccumZoom *= zoomChange
                                twoFingerAccumMovePx += panChange.getDistance()
                                if (!prefs.gesturePinchZoomEnabled) continue
                                val startedRealPinch = abs(twoFingerAccumZoom - 1f) >= 0.06f || twoFingerAccumMovePx >= touchSlopPx * 2f
                                if (!startedRealPinch && state != UnifiedGestureState.ZOOM_PAN) continue
                                if (state != UnifiedGestureState.ZOOM_PAN) {
                                    if (state == UnifiedGestureState.SEEK) latestScrubCancel()
                                    latestClearLevelHud()
                                    state = UnifiedGestureState.ZOOM_PAN
                                }
                                val centroid = event.calculateCentroid(useCurrent = true)
                                if (zoomChange != 1f || panChange != Offset.Zero) {
                                    val prevZoom = latestZoom
                                    val zp = VideoZoomEngine.applyPinchZoomAroundCentroid(
                                        prevZoom, latestPan, zoomChange, panChange.x, panChange.y,
                                        centroid.x, centroid.y, baseSize.widthPx, baseSize.heightPx, viewW, viewH,
                                    )
                                    val crossed100 = (prevZoom < 1.0f && zp.zoom >= 1.0f) || (prevZoom > 1.0f && zp.zoom <= 1.0f)
                                    val crossedFill = fillDetentScale > 1.05f && ((prevZoom < fillDetentScale && zp.zoom >= fillDetentScale) || (prevZoom > fillDetentScale && zp.zoom <= fillDetentScale))
                                    if (crossed100 || crossedFill) PranavHaptics.tick(hostView)
                                    latestZoomPan(zp.zoom, zp.pan)
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                }
                                continue
                            }

                            if (sawTwoFingers && state != UnifiedGestureState.ZOOM_PAN) continue
                            if (state == UnifiedGestureState.ZOOM_PAN) { event.changes.forEach { if (it.positionChanged()) it.consume() }; continue }
                            if (state == UnifiedGestureState.LONG_PRESS) continue

                            val change = pressedPointers.first()
                            val dx = change.position.x - change.previousPosition.x
                            val dy = change.position.y - change.previousPosition.y
                            val dtMs = (change.uptimeMillis - change.previousUptimeMillis).coerceAtLeast(8L)
                            totalDragX += dx
                            totalDragY += dy

                            if (state == UnifiedGestureState.IDLE) {
                                if (downPos.x < edgeMarginPx || downPos.x > (viewW - edgeMarginPx) || downPos.y < edgeMarginPx || downPos.y > (viewH - edgeMarginPx)) continue
                                if (abs(totalDragX) > touchSlopPx || abs(totalDragY) > touchSlopPx) {
                                    longPressJob?.cancel()
                                    val xFrac = downPos.x / viewW
                                    val horizontal = abs(totalDragX) > abs(totalDragY) * 1.15f
                                    state = when {
                                        latestZoom > 1.05f && prefs.gesturePinchZoomEnabled && xFrac in 0.22f..0.78f -> UnifiedGestureState.ZOOM_PAN
                                        horizontal && latestZoom <= 1.05f && prefs.gestureSeekEnabled -> UnifiedGestureState.SEEK
                                        !horizontal && xFrac < 0.35f && prefs.gestureBrightnessEnabled -> UnifiedGestureState.BRIGHTNESS
                                        !horizontal && xFrac > 0.65f && prefs.gestureVolumeEnabled -> UnifiedGestureState.VOLUME
                                        !horizontal && totalDragY > touchSlopPx && xFrac in 0.35f..0.65f && latestZoom <= 1.05f && prefs.gestureSwipeDownPipEnabled && !isVaultItem -> UnifiedGestureState.SWIPE_DOWN_PIP
                                        latestZoom <= 1.05f && horizontal && prefs.gestureSeekEnabled -> UnifiedGestureState.SEEK
                                        else -> UnifiedGestureState.IDLE
                                    }
                                    if (state == UnifiedGestureState.SEEK) {
                                        seekStartPos = latestGetPos()
                                        seekAccumMs = 0L
                                    }
                                }
                            }

                            val sens = prefs.gestureSensitivity
                            when (state) {
                                UnifiedGestureState.BRIGHTNESS -> {
                                    change.consume()
                                    activity?.window?.let { w ->
                                        val lp = w.attributes
                                        val cur = if (lp.screenBrightness < 0f) readSystemBrightnessFraction(context) else lp.screenBrightness
                                        val next = (cur - (dy / viewH) * 1.4f * sens).coerceIn(0.01f, 1.0f)
                                        lp.screenBrightness = next
                                        w.attributes = lp
                                        latestBrightnessHud((next * 100).toInt())
                                    }
                                }
                                UnifiedGestureState.VOLUME -> {
                                    change.consume()
                                    latestVolumeChange(latestVolume - (dy / viewH) * 220f * sens)
                                }
                                UnifiedGestureState.SWIPE_DOWN_PIP -> {
                                    change.consume()
                                    if (!pipTriggeredThisGesture && totalDragY >= swipePipThresholdPx * 1.35f && !isVaultItem) {
                                        pipTriggeredThisGesture = true
                                        PranavHaptics.tick(hostView)
                                        latestSwipeDownPip()
                                    }
                                }
                                UnifiedGestureState.SEEK -> {
                                    change.consume()
                                    val safeDur = latestGetDur()
                                    if (safeDur > 0L) {
                                        seekAccumMs += PlayerSeekMath.computeAdaptiveHorizontalSeekDeltaMs(
                                            dxPx = dx,
                                            dtMs = dtMs,
                                            viewWidthPx = viewW,
                                            durationMs = safeDur,
                                            sensitivity = sens,
                                        )
                                        val target = (seekStartPos + seekAccumMs).coerceIn(0L, safeDur)
                                        latestScrubUpdate(target, target - seekStartPos)
                                    }
                                }
                                UnifiedGestureState.ZOOM_PAN -> {
                                    change.consume()
                                    val clamped = VideoZoomEngine.clampPanOffset(
                                        latestPan.x + dx, latestPan.y + dy,
                                        baseSize.widthPx, baseSize.heightPx, latestZoom, viewW, viewH,
                                    )
                                    latestZoomPan(latestZoom, clamped)
                                }
                                else -> Unit
                            }
                        }
                    } finally {
                        longPressJob?.cancel()
                        if (boostActiveHere) {
                            latestLongPress(false)
                        }
                    }
                }
            },
    )
}
