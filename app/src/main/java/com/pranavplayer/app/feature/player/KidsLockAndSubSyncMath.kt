package com.pranavplayer.app.feature.player

enum class KidsLockCorner { TOP_LEFT, TOP_RIGHT, BOTTOM_RIGHT, BOTTOM_LEFT }

/**
 * Pure JVM-testable 4-corner Kids Lock state machine (Phase 5, Item 9).
 * Requires clockwise corner taps: Top-Left -> Top-Right -> Bottom-Right -> Bottom-Left within [timeoutMs].
 */
data class KidsLockProgress(
    val nextExpectedIndex: Int = 0,
    val lastTapMs: Long = 0L,
    val unlocked: Boolean = false,
) {
    fun onCornerTap(corner: KidsLockCorner, nowMs: Long, timeoutMs: Long = 4_000L): KidsLockProgress {
        val sequence = listOf(
            KidsLockCorner.TOP_LEFT,
            KidsLockCorner.TOP_RIGHT,
            KidsLockCorner.BOTTOM_RIGHT,
            KidsLockCorner.BOTTOM_LEFT,
        )
        val timedOut = nextExpectedIndex > 0 && (nowMs - lastTapMs) > timeoutMs
        val currentIdx = if (timedOut) 0 else nextExpectedIndex
        val expected = sequence[currentIdx]
        return when {
            corner == expected -> {
                val next = currentIdx + 1
                if (next >= sequence.size) KidsLockProgress(nextExpectedIndex = 0, lastTapMs = nowMs, unlocked = true)
                else KidsLockProgress(nextExpectedIndex = next, lastTapMs = nowMs, unlocked = false)
            }
            corner == sequence[0] -> KidsLockProgress(nextExpectedIndex = 1, lastTapMs = nowMs, unlocked = false)
            else -> KidsLockProgress(nextExpectedIndex = 0, lastTapMs = nowMs, unlocked = false)
        }
    }
}

/**
 * Pure JVM-testable Tap-a-Line Subtitle Sync math (Phase 5, Item 3).
 */
object SubtitleSyncMath {
    const val MIN_DELAY_MS = -60_000L
    const val MAX_DELAY_MS = 60_000L

    fun computeTapSyncDelayMs(
        currentPlaybackMs: Long,
        displayedCueStartMs: Long,
        currentDelayMs: Long,
    ): Long {
        val originalCueStartMs = (displayedCueStartMs - currentDelayMs).coerceAtLeast(0L)
        return (currentPlaybackMs - originalCueStartMs).coerceIn(MIN_DELAY_MS, MAX_DELAY_MS)
    }
}
