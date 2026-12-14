package com.splitify.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// -----------------------------------------------------------------------------
// Palette
//
// Calm neutral surfaces, one confident accent (emerald) and a warm coral for
// "you owe". Everything else is ink at different opacities. The color schemes
// are static vals so switching screens never allocates a new scheme.
// -----------------------------------------------------------------------------

private val Emerald = Color(0xFF0E9F6E)
private val EmeraldDeep = Color(0xFF087A54)
private val EmeraldLight = Color(0xFF34D399)
private val Coral = Color(0xFFE5484D)
private val CoralLight = Color(0xFFFF8589)
private val Amber = Color(0xFFD97706)
private val AmberLight = Color(0xFFFBBF24)

private val LightScheme: ColorScheme = lightColorScheme(
    primary = EmeraldDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD1F5E4),
    onPrimaryContainer = Color(0xFF00291A),
    inversePrimary = EmeraldLight,
    secondary = Color(0xFF4B5563),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE9ECF1),
    onSecondaryContainer = Color(0xFF111827),
    tertiary = Color(0xFF6D5BD0),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE9E5FF),
    onTertiaryContainer = Color(0xFF1E1452),
    background = Color(0xFFF6F7F9),
    onBackground = Color(0xFF0F1115),
    surface = Color(0xFFF6F7F9),
    onSurface = Color(0xFF0F1115),
    surfaceVariant = Color(0xFFECEEF2),
    onSurfaceVariant = Color(0xFF5B6270),
    surfaceTint = Color.Transparent,
    surfaceDim = Color(0xFFE3E5EA),
    surfaceBright = Color.White,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFBFBFC),
    surfaceContainer = Color(0xFFF1F2F5),
    surfaceContainerHigh = Color(0xFFFFFFFF),
    surfaceContainerHighest = Color(0xFFE6E8EC),
    inverseSurface = Color(0xFF1A1D23),
    inverseOnSurface = Color(0xFFF2F3F5),
    outline = Color(0xFFB9BEC8),
    outlineVariant = Color(0xFFE4E6EB),
    error = Color(0xFFD92D35),
    onError = Color.White,
    errorContainer = Color(0xFFFFE4E3),
    onErrorContainer = Color(0xFF4A0708),
    scrim = Color(0xFF000000),
)

private val DarkScheme: ColorScheme = darkColorScheme(
    primary = EmeraldLight,
    onPrimary = Color(0xFF00281A),
    primaryContainer = Color(0xFF0B3D2B),
    onPrimaryContainer = Color(0xFFB4F2D6),
    inversePrimary = EmeraldDeep,
    secondary = Color(0xFFB4BAC5),
    onSecondary = Color(0xFF1A1D23),
    secondaryContainer = Color(0xFF262A31),
    onSecondaryContainer = Color(0xFFE6E8EC),
    tertiary = Color(0xFFB7AAFF),
    onTertiary = Color(0xFF221763),
    tertiaryContainer = Color(0xFF2E2560),
    onTertiaryContainer = Color(0xFFE6E0FF),
    background = Color(0xFF0B0C0F),
    onBackground = Color(0xFFECEDF0),
    surface = Color(0xFF0B0C0F),
    onSurface = Color(0xFFECEDF0),
    surfaceVariant = Color(0xFF1C1F25),
    onSurfaceVariant = Color(0xFF9BA1AD),
    surfaceTint = Color.Transparent,
    surfaceDim = Color(0xFF0B0C0F),
    surfaceBright = Color(0xFF2A2E35),
    surfaceContainerLowest = Color(0xFF08090B),
    surfaceContainerLow = Color(0xFF111317),
    surfaceContainer = Color(0xFF15171B),
    surfaceContainerHigh = Color(0xFF181A1F),
    surfaceContainerHighest = Color(0xFF23262D),
    inverseSurface = Color(0xFFECEDF0),
    inverseOnSurface = Color(0xFF1A1D23),
    outline = Color(0xFF4A505B),
    outlineVariant = Color(0xFF24272E),
    error = CoralLight,
    onError = Color(0xFF450A0C),
    errorContainer = Color(0xFF4A1416),
    onErrorContainer = Color(0xFFFFDAD9),
    scrim = Color(0xFF000000),
)

/**
 * Semantic colors that Material's [ColorScheme] does not model.
 *
 * - `positive` / `negative`: money you get back vs. money you owe.
 * - `card` / `cardBorder`: the elevated surface every list row sits on.
 * - `hero*`: the dark "balance" card that anchors each group screen.
 */
