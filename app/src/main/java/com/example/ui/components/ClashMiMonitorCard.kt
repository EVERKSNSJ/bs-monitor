package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ClashMode
import com.example.data.model.ClashRuntimeState
import com.example.data.model.WifiVpnDisableMode
import com.example.network.ClashMiApiClient
import com.example.ui.theme.LocalTelemetryColors

@Composable
fun ClashMiMonitorCard(
    runtimeState: ClashRuntimeState,
    rulesCount: Int,
    disableVpnOnWifi: Boolean,
    wifiVpnDisableMode: WifiVpnDisableMode,
    onManualSwitch: (ClashMode) -> Unit,
    onStartVpnSlot: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val telemetry = LocalTelemetryColors.current

    val (modeLabel, accentColor, containerColor) = when (runtimeState.activeMode) {
        ClashMode.NORMAL -> Triple(
            stringResource(R.string.clash_mode_normal),
            telemetry.signalClear,
            telemetry.signalClearContainer,
        )
        ClashMode.WHITELIST -> Triple(
            stringResource(R.string.clash_mode_whitelist),
            telemetry.signalBlocked,
            telemetry.signalBlockedContainer,
        )
        ClashMode.DIRECT_WIFI -> Triple(
            stringResource(R.string.clash_mode_direct_wifi),
            telemetry.signalStandby,
            telemetry.signalStandbyContainer,
        )
        ClashMode.VPN_SLOT_OFF -> Triple(
            stringResource(R.string.clash_mode_vpn_slot_off),
            telemetry.signalStandby,
            telemetry.signalStandbyContainer,
        )
        ClashMode.STANDBY -> Triple(
            stringResource(R.string.clash_mode_standby),
            telemetry.signalStandby,
            telemetry.signalStandbyContainer,
        )
    }

    val pendingBadge = if (runtimeState.pendingMode != null && runtimeState.pendingStreak > 0) {
        val nextLabel = if (runtimeState.pendingMode == ClashMode.WHITELIST) "БС" else "Обычн."
        "$nextLabel ${runtimeState.pendingStreak}/${runtimeState.requiredDebounce}"
    } else {
        null
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("clash_monitor_card"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.4f)),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Hub,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Clash Mi",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (pendingBadge != null) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Text(
                                text = pendingBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = containerColor,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(accentColor),
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = modeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = accentColor,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            val isNoClashConnection = ClashMiApiClient.isNoConnectionError(runtimeState.lastError)
            val statusLine = when {
                runtimeState.lastError != null -> runtimeState.lastError
                runtimeState.lastSwitchSummary != null -> {
                    val timePart = runtimeState.lastSwitchAtMs?.let { " · ${formatTimeFull(it)}" }.orEmpty()
                    "${runtimeState.lastSwitchSummary}$timePart"
                }
                rulesCount == 0 && !disableVpnOnWifi -> stringResource(R.string.clash_rules_empty)
                else -> "${stringResource(R.string.clash_last_switch_label)}: — · Правил: $rulesCount"
            }

            Text(
                text = statusLine,
                style = MaterialTheme.typography.bodySmall,
                color = if (runtimeState.lastError != null) telemetry.signalOffline else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (isNoClashConnection) 3 else 2,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(12.dp))

            if (isNoClashConnection) {
                FilledTonalButton(
                    onClick = onStartVpnSlot,
                    enabled = !runtimeState.isSwitching,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("monitor_clash_no_connection_start_vpn_button"),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PowerSettingsNew,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.clash_action_enable_vpn),
                        style = MaterialTheme.typography.labelLarge,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                if (runtimeState.activeMode == ClashMode.NORMAL) {
                    FilledTonalButton(
                        onClick = { onManualSwitch(ClashMode.NORMAL) },
                        enabled = !runtimeState.isSwitching,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("monitor_clash_normal_button"),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.clash_quick_normal),
                            style = MaterialTheme.typography.labelLarge,
                            textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    OutlinedButton(
                        onClick = { onManualSwitch(ClashMode.NORMAL) },
                        enabled = !runtimeState.isSwitching,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("monitor_clash_normal_button"),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.clash_quick_normal),
                            style = MaterialTheme.typography.labelLarge,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                if (runtimeState.activeMode == ClashMode.WHITELIST) {
                    FilledTonalButton(
                        onClick = { onManualSwitch(ClashMode.WHITELIST) },
                        enabled = !runtimeState.isSwitching,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("monitor_clash_whitelist_button"),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.clash_quick_whitelist),
                            style = MaterialTheme.typography.labelLarge,
                            textAlign = TextAlign.Center,
                        )
                    }
                } else {
                    OutlinedButton(
                        onClick = { onManualSwitch(ClashMode.WHITELIST) },
                        enabled = !runtimeState.isSwitching,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("monitor_clash_whitelist_button"),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.clash_quick_whitelist),
                            style = MaterialTheme.typography.labelLarge,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            if (disableVpnOnWifi ||
                runtimeState.activeMode == ClashMode.DIRECT_WIFI ||
                runtimeState.activeMode == ClashMode.VPN_SLOT_OFF
            ) {
                Spacer(modifier = Modifier.height(8.dp))
                if (wifiVpnDisableMode == WifiVpnDisableMode.STOP_SLOT) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (runtimeState.activeMode == ClashMode.VPN_SLOT_OFF) {
                            FilledTonalButton(
                                onClick = { onManualSwitch(ClashMode.VPN_SLOT_OFF) },
                                enabled = !runtimeState.isSwitching,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("monitor_clash_stop_slot_button"),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.clash_quick_stop_slot),
                                    style = MaterialTheme.typography.labelLarge,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        } else {
                            OutlinedButton(
                                onClick = { onManualSwitch(ClashMode.VPN_SLOT_OFF) },
                                enabled = !runtimeState.isSwitching,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("monitor_clash_stop_slot_button"),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.clash_quick_stop_slot),
                                    style = MaterialTheme.typography.labelLarge,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = onStartVpnSlot,
                            enabled = !runtimeState.isSwitching,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("monitor_clash_start_slot_button"),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.clash_quick_start_slot),
                                style = MaterialTheme.typography.labelLarge,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                } else {
                    if (runtimeState.activeMode == ClashMode.DIRECT_WIFI) {
                        FilledTonalButton(
                            onClick = { onManualSwitch(ClashMode.DIRECT_WIFI) },
                            enabled = !runtimeState.isSwitching,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("monitor_clash_direct_button"),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.clash_quick_direct),
                                style = MaterialTheme.typography.labelLarge,
                                textAlign = TextAlign.Center,
                            )
                        }
                    } else {
                        OutlinedButton(
                            onClick = { onManualSwitch(ClashMode.DIRECT_WIFI) },
                            enabled = !runtimeState.isSwitching,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("monitor_clash_direct_button"),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.clash_quick_direct),
                                style = MaterialTheme.typography.labelLarge,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
            }
        }
    }
}
