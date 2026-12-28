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
 * Midnight Liquid Glass & Private Cinema Palette Constants.
 * Combines deep obsidian velvet surfaces with luminous iPhone-style specular glass highlights
 * and vibrant dual-tone Aurora Ember accents.
 */
object PranavPalette {
    // Canonical Private Cinema constants (kept for backward compatibility)
    val CinemaBackground = Color(0xFF0B0E14)
    val CinemaSurface = Color(0xFF141A24)
    val CinemaRaised = Color(0xFF1D2533)
    val CinemaText = Color(0xFFF2F4F8)
    val CinemaMuted = Color(0xFF9BA5B7)
    val CinemaAmber = Color(0xFFFFB547)
    val CinemaOnAmber = Color(0xFF1A1100)
    val VideoPureBlack = Color(0xFF000000)

    // v9.7 Midnight Liquid Glass constants (inspired by v8.0.0 + iOS Liquid Glass)
    val MidnightBackground = Color(0xFF07080C)
    val MidnightSurface = Color(0xFF12151E)
    val MidnightRaised = Color(0xFF1A1F2B)
    val MidnightHighest = Color(0xFF242A3A)
    val MidnightText = Color(0xFFF8FAFC)
    val MidnightMuted = Color(0xFF9AA3B6)
    val AuroraEmberStart = Color(0xFFFF7A00)
    val AuroraEmberEnd = Color(0xFFFF3D71)

    val LightBackground = Color(0xFFF2F4F8)
    val LightSurface = Color(0xFFFFFFFF)
    val LightRaised = Color(0xFFE7ECF4)
    val LightText = Color(0xFF111622)
    val LightMuted = Color(0xFF5A6478)
    val LightAmber = Color(0xFFD97706)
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

/** Corner tokens: 10 dp thumbnails, 18 dp glass cards, 28 dp floating docks & sheets. */
object PranavShapes {
    val Thumbnail = RoundedCornerShape(10.dp)
    val Card = RoundedCornerShape(18.dp)
    val Sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val SideSheet = RoundedCornerShape(28.dp)
    val Pill = RoundedCornerShape(20.dp)
    val FloatingDock = RoundedCornerShape(28.dp)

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
    val overlayGlassFill: Color = Color(0xA6090C12),
    val overlayGlassActiveFill: Color = PranavPalette.AuroraEmberStart.copy(alpha = 0.24f),
    val overlayGlassBorder: Color = Color.White.copy(alpha = 0.22f),
    val overlayScrimTop: Color = Color(0xB3000000),
    val overlayScrimBottom: Color = Color(0xCC000000),
    val overlayText: Color = PranavPalette.MidnightText,
    val overlayMutedText: Color = Color(0xCCFFFFFF),
    val accentAmber: Color = PranavPalette.AuroraEmberStart,
    val isLightTheme: Boolean = false,
)

@Immutable
data class PranavExtendedColors(
    val hairlineBorder: Color,
    val glassHighlightBorder: Brush,
    val glassCardFill: Color,
    val glassElevatedFill: Color,
    val glassSpecularSheen: Brush,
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
        hairlineBorder = Color.White.copy(alpha = 0.11f),
        glassHighlightBorder = Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.26f), Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.03f))
        ),
        glassCardFill = Color(0xCC121621),
        glassElevatedFill = Color(0xDE1B2030),
        glassSpecularSheen = Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.11f), Color.White.copy(alpha = 0.02f), Color.Transparent)
        ),
        accentCyan = PranavPalette.AuroraEmberStart,
        accentViolet = PranavPalette.AuroraEmberEnd,
        accentGradient = Brush.horizontalGradient(listOf(PranavPalette.AuroraEmberStart, PranavPalette.AuroraEmberEnd)),
        badgeNew = Color(0xFF22C55E),
        badgeHdr = Color(0xFFF59E0B),
        badge4k = PranavPalette.AuroraEmberStart,
        boostAmber = PranavPalette.AuroraEmberStart,
        progressTrack = Color.White.copy(alpha = 0.20f),
        scrimBottom = Color.Black.copy(alpha = 0.80f),
        shimmerBase = PranavPalette.MidnightSurface,
        shimmerHighlight = PranavPalette.MidnightRaised,
    )
}

