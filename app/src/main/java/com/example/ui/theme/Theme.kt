package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = EmeraldAccentDark,
    onPrimary = EmeraldOnDark,
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = Color(0xFF7CFAC4),
    secondary = CyanSecondaryDark,
    onSecondary = Color(0xFF002536),
    secondaryContainer = Color(0xFF0B2E42),
    onSecondaryContainer = Color(0xFFB8EAFF),
    tertiary = Color(0xFFFBBF24),
    onTertiary = Color(0xFF2E1E00),
    background = ObsidianBackground,
    onBackground = InkLight,
    surface = SlateSurface,
    onSurface = InkLight,
    surfaceVariant = SlateSurfaceVariant,
    onSurfaceVariant = InkLightMuted,
    surfaceContainerLowest = ObsidianBackground,
    surfaceContainerLow = SlateSurface,
    surfaceContainer = SlateSurfaceVariant,
    surfaceContainerHigh = SlateSurfaceElevated,
    outline = SlateOutline,
    outlineVariant = SlateOutlineSubtle,
    error = Color(0xFFFF5C3A),
    onError = Color(0xFF2B0700),
    errorContainer = Color(0xFF38140E),
    onErrorContainer = Color(0xFFFFB5A6),
)

private val LightColorScheme = lightColorScheme(
    primary = EmeraldAccentLight,
    onPrimary = EmeraldOnLight,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = Color(0xFF003820),
    secondary = CyanSecondaryLight,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCEFF9),
    onSecondaryContainer = Color(0xFF00344F),
    tertiary = Color(0xFFB45309),
    onTertiary = Color.White,
    background = AlabasterBackground,
    onBackground = InkDark,
    surface = CrispSurface,
    onSurface = InkDark,
    surfaceVariant = CoolSurfaceVariant,
    onSurfaceVariant = InkDarkMuted,
    surfaceContainerLowest = CrispSurface,
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = CoolSurfaceVariant,
    surfaceContainerHigh = Color(0xFFDBE5F0),
    outline = CoolOutline,
    outlineVariant = Color(0xFFE2E8F0),
    error = Color(0xFFD1381B),
    onError = Color.White,
    errorContainer = Color(0xFFFCE1DB),
    onErrorContainer = Color(0xFF410E05),
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun BsMonitorTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val telemetryColors = if (darkTheme) DarkTelemetryColors else LightTelemetryColors

    CompositionLocalProvider(LocalTelemetryColors provides telemetryColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
