package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.model.AppTheme

private val NavyColorScheme = darkColorScheme(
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
    background = NavyBackground,
    onBackground = InkLight,
    surface = NavySurface,
    onSurface = InkLight,
    surfaceVariant = NavySurfaceVariant,
    onSurfaceVariant = InkLightMuted,
    surfaceContainerLowest = NavyBackground,
    surfaceContainerLow = NavySurface,
    surfaceContainer = NavySurfaceVariant,
    surfaceContainerHigh = NavySurfaceElevated,
    outline = NavyOutline,
    outlineVariant = NavyOutlineSubtle,
    error = Color(0xFFFF5C3A),
    onError = Color(0xFF2B0700),
    errorContainer = Color(0xFF38140E),
    onErrorContainer = Color(0xFFFFB5A6),
)

private val CharcoalDarkColorScheme = darkColorScheme(
    primary = EmeraldAccentDark,
    onPrimary = EmeraldOnDark,
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = Color(0xFF7CFAC4),
    secondary = CyanSecondaryDark,
    onSecondary = Color(0xFF002536),
    secondaryContainer = Color(0xFF142936),
    onSecondaryContainer = Color(0xFFB8EAFF),
    tertiary = Color(0xFFFBBF24),
    onTertiary = Color(0xFF2E1E00),
    background = CharcoalBackground,
    onBackground = InkLight,
    surface = CharcoalSurface,
    onSurface = InkLight,
    surfaceVariant = CharcoalSurfaceVariant,
    onSurfaceVariant = InkNeutralMuted,
    surfaceContainerLowest = CharcoalBackground,
    surfaceContainerLow = CharcoalSurface,
    surfaceContainer = CharcoalSurfaceVariant,
    surfaceContainerHigh = CharcoalSurfaceElevated,
    outline = CharcoalOutline,
    outlineVariant = CharcoalOutlineSubtle,
    error = Color(0xFFFF5C3A),
    onError = Color(0xFF2B0700),
    errorContainer = Color(0xFF3A1510),
    onErrorContainer = Color(0xFFFFB5A6),
)

private val AmoledColorScheme = darkColorScheme(
    primary = Color(0xFF00E08E),
    onPrimary = EmeraldOnDark,
    primaryContainer = Color(0xFF052419),
    onPrimaryContainer = Color(0xFF8CFFD0),
    secondary = CyanSecondaryDark,
    onSecondary = Color(0xFF002536),
    secondaryContainer = Color(0xFF071E2C),
    onSecondaryContainer = Color(0xFFB8EAFF),
    tertiary = Color(0xFFFBBF24),
    onTertiary = Color(0xFF2E1E00),
    background = AmoledBackground,
    onBackground = Color(0xFFF8FAFC),
    surface = AmoledSurface,
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = AmoledSurfaceVariant,
    onSurfaceVariant = InkNeutralMuted,
    surfaceContainerLowest = AmoledBackground,
    surfaceContainerLow = AmoledSurface,
    surfaceContainer = AmoledSurfaceVariant,
    surfaceContainerHigh = AmoledSurfaceElevated,
    outline = AmoledOutline,
    outlineVariant = AmoledOutlineSubtle,
    error = Color(0xFFFF4D6D),
    onError = Color(0xFF2B000A),
    errorContainer = Color(0xFF2B0A13),
    onErrorContainer = Color(0xFFFFB3C1),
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
    appTheme: AppTheme = AppTheme.NAVY,
    content: @Composable () -> Unit,
) {
    val colorScheme = when (appTheme) {
        AppTheme.NAVY -> NavyColorScheme
        AppTheme.DARK -> CharcoalDarkColorScheme
        AppTheme.AMOLED -> AmoledColorScheme
        AppTheme.LIGHT -> LightColorScheme
    }
    val telemetryColors = when (appTheme) {
        AppTheme.NAVY -> NavyTelemetryColors
        AppTheme.DARK -> CharcoalTelemetryColors
        AppTheme.AMOLED -> AmoledTelemetryColors
        AppTheme.LIGHT -> LightTelemetryColors
    }

    CompositionLocalProvider(LocalTelemetryColors provides telemetryColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
