package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.model.AppTheme
import com.example.data.model.ClashConnectionUiState
import com.example.data.model.ClashMiSettings
import com.example.data.model.ClashMode
import com.example.data.model.ClashRule
import com.example.data.model.ClashRuntimeState
import com.example.data.model.MonitorSettings
import com.example.data.model.UpdateCheckUiState
import com.example.data.model.WifiVpnDisableMode
import com.example.network.GitHubUpdateChecker
import com.example.ui.components.ClashMiSettingsCard
import com.example.ui.theme.AlabasterBackground
import com.example.ui.theme.AmoledBackground
import com.example.ui.theme.CharcoalBackground
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.CrispSurface
import com.example.ui.theme.EmeraldAccentDark
import com.example.ui.theme.EmeraldAccentLight
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalTelemetryColors
import com.example.ui.theme.NavyBackground
import com.example.ui.theme.NavySurface

private val PRESET_HOSTS = listOf("google.com", "1.1.1.1", "youtube.com", "cloudflare.com")
private val PRESET_BASELINE_HOSTS = listOf("ya.ru", "vk.com", "gosuslugi.ru", "mail.ru")
private val INTERVAL_OPTIONS = listOf(30 to "30 с", 60 to "1 мин", 120 to "2 мин", 300 to "5 мин")
private val TIMEOUT_OPTIONS = listOf(3 to "3 с", 5 to "5 с", 8 to "8 с")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: MonitorSettings,
    isVpnActiveForApp: Boolean,
    updateState: UpdateCheckUiState,
    clashSettings: ClashMiSettings,
    clashRuntimeState: ClashRuntimeState,
    clashConnectionState: ClashConnectionUiState,
    onUpdateHost: (String) -> Unit,
    onUpdateBaselineHost: (String) -> Unit,
    onUpdateInterval: (Int) -> Unit,
    onUpdateTimeout: (Int) -> Unit,
    onUpdateMobileOnly: (Boolean) -> Unit,
    onUpdateAutoStartOnBoot: (Boolean) -> Unit,
    onUpdateLoggingEnabled: (Boolean) -> Unit,
    onUpdateAppTheme: (AppTheme) -> Unit,
    onUpdateAutoCheckUpdates: (Boolean) -> Unit,
    onCheckUpdatesNow: () -> Unit,
    onAddQuickSettingsTile: () -> Unit,
    onOpenNotificationChannelSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onUpdateClashEnabled: (Boolean) -> Unit,
    onSaveClashApiConfig: (String, String) -> Unit,
    onConnectClashAndLoad: (String, String) -> Unit,
    onAddClashRule: (ClashRule) -> Unit,
    onRemoveClashRule: (String) -> Unit,
    onUpdateClashDebounce: (Int) -> Unit,
    onUpdateClashCloseConnections: (Boolean) -> Unit,
    onUpdateClashSwitchOnWifi: (Boolean) -> Unit,
    onUpdateClashDisableVpnOnWifi: (Boolean) -> Unit,
    onUpdateClashWifiVpnDisableMode: (WifiVpnDisableMode) -> Unit,
    onManualClashSwitch: (ClashMode) -> Unit,
    onStartClashVpnSlot: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    var hostInput by remember { mutableStateOf(settings.targetHost) }
    var hostError by remember { mutableStateOf(false) }

    var baselineInput by remember { mutableStateOf(settings.baselineHost) }
    var baselineError by remember { mutableStateOf(false) }

    LaunchedEffect(settings.targetHost) {
        hostInput = settings.targetHost
        hostError = false
    }

    LaunchedEffect(settings.baselineHost) {
        baselineInput = settings.baselineHost
        baselineError = false
    }

    fun submitHost() {
        val clean = MonitorSettings.sanitizeHost(hostInput)
        if (MonitorSettings.isValidHost(clean)) {
            hostError = false
            hostInput = clean
            onUpdateHost(clean)
            focusManager.clearFocus()
        } else {
            hostError = true
        }
    }

    fun submitBaselineHost() {
        val clean = MonitorSettings.sanitizeHost(baselineInput)
        if (MonitorSettings.isValidHost(clean)) {
            baselineError = false
            baselineInput = clean
            onUpdateBaselineHost(clean)
            focusManager.clearFocus()
        } else {
            baselineError = true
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
            item(key = "header") {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            // Theme Picker (4 themes: Navy default, Dark, AMOLED, Light)
            item(key = "theme_picker") {
                SettingsSectionCard(
                    icon = Icons.Rounded.Palette,
                    title = stringResource(R.string.settings_theme_section),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ThemeOptionTile(
                                theme = AppTheme.NAVY,
                                label = stringResource(R.string.theme_navy),
                                bgPreview = NavyBackground,
                                surfacePreview = NavySurface,
                                accentPreview = EmeraldAccentDark,
                                selected = settings.appTheme == AppTheme.NAVY,
                                onClick = { onUpdateAppTheme(AppTheme.NAVY) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("theme_option_navy"),
                            )
                            ThemeOptionTile(
                                theme = AppTheme.DARK,
                                label = stringResource(R.string.theme_dark),
                                bgPreview = CharcoalBackground,
                                surfacePreview = CharcoalSurface,
                                accentPreview = EmeraldAccentDark,
                                selected = settings.appTheme == AppTheme.DARK,
                                onClick = { onUpdateAppTheme(AppTheme.DARK) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("theme_option_dark"),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ThemeOptionTile(
                                theme = AppTheme.AMOLED,
                                label = stringResource(R.string.theme_amoled),
                                bgPreview = AmoledBackground,
                                surfacePreview = Color(0xFF101014),
                                accentPreview = Color(0xFF00E08E),
                                selected = settings.appTheme == AppTheme.AMOLED,
                                onClick = { onUpdateAppTheme(AppTheme.AMOLED) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("theme_option_amoled"),
                            )
                            ThemeOptionTile(
                                theme = AppTheme.LIGHT,
                                label = stringResource(R.string.theme_light),
                                bgPreview = AlabasterBackground,
                                surfacePreview = CrispSurface,
                                accentPreview = EmeraldAccentLight,
                                selected = settings.appTheme == AppTheme.LIGHT,
                                onClick = { onUpdateAppTheme(AppTheme.LIGHT) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("theme_option_light"),
                            )
                        }
                    }
                }
            }

            // System: Auto-start, Quick Settings Tile & Logging toggle
            item(key = "system_controls") {
                SettingsSectionCard(
                    icon = Icons.Rounded.PowerSettingsNew,
                    title = stringResource(R.string.settings_system_section),
                ) {
                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_autostart_title),
                        description = stringResource(R.string.settings_autostart_desc),
                        checked = settings.autoStartOnBoot,
                        onCheckedChange = onUpdateAutoStartOnBoot,
                        switchTag = "autostart_boot_switch",
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 12.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_logging_title),
                        description = stringResource(R.string.settings_logging_desc),
                        checked = settings.loggingEnabled,
                        onCheckedChange = onUpdateLoggingEnabled,
                        switchTag = "logging_enabled_switch",
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 12.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    Text(
                        text = stringResource(R.string.settings_qs_tile_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.settings_qs_tile_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    FilledTonalButton(
                        onClick = onAddQuickSettingsTile,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("add_qs_tile_button"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddToHomeScreen,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_add_qs_tile),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }

            // Target Host Section (google.com)
            item(key = "target_host") {
                SettingsSectionCard(
                    icon = Icons.Rounded.Dns,
                    title = stringResource(R.string.settings_target_section),
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        PRESET_HOSTS.forEach { preset ->
                            FilterChip(
                                selected = settings.targetHost.equals(preset, ignoreCase = true),
                                onClick = {
                                    hostInput = preset
                                    hostError = false
                                    onUpdateHost(preset)
                                },
                                label = {
                                    Text(
                                        text = preset,
                                        fontFamily = JetBrainsMonoFontFamily,
                                    )
                                },
                                modifier = Modifier.testTag("preset_host_${preset.replace('.', '_')}"),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = hostInput,
                            onValueChange = {
                                hostInput = it
                                hostError = false
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("custom_host_input"),
                            placeholder = { Text(stringResource(R.string.settings_target_hint)) },
                            singleLine = true,
                            isError = hostError,
                            supportingText = {
                                if (hostError) {
                                    Text(stringResource(R.string.settings_error_invalid_host))
                                } else {
                                    Text(stringResource(R.string.settings_target_helper))
                                }
                            },
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                            ),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(onDone = { submitHost() }),
                        )

                        Button(
                            onClick = { submitHost() },
                            modifier = Modifier
                                .height(56.dp)
                                .testTag("save_host_button"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text(stringResource(R.string.settings_save_host))
                        }
                    }
                }
            }

            // Baseline Host Section (ya.ru)
            item(key = "baseline_host") {
                SettingsSectionCard(
                    icon = Icons.Rounded.Dns,
                    title = stringResource(R.string.settings_baseline_section),
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        PRESET_BASELINE_HOSTS.forEach { preset ->
                            FilterChip(
                                selected = settings.baselineHost.equals(preset, ignoreCase = true),
                                onClick = {
                                    baselineInput = preset
                                    baselineError = false
                                    onUpdateBaselineHost(preset)
                                },
                                label = {
                                    Text(
                                        text = preset,
                                        fontFamily = JetBrainsMonoFontFamily,
                                    )
                                },
                                modifier = Modifier.testTag("preset_baseline_${preset.replace('.', '_')}"),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = baselineInput,
                            onValueChange = {
                                baselineInput = it
                                baselineError = false
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("custom_baseline_input"),
                            placeholder = { Text(stringResource(R.string.settings_baseline_hint)) },
                            singleLine = true,
                            isError = baselineError,
                            supportingText = {
                                if (baselineError) {
                                    Text(stringResource(R.string.settings_error_invalid_host))
                                } else {
                                    Text(stringResource(R.string.settings_baseline_helper))
                                }
                            },
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                            ),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(onDone = { submitBaselineHost() }),
                        )

                        Button(
                            onClick = { submitBaselineHost() },
                            modifier = Modifier
                                .height(56.dp)
                                .testTag("save_baseline_button"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text(stringResource(R.string.settings_save_host))
                        }
                    }
                }
            }

            // Interval & Timeout Section
            item(key = "timing") {
                SettingsSectionCard(
                    icon = Icons.Rounded.Timer,
                    title = stringResource(R.string.settings_interval_section),
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        INTERVAL_OPTIONS.forEach { (sec, label) ->
                            FilterChip(
                                selected = settings.intervalSeconds == sec,
                                onClick = { onUpdateInterval(sec) },
                                label = { Text(label) },
                                modifier = Modifier.testTag("interval_chip_$sec"),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = stringResource(R.string.settings_timeout_section),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        TIMEOUT_OPTIONS.forEach { (sec, label) ->
                            FilterChip(
                                selected = settings.timeoutSeconds == sec,
                                onClick = { onUpdateTimeout(sec) },
                                label = { Text(label) },
                                modifier = Modifier.testTag("timeout_chip_$sec"),
                            )
                        }
                    }
                }
            }

            // Mobile Only Switch
            item(key = "mobile_only") {
                SettingsSectionCard(
                    icon = Icons.Rounded.CellTower,
                    title = stringResource(R.string.settings_mobile_only_title),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.settings_mobile_only_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp),
                        )
                        Switch(
                            checked = settings.mobileOnly,
                            onCheckedChange = onUpdateMobileOnly,
                            modifier = Modifier.testTag("mobile_only_switch"),
                        )
                    }
                }
            }

            // Silent Notifications & Background Battery Settings
            item(key = "silent_and_battery") {
                SettingsSectionCard(
                    icon = Icons.Rounded.NotificationsOff,
                    title = stringResource(R.string.settings_notifications_section),
                ) {
                    Text(
                        text = stringResource(R.string.settings_notifications_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = onOpenNotificationChannelSettings,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("open_notif_settings_button"),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.action_open_notif_settings),
                                style = MaterialTheme.typography.labelLarge,
                                textAlign = TextAlign.Center,
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenBatterySettings,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("open_battery_settings_button"),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BatterySaver,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_open_battery_settings),
                                style = MaterialTheme.typography.labelLarge,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }

            // VPN Bypass Guide
            item(key = "vpn_guide") {
                val telemetry = LocalTelemetryColors.current
                SettingsSectionCard(
                    icon = Icons.Rounded.VpnLock,
                    title = stringResource(R.string.settings_vpn_guide_title),
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isVpnActiveForApp) telemetry.vpnWarnContainer else telemetry.signalClearContainer,
                    ) {
                        Text(
                            text = if (isVpnActiveForApp) {
                                stringResource(R.string.label_vpn_warning)
                            } else {
                                stringResource(R.string.label_vpn_direct)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isVpnActiveForApp) telemetry.vpnWarn else telemetry.signalClear,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.settings_vpn_guide_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Clash Mi / Mihomo Auto-Switch Card
            item(key = "clash_mi_auto_switch") {
                ClashMiSettingsCard(
                    settings = clashSettings,
                    runtimeState = clashRuntimeState,
                    connectionState = clashConnectionState,
                    onUpdateEnabled = onUpdateClashEnabled,
                    onSaveApiConfig = onSaveClashApiConfig,
                    onConnectAndLoad = onConnectClashAndLoad,
                    onAddRule = onAddClashRule,
                    onRemoveRule = onRemoveClashRule,
                    onUpdateDebounce = onUpdateClashDebounce,
                    onUpdateCloseConnections = onUpdateClashCloseConnections,
                    onUpdateSwitchOnWifi = onUpdateClashSwitchOnWifi,
                    onUpdateDisableVpnOnWifi = onUpdateClashDisableVpnOnWifi,
                    onUpdateWifiVpnDisableMode = onUpdateClashWifiVpnDisableMode,
                    onManualSwitch = onManualClashSwitch,
                    onStartVpnSlot = onStartClashVpnSlot,
                )
            }

            // GitHub Releases Updates Section
            item(key = "github_updates") {
                val telemetry = LocalTelemetryColors.current
                SettingsSectionCard(
                    icon = Icons.Rounded.SystemUpdate,
                    title = stringResource(R.string.settings_updates_section),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "${stringResource(R.string.update_current_version_label)}: v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "github.com/${GitHubUpdateChecker.REPO_OWNER}/${GitHubUpdateChecker.REPO_NAME}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 12.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )

                    SettingsSwitchRow(
                        title = stringResource(R.string.settings_autoupdate_title),
                        description = stringResource(R.string.settings_autoupdate_desc),
                        checked = settings.autoCheckUpdates,
                        onCheckedChange = onUpdateAutoCheckUpdates,
                        switchTag = "autoupdate_switch",
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    FilledTonalButton(
                        onClick = onCheckUpdatesNow,
                        enabled = updateState !is UpdateCheckUiState.Checking,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("check_updates_button"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (updateState is UpdateCheckUiState.Checking) {
                                stringResource(R.string.update_status_checking)
                            } else {
                                stringResource(R.string.action_check_updates)
                            },
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }

                    when (updateState) {
                        is UpdateCheckUiState.UpToDate -> {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.update_status_up_to_date),
                                style = MaterialTheme.typography.bodySmall,
                                color = telemetry.signalClear,
                            )
                        }
                        is UpdateCheckUiState.Error -> {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "${stringResource(R.string.update_status_error)}: ${updateState.message}",
                                style = MaterialTheme.typography.bodySmall,
                                color = telemetry.signalOffline,
                            )
                        }
                        else -> Unit
                    }
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun ThemeOptionTile(
    theme: AppTheme,
    label: String,
    bgPreview: Color,
    surfacePreview: Color,
    accentPreview: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val telemetry = LocalTelemetryColors.current
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else telemetry.cardBorder

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Miniature theme swatch preview
                Surface(
                    shape = CircleShape,
                    color = bgPreview,
                    border = BorderStroke(1.dp, borderColor.copy(alpha = 0.7f)),
                    modifier = Modifier.size(28.dp),
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(surfacePreview),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(accentPreview),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = label,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    switchTag: String,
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
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(switchTag),
        )
    }
}

@Composable
private fun SettingsSectionCard(
    icon: ImageVector,
    title: String,
    content: @Composable () -> Unit,
) {
    val telemetry = LocalTelemetryColors.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, telemetry.cardBorder),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}
