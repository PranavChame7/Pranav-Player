package com.pranavplayer.app.core.ui.theme

import android.content.Context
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
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pranavplayer.app.core.datastore.AccentPreset
import com.pranavplayer.app.core.datastore.ThemeMode

/**
 * Private Cinema Design System — Canonical Palette Constants.
 * Posters and album art provide colour; app chrome stays quiet around them.
 */
object PranavPalette {
    val CinemaBackground = Color(0xFF0B0E14)
    val CinemaSurface = Color(0xFF141A24)
    val CinemaRaised = Color(0xFF1D2533)
    val CinemaText = Color(0xFFF2F4F8)
    val CinemaMuted = Color(0xFF9BA5B7)
    val CinemaAmber = Color(0xFFFFB547)
    val CinemaOnAmber = Color(0xFF1A1100)
    val VideoPureBlack = Color(0xFF000000)

    val LightBackground = Color(0xFFF6F7FA)
    val LightSurface = Color(0xFFFFFFFF)
    val LightRaised = Color(0xFFEBEFF5)
    val LightText = Color(0xFF111622)
    val LightMuted = Color(0xFF5A6478)
    val LightAmber = Color(0xFFD98806)
}

/** 8 dp spatial rhythm and minimum 48 dp touch targets. */
object PranavSpace {
    val Unit: Dp = 8.dp
    val Xs: Dp = 8.dp
    val Sm: Dp = 16.dp
    val Md: Dp = 24.dp
    val Lg: Dp = 32.dp
    val MinTouchTarget: Dp = 48.dp
}

/** Corner tokens: 8 dp thumbnails, 16 dp cards, 28 dp sheets. */
object PranavShapes {
    val Thumbnail = RoundedCornerShape(8.dp)
    val Card = RoundedCornerShape(16.dp)
    val Sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val SideSheet = RoundedCornerShape(28.dp)
    val Pill = RoundedCornerShape(16.dp)

    val Material = Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = Thumbnail,
        medium = Card,
        large = RoundedCornerShape(24.dp),
        extraLarge = SideSheet,
    )
}

@Immutable
data class PranavDesignTokens(
    val videoBlack: Color = PranavPalette.VideoPureBlack,
    val overlayGlassFill: Color = Color(0x990B0E14),
    val overlayGlassActiveFill: Color = PranavPalette.CinemaAmber.copy(alpha = 0.22f),
    val overlayGlassBorder: Color = Color.White.copy(alpha = 0.16f),
    val overlayScrimTop: Color = Color(0xB3000000),
    val overlayScrimBottom: Color = Color(0xCC000000),
    val overlayText: Color = PranavPalette.CinemaText,
    val overlayMutedText: Color = Color(0xCCFFFFFF),
    val accentAmber: Color = PranavPalette.CinemaAmber,
    val isLightTheme: Boolean = false,
)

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

val LocalPranavTokens = staticCompositionLocalOf { PranavDesignTokens() }

val LocalPranavColors = staticCompositionLocalOf {
    PranavExtendedColors(
        hairlineBorder = Color.White.copy(alpha = 0.08f),
        glassHighlightBorder = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.04f))),
        accentCyan = PranavPalette.CinemaAmber,
        accentViolet = PranavPalette.CinemaAmber,
        accentGradient = Brush.horizontalGradient(listOf(PranavPalette.CinemaAmber, PranavPalette.CinemaAmber)),
        badgeNew = Color(0xFF34D399),
        badgeHdr = PranavPalette.CinemaAmber,
        badge4k = PranavPalette.CinemaAmber,
        boostAmber = PranavPalette.CinemaAmber,
        progressTrack = Color.White.copy(alpha = 0.20f),
        scrimBottom = Color.Black.copy(alpha = 0.78f),
        shimmerBase = PranavPalette.CinemaSurface,
        shimmerHighlight = PranavPalette.CinemaRaised,
    )
}

