package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class SuiShiPalette(
    val isDark: Boolean,
    val canvasBg: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val hairline: Color,
    val track: Color,
    val sand: Color,
    val sandDeep: Color,
    val sandSoft: Color,
    val slate: Color,
    val glassEdge: Color,
    val glassSheen: Color,
    val cellFutureStroke: Color,
    val selectedHighlight: Color
)

private val LightPalette = SuiShiPalette(
    isDark = false,
    canvasBg = LightPaperBg,
    inkPrimary = LightInkPrimary,
    inkSecondary = LightInkSecondary,
    inkMuted = LightInkMuted,
    hairline = LightHairline,
    track = LightTrack,
    sand = LightAccentSand,
    sandDeep = LightAccentSandDeep,
    sandSoft = LightAccentSandSoft,
    slate = LightAccentSlate,
    glassEdge = LightGlassEdge,
    glassSheen = LightGlassSheen,
    cellFutureStroke = Color(0xFFCFCAC0),
    selectedHighlight = LightInkPrimary
)

private val DarkPalette = SuiShiPalette(
    isDark = true,
    canvasBg = DarkInkBg,
    inkPrimary = DarkPaperPrimary,
    inkSecondary = DarkPaperSecondary,
    inkMuted = DarkPaperMuted,
    hairline = DarkHairline,
    track = DarkTrack,
    sand = DarkAccentSand,
    sandDeep = DarkAccentSandDeep,
    sandSoft = DarkAccentSandSoft,
    slate = DarkAccentSlate,
    glassEdge = DarkGlassEdge,
    glassSheen = DarkGlassSheen,
    cellFutureStroke = Color(0xFF393C36),
    selectedHighlight = DarkPaperPrimary
)

val LocalSuiShiPalette = staticCompositionLocalOf { LightPalette }

private val LightColorScheme = lightColorScheme(
    primary = LightAccentSand,
    onPrimary = LightPaperBg,
    primaryContainer = LightAccentSandSoft,
    onPrimaryContainer = LightAccentSandDeep,
    secondary = LightAccentSlate,
    onSecondary = LightPaperBg,
    background = LightPaperBg,
    onBackground = LightInkPrimary,
    surface = LightPaperBg,
    onSurface = LightInkPrimary,
    surfaceVariant = LightSurface,
    onSurfaceVariant = LightInkSecondary,
    surfaceContainerLowest = LightPaperBg,
    surfaceContainerLow = LightSurface,
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightSurfaceHigh,
    outline = LightHairline,
    outlineVariant = LightHairline,
    error = LightError
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkAccentSand,
    onPrimary = DarkInkBg,
    primaryContainer = DarkAccentSandSoft,
    onPrimaryContainer = DarkAccentSand,
    secondary = DarkAccentSlate,
    onSecondary = DarkInkBg,
    background = DarkInkBg,
    onBackground = DarkPaperPrimary,
    surface = DarkInkBg,
    onSurface = DarkPaperPrimary,
    surfaceVariant = DarkSurface,
    onSurfaceVariant = DarkPaperSecondary,
    surfaceContainerLowest = DarkInkBg,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = DarkSurfaceHigh,
    outline = DarkHairline,
    outlineVariant = DarkHairline,
    error = DarkError
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun SuiShiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val palette = if (darkTheme) DarkPalette else LightPalette

    CompositionLocalProvider(LocalSuiShiPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
