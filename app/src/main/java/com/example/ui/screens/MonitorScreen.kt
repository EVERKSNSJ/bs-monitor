package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.SignalWifiOff
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.CheckLogEntity
import com.example.data.model.ClashMiSettings
import com.example.data.model.ClashMode
import com.example.data.model.ClashRuntimeState
import com.example.data.model.MonitorLiveState
import com.example.data.model.MonitorSettings
import com.example.data.model.NetworkTransport
import com.example.data.model.WhitelistStatus
import com.example.ui.components.ClashMiMonitorCard
import com.example.ui.components.RecentTimelineCard
import com.example.ui.components.SignalRadarIndicator
import com.example.ui.components.SilentNotificationPreviewCard
import com.example.ui.components.formatTimeFull
import com.example.ui.components.statusAccentColor
import com.example.ui.components.statusDescription
import com.example.ui.components.statusTitle
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalTelemetryColors
import kotlinx.coroutines.delay

@Composable
fun MonitorScreen(
    liveState: MonitorLiveState,
    settings: MonitorSettings,
    clashSettings: ClashMiSettings,
    clashRuntimeState: ClashRuntimeState,
    recentLogs: List<CheckLogEntity>,
    needsNotificationPermission: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onToggleMonitoring: () -> Unit,
    onCheckNow: () -> Unit,
    onManualClashSwitch: (ClashMode) -> Unit,
    onStartClashVpnSlot: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val telemetry = LocalTelemetryColors.current
    val effectiveStatus = when {
        liveState.isCheckingNow && liveState.lastResult == null -> WhitelistStatus.CHECKING
        liveState.lastResult != null -> liveState.lastResult.status
        liveState.isServiceRunning -> WhitelistStatus.CHECKING
        else -> WhitelistStatus.IDLE
    }

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(liveState.isServiceRunning, liveState.nextCheckAtMs) {
        while (liveState.isServiceRunning && liveState.nextCheckAtMs != null) {
            nowMs = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val countdownText = remember(liveState.isServiceRunning, liveState.nextCheckAtMs, liveState.isCheckingNow, nowMs) {
        when {
            liveState.isCheckingNow -> "Сейчас"
            !liveState.isServiceRunning -> "Пауза"
            liveState.nextCheckAtMs == null -> "${settings.intervalSeconds} с"
            else -> {
                val remainingSec = ((liveState.nextCheckAtMs - nowMs) / 1000L).coerceAtLeast(0L)
                "${remainingSec} с"
            }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Notification Permission Alert on Android 13+
            item(key = "permission_banner") {
                AnimatedVisibility(
                    visible = needsNotificationPermission,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    AlertBannerCard(
                        icon = Icons.Rounded.NotificationsActive,
                        title = stringResource(R.string.label_permission_banner_title),
                        body = stringResource(R.string.label_permission_banner_body),
                        accentColor = telemetry.signalStandby,
                        containerColor = telemetry.signalStandbyContainer,
                        actionLabel = stringResource(R.string.action_grant_notification),
                        actionTag = "grant_notification_button",
                        onAction = onRequestNotificationPermission,
                    )
                }
            }

            // Live VPN Warning if app itself is still going through VPN
            item(key = "vpn_banner") {
                AnimatedVisibility(
                    visible = liveState.currentNetwork.isVpnActiveForApp,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    AlertBannerCard(
                        icon = Icons.Rounded.WarningAmber,
                        title = stringResource(R.string.label_vpn_banner_title),
                        body = stringResource(R.string.label_vpn_banner_body),
                        accentColor = telemetry.vpnWarn,
                        containerColor = telemetry.vpnWarnContainer,
                    )
                }
            }

            // Hero Radar Status Card
            item(key = "hero_status_card") {
                HeroStatusCard(
                    status = effectiveStatus,
                    liveState = liveState,
                    onToggleMonitoring = onToggleMonitoring,
                    onCheckNow = onCheckNow,
                )
            }

            // Parallel Dual-Probe Status Card (google.com + ya.ru)
            item(key = "dual_probe_card") {
                DualProbeTelemetryCard(
                    targetHost = settings.targetHost,
                    targetReachable = liveState.lastResult?.targetReachable,
                    targetDetail = liveState.lastResult?.targetDetail,
                    baselineHost = settings.baselineHost,
                    baselineReachable = liveState.lastResult?.baselineReachable,
                    baselineDetail = liveState.lastResult?.baselineDetail,
                    countdownText = countdownText,
                )
            }

            // Clash Mi Compact Status Card (visible only when Clash Mi auto-switch is enabled)
            if (clashSettings.enabled) {
                item(key = "clash_mi_monitor_card") {
                    ClashMiMonitorCard(
                        runtimeState = clashRuntimeState,
                        rulesCount = clashSettings.rules.size,
                        disableVpnOnWifi = clashSettings.disableVpnOnWifi,
                        wifiVpnDisableMode = clashSettings.wifiVpnDisableMode,
                        onManualSwitch = onManualClashSwitch,
                        onStartVpnSlot = onStartClashVpnSlot,
                    )
                }
            }

            // Silent Notification Live Preview
            item(key = "silent_notif_preview") {
                SilentNotificationPreviewCard(
                    lastResult = liveState.lastResult,
                    isServiceRunning = liveState.isServiceRunning,
                )
            }

            // Recent Timeline Strip
            item(key = "recent_timeline") {
                RecentTimelineCard(logs = recentLogs)
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun HeroStatusCard(
    status: WhitelistStatus,
    liveState: MonitorLiveState,
    onToggleMonitoring: () -> Unit,
    onCheckNow: () -> Unit,
) {
    val telemetry = LocalTelemetryColors.current
    val accent = statusAccentColor(status, telemetry)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(accent.copy(alpha = 0.14f), Color.Transparent),
                            center = Offset(size.width * 0.5f, size.height * 0.2f),
                            radius = size.maxDimension * 0.72f,
                        )
                    )
                }
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Transport & VPN Bypass Status Pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TransportPill(transport = liveState.currentNetwork.transport)
                VpnBypassPill(isVpnActiveForApp = liveState.currentNetwork.isVpnActiveForApp)
            }

            Spacer(modifier = Modifier.height(20.dp))

            SignalRadarIndicator(
                status = status,
                isActive = liveState.isServiceRunning,
                isCheckingNow = liveState.isCheckingNow,
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = statusTitle(status),
                style = MaterialTheme.typography.displaySmall,
                color = accent,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("hero_status_title"),
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = statusDescription(status),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp),
            )

            liveState.lastResult?.let { last ->
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
                ) {
                    Text(
                        text = "${last.detail} · ${stringResource(R.string.label_last_update)} ${formatTimeFull(last.timestampMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Primary Start/Stop + Check Now Buttons
            Button(
                onClick = onToggleMonitoring,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("toggle_monitoring_button"),
                shape = RoundedCornerShape(16.dp),
                colors = if (liveState.isServiceRunning) {
                    ButtonDefaults.buttonColors(
                        containerColor = telemetry.signalBlockedContainer,
                        contentColor = telemetry.signalBlocked,
                    )
                } else {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    )
                },
            ) {
                Icon(
                    imageVector = if (liveState.isServiceRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (liveState.isServiceRunning) {
                        stringResource(R.string.action_stop_monitoring)
                    } else {
                        stringResource(R.string.action_start_monitoring)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            FilledTonalButton(
                onClick = onCheckNow,
                enabled = !liveState.isCheckingNow,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("check_now_button"),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (liveState.isCheckingNow) {
                        stringResource(R.string.status_checking)
                    } else {
                        stringResource(R.string.action_check_now)
                    },
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun TransportPill(transport: NetworkTransport) {
    val telemetry = LocalTelemetryColors.current
    val (icon, label, color, bg) = when (transport) {
        NetworkTransport.CELLULAR -> Quad(
            Icons.Rounded.CellTower,
            stringResource(R.string.label_network_mobile),
            telemetry.signalClear,
            telemetry.signalClearContainer,
        )
        NetworkTransport.WIFI -> Quad(
            Icons.Rounded.Wifi,
            stringResource(R.string.label_network_wifi),
            telemetry.signalStandby,
            telemetry.signalStandbyContainer,
        )
        NetworkTransport.ETHERNET -> Quad(
            Icons.Rounded.Router,
            stringResource(R.string.label_network_ethernet),
            telemetry.signalStandby,
            telemetry.signalStandbyContainer,
        )
        NetworkTransport.NONE -> Quad(
            Icons.Rounded.SignalWifiOff,
            stringResource(R.string.label_network_none),
            telemetry.signalMuted,
            telemetry.signalMutedContainer,
        )
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bg,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = color,
                modifier = Modifier.size(15.dp),
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun VpnBypassPill(isVpnActiveForApp: Boolean) {
    val telemetry = LocalTelemetryColors.current
    val color = if (isVpnActiveForApp) telemetry.vpnWarn else telemetry.signalMuted
    val bg = if (isVpnActiveForApp) telemetry.vpnWarnContainer else telemetry.signalMutedContainer
    val icon = if (isVpnActiveForApp) Icons.Rounded.VpnKey else Icons.Rounded.VerifiedUser
    val text = if (isVpnActiveForApp) "VPN!" else stringResource(R.string.label_vpn_direct)

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bg,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = text,
                tint = color,
                modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DualProbeTelemetryCard(
    targetHost: String,
    targetReachable: Boolean?,
    targetDetail: String?,
    baselineHost: String,
    baselineReachable: Boolean?,
    baselineDetail: String?,
    countdownText: String,
) {
    val telemetry = LocalTelemetryColors.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dual_probe_card"),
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
                    text = stringResource(R.string.label_dual_probe_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Text(
                        text = "${stringResource(R.string.label_next_check)}: $countdownText",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ProbeHostTile(
                    roleLabel = stringResource(R.string.label_target_host),
                    host = targetHost,
                    reachable = targetReachable,
                    detail = targetDetail,
                    modifier = Modifier.weight(1f),
                )
                ProbeHostTile(
                    roleLabel = stringResource(R.string.label_baseline_host),
                    host = baselineHost,
                    reachable = baselineReachable,
                    detail = baselineDetail,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun ProbeHostTile(
    roleLabel: String,
    host: String,
    reachable: Boolean?,
    detail: String?,
    modifier: Modifier = Modifier,
) {
    val telemetry = LocalTelemetryColors.current
    val dotColor = when (reachable) {
        true -> telemetry.signalClear
        false -> telemetry.signalOffline
        null -> telemetry.signalMuted
    }
    val statusWord = when (reachable) {
        true -> stringResource(R.string.label_probe_ok)
        false -> stringResource(R.string.label_probe_fail)
        null -> stringResource(R.string.label_probe_waiting)
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, dotColor.copy(alpha = if (reachable == null) 0.25f else 0.45f)),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = roleLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = host,
                style = MaterialTheme.typography.titleMedium,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = detail ?: statusWord,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (reachable == null) MaterialTheme.colorScheme.onSurfaceVariant else dotColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun AlertBannerCard(
    icon: ImageVector,
    title: String,
    body: String,
    accentColor: Color,
    containerColor: Color,
    actionLabel: String? = null,
    actionTag: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = containerColor,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = accentColor,
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onAction,
                    modifier = Modifier
                        .height(48.dp)
                        .then(if (actionTag != null) Modifier.testTag(actionTag) else Modifier),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentColor,
                        contentColor = Color.Black,
                    ),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
