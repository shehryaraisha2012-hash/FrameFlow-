package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = StudioViolet,
    onPrimary = Color.White,
    primaryContainer = StudioVioletSoft,
    onPrimaryContainer = StudioVioletText,
    secondary = StudioCyan,
    onSecondary = Color(0xFF042228),
    secondaryContainer = StudioCyanSoft,
    onSecondaryContainer = StudioCyan,
    tertiary = StudioAmber,
    onTertiary = Color(0xFF2B1A00),
    tertiaryContainer = StudioAmberSoft,
    onTertiaryContainer = StudioAmber,
    background = StudioBg,
    onBackground = StudioOnDark,
    surface = StudioSurface,
    onSurface = StudioOnDark,
    surfaceVariant = StudioSurfaceVariant,
    onSurfaceVariant = StudioOnDarkMuted,
    surfaceContainerLowest = StudioBg,
    surfaceContainerLow = StudioSurface,
    surfaceContainer = StudioSurfaceVariant,
    surfaceContainerHigh = StudioSurfaceHigh,
    surfaceContainerHighest = Color(0xFF2E374D),
    outline = StudioOutline,
    outlineVariant = StudioOutlineVariant,
    error = StudioCoral,
    onError = Color.White,
    errorContainer = StudioCoralSoft,
    onErrorContainer = Color(0xFFFFB4B4)
)

private val LightColorScheme = lightColorScheme(
    primary = LightViolet,
    onPrimary = Color.White,
    primaryContainer = LightVioletSoft,
    onPrimaryContainer = Color(0xFF2E1065),
    secondary = LightCyan,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFCFFAFE),
    onSecondaryContainer = Color(0xFF083344),
    tertiary = LightAmber,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFEF3C7),
    onTertiaryContainer = Color(0xFF451A03),
    background = LightBg,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnMuted,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightBg,
    surfaceContainer = LightSurfaceVariant,
    surfaceContainerHigh = LightSurfaceHigh,
    surfaceContainerHighest = Color(0xFFD5DCE8),
    outline = LightOutline,
    outlineVariant = Color(0xFFE2E8F0),
    error = Color(0xFFDC2626),
    onError = Color.White
)

val FrameFlowShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun FrameFlowTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = FrameFlowTypography,
        shapes = FrameFlowShapes,
        content = content
    )
}
