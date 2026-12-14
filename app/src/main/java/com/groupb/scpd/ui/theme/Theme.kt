package com.groupb.scpd.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

// Light only, so every phone shows the same Nottingham look
private val ColorScheme = lightColorScheme(
    primary = Navy,
    onPrimary = White,
    primaryContainer = NavyTint,
    onPrimaryContainer = Navy,
    secondary = NavyMuted,
    onSecondary = White,
    secondaryContainer = NavyTint,
    onSecondaryContainer = Navy,
    tertiary = NavyLight,
    background = Slate50,
    onBackground = Slate900,
    surface = White,
    onSurface = Slate900,
    surfaceVariant = Slate100,
    onSurfaceVariant = Slate500,
    surfaceContainerLowest = White,
    surfaceContainerLow = White,
    surfaceContainer = White,
    surfaceContainerHigh = White,
    surfaceContainerHighest = Slate100,
    outline = Slate300,
    outlineVariant = Slate200,
    error = Danger,
    onError = White,
    errorContainer = DangerContainer,
    onErrorContainer = Danger,
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),   // text fields
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(16.dp),       // cards
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(24.dp),   // dialogs
)

@Composable
fun SCPDTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ColorScheme,
        typography = Typography,
        shapes = AppShapes,
        content = content,
    )
}
