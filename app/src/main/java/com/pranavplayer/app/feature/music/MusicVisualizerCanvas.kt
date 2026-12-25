package com.pranavplayer.app.feature.music

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.pranavplayer.app.core.datastore.FftVisualizerMode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

@Composable
fun MusicVisualizerCanvas(
    mode: FftVisualizerMode,
    bins: List<Float>,
    primaryColor: Color,
    secondaryColor: Color,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    if (mode == FftVisualizerMode.OFF) return

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(if (mode == FftVisualizerMode.ORBITAL_RING) 76.dp else 54.dp),
    ) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val count = if (bins.isEmpty()) 32 else bins.size
        val gradient = Brush.horizontalGradient(listOf(primaryColor, secondaryColor, primaryColor))

        when (mode) {
            FftVisualizerMode.AURORA_BARS -> {
                val gap = 3.dp.toPx()
                val barW = ((w - gap * (count - 1)) / count).coerceAtLeast(2.dp.toPx())
                val minH = 4.dp.toPx()
                for (i in 0 until count) {
                    val raw = bins.getOrElse(i) { 0f }
                    val mag = if (isPlaying && raw.isFinite()) raw.coerceIn(0.04f, 1f) else 0.04f
                    val barH = (minH + (h - minH) * mag).coerceIn(minH, h)
                    val x = i * (barW + gap)
                    val top = (h - barH) * 0.5f
                    drawRoundRect(
                        brush = gradient,
                        topLeft = Offset(x, top),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(barW * 0.5f, barW * 0.5f),
                        alpha = 0.35f + 0.65f * mag,
                    )
                }
            }
            FftVisualizerMode.ORBITAL_RING -> {
                val cx = w * 0.5f
                val cy = h * 0.5f
                val baseR = min(w, h) * 0.28f
                val maxSpike = min(w, h) * 0.20f
                drawCircle(
                    color = primaryColor.copy(alpha = 0.22f),
                    radius = baseR,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.5.dp.toPx()),
                )
                for (i in 0 until count) {
                    val angle = (2.0 * PI * i / count).toFloat()
                    val raw = bins.getOrElse(i) { 0f }
                    val mag = if (isPlaying && raw.isFinite()) raw.coerceIn(0.05f, 1f) else 0.05f
                    val r0 = baseR
                    val r1 = baseR + 3.dp.toPx() + maxSpike * mag
                    val start = Offset(cx + cos(angle) * r0, cy + sin(angle) * r0)
                    val end = Offset(cx + cos(angle) * r1, cy + sin(angle) * r1)
                    drawLine(
                        color = if (i % 2 == 0) primaryColor else secondaryColor,
                        start = start,
                        end = end,
                        strokeWidth = 2.6.dp.toPx(),
                        cap = StrokeCap.Round,
                        alpha = 0.45f + 0.55f * mag,
                    )
                }
            }
            FftVisualizerMode.LIQUID_WAVE -> {
                val midY = h * 0.5f
                val stepX = w / (count - 1).coerceAtLeast(1)
                val upperPath = Path()
                val lowerPath = Path()
                for (i in 0 until count) {
                    val raw = bins.getOrElse(i) { 0f }
                    val mag = if (isPlaying && raw.isFinite()) raw.coerceIn(0.03f, 1f) else 0.03f
                    val x = i * stepX
                    val dy = (h * 0.44f) * mag
                    if (i == 0) {
                        upperPath.moveTo(x, midY - dy)
                        lowerPath.moveTo(x, midY + dy)
                    } else {
                        upperPath.lineTo(x, midY - dy)
                        lowerPath.lineTo(x, midY + dy)
                    }
                }
                drawPath(upperPath, brush = gradient, style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round))
                drawPath(lowerPath, brush = gradient, alpha = 0.50f, style = Stroke(width = 2.0.dp.toPx(), cap = StrokeCap.Round))
            }
            FftVisualizerMode.OFF -> Unit
        }
    }
}
