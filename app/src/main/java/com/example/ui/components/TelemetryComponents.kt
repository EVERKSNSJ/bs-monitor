package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SignalWifiStatusbarConnectedNoInternet4
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.CheckLogEntity
import com.example.data.model.ProbeResult
import com.example.data.model.WhitelistStatus
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalTelemetryColors
import com.example.ui.theme.TelemetryColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun statusAccentColor(status: WhitelistStatus, colors: TelemetryColors = LocalTelemetryColors.current): Color {
    return when (status) {
        WhitelistStatus.NO_WHITELIST -> colors.signalClear
        WhitelistStatus.WHITELIST_ACTIVE -> colors.signalBlocked
        WhitelistStatus.INTERNET_DOWN -> colors.signalOffline
        WhitelistStatus.WIFI_STANDBY -> colors.signalStandby
        WhitelistStatus.CHECKING -> colors.signalStandby
        WhitelistStatus.NO_NETWORK, WhitelistStatus.IDLE -> colors.signalMuted
    }
}

@Composable
fun statusContainerColor(status: WhitelistStatus, colors: TelemetryColors = LocalTelemetryColors.current): Color {
    return when (status) {
        WhitelistStatus.NO_WHITELIST -> colors.signalClearContainer
        WhitelistStatus.WHITELIST_ACTIVE -> colors.signalBlockedContainer
        WhitelistStatus.INTERNET_DOWN -> colors.signalOfflineContainer
        WhitelistStatus.WIFI_STANDBY -> colors.signalStandbyContainer
        WhitelistStatus.CHECKING -> colors.signalStandbyContainer
        WhitelistStatus.NO_NETWORK, WhitelistStatus.IDLE -> colors.signalMutedContainer
    }
}

fun statusIcon(status: WhitelistStatus): ImageVector {
    return when (status) {
        WhitelistStatus.NO_WHITELIST -> Icons.Rounded.CheckCircle
        WhitelistStatus.WHITELIST_ACTIVE -> Icons.Rounded.Shield
        WhitelistStatus.INTERNET_DOWN -> Icons.Rounded.CloudOff
        WhitelistStatus.WIFI_STANDBY -> Icons.Rounded.Wifi
        WhitelistStatus.NO_NETWORK -> Icons.Rounded.SignalWifiStatusbarConnectedNoInternet4
        WhitelistStatus.CHECKING -> Icons.Rounded.Sensors
        WhitelistStatus.IDLE -> Icons.Rounded.PauseCircle
    }
}

@Composable
fun statusTitle(status: WhitelistStatus): String {
    return when (status) {
        WhitelistStatus.NO_WHITELIST -> stringResource(R.string.status_no_whitelist)
        WhitelistStatus.WHITELIST_ACTIVE -> stringResource(R.string.status_whitelist_active)
        WhitelistStatus.INTERNET_DOWN -> stringResource(R.string.status_internet_down)
        WhitelistStatus.WIFI_STANDBY -> stringResource(R.string.status_wifi_standby)
        WhitelistStatus.NO_NETWORK -> stringResource(R.string.status_no_network)
        WhitelistStatus.CHECKING -> stringResource(R.string.status_checking)
        WhitelistStatus.IDLE -> stringResource(R.string.status_idle)
    }
}

@Composable
fun statusDescription(status: WhitelistStatus): String {
    return when (status) {
        WhitelistStatus.NO_WHITELIST -> stringResource(R.string.desc_no_whitelist)
        WhitelistStatus.WHITELIST_ACTIVE -> stringResource(R.string.desc_whitelist_active)
        WhitelistStatus.INTERNET_DOWN -> stringResource(R.string.desc_internet_down)
        WhitelistStatus.WIFI_STANDBY -> stringResource(R.string.desc_wifi_standby)
        WhitelistStatus.NO_NETWORK -> stringResource(R.string.desc_no_network)
        WhitelistStatus.CHECKING -> stringResource(R.string.desc_checking)
        WhitelistStatus.IDLE -> stringResource(R.string.desc_idle)
    }
}

@Composable
fun SignalRadarIndicator(
    status: WhitelistStatus,
    isActive: Boolean,
    isCheckingNow: Boolean,
    modifier: Modifier = Modifier,
) {
    val accent = statusAccentColor(status)
    val container = statusContainerColor(status)

    val transition = rememberInfiniteTransition(label = "radar")
    val pulseProgress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isCheckingNow) 1100 else 2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulse",
    )
    val sweepAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isCheckingNow) 1400 else 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "sweep",
    )

    Box(
        modifier = modifier.size(132.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxRadius = size.minDimension / 2f

            // Subtle radial atmosphere
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.22f), Color.Transparent),
                    center = center,
                    radius = maxRadius,
                ),
                radius = maxRadius,
                center = center,
            )

            // Concentric technical reticle rings
            drawCircle(
                color = accent.copy(alpha = 0.18f),
                radius = maxRadius * 0.94f,
                center = center,
                style = Stroke(width = 1.dp.toPx()),
            )
            drawCircle(
                color = accent.copy(alpha = 0.25f),
                radius = maxRadius * 0.72f,
                center = center,
                style = Stroke(width = 1.2.dp.toPx()),
            )

            if (isActive || isCheckingNow) {
                // Expanding pulse ring
                val pulseRadius = maxRadius * (0.48f + 0.48f * pulseProgress)
                drawCircle(
                    color = accent.copy(alpha = (1f - pulseProgress) * 0.55f),
                    radius = pulseRadius,
                    center = center,
                    style = Stroke(width = 2.dp.toPx()),
                )

                // Radar sweep arc
                val arcRadius = maxRadius * 0.84f
                drawArc(
                    color = accent.copy(alpha = if (isCheckingNow) 0.95f else 0.55f),
                    startAngle = sweepAngle,
                    sweepAngle = if (isCheckingNow) 95f else 52f,
                    useCenter = false,
                    topLeft = Offset(center.x - arcRadius, center.y - arcRadius),
                    size = Size(arcRadius * 2f, arcRadius * 2f),
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                )
            }
        }

        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(container),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = statusIcon(if (isCheckingNow) WhitelistStatus.CHECKING else status),
                contentDescription = statusTitle(status),
                tint = accent,
                modifier = Modifier.size(34.dp),
            )
        }
    }
}

