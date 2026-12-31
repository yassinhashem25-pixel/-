package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val EzzDarkColorScheme = darkColorScheme(
    primary = MoltenOrange,
    onPrimary = Color.White,
    primaryContainer = MoltenCrimson,
    onPrimaryContainer = Color.White,
    secondary = MoltenAmber,
    onSecondary = ForgedObsidian,
    secondaryContainer = SteelSurfaceHigh,
    onSecondaryContainer = TextOnDark,
    tertiary = MoltenGlow,
    onTertiary = ForgedObsidian,
    background = ForgedCharcoal,
    onBackground = TextOnDark,
    surface = ForgedObsidian,
    onSurface = TextOnDark,
    surfaceVariant = BrushedSteel,
    onSurfaceVariant = TextMutedOnDark,
    outline = SteelOutline,
    outlineVariant = BrushedSteel,
    error = Color(0xFFFF6B57),
    onError = ForgedObsidian,
)

private val EzzLightColorScheme = lightColorScheme(
    primary = MoltenOrange,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE0D1),
    onPrimaryContainer = Color(0xFF4A1600),
    secondary = MoltenAmber,
    onSecondary = ForgedObsidian,
    secondaryContainer = Color(0xFFFFF0C2),
    onSecondaryContainer = Color(0xFF3E2900),
    tertiary = MoltenCrimson,
    onTertiary = Color.White,
    background = LightSteelBg,
    onBackground = TextOnLight,
    surface = LightSteelSurface,
    onSurface = TextOnLight,
    surfaceVariant = LightSteelSurfaceVariant,
    onSurfaceVariant = TextMutedOnLight,
    outline = Color(0xFFCBD2DC),
    outlineVariant = Color(0xFFE1E6ED),
)

@Composable
fun EzzSteelTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) EzzDarkColorScheme else EzzLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = EzzSteelTypography,
        content = content,
    )
}
