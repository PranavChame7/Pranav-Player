package com.pranavplayer.app.core.ui.shaders

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pranavplayer.app.core.ui.motion.LocalPranavMotionConfig
import kotlin.math.cos
import kotlin.math.sin

/**
 * 1. Liquid Aurora Ambient Shader:
 * Flowing multi-color AGSL mesh gradient blended into Deep Obsidian / AMOLED black,
 * gently pulsing with real-time audio loudness / beat energy.
 * Strictly premultiplied alpha output, zero-size guarded, API 33+ with Canvas fallback on API 26–32.
 */
fun Modifier.liquidAuroraShader(
    primaryColor: Color,
    secondaryColor: Color,
    baseColor: Color = Color(0xFF07090D),
    timeProvider: () -> Float,
    audioEnergyProvider: () -> Float = { 0f },
    enabled: Boolean = true,
): Modifier = composed {
    val motion = LocalPranavMotionConfig.current
    val useAgsl = enabled && motion.shadersEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    val agslShader = remember(useAgsl) {
        if (useAgsl && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) runCatching { RuntimeShader(LIQUID_AURORA_AGSL) }.getOrNull() else null
    }
    if (agslShader != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val shader = agslShader
        val brush = remember(shader) { ShaderBrush(shader) }
        this.drawWithCache {
            onDrawBehind {
                if (size.width <= 0f || size.height <= 0f) return@onDrawBehind
                val t = timeProvider()
                val energy = audioEnergyProvider().coerceIn(0f, 1f)
                shader.setFloatUniform("iResolution", size.width, size.height)
                shader.setFloatUniform("iTime", t)
                shader.setFloatUniform("iEnergy", energy)
                shader.setFloatUniform("cBase", baseColor.red, baseColor.green, baseColor.blue)
                shader.setFloatUniform("c1", primaryColor.red, primaryColor.green, primaryColor.blue)
                shader.setFloatUniform("c2", secondaryColor.red, secondaryColor.green, secondaryColor.blue)
                drawRect(brush = brush)
            }
        }
    } else {
        this.drawWithCache {
            onDrawBehind {
                if (size.width <= 0f || size.height <= 0f) return@onDrawBehind
                val t = timeProvider()
                val energy = audioEnergyProvider().coerceIn(0f, 1f)
                drawRect(baseColor)
                val cx1 = size.width * (0.30f + 0.16f * cos(t * 0.7f))
                val cy1 = size.height * (0.28f + 0.12f * sin(t * 0.6f))
                val cx2 = size.width * (0.72f - 0.16f * sin(t * 0.5f))
                val cy2 = size.height * (0.72f - 0.12f * cos(t * 0.65f))
                drawRect(
                    Brush.radialGradient(
                        listOf(primaryColor.copy(alpha = (0.48f + energy * 0.22f).coerceAtMost(0.85f)), Color.Transparent),
                        Offset(cx1, cy1),
                        size.maxDimension * (0.68f + energy * 0.10f),
                    )
                )
                drawRect(
                    Brush.radialGradient(
                        listOf(secondaryColor.copy(alpha = (0.42f + energy * 0.18f).coerceAtMost(0.80f)), Color.Transparent),
                        Offset(cx2, cy2),
                        size.maxDimension * 0.65f,
                    )
                )
            }
        }
    }
}

/**
 * 2. Prismatic Luminous Border Shader:
 * Animated cyan-to-violet (#00E5FF -> #7C4DFF) rotating light-beam border drawn strictly in draw phase.
 */
fun Modifier.prismaticBorderShader(
    cornerRadius: Dp = 18.dp,
    borderWidth: Dp = 1.5.dp,
    timeProvider: () -> Float,
    cyanColor: Color = Color(0xFF00E5FF),
    violetColor: Color = Color(0xFF7C4DFF),
    enabled: Boolean = true,
): Modifier = composed {
    val motion = LocalPranavMotionConfig.current
    if (!enabled) return@composed this

    val useAgsl = motion.shadersEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val agslShader = remember(useAgsl) {
        if (useAgsl && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) runCatching { RuntimeShader(PRISMATIC_BORDER_AGSL) }.getOrNull() else null
    }
    if (agslShader != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val shader = agslShader
        val brush = remember(shader) { ShaderBrush(shader) }
        this.drawWithCache {
            val strokePx = borderWidth.toPx().coerceAtLeast(1f)
            val radPx = cornerRadius.toPx()
            val stroke = Stroke(width = strokePx)
            onDrawWithContent {
                drawContent()
                if (size.width <= 0f || size.height <= 0f) return@onDrawWithContent
                shader.setFloatUniform("iResolution", size.width, size.height)
                shader.setFloatUniform("iTime", timeProvider())
                shader.setFloatUniform("cCyan", cyanColor.red, cyanColor.green, cyanColor.blue)
                shader.setFloatUniform("cViolet", violetColor.red, violetColor.green, violetColor.blue)
                drawRoundRect(
                    brush = brush,
                    cornerRadius = CornerRadius(radPx, radPx),
                    style = stroke,
                )
            }
        }
    } else {
        this.drawWithCache {
            val strokePx = borderWidth.toPx().coerceAtLeast(1f)
            val radPx = cornerRadius.toPx()
            val stroke = Stroke(width = strokePx)
            val fallbackBrush = Brush.linearGradient(listOf(cyanColor.copy(alpha = 0.65f), violetColor.copy(alpha = 0.65f)))
            onDrawWithContent {
                drawContent()
                if (size.width <= 0f || size.height <= 0f) return@onDrawWithContent
                drawRoundRect(brush = fallbackBrush, cornerRadius = CornerRadius(radPx, radPx), style = stroke)
            }
        }
    }
}

