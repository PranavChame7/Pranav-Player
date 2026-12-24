package com.pranavplayer.app.core.ui.theme

import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pranavplayer.app.core.datastore.ThemeMode

@Immutable
data class PranavExtendedColors(
    val hairlineBorder: Color,
    val accentCyan: Color,
    val accentViolet: Color,
    val accentGradient: Brush,
    val badgeNew: Color,
    val badgeHdr: Color,
    val badge4k: Color,
    val boostAmber: Color,
    val progressTrack: Color,
    val scrimBottom: Color,
    val shimmerBase: Color,
    val shimmerHighlight: Color,
)

private val DefaultCyan = Color(0xFF00E5FF)
private val DefaultViolet = Color(0xFF7C4DFF)

val LocalPranavColors = staticCompositionLocalOf {
    PranavExtendedColors(
        hairlineBorder = Color.White.copy(alpha = 0.08f),
        accentCyan = DefaultCyan,
        accentViolet = DefaultViolet,
        accentGradient = Brush.horizontalGradient(listOf(DefaultCyan, DefaultViolet)),
        badgeNew = Color(0xFF34D399),
        badgeHdr = Color(0xFFFBBF24),
        badge4k = DefaultCyan,
        boostAmber = Color(0xFFFB923C),
        progressTrack = Color.White.copy(alpha = 0.16f),
        scrimBottom = Color.Black.copy(alpha = 0.82f),
        shimmerBase = Color(0xFF141821),
        shimmerHighlight = Color(0xFF202634),
    )
}

private val DeepObsidianScheme = darkColorScheme(
    primary = DefaultCyan,
    onPrimary = Color(0xFF001F28),
    primaryContainer = Color(0xFF0D334A),
    onPrimaryContainer = Color(0xFFD6F7FF),
    secondary = DefaultViolet,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF231B45),
    onSecondaryContainer = Color(0xFFE7DEFF),
    tertiary = Color(0xFF34D399),
    onTertiary = Color(0xFF022C22),
    background = Color(0xFF0B0D12),
    onBackground = Color(0xFFF8FAFC),
    surface = Color(0xFF0B0D12),
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = Color(0xFF181D27),
    onSurfaceVariant = Color(0xFF94A3B8),
    surfaceContainerLowest = Color(0xFF07090D),
    surfaceContainerLow = Color(0xFF10131B),
    surfaceContainer = Color(0xFF141821),
    surfaceContainerHigh = Color(0xFF1C222E),
    surfaceContainerHighest = Color(0xFF252C3B),
    outline = Color(0xFF2D3546),
    outlineVariant = Color(0xFF1E2430),
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
)

private val AmoledPureBlackScheme = DeepObsidianScheme.copy(
    background = Color(0xFF000000),
    surface = Color(0xFF000000),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF08080C),
    surfaceContainer = Color(0xFF0E0E12),
    surfaceContainerHigh = Color(0xFF16161C),
    surfaceContainerHighest = Color(0xFF1F1F27),
)

val TabularLabelSmall = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
val TabularLabelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
val TabularBodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal, fontFeatureSettings = "tnum")

private val PranavTypography = Typography(
    titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.25).sp),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.1).sp),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal),
    bodySmall = TabularBodySmall,
    labelLarge = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
    labelMedium = TabularLabelMedium,
    labelSmall = TabularLabelSmall,
)

@Composable
fun PranavPlayerTheme(
    themeMode: ThemeMode = ThemeMode.DEEP_OBSIDIAN,
    useDynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val dynamicRequested = useDynamicColor || themeMode == ThemeMode.DYNAMIC_DARK
    val base = if (dynamicRequested && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        dynamicDarkColorScheme(context)
    } else if (themeMode == ThemeMode.AMOLED_BLACK) {
        AmoledPureBlackScheme
    } else {
        DeepObsidianScheme
    }

    val finalScheme = when (themeMode) {
        ThemeMode.AMOLED_BLACK -> base.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainer = Color(0xFF0E0E12),
            surfaceContainerHigh = Color(0xFF16161C),
        )
        ThemeMode.DEEP_OBSIDIAN -> base.copy(
            background = Color(0xFF0B0D12),
            surface = Color(0xFF0B0D12),
            surfaceContainer = Color(0xFF141821),
            surfaceContainerHigh = Color(0xFF1C222E),
        )
        ThemeMode.DYNAMIC_DARK -> base
    }

    val cyan = if (dynamicRequested) finalScheme.primary else DefaultCyan
    val violet = if (dynamicRequested) finalScheme.secondary else DefaultViolet

    val extended = PranavExtendedColors(
        hairlineBorder = Color.White.copy(alpha = 0.08f),
        accentCyan = cyan,
        accentViolet = violet,
        accentGradient = Brush.horizontalGradient(listOf(cyan, violet)),
        badgeNew = Color(0xFF34D399),
        badgeHdr = Color(0xFFFBBF24),
        badge4k = cyan,
        boostAmber = Color(0xFFFB923C),
        progressTrack = Color.White.copy(alpha = 0.16f),
        scrimBottom = Color.Black.copy(alpha = 0.82f),
        shimmerBase = finalScheme.surfaceContainer,
        shimmerHighlight = finalScheme.surfaceContainerHigh,
    )

    CompositionLocalProvider(LocalPranavColors provides extended) {
        MaterialTheme(colorScheme = finalScheme, typography = PranavTypography, content = content)
    }
}

/** Lightweight animated 3-bar equalizer displayed beside the currently playing song. */
@Composable
fun AnimatedEqualizerBars(isPlaying: Boolean, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "eq_bars")
    val b1 by transition.animateFloat(0.25f, 1.0f, infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse), label = "b1")
    val b2 by transition.animateFloat(0.95f, 0.30f, infiniteRepeatable(tween(520, easing = LinearEasing), RepeatMode.Reverse), label = "b2")
    val b3 by transition.animateFloat(0.40f, 0.90f, infiniteRepeatable(tween(370, easing = LinearEasing), RepeatMode.Reverse), label = "b3")
    val gradient = LocalPranavColors.current.accentGradient

    Row(
        modifier = modifier.height(16.dp),
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        listOf(b1, b2, b3).forEach { frac ->
            val h = if (isPlaying) (16f * frac).dp else 4.dp
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(h)
                    .clip(RoundedCornerShape(2.dp))
                    .background(gradient),
            )
        }
    }
}
