package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Dark telemetry palette
val ObsidianBackground = Color(0xFF0A0E14)
val SlateSurface = Color(0xFF111822)
val SlateSurfaceVariant = Color(0xFF192330)
val SlateSurfaceElevated = Color(0xFF212E3F)
val SlateOutline = Color(0xFF2B3A4E)
val SlateOutlineSubtle = Color(0xFF1E2938)
val InkLight = Color(0xFFF1F5F9)
val InkLightMuted = Color(0xFF94A3B8)

// Light technical palette
val AlabasterBackground = Color(0xFFF3F6FA)
val CrispSurface = Color(0xFFFFFFFF)
val CoolSurfaceVariant = Color(0xFFE7EEF6)
val CoolOutline = Color(0xFFCBD5E1)
val InkDark = Color(0xFF0F172A)
val InkDarkMuted = Color(0xFF475569)

// Primary accents
val EmeraldAccentDark = Color(0xFF00D084)
val EmeraldOnDark = Color(0xFF002114)
val EmeraldContainerDark = Color(0xFF073122)

val EmeraldAccentLight = Color(0xFF008753)
val EmeraldOnLight = Color(0xFFFFFFFF)
val EmeraldContainerLight = Color(0xFFD4F5E5)

val CyanSecondaryDark = Color(0xFF38BDF8)
val CyanSecondaryLight = Color(0xFF0284C7)

@Immutable
data class TelemetryColors(
    val signalClear: Color,
    val signalClearContainer: Color,
    val signalBlocked: Color,
    val signalBlockedContainer: Color,
    val signalOffline: Color,
    val signalOfflineContainer: Color,
    val signalStandby: Color,
    val signalStandbyContainer: Color,
    val signalMuted: Color,
    val signalMutedContainer: Color,
    val vpnWarn: Color,
    val vpnWarnContainer: Color,
    val cardBorder: Color,
)

val DarkTelemetryColors = TelemetryColors(
    signalClear = Color(0xFF00D084),
    signalClearContainer = Color(0xFF072E21),
    signalBlocked = Color(0xFFFF8C2A),
    signalBlockedContainer = Color(0xFF362009),
    signalOffline = Color(0xFFF43F5E),
    signalOfflineContainer = Color(0xFF380F19),
    signalStandby = Color(0xFF38BDF8),
    signalStandbyContainer = Color(0xFF0B2738),
    signalMuted = Color(0xFF8E9EB3),
    signalMutedContainer = Color(0xFF1B2430),
    vpnWarn = Color(0xFFFBBF24),
    vpnWarnContainer = Color(0xFF332509),
    cardBorder = Color(0xFF243244),
)

val LightTelemetryColors = TelemetryColors(
    signalClear = Color(0xFF008753),
    signalClearContainer = Color(0xFFD7F5E8),
    signalBlocked = Color(0xFFD45B00),
    signalBlockedContainer = Color(0xFFFEE8D6),
    signalOffline = Color(0xFFBE123C),
    signalOfflineContainer = Color(0xFFFCE0E6),
    signalStandby = Color(0xFF0284C7),
    signalStandbyContainer = Color(0xFFDCEFF9),
    signalMuted = Color(0xFF64748B),
    signalMutedContainer = Color(0xFFE6ECF2),
    vpnWarn = Color(0xFFB45309),
    vpnWarnContainer = Color(0xFFFEF3C7),
    cardBorder = Color(0xFFD5DFEA),
)

val LocalTelemetryColors = staticCompositionLocalOf { DarkTelemetryColors }
