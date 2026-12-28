package com.pranavplayer.app.core.media

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class CrossfadeVolumes(
    val outgoingVolume: Float,
    val incomingVolume: Float,
)

/**
 * Pure JVM-testable equal-power two-player crossfade gain calculator (Phase 5, Item 4).
 */
object CrossfadeMath {
    fun computeEqualPowerVolumes(
        progressFraction: Float,
        outgoingGainCap: Float = 1f,
        incomingGainCap: Float = 1f,
    ): CrossfadeVolumes {
        val t = progressFraction.coerceIn(0f, 1f)
        val outCurve = cos(t * (PI / 2.0)).toFloat().coerceIn(0f, 1f)
        val inCurve = sin(t * (PI / 2.0)).toFloat().coerceIn(0f, 1f)
        return CrossfadeVolumes(
            outgoingVolume = (outCurve * outgoingGainCap.coerceIn(0f, 1f)).coerceIn(0f, 1f),
            incomingVolume = (inCurve * incomingGainCap.coerceIn(0f, 1f)).coerceIn(0f, 1f),
        )
    }
}
