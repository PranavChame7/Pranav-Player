package com.pranavplayer.app.feature.player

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
}
