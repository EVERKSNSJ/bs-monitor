package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AltRoute
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.model.ClashConnectionUiState
import com.example.data.model.ClashMiSettings
import com.example.data.model.ClashMode
import com.example.data.model.ClashRule
import com.example.data.model.ClashRuntimeState
import com.example.data.model.ClashSelectorGroup
import com.example.data.model.WifiVpnDisableMode
import com.example.network.ClashMiApiClient
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalTelemetryColors

private val DEBOUNCE_OPTIONS = listOf(1 to "1×", 2 to "2×", 3 to "3×")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClashMiSettingsCard(
    settings: ClashMiSettings,
    runtimeState: ClashRuntimeState,
    connectionState: ClashConnectionUiState,
    onUpdateEnabled: (Boolean) -> Unit,
    onSaveApiConfig: (String, String) -> Unit,
    onConnectAndLoad: (String, String) -> Unit,
    onAddRule: (ClashRule) -> Unit,
    onRemoveRule: (String) -> Unit,
    onUpdateDebounce: (Int) -> Unit,
    onUpdateCloseConnections: (Boolean) -> Unit,
    onUpdateSwitchOnWifi: (Boolean) -> Unit,
    onUpdateDisableVpnOnWifi: (Boolean) -> Unit,
    onUpdateWifiVpnDisableMode: (WifiVpnDisableMode) -> Unit,
    onManualSwitch: (ClashMode) -> Unit,
    onStartVpnSlot: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val telemetry = LocalTelemetryColors.current
    val focusManager = LocalFocusManager.current

    var apiUrlInput by remember { mutableStateOf(settings.apiUrl) }
    var secretInput by remember { mutableStateOf(settings.secret) }
    var secretVisible by remember { mutableStateOf(false) }
    var showAddRuleDialog by remember { mutableStateOf(false) }

    LaunchedEffect(settings.apiUrl) {
        apiUrlInput = settings.apiUrl
    }
    LaunchedEffect(settings.secret) {
        secretInput = settings.secret
    }

    val loadedGroups = remember(connectionState) {
        (connectionState as? ClashConnectionUiState.Connected)?.groups.orEmpty()
    }
    val isNoConnectionInBanner = connectionState is ClashConnectionUiState.Error &&
        ClashMiApiClient.isNoConnectionError(connectionState.message)
    val isNoConnectionInRuntime = ClashMiApiClient.isNoConnectionError(runtimeState.lastError)

    if (showAddRuleDialog) {
        AddClashRuleDialog(
            loadedGroups = loadedGroups,
            onDismiss = { showAddRuleDialog = false },
            onSave = { rule ->
                showAddRuleDialog = false
                onAddRule(rule)
            },
        )
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, telemetry.cardBorder),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Hub,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.clash_section_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Switch(
                    checked = settings.enabled,
                    onCheckedChange = onUpdateEnabled,
                    modifier = Modifier.testTag("clash_enabled_switch"),
                )
            }

            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.clash_enabled_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(14.dp))

            // API URL & Secret inputs
            OutlinedTextField(
                value = apiUrlInput,
                onValueChange = { apiUrlInput = it },
                label = { Text(stringResource(R.string.clash_api_url_label)) },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Next,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("clash_api_url_input"),
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = secretInput,
                onValueChange = { secretInput = it },
                label = { Text(stringResource(R.string.clash_secret_label)) },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                visualTransformation = if (secretVisible) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(
                        onClick = { secretVisible = !secretVisible },
                        modifier = Modifier.testTag("clash_toggle_secret_visibility"),
                    ) {
                        Icon(
                            imageVector = if (secretVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (secretVisible) {
                                stringResource(R.string.clash_hide_secret)
                            } else {
                                stringResource(R.string.clash_show_secret)
                            },
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        onSaveApiConfig(apiUrlInput, secretInput)
                        focusManager.clearFocus()
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("clash_secret_input"),
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Connect & Load Groups button
            FilledTonalButton(
                onClick = {
                    focusManager.clearFocus()
                    onConnectAndLoad(apiUrlInput, secretInput)
                },
                enabled = connectionState !is ClashConnectionUiState.Loading,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("clash_connect_button"),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Sync,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (connectionState is ClashConnectionUiState.Loading) {
                        stringResource(R.string.clash_connecting)
                    } else {
                        stringResource(R.string.clash_connect_button)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center,
                )
            }

            // Connection result feedback
            when (connectionState) {
                is ClashConnectionUiState.Connected -> {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = telemetry.signalClearContainer,
                    ) {
                        Text(
                            text = "Mihomo ${connectionState.version} · Selector-групп: ${connectionState.groups.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = telemetry.signalClear,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
                is ClashConnectionUiState.Error -> {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = telemetry.signalOfflineContainer,
                    ) {
                        Text(
                            text = connectionState.message,
                            style = MaterialTheme.typography.labelSmall,
                            color = telemetry.signalOffline,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                    if (isNoConnectionInBanner) {
                        Spacer(modifier = Modifier.height(10.dp))
                        FilledTonalButton(
                            onClick = onStartVpnSlot,
                            enabled = !runtimeState.isSwitching,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("clash_no_connection_start_vpn_button"),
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
                    }
                }
                else -> Unit
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 14.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )

            // Group Rules list
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.clash_rules_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                TextButton(
                    onClick = { showAddRuleDialog = true },
                    modifier = Modifier.testTag("clash_add_rule_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.clash_add_rule))
                }
            }

            if (settings.rules.isEmpty()) {
                Text(
                    text = stringResource(R.string.clash_rules_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    settings.rules.forEachIndexed { index, rule ->
                        ClashRuleRow(
                            rule = rule,
                            onDelete = { onRemoveRule(rule.groupName) },
                            deleteTag = "clash_delete_rule_$index",
                        )
                    }
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 14.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )

            // Debounce chips (1x / 2x / 3x)
            Text(
                text = stringResource(R.string.clash_debounce_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                DEBOUNCE_OPTIONS.forEach { (count, label) ->
                    FilterChip(
                        selected = settings.debounceCount == count,
                        onClick = { onUpdateDebounce(count) },
                        label = {
                            Text(
                                text = label,
                                fontFamily = JetBrainsMonoFontFamily,
                            )
                        },
                        modifier = Modifier.testTag("clash_debounce_$count"),
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Close connections & Wi-Fi return switches
            ClashToggleRow(
                title = stringResource(R.string.clash_close_conns_title),
                description = stringResource(R.string.clash_close_conns_desc),
                checked = settings.closeConnectionsOnSwitch,
                onCheckedChange = onUpdateCloseConnections,
                testTag = "clash_close_conns_switch",
            )

            Spacer(modifier = Modifier.height(10.dp))

            ClashToggleRow(
                title = stringResource(R.string.clash_wifi_normal_title),
                description = stringResource(R.string.clash_wifi_normal_desc),
                checked = settings.switchToNormalOnWifi,
                onCheckedChange = onUpdateSwitchOnWifi,
                testTag = "clash_wifi_normal_switch",
            )

            Spacer(modifier = Modifier.height(10.dp))

            ClashToggleRow(
                title = stringResource(R.string.clash_wifi_disable_vpn_title),
                description = stringResource(R.string.clash_wifi_disable_vpn_desc),
                checked = settings.disableVpnOnWifi,
                onCheckedChange = onUpdateDisableVpnOnWifi,
                testTag = "clash_wifi_disable_vpn_switch",
            )

            if (settings.disableVpnOnWifi) {
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(
                        selected = settings.wifiVpnDisableMode == WifiVpnDisableMode.STOP_SLOT,
                        onClick = { onUpdateWifiVpnDisableMode(WifiVpnDisableMode.STOP_SLOT) },
                        label = { Text(stringResource(R.string.clash_wifi_mode_stop_slot)) },
                        modifier = Modifier.testTag("clash_wifi_mode_stop_slot"),
                    )
                    FilterChip(
                        selected = settings.wifiVpnDisableMode == WifiVpnDisableMode.DIRECT_API,
                        onClick = { onUpdateWifiVpnDisableMode(WifiVpnDisableMode.DIRECT_API) },
                        label = { Text(stringResource(R.string.clash_wifi_mode_direct_api)) },
                        modifier = Modifier.testTag("clash_wifi_mode_direct_api"),
                    )
                }

                if (settings.wifiVpnDisableMode == WifiVpnDisableMode.STOP_SLOT) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.clash_wifi_slot_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 14.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )

            // Manual test buttons (replaced by a single Enable VPN button when Clash Mi is unreachable)
            if (!isNoConnectionInBanner) {
                if (isNoConnectionInRuntime) {
                    FilledTonalButton(
                        onClick = onStartVpnSlot,
                        enabled = !runtimeState.isSwitching,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("clash_no_connection_start_vpn_button"),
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
                        OutlinedButton(
                            onClick = {
                                onSaveApiConfig(apiUrlInput, secretInput)
                                onManualSwitch(ClashMode.NORMAL)
                            },
                            enabled = !runtimeState.isSwitching,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("clash_test_normal_button"),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.clash_test_normal),
                                style = MaterialTheme.typography.labelLarge,
                                textAlign = TextAlign.Center,
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                onSaveApiConfig(apiUrlInput, secretInput)
                                onManualSwitch(ClashMode.WHITELIST)
                            },
                            enabled = !runtimeState.isSwitching,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("clash_test_whitelist_button"),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.clash_test_whitelist),
                                style = MaterialTheme.typography.labelLarge,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    if (settings.wifiVpnDisableMode == WifiVpnDisableMode.STOP_SLOT) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = { onManualSwitch(ClashMode.VPN_SLOT_OFF) },
                                enabled = !runtimeState.isSwitching,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("clash_test_stop_slot_button"),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.clash_test_stop_slot),
                                    style = MaterialTheme.typography.labelLarge,
                                    textAlign = TextAlign.Center,
                                )
                            }
                            OutlinedButton(
                                onClick = onStartVpnSlot,
                                enabled = !runtimeState.isSwitching,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("clash_test_start_slot_button"),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.clash_test_start_slot),
                                    style = MaterialTheme.typography.labelLarge,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                onSaveApiConfig(apiUrlInput, secretInput)
                                onManualSwitch(ClashMode.DIRECT_WIFI)
                            },
                            enabled = !runtimeState.isSwitching,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("clash_test_direct_button"),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.clash_test_direct),
                                style = MaterialTheme.typography.labelLarge,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }

            // Last switch status / error readout
            if (runtimeState.lastSwitchSummary != null || runtimeState.lastError != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, telemetry.cardBorder),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        runtimeState.lastSwitchSummary?.let { summary ->
                            val timeStr = runtimeState.lastSwitchAtMs?.let { " · ${formatTimeFull(it)}" }.orEmpty()
                            Text(
                                text = "$summary$timeStr",
                                style = MaterialTheme.typography.labelSmall,
                                color = telemetry.signalClear,
                            )
                        }
                        runtimeState.lastError?.let { error ->
                            Text(
                                text = error,
                                style = MaterialTheme.typography.labelSmall,
                                color = telemetry.signalOffline,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Brief setup guide
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, telemetry.cardBorder),
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.AltRoute,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.clash_guide_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.clash_guide_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun ClashRuleRow(
    rule: ClashRule,
    onDelete: () -> Unit,
    deleteTag: String,
) {
    val telemetry = LocalTelemetryColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, telemetry.cardBorder),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = rule.groupName,
                    style = MaterialTheme.typography.titleSmall,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(telemetry.signalClear),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Обычный: ${rule.normalProxy}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(telemetry.signalBlocked),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "БС: ${rule.whitelistProxy}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag(deleteTag),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.clash_delete_rule),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ClashToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddClashRuleDialog(
    loadedGroups: List<ClashSelectorGroup>,
    onDismiss: () -> Unit,
    onSave: (ClashRule) -> Unit,
) {
    val telemetry = LocalTelemetryColors.current
    var groupName by remember { mutableStateOf(loadedGroups.firstOrNull()?.name.orEmpty()) }
    var normalProxy by remember { mutableStateOf(loadedGroups.firstOrNull()?.currentProxy.orEmpty()) }
    var whitelistProxy by remember { mutableStateOf("") }

    val selectedGroupNodes = remember(groupName, loadedGroups) {
        loadedGroups.firstOrNull { it.name == groupName }?.allProxies.orEmpty()
    }
    val canSave = groupName.isNotBlank() && normalProxy.isNotBlank() && whitelistProxy.isNotBlank()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .testTag("add_clash_rule_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, telemetry.cardBorder),
            tonalElevation = 8.dp,
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.clash_dialog_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                EditableDropdownField(
                    label = stringResource(R.string.clash_field_group),
                    value = groupName,
                    onValueChange = { chosen ->
                        groupName = chosen
                        val match = loadedGroups.firstOrNull { it.name == chosen }
                        if (match != null && normalProxy.isBlank()) {
                            normalProxy = match.currentProxy
                        }
                    },
                    options = loadedGroups.map { it.name },
                    testTag = "clash_rule_group_input",
                )

                EditableDropdownField(
                    label = stringResource(R.string.clash_field_normal_proxy),
                    value = normalProxy,
                    onValueChange = { normalProxy = it },
                    options = selectedGroupNodes,
                    testTag = "clash_rule_normal_input",
                )

                EditableDropdownField(
                    label = stringResource(R.string.clash_field_whitelist_proxy),
                    value = whitelistProxy,
                    onValueChange = { whitelistProxy = it },
                    options = selectedGroupNodes,
                    testTag = "clash_rule_whitelist_input",
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.action_cancel))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onSave(
                                ClashRule(
                                    groupName = groupName.trim(),
                                    normalProxy = normalProxy.trim(),
                                    whitelistProxy = whitelistProxy.trim(),
                                )
                            )
                        },
                        enabled = canSave,
                        modifier = Modifier.testTag("clash_rule_save_button"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(stringResource(R.string.clash_dialog_save))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditableDropdownField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    options: List<String>,
    testTag: String,
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded && options.isNotEmpty(),
        onExpandedChange = { if (options.isNotEmpty()) expanded = !expanded },
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
            trailingIcon = {
                if (options.isNotEmpty()) {
                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryEditable)
                .testTag(testTag),
        )

        if (options.isNotEmpty()) {
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
            ) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = option,
                                fontFamily = JetBrainsMonoFontFamily,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        onClick = {
                            onValueChange(option)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}
