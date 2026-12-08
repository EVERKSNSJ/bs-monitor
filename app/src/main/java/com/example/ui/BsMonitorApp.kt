package com.example.ui

import android.Manifest
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.network.GitHubUpdateChecker
import com.example.service.BsMonitorTileService
import com.example.service.SilentNotificationHelper
import com.example.ui.components.UpdateAvailableDialog
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.MonitorScreen
import com.example.ui.screens.SettingsScreen

enum class AppTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    MONITOR(R.string.nav_monitor, Icons.Rounded.Radar, Icons.Outlined.Radar, "nav_tab_monitor"),
    HISTORY(R.string.nav_history, Icons.Rounded.History, Icons.Outlined.History, "nav_tab_history"),
    SETTINGS(R.string.nav_settings, Icons.Rounded.Tune, Icons.Outlined.Tune, "nav_tab_settings"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BsMonitorApp(
    viewModel: MonitorViewModel = viewModel(factory = MonitorViewModel.Factory),
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val liveState by viewModel.liveState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val clashSettings by viewModel.clashSettings.collectAsStateWithLifecycle()
    val clashRuntimeState by viewModel.clashRuntimeState.collectAsStateWithLifecycle()
    val clashConnectionState by viewModel.clashConnectionState.collectAsStateWithLifecycle()
    val recentLogs by viewModel.recentLogs.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val activeUpdatePrompt by viewModel.activeUpdatePrompt.collectAsStateWithLifecycle()

    var selectedTab by rememberSaveable { mutableStateOf(AppTab.MONITOR) }
    var hasNotificationPermission by remember {
        mutableStateOf(checkNotificationPermission(context))
    }
    var pendingStartAfterPermission by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasNotificationPermission = granted || checkNotificationPermission(context)
        if (pendingStartAfterPermission) {
            pendingStartAfterPermission = false
            viewModel.startMonitoring()
        }
    }

    // Re-check notification permission and network snapshot whenever returning to foreground
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotificationPermission = checkNotificationPermission(context)
                viewModel.refreshNetworkSnapshot()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Return to Monitor tab when pressing system back on History or Settings
    BackHandler(enabled = selectedTab != AppTab.MONITOR) {
        selectedTab = AppTab.MONITOR
    }

    fun handleToggleMonitoring() {
        if (liveState.isServiceRunning) {
            viewModel.stopMonitoring()
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
                pendingStartAfterPermission = true
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                viewModel.startMonitoring()
            }
        }
    }

    fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground,
                    ),
                )
            },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavigationRail) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes),
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (selectedTab) {
                        AppTab.MONITOR -> MonitorScreen(
                            liveState = liveState,
                            settings = settings,
                            clashSettings = clashSettings,
                            clashRuntimeState = clashRuntimeState,
                            recentLogs = recentLogs,
                            needsNotificationPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !hasNotificationPermission,
                            onRequestNotificationPermission = ::requestNotificationPermission,
                            onToggleMonitoring = ::handleToggleMonitoring,
                            onCheckNow = viewModel::checkNow,
                            onManualClashSwitch = viewModel::switchClashManually,
                            onStartClashVpnSlot = viewModel::startClashVpnSlotManually,
                        )

                        AppTab.HISTORY -> HistoryScreen(
                            logs = recentLogs,
                            loggingEnabled = settings.loggingEnabled,
                            onClearHistory = viewModel::clearHistory,
                        )

                        AppTab.SETTINGS -> SettingsScreen(
                            settings = settings,
                            isVpnActiveForApp = liveState.currentNetwork.isVpnActiveForApp,
                            updateState = updateState,
                            clashSettings = clashSettings,
                            clashRuntimeState = clashRuntimeState,
                            clashConnectionState = clashConnectionState,
                            onUpdateHost = viewModel::updateTargetHost,
                            onUpdateBaselineHost = viewModel::updateBaselineHost,
                            onUpdateInterval = viewModel::updateIntervalSeconds,
                            onUpdateTimeout = viewModel::updateTimeoutSeconds,
                            onUpdateMobileOnly = viewModel::updateMobileOnly,
                            onUpdateAutoStartOnBoot = viewModel::updateAutoStartOnBoot,
                            onUpdateLoggingEnabled = viewModel::updateLoggingEnabled,
                            onUpdateAppTheme = viewModel::updateAppTheme,
                            onUpdateAutoCheckUpdates = viewModel::updateAutoCheckUpdates,
                            onCheckUpdatesNow = { viewModel.checkForUpdates(manual = true) },
                            onAddQuickSettingsTile = { requestAddQuickSettingsTile(context) },
                            onOpenNotificationChannelSettings = { openNotificationChannelSettings(context) },
                            onOpenBatterySettings = { openBatteryOptimizationSettings(context) },
                            onUpdateClashEnabled = viewModel::updateClashEnabled,
                            onSaveClashApiConfig = viewModel::updateClashApiConfig,
                            onConnectClashAndLoad = viewModel::connectAndLoadClashGroups,
                            onAddClashRule = viewModel::addClashRule,
                            onRemoveClashRule = viewModel::removeClashRule,
                            onUpdateClashDebounce = viewModel::updateClashDebounceCount,
                            onUpdateClashCloseConnections = viewModel::updateClashCloseConnections,
                            onUpdateClashSwitchOnWifi = viewModel::updateClashSwitchOnWifi,
                            onUpdateClashDisableVpnOnWifi = viewModel::updateClashDisableVpnOnWifi,
                            onUpdateClashWifiVpnDisableMode = viewModel::updateClashWifiVpnDisableMode,
                            onManualClashSwitch = viewModel::switchClashManually,
                            onStartClashVpnSlot = viewModel::startClashVpnSlotManually,
                        )
                    }
                }
            }
        }

        activeUpdatePrompt?.let { release ->
            UpdateAvailableDialog(
                release = release,
                onInstall = {
                    viewModel.dismissUpdatePrompt()
                    openReleaseUrl(context, release.openUrl)
                },
                onSkip = { viewModel.skipUpdate(release) },
                onDismiss = viewModel::dismissUpdatePrompt,
            )
        }
    }
}

private fun checkNotificationPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
}

private fun openNotificationChannelSettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            putExtra(Settings.EXTRA_CHANNEL_ID, SilentNotificationHelper.CHANNEL_ID)
        }
    } else {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra("app_package", context.packageName)
            putExtra("app_uid", context.applicationInfo.uid)
        }
    }
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

private fun openBatteryOptimizationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

private fun requestAddQuickSettingsTile(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val statusBarManager = context.getSystemService(StatusBarManager::class.java)
        if (statusBarManager != null) {
            runCatching {
                statusBarManager.requestAddTileService(
                    ComponentName(context, BsMonitorTileService::class.java),
                    context.getString(R.string.app_name),
                    Icon.createWithResource(context, R.drawable.ic_qs_tile),
                    context.mainExecutor,
                ) { resultCode ->
                    if (resultCode == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ||
                        resultCode == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED
                    ) {
                        Toast.makeText(
                            context,
                            context.getString(R.string.qs_tile_added_hint),
                            Toast.LENGTH_SHORT,
                        ).show()
                    }
                }
                return
            }
        }
    }
    Toast.makeText(
        context,
        context.getString(R.string.qs_tile_manual_hint),
        Toast.LENGTH_LONG,
    ).show()
}

private fun openReleaseUrl(context: Context, url: String) {
    val safeUrl = if (GitHubUpdateChecker.isSafeGitHubUrl(url)) {
        url
    } else {
        GitHubUpdateChecker.RELEASES_WEB_URL
    }
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}
