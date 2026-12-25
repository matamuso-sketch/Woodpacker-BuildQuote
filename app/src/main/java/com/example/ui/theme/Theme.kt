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

private val LightColorScheme = lightColorScheme(
    primary = ForestGreen,
    onPrimary = WarmCream,
    primaryContainer = ForestGreenSoft,
    onPrimaryContainer = ForestGreenDeep,
    secondary = WoodBrown,
    onSecondary = PaperWhite,
    secondaryContainer = WoodCreamSand,
    onSecondaryContainer = WoodBrownDark,
    tertiary = LeafGreen,
    onTertiary = PaperWhite,
    tertiaryContainer = SavannahGreenBg,
    onTertiaryContainer = SavannahGreenText,
    background = WarmCream,
    onBackground = DeepBark,
    surface = PaperWhite,
    onSurface = DeepBark,
    surfaceVariant = CreamSurface,
    onSurfaceVariant = MutedBark,
    surfaceContainerLowest = PaperWhite,
    surfaceContainerLow = CreamSurfaceSubtle,
    surfaceContainer = CreamSurface,
    surfaceContainerHigh = CreamOutlineSoft,
    surfaceContainerHighest = CreamOutline,
    outline = CreamOutline,
    outlineVariant = CreamOutlineSoft,
    error = WoodpeckerRed,
    onError = PaperWhite,
    errorContainer = WoodpeckerRedBg,
    onErrorContainer = WoodpeckerRed
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF7FD19F),
    onPrimary = ForestGreenDeep,
    primaryContainer = DarkSurfaceVariant,
    onPrimaryContainer = DarkOnSurface,
    secondary = DarkWood,
    onSecondary = Color(0xFF2B1304),
    secondaryContainer = DarkWoodContainer,
    onSecondaryContainer = WoodCreamSand,
    tertiary = Color(0xFF4ADE80),
    onTertiary = Color(0xFF052E16),
    tertiaryContainer = Color(0xFF14532D),
    onTertiaryContainer = SavannahGreenBg,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceMuted,
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = Color(0xFF0D2218),
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = DarkSurfaceVariant,
    surfaceContainerHighest = Color(0xFF244736),
    outline = DarkOutline,
    outlineVariant = DarkSurfaceVariant,
    error = Color(0xFFFCA5A5),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = WoodpeckerRedBg
)

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun QuotationManagerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
