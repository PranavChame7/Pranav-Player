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
import com.pranavplayer.app.core.datastore.AccentPreset
import com.pranavplayer.app.core.datastore.ThemeMode

@Immutable
data class PranavExtendedColors(
    val hairlineBorder: Color,
    val glassHighlightBorder: Brush,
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

private val DefaultPrimary = Color(0xFFFF7A00)
private val DefaultSecondary = Color(0xFFFF3D71)

val LocalPranavColors = staticCompositionLocalOf {
    PranavExtendedColors(
        hairlineBorder = Color.White.copy(alpha = 0.08f),
        glassHighlightBorder = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.03f))),
        accentCyan = DefaultPrimary,
        accentViolet = DefaultSecondary,
        accentGradient = Brush.horizontalGradient(listOf(DefaultPrimary, DefaultSecondary)),
        badgeNew = Color(0xFF22C55E),
        badgeHdr = Color(0xFFF59E0B),
        badge4k = DefaultPrimary,
        boostAmber = Color(0xFFFF7A00),
        progressTrack = Color.White.copy(alpha = 0.20f),
        scrimBottom = Color.Black.copy(alpha = 0.78f),
        shimmerBase = Color(0xFF12151E),
        shimmerHighlight = Color(0xFF1C2130),
    )
}

private val MidnightGlassScheme = darkColorScheme(
    primary = DefaultPrimary,
    onPrimary = Color(0xFF120800),
    primaryContainer = Color(0xFF3A1D08),
    onPrimaryContainer = Color(0xFFFFDFC4),
    secondary = DefaultSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF2A1422),
    onSecondaryContainer = Color(0xFFFFD9E3),
    tertiary = Color(0xFF22C55E),
    onTertiary = Color(0xFF022C22),
    background = Color(0xFF07080C),
    onBackground = Color(0xFFF8FAFC),
    surface = Color(0xFF07080C),
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = Color(0xFF171B26),
    onSurfaceVariant = Color(0xFF9AA3B6),
    surfaceContainerLowest = Color(0xFF050609),
    surfaceContainerLow = Color(0xFF0D1017),
    surfaceContainer = Color(0xFF12151E),
    surfaceContainerHigh = Color(0xFF1A1F2B),
    surfaceContainerHighest = Color(0xFF242A3A),
    outline = Color(0xFF2C3242),
    outlineVariant = Color(0xFF1C212E),
    error = Color(0xFFEF4444),
    onError = Color(0xFF450A0A),
)

private val AmoledPureBlackScheme = MidnightGlassScheme.copy(
    background = Color(0xFF000000),
    surface = Color(0xFF000000),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF08090D),
    surfaceContainer = Color(0xFF0E1016),
    surfaceContainerHigh = Color(0xFF171A24),
    surfaceContainerHighest = Color(0xFF202532),
)

val TabularLabelSmall = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
val TabularLabelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
val TabularBodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Normal, fontFeatureSettings = "tnum")

private val PranavTypography = Typography(
    titleLarge = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.15).sp),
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
    accentPreset: AccentPreset = AccentPreset.AURORA_EMBER,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val dynamicRequested = useDynamicColor || themeMode == ThemeMode.DYNAMIC_DARK || accentPreset == AccentPreset.DYNAMIC
    val base = if (dynamicRequested && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        dynamicDarkColorScheme(context)
    } else if (themeMode == ThemeMode.AMOLED_BLACK) {
        AmoledPureBlackScheme
    } else {
        MidnightGlassScheme
    }

    val chosenPrimary = if (dynamicRequested) base.primary else Color(accentPreset.primaryArgb)
    val chosenSecondary = if (dynamicRequested) base.secondary else Color(accentPreset.secondaryArgb)
    val chosenOnPrimary = when (accentPreset) {
        AccentPreset.PURE_PLATINUM -> Color(0xFF07080C)
        AccentPreset.ELECTRIC_CYAN -> Color(0xFF001C24)
        else -> Color(0xFF120800)
    }

    val surfaceAdjusted = when (themeMode) {
        ThemeMode.AMOLED_BLACK -> base.copy(
            background = Color.Black,
            surface = Color.Black,
            surfaceContainerLowest = Color.Black,
            surfaceContainer = Color(0xFF0E1016),
            surfaceContainerHigh = Color(0xFF171A24),
        )
        ThemeMode.DEEP_OBSIDIAN -> base.copy(
            background = Color(0xFF07080C),
            surface = Color(0xFF07080C),
            surfaceContainer = Color(0xFF12151E),
            surfaceContainerHigh = Color(0xFF1A1F2B),
        )
        ThemeMode.DYNAMIC_DARK -> base
    }

    val finalScheme = if (dynamicRequested) {
        surfaceAdjusted
    } else {
        surfaceAdjusted.copy(
            primary = chosenPrimary,
            onPrimary = chosenOnPrimary,
            secondary = chosenSecondary,
            primaryContainer = chosenPrimary.copy(alpha = 0.22f),
            onPrimaryContainer = Color(0xFFF8FAFC),
        )
    }

    val extended = PranavExtendedColors(
        hairlineBorder = Color.White.copy(alpha = 0.08f),
        glassHighlightBorder = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.03f))),
        accentCyan = finalScheme.primary,
        accentViolet = finalScheme.secondary,
        accentGradient = Brush.horizontalGradient(listOf(finalScheme.primary, finalScheme.secondary)),
        badgeNew = Color(0xFF22C55E),
        badgeHdr = Color(0xFFF59E0B),
        badge4k = finalScheme.primary,
        boostAmber = Color(0xFFFF7A00),
        progressTrack = Color.White.copy(alpha = 0.20f),
        scrimBottom = Color.Black.copy(alpha = 0.78f),
        shimmerBase = finalScheme.surfaceContainer,
        shimmerHighlight = finalScheme.surfaceContainerHigh,
    )

    CompositionLocalProvider(LocalPranavColors provides extended) {
        MaterialTheme(colorScheme = finalScheme, typography = PranavTypography, content = content)
    }
}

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
