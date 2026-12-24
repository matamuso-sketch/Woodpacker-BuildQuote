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
    primary = SlateTimber,
    onPrimary = PaperWhite,
    primaryContainer = SlateMist,
    onPrimaryContainer = SlateTimberDeep,
    secondary = Terracotta,
    onSecondary = PaperWhite,
    secondaryContainer = AmberSand,
    onSecondaryContainer = AmberDark,
    tertiary = SavannahGreen,
    onTertiary = PaperWhite,
    tertiaryContainer = SavannahGreenBg,
    onTertiaryContainer = SavannahGreenText,
    background = WarmAlabaster,
    onBackground = SlateTimberDeep,
    surface = PaperWhite,
    onSurface = SlateTimberDeep,
    surfaceVariant = WarmStone,
    onSurfaceVariant = SlateTextMuted,
    surfaceContainerLowest = PaperWhite,
    surfaceContainerLow = WarmStoneSubtle,
    surfaceContainer = WarmStone,
    surfaceContainerHigh = SandlineSoft,
    surfaceContainerHighest = Sandline,
    outline = Sandline,
    outlineVariant = SandlineSoft,
    error = BrickRed,
    onError = PaperWhite,
    errorContainer = BrickRedBg,
    onErrorContainer = BrickRed
)

private val DarkColorScheme = darkColorScheme(
    primary = PaperWhite,
    onPrimary = SlateTimberDeep,
    primaryContainer = DarkSurfaceVariant,
    onPrimaryContainer = DarkOnSurface,
    secondary = DarkTerracotta,
    onSecondary = SlateTimberDeep,
    secondaryContainer = DarkTerracottaContainer,
    onSecondaryContainer = AmberSand,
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
    surfaceContainerLow = Color(0xFF152033),
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = DarkSurfaceVariant,
    surfaceContainerHighest = Color(0xFF334155),
    outline = DarkOutline,
    outlineVariant = DarkSurfaceVariant,
    error = Color(0xFFFCA5A5),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = BrickRedBg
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
