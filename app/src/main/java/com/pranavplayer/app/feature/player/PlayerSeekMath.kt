package com.pranavplayer.app.feature.player

import kotlin.math.abs

object PlayerSeekMath {
    const val TIME_UNSET: Long = Long.MIN_VALUE + 1L

    fun resolveSafeDuration(playerDurationMs: Long, fallbackMetadataDurationMs: Long): Long {
        if (playerDurationMs > 0L && playerDurationMs != TIME_UNSET) return playerDurationMs
        if (fallbackMetadataDurationMs > 0L && fallbackMetadataDurationMs != TIME_UNSET) return fallbackMetadataDurationMs
        return 0L
    }

    fun computeScrubTargetMs(fraction: Float, safeDurationMs: Long): Long? {
        if (safeDurationMs <= 0L || safeDurationMs == TIME_UNSET || !fraction.isFinite()) return null
        val clamped = fraction.coerceIn(0f, 1f)
        return (clamped * safeDurationMs.toDouble()).toLong().coerceIn(0L, safeDurationMs)
    }

    fun computeStepSeekTargetMs(
        pendingTargetMs: Long?,
        currentPositionMs: Long,
        deltaMs: Long,
        safeDurationMs: Long,
    ): Long {
        val base = (pendingTargetMs ?: currentPositionMs).coerceAtLeast(0L)
        val raw = (base + deltaMs).coerceAtLeast(0L)
        return if (safeDurationMs > 0L && safeDurationMs != TIME_UNSET) {
            raw.coerceAtMost(safeDurationMs)
        } else {
            raw
        }
    }

    /**
     * Phase 5 (#6): Horizontal seek scales with movie length, with velocity-sensitive fine seek
     * when dragging slowly and faster travel when swiping briskly.
     * - Full-width base span = 4.5% of duration, clamped to [30 s, 480 s] (so a 2h movie spans ~5.4 min,
     *   a 10m video spans 30 s, and a 3h epic spans 8 min).
     * - Slow drags (< 0.25 screen-widths/sec) scale down to 0.22x for second-accurate fine seeking.
     * - Fast swipes (> 1.0 screen-widths/sec) scale up to 1.45x.
     */
    fun computeAdaptiveHorizontalSeekDeltaMs(
        dxPx: Float,
        dtMs: Long,
        viewWidthPx: Float,
        durationMs: Long,
        sensitivity: Float = 1.0f,
    ): Long {
        if (!dxPx.isFinite() || dxPx == 0f || viewWidthPx <= 0f || durationMs <= 0L || durationMs == TIME_UNSET) {
            return 0L
        }
        val baseFullSwipeMs = (durationMs * 0.045).toLong().coerceIn(30_000L, 480_000L).coerceAtMost(durationMs)
        val safeDtSec = (dtMs.coerceIn(8L, 250L)) / 1_000f
        val widthsPerSec = (abs(dxPx) / viewWidthPx) / safeDtSec
        val velocityScale = when {
            widthsPerSec <= 0.12f -> 0.22f
            widthsPerSec < 0.70f -> {
                val t = (widthsPerSec - 0.12f) / (0.70f - 0.12f)
                0.22f + t * (1.0f - 0.22f)
            }
            widthsPerSec < 1.60f -> {
                val t = (widthsPerSec - 0.70f) / (1.60f - 0.70f)
                1.0f + t * 0.45f
            }
            else -> 1.45f
        }
        val frac = dxPx / viewWidthPx
        return (frac * baseFullSwipeMs * velocityScale * sensitivity.coerceIn(0.4f, 2.5f)).toLong()
    }

    /**
     * Resolves end-of-video playback behavior (including Phase 5 #2 "End of this video" sleep timer):
     * - sleepAtEndOfVideo == true -> SLEEP_PAUSE (stops cleanly without repeating or auto-advancing)
     * - repeatMode == 1 -> REPLAY_CURRENT
     * - repeatMode == 2 (Repeat Folder) -> PLAY_NEXT_NOW if next exists, else PLAY_FIRST_IN_FOLDER (or REPLAY_CURRENT).
     * - repeatMode == 0 -> COUNTDOWN_NEXT when autoPlayNext is on and next video is available.
     */
    fun resolveEndAction(
        repeatMode: Int,
        hasNextVideo: Boolean,
        canPlayNext: Boolean,
        canPlayFirstInFolder: Boolean,
        autoPlayNext: Boolean,
        autoPlayDismissed: Boolean,
        sleepAtEndOfVideo: Boolean = false,
    ): VideoEndAction {
        if (sleepAtEndOfVideo) return VideoEndAction.SLEEP_PAUSE
        return when (repeatMode) {
            1 -> VideoEndAction.REPLAY_CURRENT
            2 -> when {
                hasNextVideo && canPlayNext -> VideoEndAction.PLAY_NEXT_NOW
                canPlayFirstInFolder -> VideoEndAction.PLAY_FIRST_IN_FOLDER
                else -> VideoEndAction.REPLAY_CURRENT
            }
            else -> if (hasNextVideo && canPlayNext && autoPlayNext && !autoPlayDismissed) {
                VideoEndAction.COUNTDOWN_NEXT
            } else {
                VideoEndAction.NONE
            }
        }
    }
}

