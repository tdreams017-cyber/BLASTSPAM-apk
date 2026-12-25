package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val BlastDarkColorScheme = darkColorScheme(
    primary = BlastNeonPurple,
    onPrimary = BlastWhite,
    primaryContainer = BlastDeepPurple,
    onPrimaryContainer = BlastElectricPurple,
    secondary = BlastElectricPurple,
    onSecondary = BlastCharcoal,
    secondaryContainer = BlastElevatedGrey,
    onSecondaryContainer = BlastWhite,
    tertiary = BlastLiveGreen,
    background = BlastCharcoal,
    onBackground = BlastWhite,
    surface = BlastObsidian,
    onSurface = BlastWhite,
    surfaceVariant = BlastDarkGrey,
    onSurfaceVariant = BlastMutedGrey,
    outline = BlastDivider,
    error = BlastRed,
    onError = BlastWhite,
)

@Composable
fun BlastSpamTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = BlastDarkColorScheme,
        typography = Typography,
        content = content,
    )
}
