package com.tessera.app.ui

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
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Porcelain and ink, one copper accent, a serif that is allowed to be quiet.
 * Large figures are sans and light; display is serif and regular. Nothing is
 * synthetically bold, which is where the last theme lost its composure.
 */
@Immutable
data class TesseraPalette(
    val paper: Color,
    val surface: Color,
    val ink: Color,
    val soft: Color,
    val hairline: Color,
    val line: Color,
    val accent: Color,
    val onAccent: Color,
    val accentSoft: Color,
    val tileLived: Color,
    val tileFutureBorder: Color,
    val tileFutureFill: Color,
    val error: Color,
    val isDark: Boolean,
)

private val LightPalette = TesseraPalette(
    paper = Color(0xFFEFEDE5),
    surface = Color(0xFFF8F6EF),
    ink = Color(0xFF141815),
    soft = Color(0xFF5F665F),
    hairline = Color(0xFFD4D3C8),
    line = Color(0xFF8F887A),
    accent = Color(0xFFA64A2A),
    onAccent = Color(0xFFFFF9F0),
    accentSoft = Color(0xFFEDDCD1),
    tileLived = Color(0xFF1A211C),
    tileFutureBorder = Color(0xFF8F887A),
    tileFutureFill = Color(0xFFA9A292),
    error = Color(0xFF8B2F24),
    isDark = false,
)

private val DarkPalette = TesseraPalette(
    paper = Color(0xFF0E1110),
    surface = Color(0xFF171B18),
    ink = Color(0xFFEDEAE0),
    soft = Color(0xFF9DA59B),
    hairline = Color(0xFF303830),
    line = Color(0xFF6A7566),
    accent = Color(0xFFD88A5A),
    onAccent = Color(0xFF1C0F07),
    accentSoft = Color(0xFF2B211A),
    tileLived = Color(0xFF8A8478),
    tileFutureBorder = Color(0xFF4E584C),
    tileFutureFill = Color(0xFF3A423A),
    error = Color(0xFFE58B78),
    isDark = true,
)

val LocalTesseraPalette = staticCompositionLocalOf { LightPalette }

val TesseraColors: TesseraPalette
    @Composable get() = LocalTesseraPalette.current

private val LightColors = lightColorScheme(
    primary = LightPalette.accent,
    onPrimary = LightPalette.onAccent,
    primaryContainer = LightPalette.accentSoft,
    onPrimaryContainer = LightPalette.ink,
    secondary = LightPalette.ink,
    onSecondary = LightPalette.paper,
    secondaryContainer = Color(0xFFE4E3D9),
    onSecondaryContainer = LightPalette.ink,
    background = LightPalette.paper,
    onBackground = LightPalette.ink,
    surface = LightPalette.surface,
    onSurface = LightPalette.ink,
    surfaceVariant = Color(0xFFE6E4DB),
    onSurfaceVariant = LightPalette.soft,
    outline = LightPalette.line,
    outlineVariant = LightPalette.hairline,
    error = LightPalette.error,
    onError = Color(0xFFFFF9F0),
    errorContainer = LightPalette.accentSoft,
    onErrorContainer = Color(0xFF52160B),
    scrim = Color(0xD90E1110),
)

private val DarkColors = darkColorScheme(
    primary = DarkPalette.accent,
    onPrimary = DarkPalette.onAccent,
    primaryContainer = DarkPalette.accentSoft,
    onPrimaryContainer = DarkPalette.ink,
    secondary = DarkPalette.ink,
    onSecondary = DarkPalette.paper,
    secondaryContainer = Color(0xFF222822),
    onSecondaryContainer = DarkPalette.ink,
    background = DarkPalette.paper,
    onBackground = DarkPalette.ink,
    surface = DarkPalette.surface,
    onSurface = DarkPalette.ink,
    surfaceVariant = Color(0xFF20251F),
    onSurfaceVariant = DarkPalette.soft,
    outline = DarkPalette.line,
    outlineVariant = DarkPalette.hairline,
    error = DarkPalette.error,
    onError = Color(0xFF2A0C06),
    errorContainer = Color(0xFF4A1A10),
    onErrorContainer = Color(0xFFFFD9D0),
    scrim = Color(0xD9000000),
)

private val TesseraSerif = FontFamily.Serif
private val TesseraSans = FontFamily.SansSerif

/**
 * The figure style used for weeks, percentages and years. Sans, light,
 * tabular, so numbers read as data rather than as more display type.
 */
internal val Numerals = TextStyle(
    fontFamily = TesseraSans,
    fontWeight = FontWeight.Light,
    fontSize = 31.sp,
    lineHeight = 36.sp,
    letterSpacing = (-0.4).sp,
)

private val TesseraTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = TesseraSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 58.sp,
        lineHeight = 60.sp,
        letterSpacing = (-1.3).sp,
    ),
    displayMedium = TextStyle(
        fontFamily = TesseraSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 44.sp,
        lineHeight = 47.sp,
        letterSpacing = (-0.8).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = TesseraSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 34.sp,
        lineHeight = 39.sp,
        letterSpacing = (-0.5).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = TesseraSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 25.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = TesseraSans,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = TesseraSans,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = TesseraSans,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = TesseraSans,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 18.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = TesseraSans,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.2.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = TesseraSans,
        fontWeight = FontWeight.Medium,
        fontSize = 11.5.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.4.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = TesseraSans,
        fontWeight = FontWeight.Normal,
        fontSize = 10.5.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.2.sp,
    ),
)

internal val TesseraShapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(26.dp),
)

@Composable
fun TesseraTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val palette = if (dark) DarkPalette else LightPalette
    CompositionLocalProvider(LocalTesseraPalette provides palette) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            typography = TesseraTypography,
            shapes = TesseraShapes,
            content = content,
        )
    }
}

/** White or ink, whichever reads on a reflection colour. */
internal fun onTileColor(argb: Long): Color {
    val r = ((argb shr 16) and 0xFF) / 255f
    val g = ((argb shr 8) and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    val luminance = 0.2126f * r + 0.7152f * g + 0.0722f * b
    return if (luminance > 0.62f) Color(0xFF141815) else Color(0xFFFFF9F0)
}
