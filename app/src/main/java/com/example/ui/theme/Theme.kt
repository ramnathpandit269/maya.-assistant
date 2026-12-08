package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val MayaDarkColorScheme = darkColorScheme(
    primary = CyberCyan,
    onPrimary = CyberVoid,
    primaryContainer = CyberSurfaceElevated,
    onPrimaryContainer = CyberTextPrimary,
    secondary = CyberTurquoise,
    onSecondary = CyberVoid,
    secondaryContainer = CyberSurface,
    onSecondaryContainer = CyberTextPrimary,
    tertiary = CyberBlue,
    onTertiary = CyberTextPrimary,
    background = CyberVoid,
    onBackground = CyberTextPrimary,
    surface = CyberDeep,
    onSurface = CyberTextPrimary,
    surfaceVariant = CyberSurface,
    onSurfaceVariant = CyberTextSecondary,
    outline = CyberBorder,
    error = CyberDanger,
    onError = CyberTextPrimary
)

@Composable
fun MayaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MayaDarkColorScheme,
        typography = MayaTypography,
        content = content
    )
}