private val MidnightGlassScheme = darkColorScheme(
    primary = PranavPalette.AuroraEmberStart,
    onPrimary = Color(0xFF140800),
    primaryContainer = Color(0xFF3A1D08),
    onPrimaryContainer = Color(0xFFFFE4CC),
    secondary = PranavPalette.AuroraEmberEnd,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF2C1423),
    onSecondaryContainer = Color(0xFFFFDAE4),
    tertiary = Color(0xFF22C55E),
    onTertiary = Color(0xFF022C22),
    background = PranavPalette.MidnightBackground,
    onBackground = PranavPalette.MidnightText,
    surface = PranavPalette.MidnightBackground,
    onSurface = PranavPalette.MidnightText,
    surfaceVariant = PranavPalette.MidnightRaised,
    onSurfaceVariant = PranavPalette.MidnightMuted,
    surfaceContainerLowest = Color(0xFF050609),
    surfaceContainerLow = Color(0xFF0D1017),
    surfaceContainer = PranavPalette.MidnightSurface,
    surfaceContainerHigh = PranavPalette.MidnightRaised,
    surfaceContainerHighest = PranavPalette.MidnightHighest,
    outline = Color(0xFF2E3548),
    outlineVariant = Color(0xFF1D2230),
    error = Color(0xFFEF4444),
    onError = Color(0xFF450A0A),
)

private val AmoledPureBlackScheme = MidnightGlassScheme.copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF080A0F),
    surfaceContainer = Color(0xFF0E1118),
    surfaceContainerHigh = Color(0xFF171B26),
    surfaceContainerHighest = Color(0xFF212636),
)

private val LiquidGlassLightScheme = lightColorScheme(
    primary = PranavPalette.LightAmber,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFECC9),
    onPrimaryContainer = Color(0xFF2E1B00),
    secondary = Color(0xFFE11D48),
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
 * Loads bundled variable fonts (`outfit_variable.ttf` for display headings,
 * `plus_jakarta_sans_variable.ttf` for crisp UI body) with automatic fallback
 * to `manrope_variable` and Android system fonts (including Hindi/Marathi Devanagari).
 */
