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
 * Ambient Artwork Backdrop Shader (used over artwork in Now Playing ONLY):
 * Automatically stops AGSL execution and falls back to a quiet static gradient whenever
 * the screen is hidden, paused, in battery saver, thermally warm, or remove-animations is active.
 */
fun Modifier.liquidAuroraShader(
    primaryColor: Color,
    secondaryColor: Color,
    baseColor: Color = Color(0xFF07080C),
    timeProvider: () -> Float,
    audioEnergyProvider: () -> Float = { 0f },
    enabled: Boolean = true,
): Modifier = composed {
    val motion = LocalPranavMotionConfig.current
    val shaderAllowed = enabled && motion.shadersEnabled
    val useAgsl = shaderAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    val agslShader = remember(useAgsl) {
        if (useAgsl && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching { RuntimeShader(LIQUID_AURORA_AGSL) }.getOrNull()
        } else null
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
            val staticTop = Brush.verticalGradient(
                listOf(primaryColor.copy(alpha = 0.36f), secondaryColor.copy(alpha = 0.16f), baseColor)
            )
            onDrawBehind {
                if (size.width <= 0f || size.height <= 0f) return@onDrawBehind
                drawRect(baseColor)
                if (!motion.isWindowResumed || motion.isReduced || motion.batterySaverActive || motion.thermalThrottled) {
                    drawRect(staticTop)
                    return@onDrawBehind
                }
                val t = if (shaderAllowed) timeProvider() else 0f
                val energy = if (shaderAllowed) audioEnergyProvider().coerceIn(0f, 1f) else 0f
                val cx1 = size.width * (0.30f + 0.12f * cos(t * 0.6f))
                val cy1 = size.height * (0.26f + 0.10f * sin(t * 0.5f))
                val cx2 = size.width * (0.72f - 0.12f * sin(t * 0.45f))
                val cy2 = size.height * (0.70f - 0.10f * cos(t * 0.55f))
                drawRect(
                    Brush.radialGradient(
                        listOf(primaryColor.copy(alpha = (0.38f + energy * 0.18f).coerceAtMost(0.65f)), Color.Transparent),
                        Offset(cx1, cy1),
                        size.maxDimension * 0.65f,
                    )
                )
                drawRect(
                    Brush.radialGradient(
                        listOf(secondaryColor.copy(alpha = (0.28f + energy * 0.14f).coerceAtMost(0.55f)), Color.Transparent),
                        Offset(cx2, cy2),
                        size.maxDimension * 0.60f,
                    )
                )
            }
        }
    }
}

/**
 * Luminous border shader — strictly gated off when hidden, paused, in battery saver, under heat, or reduced motion.
 */
fun Modifier.prismaticBorderShader(
    cornerRadius: Dp = 18.dp,
    borderWidth: Dp = 1.3.dp,
    timeProvider: () -> Float,
    cyanColor: Color = Color(0xFFFF7A00),
    violetColor: Color = Color(0xFFFF3D71),
    enabled: Boolean = true,
): Modifier = composed {
    val motion = LocalPranavMotionConfig.current
    if (!enabled || motion.isMinimal) return@composed this
    if (!motion.shadersEnabled) {
        return@composed this.drawWithCache {
            val strokePx = borderWidth.toPx().coerceAtLeast(1f)
            val radPx = cornerRadius.toPx()
            val grad = Brush.linearGradient(
                listOf(cyanColor.copy(alpha = 0.72f), Color.White.copy(alpha = 0.30f), violetColor.copy(alpha = 0.65f))
            )
            onDrawWithContent {
                drawContent()
                drawRoundRect(
                    brush = grad,
                    cornerRadius = CornerRadius(radPx, radPx),
                    style = Stroke(width = strokePx),
                )
            }
        }
    }

    val agslShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) runCatching { RuntimeShader(PRISMATIC_BORDER_AGSL) }.getOrNull() else null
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
                drawRoundRect(brush = brush, cornerRadius = CornerRadius(radPx, radPx), style = stroke)
            }
        }
    } else {
        this
    }
}

/**
 * Shockwave ripple shader — gated strictly by performance budget (`motion.shadersEnabled`).
 */
fun Modifier.shockwaveRippleShader(
    originProvider: () -> Offset,
    progressProvider: () -> Float,
    accentColor: Color = Color(0xFFFFB547),
    enabled: Boolean = true,
): Modifier = composed {
    val motion = LocalPranavMotionConfig.current
    if (!enabled || !motion.shadersEnabled) return@composed this

    val agslShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) runCatching { RuntimeShader(SHOCKWAVE_RIPPLE_AGSL) }.getOrNull() else null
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
        this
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
    float pulse = 1.0 + iEnergy * 0.35;
    float2 p1 = float2(0.28 + 0.18 * cos(iTime * 0.45), 0.25 + 0.14 * sin(iTime * 0.40));
    float2 p2 = float2(0.72 - 0.16 * sin(iTime * 0.38), 0.72 - 0.14 * cos(iTime * 0.46));

    float w1 = exp(-3.2 * dot(uv - p1, uv - p1));
    float w2 = exp(-3.0 * dot(uv - p2, uv - p2));

    float3 col = cBase
        + c1 * (w1 * 0.44 * pulse)
        + c2 * (w2 * 0.38 * pulse);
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
    float beam = 0.5 + 0.5 * sin(angle * 2.0 - iTime * 2.0);
    float highlight = pow(0.5 + 0.5 * cos(angle - iTime * 1.5), 4.0);
    float3 col = mix(cCyan, cViolet, beam) + float3(0.20) * highlight;
    float alpha = clamp(0.32 + 0.56 * highlight, 0.0, 1.0);
    col = clamp(col, 0.0, 1.0);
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
    float fade = 1.0 - smoothstep(0.35, 1.0, iProgress);
    float alpha = clamp(ring * 0.45 * fade, 0.0, 1.0);
    float3 col = clamp(cAccent + float3(0.16 * ring), 0.0, 1.0);
    return half4(half3(col * alpha), half(alpha));
}
"""


/**
 * iPhone-inspired Liquid Glass specular sheen & frosted rim modifier.
 * Lightweight draw-phase effect (zero extra recompositions, 120 Hz smooth on Redmi 15 5G).
 */
fun Modifier.liquidGlassSheen(
    cornerRadius: Dp = 18.dp,
    isLight: Boolean = false,
): Modifier = this.drawWithCache {
    val rad = CornerRadius(cornerRadius.toPx(), cornerRadius.toPx())
    val topSheen = if (isLight) {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.08f), Color.Transparent))
    } else {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.12f), Color.White.copy(alpha = 0.02f), Color.Transparent))
    }
    onDrawWithContent {
        drawRoundRect(brush = topSheen, cornerRadius = rad)
        drawContent()
    }
}
