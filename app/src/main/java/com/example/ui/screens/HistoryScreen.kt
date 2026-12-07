package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.example.data.local.CheckLogEntity
import com.example.data.model.NetworkTransport
import com.example.data.model.WhitelistStatus
import com.example.ui.components.formatDateShort
import com.example.ui.components.formatTimeFull
import com.example.ui.components.statusAccentColor
import com.example.ui.components.statusContainerColor
import com.example.ui.components.statusTitle
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalTelemetryColors
import kotlin.math.roundToInt

enum class HistoryFilter {
    ALL,
    CHANGES,
    WHITELIST_ACTIVE,
    NO_WHITELIST,
    INTERNET_DOWN,
}

@Composable
fun HistoryScreen(
    logs: List<CheckLogEntity>,
    loggingEnabled: Boolean,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedFilter by remember { mutableStateOf(HistoryFilter.ALL) }
    var showClearDialog by remember { mutableStateOf(false) }

    val filteredLogs = remember(logs, selectedFilter) {
        when (selectedFilter) {
            HistoryFilter.ALL -> logs
            HistoryFilter.CHANGES -> logs.filter { it.isStatusChange }
            HistoryFilter.WHITELIST_ACTIVE -> logs.filter { it.parsedStatus() == WhitelistStatus.WHITELIST_ACTIVE }
            HistoryFilter.NO_WHITELIST -> logs.filter { it.parsedStatus() == WhitelistStatus.NO_WHITELIST }
            HistoryFilter.INTERNET_DOWN -> logs.filter { it.parsedStatus() == WhitelistStatus.INTERNET_DOWN }
        }
    }

    val mobileChecks = remember(logs) {
        logs.filter {
            val s = it.parsedStatus()
            s == WhitelistStatus.NO_WHITELIST ||
                s == WhitelistStatus.WHITELIST_ACTIVE ||
                s == WhitelistStatus.INTERNET_DOWN
        }
    }
    val clearPercent = remember(mobileChecks) {
        if (mobileChecks.isEmpty()) null
        else {
            val clearCount = mobileChecks.count { it.parsedStatus() == WhitelistStatus.NO_WHITELIST }
            ((clearCount * 100.0) / mobileChecks.size).roundToInt()
        }
    }
    val avgPing = remember(mobileChecks) {
        val latencies = mobileChecks.mapNotNull { it.latencyMs }
        if (latencies.isEmpty()) null else latencies.average().roundToInt()
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text(stringResource(R.string.clear_dialog_title)) },
            text = { Text(stringResource(R.string.clear_dialog_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        onClearHistory()
                    },
                    modifier = Modifier.testTag("confirm_clear_history_button"),
                ) {
                    Text(
                        text = stringResource(R.string.action_confirm_clear),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .padding(horizontal = 16.dp),
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.history_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                if (logs.isNotEmpty()) {
                    IconButton(
                        onClick = { showClearDialog = true },
                        modifier = Modifier.testTag("clear_history_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.action_clear_history),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (!loggingEnabled) {
                val telemetry = LocalTelemetryColors.current
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = telemetry.vpnWarnContainer,
                    border = BorderStroke(1.dp, telemetry.vpnWarn.copy(alpha = 0.4f)),
                ) {
                    Text(
                        text = stringResource(R.string.history_logging_disabled_banner),
                        style = MaterialTheme.typography.bodySmall,
                        color = telemetry.vpnWarn,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            // Summary Stats
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SummaryStatCard(
                    label = stringResource(R.string.stat_total_checks),
                    value = logs.size.toString(),
                    modifier = Modifier.weight(1f),
                )
                SummaryStatCard(
                    label = stringResource(R.string.stat_clear_share),
                    value = clearPercent?.let { "$it%" } ?: "—",
                    modifier = Modifier.weight(1f),
                )
                SummaryStatCard(
                    label = stringResource(R.string.stat_avg_ping),
                    value = avgPing?.let { "$it мс" } ?: "—",
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Filter chips
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                item {
                    FilterChip(
                        selected = selectedFilter == HistoryFilter.ALL,
                        onClick = { selectedFilter = HistoryFilter.ALL },
                        label = { Text(stringResource(R.string.filter_all)) },
                        modifier = Modifier.testTag("filter_chip_all"),
                    )
                }
                item {
                    FilterChip(
                        selected = selectedFilter == HistoryFilter.CHANGES,
                        onClick = { selectedFilter = HistoryFilter.CHANGES },
                        label = { Text(stringResource(R.string.filter_changes)) },
                        modifier = Modifier.testTag("filter_chip_changes"),
                    )
                }
                item {
                    FilterChip(
                        selected = selectedFilter == HistoryFilter.WHITELIST_ACTIVE,
                        onClick = { selectedFilter = HistoryFilter.WHITELIST_ACTIVE },
                        label = { Text(stringResource(R.string.filter_active)) },
                        modifier = Modifier.testTag("filter_chip_active"),
                    )
                }
                item {
                    FilterChip(
                        selected = selectedFilter == HistoryFilter.NO_WHITELIST,
                        onClick = { selectedFilter = HistoryFilter.NO_WHITELIST },
                        label = { Text(stringResource(R.string.filter_clear)) },
                        modifier = Modifier.testTag("filter_chip_clear"),
                    )
                }
                item {
                    FilterChip(
                        selected = selectedFilter == HistoryFilter.INTERNET_DOWN,
                        onClick = { selectedFilter = HistoryFilter.INTERNET_DOWN },
                        label = { Text(stringResource(R.string.filter_offline)) },
                        modifier = Modifier.testTag("filter_chip_offline"),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (filteredLogs.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(48.dp),
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.history_empty_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.history_empty_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(bottom = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(filteredLogs, key = { it.id }) { entry ->
                        HistoryLogRow(entry = entry)
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryStatCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val telemetry = LocalTelemetryColors.current
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, telemetry.cardBorder),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun HistoryLogRow(entry: CheckLogEntity) {
    val telemetry = LocalTelemetryColors.current
    val status = entry.parsedStatus()
    val accent = statusAccentColor(status, telemetry)
    val container = statusContainerColor(status, telemetry)

    val transportLabel = when (entry.parsedTransport()) {
        NetworkTransport.CELLULAR -> "Моб. сеть"
        NetworkTransport.WIFI -> "Wi-Fi"
        NetworkTransport.ETHERNET -> "Ethernet"
        NetworkTransport.NONE -> "Нет сети"
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (entry.isStatusChange) 1.5.dp else 1.dp,
            color = if (entry.isStatusChange) accent.copy(alpha = 0.6f) else telemetry.cardBorder,
        ),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(42.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(accent),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = statusTitle(status),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                    )
                    if (entry.isStatusChange) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = container,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SwapVert,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(12.dp),
                                )
                                Spacer(modifier = Modifier.width(2.dp))
                                Text(
                                    text = stringResource(R.string.badge_status_change),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent,
                                )
                            }
                        }
                    }
                    if (entry.isVpnDetected) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = telemetry.vpnWarnContainer,
                        ) {
                            Text(
                                text = "VPN",
                                style = MaterialTheme.typography.labelSmall,
                                color = telemetry.vpnWarn,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "${entry.detail} · $transportLabel",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formatTimeFull(entry.timestampMs),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = formatDateShort(entry.timestampMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