enum class VideoEndAction {
    NONE,
    SLEEP_PAUSE,
    REPLAY_CURRENT,
    PLAY_NEXT_NOW,
    PLAY_FIRST_IN_FOLDER,
    COUNTDOWN_NEXT,
}

/**
 * Pure JVM-testable helper for Phase 5 (#3) on-screen subtitle drag-to-move & pinch-to-resize.
 */
object SubtitleGestureMath {
    const val MIN_FONT_SP = 12f
    const val MAX_FONT_SP = 38f
    const val MIN_BOTTOM_MARGIN_PCT = 2f
    const val MAX_BOTTOM_MARGIN_PCT = 65f

    fun applyVerticalDrag(currentBottomMarginPercent: Float, dyPx: Float, viewportHeightPx: Float): Float {
        if (viewportHeightPx <= 0f || !dyPx.isFinite()) return currentBottomMarginPercent.coerceIn(MIN_BOTTOM_MARGIN_PCT, MAX_BOTTOM_MARGIN_PCT)
        // Dragging UP (dyPx < 0) increases bottom margin; dragging DOWN decreases it
        val deltaPercent = -(dyPx / viewportHeightPx) * 100f
        return (currentBottomMarginPercent + deltaPercent).coerceIn(MIN_BOTTOM_MARGIN_PCT, MAX_BOTTOM_MARGIN_PCT)
    }

    fun applyPinchResize(currentFontSizeSp: Float, zoomChange: Float): Float {
        if (!zoomChange.isFinite() || zoomChange <= 0f) return currentFontSizeSp.coerceIn(MIN_FONT_SP, MAX_FONT_SP)
        return (currentFontSizeSp * zoomChange).coerceIn(MIN_FONT_SP, MAX_FONT_SP)
    }
}

/**
 * Pure JVM-testable helper for Phase 5 (#5) per-series Skip Intro memory.
 */
object SkipIntroResolver {
    const val MAX_MARKABLE_INTRO_MS: Long = 10L * 60L * 1_000L // 10 minutes
    const val MIN_MARKABLE_INTRO_MS: Long = 5_000L

    fun shouldShowSkipIntroPill(
        isSeries: Boolean,
        dismissed: Boolean,
        currentPosMs: Long,
        durationMs: Long,
        rememberedIntroEndMs: Long?,
    ): Boolean {
        if (!isSeries || dismissed || durationMs < 180_000L) return false
        return if (rememberedIntroEndMs != null && rememberedIntroEndMs > MIN_MARKABLE_INTRO_MS) {
            currentPosMs in 1_000L until (rememberedIntroEndMs - 1_500L).coerceAtLeast(1_500L)
        } else {
            currentPosMs in MIN_MARKABLE_INTRO_MS..240_000L
        }
    }

    fun computeSkipTargetMs(
        currentPosMs: Long,
        durationMs: Long,
        rememberedIntroEndMs: Long?,
        defaultSkipSeconds: Int,
    ): Long {
        val raw = if (rememberedIntroEndMs != null && rememberedIntroEndMs > currentPosMs + 1_000L) {
            rememberedIntroEndMs
        } else {
            currentPosMs + defaultSkipSeconds.coerceIn(15, 180) * 1_000L
        }
        return if (durationMs > 0L) raw.coerceIn(0L, durationMs) else raw.coerceAtLeast(0L)
    }

    fun canMarkIntroEnd(isSeries: Boolean, currentPosMs: Long, durationMs: Long): Boolean =
        isSeries && currentPosMs in MIN_MARKABLE_INTRO_MS..MAX_MARKABLE_INTRO_MS && (durationMs <= 0L || currentPosMs < durationMs - 30_000L)
}