/**
 * 3. Shockwave Glow Ripple Shader:
 * Expanding translucent light-wave originating from exact tap (x, y) coordinates.
 * progress in (0f, 1f); skips draw cleanly when progress <= 0f or >= 1f.
 */
fun Modifier.shockwaveRippleShader(
    originProvider: () -> Offset,
    progressProvider: () -> Float,
    accentColor: Color = Color(0xFF00E5FF),
    enabled: Boolean = true,
): Modifier = composed {
    val motion = LocalPranavMotionConfig.current
    val useAgsl = enabled && motion.shadersEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    val agslShader = remember(useAgsl) {
        if (useAgsl && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) runCatching { RuntimeShader(SHOCKWAVE_RIPPLE_AGSL) }.getOrNull() else null
    }
    if (agslShader != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val shader = agslShader
        val brush = remember(shader) { ShaderBrush(shader) }
        this.drawWithCache {
            onDrawWithContent {
                drawContent()
                val p = progressProvider()
                if (p <= 0.001f || p >= 0.999f || size.width <= 0f || size.height <= 0f) return@onDrawWithContent
                val origin = originProvider()
                shader.setFloatUniform("iResolution", size.width, size.height)
                shader.setFloatUniform("iOrigin", origin.x, origin.y)
                shader.setFloatUniform("iProgress", p)
                shader.setFloatUniform("cAccent", accentColor.red, accentColor.green, accentColor.blue)
                drawRect(brush = brush)
            }
        }
    } else {
        this.drawWithCache {
            onDrawWithContent {
                drawContent()
                val p = progressProvider()
                if (p <= 0.001f || p >= 0.999f || size.width <= 0f || size.height <= 0f) return@onDrawWithContent
                val origin = originProvider()
                val radius = size.maxDimension * p
                val a = (1f - p) * 0.35f
                drawCircle(
                    color = accentColor.copy(alpha = a),
                    radius = radius,
                    center = origin,
                    style = Stroke(width = 6.dp.toPx() * (1f - p * 0.5f)),
                )
            }
        }
    }
}

private const val LIQUID_AURORA_AGSL = """
uniform float2 iResolution;
uniform float iTime;
uniform float iEnergy;
uniform float3 cBase;
uniform float3 c1;
uniform float3 c2;

half4 main(float2 fragCoord) {
    float2 safeRes = max(iResolution, float2(1.0));
    float2 uv = fragCoord / safeRes;
    float pulse = 1.0 + iEnergy * 0.45;
    float2 p1 = float2(0.26 + 0.22 * cos(iTime * 0.55), 0.25 + 0.16 * sin(iTime * 0.48));
    float2 p2 = float2(0.74 - 0.20 * sin(iTime * 0.42), 0.72 - 0.16 * cos(iTime * 0.52));
    float2 p3 = float2(0.50 + 0.18 * sin(iTime * 0.35 + 1.2), 0.48 + 0.18 * cos(iTime * 0.40));

    float w1 = exp(-3.1 * dot(uv - p1, uv - p1));
    float w2 = exp(-2.9 * dot(uv - p2, uv - p2));
    float w3 = exp(-3.8 * dot(uv - p3, uv - p3));

    float3 col = cBase
        + c1 * (w1 * 0.56 * pulse)
        + c2 * (w2 * 0.52 * pulse)
        + mix(c1, c2, 0.5) * (w3 * (0.24 + iEnergy * 0.20));
    col = clamp(col, 0.0, 1.0);
    return half4(half3(col), 1.0);
}
"""

private const val PRISMATIC_BORDER_AGSL = """
uniform float2 iResolution;
uniform float iTime;
uniform float3 cCyan;
uniform float3 cViolet;

half4 main(float2 fragCoord) {
    float2 safeRes = max(iResolution, float2(1.0));
    float2 centered = (fragCoord / safeRes) - 0.5;
    float angle = atan(centered.y, centered.x);
    float beam = 0.5 + 0.5 * sin(angle * 2.0 - iTime * 2.4);
    float highlight = pow(0.5 + 0.5 * cos(angle - iTime * 1.8), 4.0);
    float3 col = mix(cCyan, cViolet, beam) + float3(0.28) * highlight;
    float alpha = clamp(0.38 + 0.62 * highlight, 0.0, 1.0);
    col = clamp(col, 0.0, 1.0);
    // Premultiplied alpha [R*A, G*A, B*A, A]
    return half4(half3(col * alpha), half(alpha));
}
"""

private const val SHOCKWAVE_RIPPLE_AGSL = """
uniform float2 iResolution;
uniform float2 iOrigin;
uniform float iProgress;
uniform float3 cAccent;

half4 main(float2 fragCoord) {
    float maxDim = max(max(iResolution.x, iResolution.y), 1.0);
    float dist = length(fragCoord - iOrigin) / maxDim;
    float waveRadius = iProgress * 1.15;
    float bandWidth = 0.08 + 0.06 * iProgress;
    float ring = exp(-pow((dist - waveRadius) / max(bandWidth, 0.01), 2.0));
    float innerGlow = smoothstep(waveRadius, 0.0, dist) * 0.22;
    float fade = 1.0 - smoothstep(0.35, 1.0, iProgress);
    float alpha = clamp((ring * 0.55 + innerGlow) * fade, 0.0, 1.0);
    float3 col = clamp(cAccent + float3(0.20 * ring), 0.0, 1.0);
    // Premultiplied alpha [R*A, G*A, B*A, A]
    return half4(half3(col * alpha), half(alpha));
}
"""
