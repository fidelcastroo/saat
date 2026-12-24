package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val SaatDarkColorScheme = darkColorScheme(
    primary = SaatGold,
    onPrimary = SaatOnGold,
    primaryContainer = SaatSurface,
    onPrimaryContainer = SaatGold,
    secondary = SaatMuted,
    onSecondary = SaatBackground,
    secondaryContainer = SaatSurface,
    onSecondaryContainer = SaatCream,
    tertiary = SaatGold,
    onTertiary = SaatOnGold,
    background = SaatBackground,
    onBackground = SaatCream,
    surface = SaatSurface,
    onSurface = SaatCream,
    surfaceVariant = SaatSurface,
    onSurfaceVariant = SaatMuted,
    outline = SaatBorder,
    outlineVariant = SaatBorder,
    error = SaatDanger,
    onError = SaatOnGold,
)

@Composable
fun SaatTheme(content: @Composable () -> Unit) {
    // Locked to exact sampled dark palette (dynamic colors disabled for visual fidelity).
    MaterialTheme(
        colorScheme = SaatDarkColorScheme,
        typography = SaatTypography,
        content = content,
    )
}