private val PrivateCinemaDarkScheme = darkColorScheme(
    primary = PranavPalette.CinemaAmber,
    onPrimary = PranavPalette.CinemaOnAmber,
    primaryContainer = Color(0xFF352610),
    onPrimaryContainer = Color(0xFFFFE5BA),
    secondary = PranavPalette.CinemaAmber,
    onSecondary = PranavPalette.CinemaOnAmber,
    secondaryContainer = PranavPalette.CinemaRaised,
    onSecondaryContainer = PranavPalette.CinemaText,
    tertiary = Color(0xFF34D399),
    onTertiary = Color(0xFF022C22),
    background = PranavPalette.CinemaBackground,
    onBackground = PranavPalette.CinemaText,
    surface = PranavPalette.CinemaBackground,
    onSurface = PranavPalette.CinemaText,
    surfaceVariant = PranavPalette.CinemaRaised,
    onSurfaceVariant = PranavPalette.CinemaMuted,
    surfaceContainerLowest = Color(0xFF07090E),
    surfaceContainerLow = Color(0xFF10151D),
    surfaceContainer = PranavPalette.CinemaSurface,
    surfaceContainerHigh = PranavPalette.CinemaRaised,
    surfaceContainerHighest = Color(0xFF263042),
    outline = Color(0xFF2E384B),
    outlineVariant = Color(0xFF1F2736),
    error = Color(0xFFEF4444),
    onError = Color(0xFF450A0A),
)

private val AmoledPureBlackScheme = PrivateCinemaDarkScheme.copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0A0D12),
    surfaceContainer = Color(0xFF11151E),
    surfaceContainerHigh = Color(0xFF1A202D),
    surfaceContainerHighest = Color(0xFF232B3B),
)

private val PrivateCinemaLightScheme = lightColorScheme(
    primary = PranavPalette.LightAmber,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFECC9),
    onPrimaryContainer = Color(0xFF2E1B00),
    secondary = PranavPalette.LightAmber,
    onSecondary = Color.White,
    secondaryContainer = PranavPalette.LightRaised,
    onSecondaryContainer = PranavPalette.LightText,
    tertiary = Color(0xFF0F766E),
    onTertiary = Color.White,
    background = PranavPalette.LightBackground,
    onBackground = PranavPalette.LightText,
    surface = PranavPalette.LightBackground,
    onSurface = PranavPalette.LightText,
    surfaceVariant = PranavPalette.LightRaised,
    onSurfaceVariant = PranavPalette.LightMuted,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFAFBFD),
    surfaceContainer = PranavPalette.LightSurface,
    surfaceContainerHigh = PranavPalette.LightRaised,
    surfaceContainerHighest = Color(0xFFDFE5EF),
    outline = Color(0xFFC5CEDC),
    outlineVariant = Color(0xFFDCE2EC),
    error = Color(0xFFDC2626),
    onError = Color.White,
)

/**
 * Resolves bundled variable font `res/font/manrope_variable.ttf` when present,
 * with automatic Android system fallback for Devanagari (Hindi/Marathi) and other scripts.
 */
