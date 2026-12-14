package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val SonoraDarkColorScheme = darkColorScheme(
    primary = CoralPrimary,
    onPrimary = CoralOnPrimary,
    primaryContainer = CoralContainer,
    onPrimaryContainer = CoralOnContainer,
    secondary = AmberSecondary,
    onSecondary = AmberOnSecondary,
    secondaryContainer = AmberContainer,
    onSecondaryContainer = AmberOnContainer,
    tertiary = CyanTertiary,
    onTertiary = CyanOnTertiary,
    tertiaryContainer = CyanContainer,
    onTertiaryContainer = CyanOnContainer,
    background = ObsidianBg,
    onBackground = StudioOnBackground,
    surface = StudioSurface,
    onSurface = StudioOnSurface,
    surfaceVariant = StudioSurfaceHigh,
    onSurfaceVariant = StudioOnSurfaceVariant,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = StudioSurfaceLow,
    surfaceContainer = StudioSurface,
    surfaceContainerHigh = StudioSurfaceHigh,
    surfaceContainerHighest = StudioSurfaceHighest,
    outline = StudioOutline,
    outlineVariant = StudioOutlineVariant,
    error = StudioError
)

private val SonoraLightColorScheme = lightColorScheme(
    primary = LightCoralPrimary,
    onPrimary = PaperSurface,
    primaryContainer = LightCoralContainer,
    onPrimaryContainer = LightCoralOnContainer,
    secondary = LightAmberSecondary,
    onSecondary = PaperSurface,
    secondaryContainer = LightAmberContainer,
    onSecondaryContainer = LightAmberOnContainer,
    tertiary = LightCyanTertiary,
    onTertiary = PaperSurface,
    tertiaryContainer = LightCyanContainer,
    onTertiaryContainer = LightCyanOnContainer,
    background = PaperBg,
    onBackground = PaperOnBackground,
    surface = PaperSurface,
    onSurface = PaperOnBackground,
    surfaceVariant = PaperSurfaceHigh,
    onSurfaceVariant = PaperOnSurfaceVariant,
    surfaceContainerLowest = PaperSurface,
    surfaceContainerLow = PaperSurfaceLow,
    surfaceContainer = PaperSurfaceLow,
    surfaceContainerHigh = PaperSurfaceHigh,
    surfaceContainerHighest = PaperSurfaceHighest,
    outline = PaperOutline,
    outlineVariant = PaperSurfaceHigh
)

val SonoraShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(34.dp)
)

@Composable
fun SonoraTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) SonoraDarkColorScheme else SonoraLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = SonoraTypography,
        shapes = SonoraShapes,
        content = content
    )
}