@Immutable
data class SplitifyColors(
    val positive: Color,
    val positiveContainer: Color,
    val negative: Color,
    val negativeContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val card: Color,
    val cardBorder: Color,
    val hero: Color,
    val heroContent: Color,
    val heroMuted: Color,
    val heroPositive: Color,
    val heroNegative: Color,
    val avatarPalette: List<Color>,
)

private val LightSplitify = SplitifyColors(
    positive = Color(0xFF078A5B),
    positiveContainer = Color(0xFFDDF7EB),
    negative = Color(0xFFD23C41),
    negativeContainer = Color(0xFFFFE6E5),
    warning = Amber,
    warningContainer = Color(0xFFFFF1D6),
    card = Color.White,
    cardBorder = Color(0xFFE7E9EE),
    hero = Color(0xFF13161C),
    heroContent = Color(0xFFF7F8FA),
    heroMuted = Color(0xFF9AA1AE),
    heroPositive = EmeraldLight,
    heroNegative = CoralLight,
    avatarPalette = listOf(
        Color(0xFF0E9F6E),
        Color(0xFF3B82F6),
        Color(0xFF8B5CF6),
        Color(0xFFEC4899),
        Color(0xFFF59E0B),
        Color(0xFF06B6D4),
        Color(0xFFEF4444),
        Color(0xFF6366F1),
    ),
)

private val DarkSplitify = SplitifyColors(
    positive = EmeraldLight,
    positiveContainer = Color(0xFF0C2E22),
    negative = CoralLight,
    negativeContainer = Color(0xFF3A1416),
    warning = AmberLight,
    warningContainer = Color(0xFF3A2A0A),
    card = Color(0xFF15171B),
    cardBorder = Color(0xFF22252C),
    hero = Color(0xFF1A1D23),
    heroContent = Color(0xFFF7F8FA),
    heroMuted = Color(0xFF8E95A2),
    heroPositive = EmeraldLight,
    heroNegative = CoralLight,
    avatarPalette = listOf(
        Color(0xFF10B981),
        Color(0xFF60A5FA),
        Color(0xFFA78BFA),
        Color(0xFFF472B6),
        Color(0xFFFBBF24),
        Color(0xFF22D3EE),
        Color(0xFFF87171),
        Color(0xFF818CF8),
    ),
)

private val LocalSplitifyColors = staticCompositionLocalOf { LightSplitify }

/** `MaterialTheme.splitify.positive` etc. */
val MaterialTheme.splitify: SplitifyColors
    @Composable
    @ReadOnlyComposable
    get() = LocalSplitifyColors.current

// Unused accent kept for charts/badges.
@Suppress("unused")
val AccentEmerald = Emerald

@Suppress("unused")
val AccentCoral = Coral

val SplitifyShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

private val Default = FontFamily.Default

val SplitifyTypography = Typography(
    displayLarge = TextStyle(fontFamily = Default, fontWeight = FontWeight.Bold, fontSize = 52.sp, lineHeight = 58.sp, letterSpacing = (-1.8).sp),
    displayMedium = TextStyle(fontFamily = Default, fontWeight = FontWeight.Bold, fontSize = 42.sp, lineHeight = 48.sp, letterSpacing = (-1.4).sp),
    displaySmall = TextStyle(fontFamily = Default, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-1).sp),
    headlineLarge = TextStyle(fontFamily = Default, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.8).sp),
    headlineMedium = TextStyle(fontFamily = Default, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 32.sp, letterSpacing = (-0.6).sp),
    headlineSmall = TextStyle(fontFamily = Default, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.4).sp),
    titleLarge = TextStyle(fontFamily = Default, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, lineHeight = 25.sp, letterSpacing = (-0.3).sp),
    titleMedium = TextStyle(fontFamily = Default, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = (-0.1).sp),
    titleSmall = TextStyle(fontFamily = Default, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.sp),
    bodyLarge = TextStyle(fontFamily = Default, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = 0.sp),
    bodyMedium = TextStyle(fontFamily = Default, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.sp),
    bodySmall = TextStyle(fontFamily = Default, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.1.sp),
    labelLarge = TextStyle(fontFamily = Default, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.sp),
    labelMedium = TextStyle(fontFamily = Default, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.2.sp),
    labelSmall = TextStyle(fontFamily = Default, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.6.sp),
)

@Composable
fun SplitifyTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkScheme else LightScheme
    val splitifyColors = if (darkTheme) DarkSplitify else LightSplitify
    CompositionLocalProvider(LocalSplitifyColors provides splitifyColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SplitifyTypography,
            shapes = SplitifyShapes,
            content = content,
        )
    }
}
