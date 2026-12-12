package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val SyqrDarkColorScheme = darkColorScheme(
    primary = NeonCyan,
    onPrimary = SyqrBlack,
    primaryContainer = Color(0xFF063240),
    onPrimaryContainer = NeonCyan,
    secondary = ElectricViolet,
    onSecondary = SyqrWhite,
    secondaryContainer = Color(0xFF271B4D),
    onSecondaryContainer = ElectricVioletBright,
    tertiary = StarmoonGold,
    onTertiary = SyqrBlack,
    tertiaryContainer = Color(0xFF3A2D0A),
    onTertiaryContainer = StarmoonGold,
    background = SyqrBlack,
    onBackground = SyqrWhite,
    surface = SyqrSurface,
    onSurface = SyqrWhite,
    surfaceVariant = SyqrSurfaceVariant,
    onSurfaceVariant = SyqrMuted,
    outline = SyqrBorder,
    outlineVariant = Color(0xFF1A2447),
    error = SyqrDanger,
    onError = SyqrWhite
)

val SyqrShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SyqrTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = SyqrDarkColorScheme,
        typography = SyqrTypography,
        shapes = SyqrShapes,
        content = content
    )
}
