package com.Unicheck.attendance.tracker.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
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

@Immutable
data class UcExtendedColors(
    val isDark: Boolean,
    val gradientStart: Color,
    val gradientEnd: Color,
    val primaryTileBg: Color,
    val present: Color,
    val presentBg: Color,
    val absent: Color,
    val absentBg: Color,
    val amber: Color,
    val amberBg: Color,
    val onPrimaryMuted: Color,
)

private val UcLightExtendedColors = UcExtendedColors(
    isDark = false,
    gradientStart = UcGradientStart,
    gradientEnd = UcGradientEnd,
    primaryTileBg = UcPrimaryLight,
    present = UcPresentGreen,
    presentBg = UcPresentBg,
    absent = UcAbsentRed,
    absentBg = UcAbsentBg,
    amber = UcAmber,
    amberBg = UcAmberBg,
    onPrimaryMuted = UcTextOnPrimaryMuted,
)

private val UcDarkExtendedColors = UcExtendedColors(
    isDark = true,
    gradientStart = UcDarkGradientStart,
    gradientEnd = UcDarkGradientEnd,
    primaryTileBg = UcDarkPrimaryLight,
    present = UcDarkPresentGreen,
    presentBg = UcDarkPresentBg,
    absent = UcDarkAbsentRed,
    absentBg = UcDarkErrorContainer,
    amber = UcDarkAmber,
    amberBg = UcDarkAmberBg,
    onPrimaryMuted = UcTextOnPrimaryMuted,
)

val LocalUcColors = staticCompositionLocalOf { UcLightExtendedColors }

/**
 * Access UniCheck's semantic/gradient color tokens matching the active
 * [UniCheckTheme] (light or dark), regardless of system theme state.
 */
object UcTheme {
    val colors: UcExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalUcColors.current
}

// Light scheme maps 1:1 onto the same brand colors used by the existing
// MDC2 XML theme (Theme.AttendanceTracker in themes.xml) so a screen looks
// identical whether it's still XML/Java or has been migrated to Compose.
private val UcLightColorScheme = lightColorScheme(
    primary = UcPrimary,
    onPrimary = UcTextOnPrimary,
    primaryContainer = UcPrimaryLight,
    onPrimaryContainer = UcPrimaryDarker,
    secondary = UcAccent,
    onSecondary = UcWhite,
    background = UcBackground,
    onBackground = UcTextPrimary,
    surface = UcSurface,
    onSurface = UcTextPrimary,
    surfaceVariant = UcSurfaceAlt,
    onSurfaceVariant = UcTextSecondary,
    error = UcAbsentRed,
    errorContainer = UcAbsentBg,
    outline = UcDivider,
    outlineVariant = UcDivider,
)

// Dark scheme matches res/values-night/colors.xml so Compose and XML screens
// share the exact same dark-mode palette.
private val UcDarkColorScheme = darkColorScheme(
    primary = UcDarkPrimary,
    onPrimary = UcPrimaryDarker,
    primaryContainer = UcPrimaryDark,
    onPrimaryContainer = UcWhite,
    secondary = UcAccent,
    onSecondary = UcPrimaryDarker,
    background = UcDarkBackground,
    onBackground = UcWhite,
    surface = UcDarkSurface,
    onSurface = UcWhite,
    surfaceVariant = UcDarkSurfaceVariant,
    onSurfaceVariant = UcDarkTextSecondary,
    error = UcDarkAbsentRed,
    errorContainer = UcDarkErrorContainer,
    outline = UcDarkDivider,
    outlineVariant = UcDarkDivider,
)

private val UcTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Black,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.2).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Black,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.15).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.1).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.8.sp,
    ),
)

private val UcShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun UniCheckTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) UcDarkColorScheme else UcLightColorScheme
    val extendedColors = if (darkTheme) UcDarkExtendedColors else UcLightExtendedColors
    CompositionLocalProvider(LocalUcColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = UcTypography,
            shapes = UcShapes,
            content = content,
        )
    }
}
