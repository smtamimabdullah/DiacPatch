package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val DiacPatchLightColorScheme = lightColorScheme(
    primary = MedicalBluePrimary,
    onPrimary = MedicalBlueOnPrimary,
    primaryContainer = MedicalBlueContainer,
    onPrimaryContainer = MedicalBlueOnContainer,
    secondary = MedicalTealSecondary,
    onSecondary = MedicalTealOnSecondary,
    secondaryContainer = MedicalTealContainer,
    onSecondaryContainer = MedicalTealOnContainer,
    tertiary = MedicalGreenTertiary,
    onTertiary = MedicalGreenOnTertiary,
    tertiaryContainer = MedicalGreenContainer,
    onTertiaryContainer = MedicalGreenOnContainer,
    background = MedicalBackground,
    onBackground = MedicalTextPrimary,
    surface = MedicalSurface,
    onSurface = MedicalTextPrimary,
    surfaceVariant = MedicalSurfaceVariant,
    onSurfaceVariant = MedicalTextSecondary,
    outline = MedicalOutline,
    outlineVariant = MedicalOutlineVariant
)

@Composable
fun DiacPatchTheme(
    content: @Composable () -> Unit
) {
    // Strictly Light-Mode Only healthcare interface as required
    MaterialTheme(
        colorScheme = DiacPatchLightColorScheme,
        typography = Typography,
        content = content
    )
}

@Composable
fun OptiPulseTheme(content: @Composable () -> Unit) = DiacPatchTheme(content)