@OptIn(ExperimentalTextApi::class)
fun resolvePranavFontFamily(context: Context): FontFamily {
    val resId = context.resources.getIdentifier("manrope_variable", "font", context.packageName)
    if (resId == 0) return FontFamily.SansSerif
    return runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            FontFamily(
                Font(resId, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
                Font(resId, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
                Font(resId, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
                Font(resId, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
            )
        } else {
            FontFamily(Font(resId, FontWeight.Normal))
        }
    }.getOrDefault(FontFamily.SansSerif)
}

/** Canonical Type Scale: 28, 20, 16, 14, and 12 sp with tabular digits for times. */
val TabularLabelSmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
val TabularLabelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")
val TabularBodySmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal, fontFeatureSettings = "tnum")

fun buildPranavTypography(fontFamily: FontFamily): Typography = Typography(
    displaySmall = TextStyle(fontFamily = fontFamily, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
    headlineSmall = TextStyle(fontFamily = fontFamily, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontFamily = fontFamily, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontFamily = fontFamily, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.1).sp),
    titleSmall = TextStyle(fontFamily = fontFamily, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontFamily = fontFamily, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Normal),
    bodyMedium = TextStyle(fontFamily = fontFamily, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontFamily = fontFamily, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Normal, fontFeatureSettings = "tnum"),
    labelLarge = TextStyle(fontFamily = fontFamily, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
    labelMedium = TextStyle(fontFamily = fontFamily, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
    labelSmall = TextStyle(fontFamily = fontFamily, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
)

@Composable
fun PranavPlayerTheme(
    themeMode: ThemeMode = ThemeMode.DEEP_OBSIDIAN,
    useDynamicColor: Boolean = false,
    accentPreset: AccentPreset = AccentPreset.CINEMA_AMBER,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val isLight = themeMode == ThemeMode.LIGHT
    val dynamicRequested = (useDynamicColor || themeMode == ThemeMode.DYNAMIC_DARK || accentPreset == AccentPreset.DYNAMIC) && !isLight

    val base = when {
        isLight -> PrivateCinemaLightScheme
        dynamicRequested && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> dynamicDarkColorScheme(context)
        themeMode == ThemeMode.AMOLED_BLACK -> AmoledPureBlackScheme
        else -> PrivateCinemaDarkScheme
    }

    val chosenPrimary = when {
        dynamicRequested -> base.primary
        isLight && accentPreset == AccentPreset.CINEMA_AMBER -> PranavPalette.LightAmber
        else -> Color(accentPreset.primaryArgb)
    }
    val chosenOnPrimary = when {
        isLight -> Color.White
        accentPreset == AccentPreset.CINEMA_AMBER -> PranavPalette.CinemaOnAmber
        accentPreset == AccentPreset.PURE_PLATINUM -> PranavPalette.CinemaBackground
        accentPreset == AccentPreset.ELECTRIC_CYAN -> Color(0xFF001C24)
        else -> PranavPalette.CinemaOnAmber
    }

    val finalScheme = if (dynamicRequested || isLight) {
        base.copy(primary = chosenPrimary, onPrimary = chosenOnPrimary)
    } else {
        base.copy(
            primary = chosenPrimary,
            onPrimary = chosenOnPrimary,
            secondary = chosenPrimary,
            onSecondary = chosenOnPrimary,
            primaryContainer = chosenPrimary.copy(alpha = 0.20f),
            onPrimaryContainer = PranavPalette.CinemaText,
        )
    }

    val hairline = if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.08f)
    val extended = PranavExtendedColors(
        hairlineBorder = hairline,
        glassHighlightBorder = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.18f), Color.White.copy(alpha = 0.04f))),
        accentCyan = finalScheme.primary,
        accentViolet = finalScheme.primary,
        accentGradient = Brush.horizontalGradient(listOf(finalScheme.primary, finalScheme.primary)),
        badgeNew = finalScheme.tertiary,
        badgeHdr = finalScheme.primary,
        badge4k = finalScheme.primary,
        boostAmber = finalScheme.primary,
        progressTrack = if (isLight) Color.Black.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.20f),
        scrimBottom = Color.Black.copy(alpha = 0.78f),
        shimmerBase = finalScheme.surfaceContainer,
        shimmerHighlight = finalScheme.surfaceContainerHigh,
    )

    val designTokens = PranavDesignTokens(
        videoBlack = PranavPalette.VideoPureBlack,
        overlayGlassFill = Color(0x990B0E14),
        overlayGlassActiveFill = finalScheme.primary.copy(alpha = 0.22f),
        overlayGlassBorder = Color.White.copy(alpha = 0.18f),
        accentAmber = finalScheme.primary,
        isLightTheme = isLight,
    )

    val fontFamily = remember(context) { resolvePranavFontFamily(context) }
    val typography = remember(fontFamily) { buildPranavTypography(fontFamily) }

    CompositionLocalProvider(
        LocalPranavColors provides extended,
        LocalPranavTokens provides designTokens,
    ) {
        MaterialTheme(
            colorScheme = finalScheme,
            typography = typography,
            shapes = PranavShapes.Material,
            content = content,
        )
    }
}

@Composable
fun AnimatedEqualizerBars(isPlaying: Boolean, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "eq_bars")
    val b1 by transition.animateFloat(0.25f, 1.0f, infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse), label = "b1")
    val b2 by transition.animateFloat(0.95f, 0.30f, infiniteRepeatable(tween(520, easing = LinearEasing), RepeatMode.Reverse), label = "b2")
    val b3 by transition.animateFloat(0.40f, 0.90f, infiniteRepeatable(tween(370, easing = LinearEasing), RepeatMode.Reverse), label = "b3")
    val barColor = MaterialTheme.colorScheme.primary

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
                    .background(barColor),
            )
        }
    }
}
