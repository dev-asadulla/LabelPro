package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LabelProLightColors = lightColorScheme(
    primary = Sky500,
    onPrimary = PureWhite,
    primaryContainer = Sky100,
    onPrimaryContainer = Sky700,
    secondary = Sky400,
    onSecondary = PureWhite,
    secondaryContainer = Sky50,
    onSecondaryContainer = Sky700,
    tertiary = Emerald600,
    onTertiary = PureWhite,
    tertiaryContainer = Emerald100,
    onTertiaryContainer = Slate900,
    background = LightCanvas,
    onBackground = Slate900,
    surface = PureWhite,
    onSurface = Slate900,
    surfaceVariant = Sky50,
    onSurfaceVariant = Slate600,
    surfaceContainerLowest = PureWhite,
    surfaceContainerLow = LightSurfaceLow,
    surfaceContainer = Sky50,
    surfaceContainerHigh = LightSurfaceHigh,
    surfaceContainerHighest = Sky100,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = Crimson600,
    onError = PureWhite,
    errorContainer = Crimson100,
    onErrorContainer = Crimson600
)

private val LabelProDarkColors = darkColorScheme(
    primary = Sky400,
    onPrimary = Color(0xFF0A1924),
    primaryContainer = Color(0xFF1D3A4E),
    onPrimaryContainer = Sky200,
    secondary = Sky300,
    onSecondary = Color(0xFF0A1924),
    secondaryContainer = DarkSurfaceElevated,
    onSecondaryContainer = PureWhite,
    tertiary = Emerald400,
    onTertiary = Color(0xFF062116),
    tertiaryContainer = Color(0xFF163329),
    onTertiaryContainer = Emerald400,
    background = DarkCanvas,
    onBackground = Color(0xFFF3F6F9),
    surface = DarkSurface,
    onSurface = Color(0xFFF3F6F9),
    surfaceVariant = DarkSurfaceElevated,
    onSurfaceVariant = Slate300,
    surfaceContainerLowest = Color(0xFF0C1014),
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceElevated,
    surfaceContainerHigh = DarkSurfaceHigh,
    surfaceContainerHighest = Color(0xFF33404F),
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = Crimson400,
    onError = Color(0xFF2B0E0E),
    errorContainer = Color(0xFF3D1D1E),
    onErrorContainer = Crimson400
)

val LabelProShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun LabelProTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    language: String = "en",
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) LabelProDarkColors else LabelProLightColors
    MaterialTheme(
        colorScheme = colorScheme,
        typography = buildTypography(language),
        shapes = LabelProShapes,
        content = content
    )
}