@Composable
fun SilentNotificationPreviewCard(
    lastResult: ProbeResult?,
    isServiceRunning: Boolean,
    modifier: Modifier = Modifier,
) {
    val telemetry = LocalTelemetryColors.current
    val previewStatus = lastResult?.status ?: if (isServiceRunning) WhitelistStatus.CHECKING else WhitelistStatus.IDLE
    val accent = statusAccentColor(previewStatus, telemetry)

    val title = when (previewStatus) {
        WhitelistStatus.WHITELIST_ACTIVE -> stringResource(R.string.status_whitelist_active)
        WhitelistStatus.NO_WHITELIST -> stringResource(R.string.status_no_whitelist)
        WhitelistStatus.INTERNET_DOWN -> stringResource(R.string.status_internet_down)
        WhitelistStatus.WIFI_STANDBY -> stringResource(R.string.status_wifi_standby)
        WhitelistStatus.NO_NETWORK -> stringResource(R.string.status_no_network)
        else -> stringResource(R.string.status_whitelist_active) + " / " + stringResource(R.string.status_no_whitelist)
    }

    val subtitle = if (lastResult != null) {
        val timeText = formatTimeShort(lastResult.timestampMs)
        "${lastResult.detail} · $timeText"
    } else {
        stringResource(R.string.notif_channel_desc)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, telemetry.cardBorder),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.label_silent_preview_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Text(
                        text = stringResource(R.string.label_silent_preview_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Simulated notification shade preview row
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(statusContainerColor(previewStatus, telemetry)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = statusIcon(previewStatus),
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (lastResult != null) formatTimeShort(lastResult.timestampMs) else "—",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = if (lastResult != null) JetBrainsMonoFontFamily else MaterialTheme.typography.bodySmall.fontFamily,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun RecentTimelineCard(
    logs: List<CheckLogEntity>,
    modifier: Modifier = Modifier,
) {
    val telemetry = LocalTelemetryColors.current
    val recentSlice = logs.take(40).reversed()

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, telemetry.cardBorder),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.label_recent_timeline),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (recentSlice.isNotEmpty()) {
                    Text(
                        text = "${recentSlice.size} замер.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (recentSlice.isEmpty()) {
                Text(
                    text = stringResource(R.string.label_no_timeline_yet),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(34.dp),
                ) {
                    val slotCount = 40
                    val gapPx = 3.dp.toPx()
                    val barWidth = ((size.width - gapPx * (slotCount - 1)) / slotCount).coerceAtLeast(2f)
                    val offsetSlots = slotCount - recentSlice.size

                    for (i in 0 until slotCount) {
                        val x = i * (barWidth + gapPx)
                        val logIndex = i - offsetSlots
                        val color = if (logIndex < 0) {
                            telemetry.cardBorder.copy(alpha = 0.4f)
                        } else {
                            when (recentSlice[logIndex].parsedStatus()) {
                                WhitelistStatus.NO_WHITELIST -> telemetry.signalClear
                                WhitelistStatus.WHITELIST_ACTIVE -> telemetry.signalBlocked
                                WhitelistStatus.INTERNET_DOWN -> telemetry.signalOffline
                                WhitelistStatus.WIFI_STANDBY -> telemetry.signalStandby
                                else -> telemetry.signalMuted
                            }
                        }
                        val barHeight = if (logIndex < 0) size.height * 0.45f else size.height
                        val topY = (size.height - barHeight) / 2f
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(x, topY),
                            size = Size(barWidth, barHeight),
                            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = formatTimeShort(recentSlice.first().timestampMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LegendDot(color = telemetry.signalClear, label = stringResource(R.string.status_no_whitelist))
                        LegendDot(color = telemetry.signalBlocked, label = stringResource(R.string.status_whitelist_active))
                        LegendDot(color = telemetry.signalOffline, label = stringResource(R.string.filter_offline))
                    }
                    Text(
                        text = formatTimeShort(recentSlice.last().timestampMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

fun formatTimeShort(timestampMs: Long): String {
    val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
    return fmt.format(Date(timestampMs))
}

fun formatTimeFull(timestampMs: Long): String {
    val fmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    return fmt.format(Date(timestampMs))
}

fun formatDateShort(timestampMs: Long): String {
    val fmt = SimpleDateFormat("dd MMM", Locale("ru"))
    return fmt.format(Date(timestampMs))
}