@OptIn(ExperimentalTextApi::class)
private fun loadVariableFontFamily(context: Context, vararg resNames: String): FontFamily {
    for (name in resNames) {
        val resId = context.resources.getIdentifier(name, "font", context.packageName)
        if (resId == 0) continue
        val loaded = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                FontFamily(
                    Font(resId, FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
                    Font(resId, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
                    Font(resId, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
                    Font(resId, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
                    Font(resId, FontWeight.ExtraBold, variationSettings = FontVariation.Settings(FontVariation.weight(800))),
                )
            } else {
                FontFamily(Font(resId, FontWeight.Normal))
            }
        }.getOrNull()
        if (loaded != null) return loaded
    }
    return FontFamily.SansSerif
}

fun resolvePranavFontFamily(context: Context): FontFamily =
    loadVariableFontFamily(context, "plus_jakarta_sans_variable", "manrope_variable")

fun resolvePranavDisplayFontFamily(context: Context): FontFamily =
    loadVariableFontFamily(context, "outfit_variable", "plus_jakarta_sans_variable", "manrope_variable")

/** Canonical Type Scale: 28, 20, 16, 14, and 12 sp with tabular digits for timers. */
val TabularLabelSmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
val TabularLabelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")
val TabularBodySmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal, fontFeatureSettings = "tnum")

fun buildPranavTypography(
    fontFamily: FontFamily,
    displayFontFamily: FontFamily = fontFamily,
): Typography = Typography(
    displaySmall = TextStyle(fontFamily = displayFontFamily, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineSmall = TextStyle(fontFamily = displayFontFamily, fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.35).sp),
    titleLarge = TextStyle(fontFamily = displayFontFamily, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.25).sp),
    titleMedium = TextStyle(fontFamily = displayFontFamily, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.15).sp),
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
    accentPreset: AccentPreset = AccentPreset.AURORA_EMBER,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val isLight = themeMode == ThemeMode.LIGHT
    val dynamicRequested = (useDynamicColor || themeMode == ThemeMode.DYNAMIC_DARK || accentPreset == AccentPreset.DYNAMIC) && !isLight

    val base = when {
        isLight -> LiquidGlassLightScheme
        dynamicRequested && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> dynamicDarkColorScheme(context)
        themeMode == ThemeMode.AMOLED_BLACK -> AmoledPureBlackScheme
        else -> MidnightGlassScheme
    }

    val chosenPrimary = when {
        dynamicRequested -> base.primary
        isLight && accentPreset == AccentPreset.CINEMA_AMBER -> PranavPalette.LightAmber
        else -> Color(accentPreset.primaryArgb)
    }
    val chosenSecondary = when {
        dynamicRequested -> base.secondary
        else -> Color(accentPreset.secondaryArgb)
    }
    val chosenOnPrimary = when {
        isLight -> Color.White
        accentPreset == AccentPreset.PURE_PLATINUM -> PranavPalette.MidnightBackground
        accentPreset == AccentPreset.ELECTRIC_CYAN -> Color(0xFF001C24)
        accentPreset == AccentPreset.EMERALD_NEON -> Color(0xFF022C22)
        else -> Color(0xFF140800)
    }

    val finalScheme = if (dynamicRequested) {
        base
    } else if (isLight) {
        base.copy(
            primary = chosenPrimary,
            onPrimary = chosenOnPrimary,
            secondary = chosenSecondary,
            primaryContainer = chosenPrimary.copy(alpha = 0.16f),
            onPrimaryContainer = PranavPalette.LightText,
        )
    } else {
        base.copy(
            primary = chosenPrimary,
            onPrimary = chosenOnPrimary,
            secondary = chosenSecondary,
            onSecondary = Color.White,
            primaryContainer = chosenPrimary.copy(alpha = 0.22f),
            onPrimaryContainer = PranavPalette.MidnightText,
            secondaryContainer = chosenSecondary.copy(alpha = 0.18f),
            onSecondaryContainer = PranavPalette.MidnightText,
        )
    }

    val hairline = if (isLight) Color.Black.copy(alpha = 0.09f) else Color.White.copy(alpha = 0.11f)
    val glassRim = if (isLight) {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.92f), Color.Black.copy(alpha = 0.08f)))
    } else {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.26f), Color.White.copy(alpha = 0.09f), Color.White.copy(alpha = 0.03f)))
    }
    val glassSheen = if (isLight) {
        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.65f), Color.White.copy(alpha = 0.10f), Color.Transparent))
    } else {
        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.11f), Color.White.copy(alpha = 0.02f), Color.Transparent))
    }
    val cardFill = when {
        isLight -> Color.White.copy(alpha = 0.86f)
        themeMode == ThemeMode.AMOLED_BLACK -> Color(0xCC0D1017)
        else -> Color(0xCC121621)
    }
    val elevatedFill = when {
        isLight -> Color.White.copy(alpha = 0.94f)
        themeMode == ThemeMode.AMOLED_BLACK -> Color(0xE0141824)
        else -> Color(0xDE1B2030)
    }

    val extended = PranavExtendedColors(
        hairlineBorder = hairline,
        glassHighlightBorder = glassRim,
        glassCardFill = cardFill,
        glassElevatedFill = elevatedFill,
        glassSpecularSheen = glassSheen,
        accentCyan = finalScheme.primary,
        accentViolet = finalScheme.secondary,
        accentGradient = Brush.horizontalGradient(listOf(finalScheme.primary, finalScheme.secondary)),
        badgeNew = Color(0xFF22C55E),
        badgeHdr = Color(0xFFF59E0B),
        badge4k = finalScheme.primary,
        boostAmber = finalScheme.primary,
        progressTrack = if (isLight) Color.Black.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.20f),
        scrimBottom = Color.Black.copy(alpha = 0.80f),
        shimmerBase = finalScheme.surfaceContainer,
        shimmerHighlight = finalScheme.surfaceContainerHigh,
    )

    val designTokens = PranavDesignTokens(
        videoBlack = PranavPalette.VideoPureBlack,
        overlayGlassFill = Color(0xA6090C12),
        overlayGlassActiveFill = finalScheme.primary.copy(alpha = 0.24f),
        overlayGlassBorder = Color.White.copy(alpha = 0.22f),
        accentAmber = finalScheme.primary,
        isLightTheme = isLight,
    )

    val bodyFontFamily = remember(context) { resolvePranavFontFamily(context) }
    val displayFontFamily = remember(context) { resolvePranavDisplayFontFamily(context) }
    val typography = remember(bodyFontFamily, displayFontFamily) {
        buildPranavTypography(fontFamily = bodyFontFamily, displayFontFamily = displayFontFamily)
    }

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
