package com.example.service

import com.example.data.model.ClashMiSettings
import com.example.data.model.ClashMode
import com.example.data.model.ClashRuntimeState
import com.example.data.model.NetworkTransport
import com.example.data.model.ProbeResult
import com.example.data.model.WhitelistStatus
import com.example.data.model.WifiVpnDisableMode
import com.example.data.prefs.SettingsStore
import com.example.network.ClashMiApiClient
import com.example.network.NetworkInspector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class ClashAutoSwitchController(
    private val settingsStore: SettingsStore,
    private val apiClient: ClashMiApiClient,
    private val vpnSlotController: ClashVpnSlotController,
    private val networkInspector: NetworkInspector,
    private val appForegroundTracker: AppForegroundTracker = AppForegroundTracker(),
) {
    data class ProbeOutcome(
        val vpnToggled: Boolean = false,
        val vpnStartedOrRestored: Boolean = false,
    )

    private val switchMutex = Mutex()

    private val _runtimeState = MutableStateFlow(ClashRuntimeState())
    val runtimeState: StateFlow<ClashRuntimeState> = _runtimeState.asStateFlow()

    private val _pendingVpnQuickAction = MutableStateFlow<SilentNotificationHelper.VpnQuickAction?>(null)
    val pendingVpnQuickAction: StateFlow<SilentNotificationHelper.VpnQuickAction?> =
        _pendingVpnQuickAction.asStateFlow()

    suspend fun onProbeResult(result: ProbeResult): ProbeOutcome {
        return try {
            switchMutex.withLock {
                onProbeResultLocked(result)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            _runtimeState.update {
                it.copy(
                    isSwitching = false,
                    lastError = t.localizedMessage?.takeIf { msg -> msg.isNotBlank() } ?: t.javaClass.simpleName,
                )
            }
            ProbeOutcome()
        }
    }

    private suspend fun onProbeResultLocked(result: ProbeResult): ProbeOutcome {
            val settings = settingsStore.clashSettingsFlow.first()
            val debounce = settings.debounceCount.coerceIn(
                ClashMiSettings.MIN_DEBOUNCE,
                ClashMiSettings.MAX_DEBOUNCE,
            )

            // Auto-clear pending notification quick action once VPN slot matches target state
            reconcilePendingQuickActionLocked()

            if (!settings.enabled || (settings.rules.isEmpty() && !settings.disableVpnOnWifi && !settings.vpnBypassedForWifi)) {
                _runtimeState.update {
                    it.copy(
                        pendingMode = null,
                        pendingStreak = 0,
                        requiredDebounce = debounce,
                    )
                }
                return ProbeOutcome()
            }

            val isCurrentlyBypassed = _runtimeState.value.activeMode == ClashMode.DIRECT_WIFI ||
                _runtimeState.value.activeMode == ClashMode.VPN_SLOT_OFF ||
                settings.vpnBypassedForWifi

            var vpnToggled = false
            var vpnStartedOrRestored = false

            when (
                evaluateWifiVpnBypass(
                    transport = result.transport,
                    probeStatus = result.status,
                    disableVpnOnWifi = settings.disableVpnOnWifi,
                    isCurrentlyBypassed = isCurrentlyBypassed,
                )
            ) {
                WifiVpnAction.ENABLE_DIRECT -> {
                    when (settings.wifiVpnDisableMode) {
                        WifiVpnDisableMode.STOP_SLOT -> {
                            vpnToggled = stopVpnSlotLocked(
                                settings = settings,
                                reasonPrefix = "Wi-Fi",
                                alsoSwitchRulesToNormal = settings.switchToNormalOnWifi,
                            )
                        }
                        WifiVpnDisableMode.DIRECT_API -> {
                            enableDirectModeLocked(
                                settings = settings,
                                reasonPrefix = "Wi-Fi",
                                alsoSwitchRulesToNormal = settings.switchToNormalOnWifi,
                            )
                        }
                    }
                    return ProbeOutcome(vpnToggled = vpnToggled, vpnStartedOrRestored = false)
                }

                WifiVpnAction.RESTORE_VPN -> {
                    val reason = if (result.transport == NetworkTransport.CELLULAR) {
                        "Мобильная сеть"
                    } else {
                        "Авто"
                    }
                    val wasSlotStopped = _runtimeState.value.activeMode == ClashMode.VPN_SLOT_OFF ||
                        settings.wifiVpnDisableMode == WifiVpnDisableMode.STOP_SLOT
                    if (wasSlotStopped) {
                        val started = startVpnSlotLocked(
                            settings = settings,
                            reasonPrefix = reason,
                        )
                        vpnToggled = true
                        vpnStartedOrRestored = started || _pendingVpnQuickAction.value != null
                    } else {
                        vpnStartedOrRestored = restoreCoreModeLocked(
                            settings = settings,
                            reasonPrefix = reason,
                            closeConnections = settings.closeConnectionsOnSwitch && settings.rules.isEmpty(),
                        )
                    }
                }

                WifiVpnAction.NONE -> {
                    val onWifi = isWifiTransport(result.transport, result.status)
                    if (onWifi && settings.disableVpnOnWifi && isCurrentlyBypassed) {
                        val expectedMode = if (settings.wifiVpnDisableMode == WifiVpnDisableMode.STOP_SLOT) {
                            ClashMode.VPN_SLOT_OFF
                        } else {
                            ClashMode.DIRECT_WIFI
                        }
                        _runtimeState.update {
                            it.copy(
                                activeMode = expectedMode,
                                pendingMode = null,
                                pendingStreak = 0,
                                requiredDebounce = debounce,
                            )
                        }
                        return ProbeOutcome()
                    }
                }
            }

            if (settings.rules.isEmpty()) {
                _runtimeState.update {
                    it.copy(
                        pendingMode = null,
                        pendingStreak = 0,
                        requiredDebounce = debounce,
                    )
                }
                return ProbeOutcome(
                    vpnToggled = vpnToggled,
                    vpnStartedOrRestored = vpnStartedOrRestored,
                )
            }

            val current = _runtimeState.value
            val decision = evaluateDebounceStep(
                probeStatus = result.status,
                currentActiveMode = current.activeMode,
                currentPendingMode = current.pendingMode,
                currentPendingStreak = current.pendingStreak,
                debounceCount = debounce,
                switchToNormalOnWifi = settings.switchToNormalOnWifi,
            )

            _runtimeState.update {
                it.copy(
                    pendingMode = decision.nextPendingMode,
                    pendingStreak = decision.nextPendingStreak,
                    requiredDebounce = debounce,
                )
            }

            val targetMode = decision.modeToSwitchNow
            if (targetMode != null) {
                val reason = if (result.status == WhitelistStatus.WIFI_STANDBY) {
                    "Wi-Fi"
                } else {
                    "Авто"
                }
                executeSwitchLocked(
                    settings = settings,
                    targetMode = targetMode,
                    reasonPrefix = reason,
                )
            }
            return ProbeOutcome(
                vpnToggled = vpnToggled,
                vpnStartedOrRestored = vpnStartedOrRestored,
            )
    }

    suspend fun restoreVpnIfBypassed() {
        switchMutex.withLock {
            val settings = settingsStore.clashSettingsFlow.first()
            val currentMode = _runtimeState.value.activeMode
            val isBypassed = currentMode == ClashMode.DIRECT_WIFI ||
                currentMode == ClashMode.VPN_SLOT_OFF ||
                settings.vpnBypassedForWifi
            if (!isBypassed) return

            if (currentMode == ClashMode.VPN_SLOT_OFF ||
                settings.wifiVpnDisableMode == WifiVpnDisableMode.STOP_SLOT
            ) {
                startVpnSlotLocked(settings = settings, reasonPrefix = "Настройка")
            } else {
                restoreCoreModeLocked(
                    settings = settings,
                    reasonPrefix = "Настройка",
                    closeConnections = settings.closeConnectionsOnSwitch,
                )
            }
        }
    }

    suspend fun switchManually(targetMode: ClashMode) {
        if (targetMode == ClashMode.STANDBY) return
        switchMutex.withLock {
            val settings = settingsStore.clashSettingsFlow.first()
            when (targetMode) {
                ClashMode.VPN_SLOT_OFF -> {
                    stopVpnSlotLocked(
                        settings = settings,
                        reasonPrefix = "Вручную",
                        alsoSwitchRulesToNormal = false,
                    )
                    return
                }

                ClashMode.DIRECT_WIFI -> {
                    enableDirectModeLocked(
                        settings = settings,
                        reasonPrefix = "Вручную",
                        alsoSwitchRulesToNormal = false,
                    )
                    return
                }

                ClashMode.NORMAL,
                ClashMode.WHITELIST,
                -> {
                    val currentMode = _runtimeState.value.activeMode
                    val wasSlotStopped = currentMode == ClashMode.VPN_SLOT_OFF ||
                        (settings.vpnBypassedForWifi && settings.wifiVpnDisableMode == WifiVpnDisableMode.STOP_SLOT)
                    val wasDirect = currentMode == ClashMode.DIRECT_WIFI ||
                        (settings.vpnBypassedForWifi && settings.wifiVpnDisableMode == WifiVpnDisableMode.DIRECT_API)

                    if (wasSlotStopped) {
                        val started = startVpnSlotLocked(
                            settings = settings,
                            reasonPrefix = "Вручную",
                        )
                        if (!started || (settings.rules.isEmpty() && targetMode == ClashMode.NORMAL)) {
                            return
                        }
                    } else if (wasDirect) {
                        val restored = restoreCoreModeLocked(
                            settings = settings,
                            reasonPrefix = "Вручную",
                            closeConnections = settings.closeConnectionsOnSwitch && settings.rules.isEmpty(),
                        )
                        if (!restored || (settings.rules.isEmpty() && targetMode == ClashMode.NORMAL)) {
                            return
                        }
                    }

                    if (settings.rules.isEmpty()) {
                        _runtimeState.update {
                            it.copy(
                                lastError = "Добавьте хотя бы одно правило группы",
                                isSwitching = false,
                            )
                        }
                        return
                    }

                    executeSwitchLocked(
                        settings = settings,
                        targetMode = targetMode,
                        reasonPrefix = "Вручную",
                    )
                }

                ClashMode.STANDBY -> Unit
            }
        }
    }

    suspend fun startVpnSlotManually(): Boolean {
        return switchMutex.withLock {
            val settings = settingsStore.clashSettingsFlow.first()
            startVpnSlotLocked(settings = settings, reasonPrefix = "Вручную")
        }
    }

    private fun reconcilePendingQuickActionLocked() {
        val pending = _pendingVpnQuickAction.value ?: return
        val slotActive = networkInspector.isAnyVpnSlotActive()
        if (slotActive == pending.expectSlotActiveAfterTap) {
            _pendingVpnQuickAction.value = null
            _runtimeState.update { it.copy(lastError = null) }
        }
    }

    private suspend fun stopVpnSlotLocked(
        settings: ClashMiSettings,
        reasonPrefix: String,
        alsoSwitchRulesToNormal: Boolean,
    ): Boolean {
        _runtimeState.update {
            it.copy(
                isSwitching = true,
                lastError = null,
                pendingMode = null,
                pendingStreak = 0,
                requiredDebounce = settings.debounceCount,
            )
        }

        // If VPN slot is already off, just mark state cleanly without spamming Clash Mi
        if (!networkInspector.isAnyVpnSlotActive()) {
            settingsStore.updateClashWifiBypassState(bypassed = true)
            _pendingVpnQuickAction.value = null
            _runtimeState.update {
                it.copy(
                    activeMode = ClashMode.VPN_SLOT_OFF,
                    isSwitching = false,
                    lastSwitchAtMs = System.currentTimeMillis(),
                    lastSwitchSummary = "$reasonPrefix → Слот VPN уже выключен",
                    lastError = null,
                )
            }
            return false
        }

        // Reset proxy rules to normal before stopping the core so next cellular connect starts clean
        if (alsoSwitchRulesToNormal && settings.rules.isNotEmpty()) {
            for (rule in settings.rules) {
                apiClient.switchProxy(settings.apiUrl, settings.secret, rule.groupName, rule.normalProxy)
            }
        }

        val wasInForeground = appForegroundTracker.isAppInForeground
        val trigger = vpnSlotController.triggerDisconnect()
        if (trigger.resolvedIntent == null) {
            _pendingVpnQuickAction.value = null
            _runtimeState.update {
                it.copy(
                    isSwitching = false,
                    lastError = trigger.errorMessage ?: "Не найден Clash Mi",
                )
            }
            return false
        }

        val clientName = trigger.clientLabel ?: "Clash Mi"
        settingsStore.updateClashWifiBypassState(bypassed = true)

        // Wait briefly to verify whether the Android VPN slot actually shut down, then restore our window
        var stillActive = true
        repeat(2) { attempt ->
            delay(if (attempt == 0) 400L else 500L)
            stillActive = networkInspector.isAnyVpnSlotActive()
            if (!stillActive) return@repeat
        }
        if (trigger.dispatched && wasInForeground && !appForegroundTracker.isAppInForeground) {
            vpnSlotController.bringAppToFront()
        }
        if (stillActive) {
            delay(650L)
            stillActive = networkInspector.isAnyVpnSlotActive()
        }

        if (!stillActive) {
            _pendingVpnQuickAction.value = null
            _runtimeState.update {
                it.copy(
                    activeMode = ClashMode.VPN_SLOT_OFF,
                    isSwitching = false,
                    lastSwitchAtMs = System.currentTimeMillis(),
                    lastSwitchSummary = "$reasonPrefix → Слот VPN выключен ($clientName)",
                    lastError = null,
                )
            }
        } else {
            _pendingVpnQuickAction.value = SilentNotificationHelper.VpnQuickAction(
                label = "Выкл VPN",
                intent = trigger.resolvedIntent,
                expectSlotActiveAfterTap = false,
            )
            _runtimeState.update {
                it.copy(
                    activeMode = ClashMode.VPN_SLOT_OFF,
                    isSwitching = false,
                    lastSwitchAtMs = System.currentTimeMillis(),
                    lastSwitchSummary = "$reasonPrefix → Запрос отключения ($clientName)",
                    lastError = trigger.errorMessage ?: "Слот VPN ещё активен — нажмите «Выкл VPN» в уведомлении или разрешите фон для БС Монитор",
                )
            }
        }
        return trigger.dispatched
    }

    private suspend fun startVpnSlotLocked(
        settings: ClashMiSettings,
        reasonPrefix: String,
    ): Boolean {
        _runtimeState.update {
            it.copy(
                isSwitching = true,
                lastError = null,
            )
        }

        if (networkInspector.isAnyVpnSlotActive()) {
            settingsStore.updateClashWifiBypassState(bypassed = false)
            _pendingVpnQuickAction.value = null
            val nextMode = if (settings.rules.isEmpty()) ClashMode.NORMAL else ClashMode.STANDBY
            _runtimeState.update {
                it.copy(
                    activeMode = nextMode,
                    isSwitching = false,
                    lastSwitchAtMs = System.currentTimeMillis(),
                    lastSwitchSummary = "$reasonPrefix → Слот VPN уже включён",
                    lastError = null,
                )
            }
            return true
        }

        val wasInForeground = appForegroundTracker.isAppInForeground
        val trigger = vpnSlotController.triggerConnect()
        if (trigger.resolvedIntent == null) {
            _pendingVpnQuickAction.value = null
            _runtimeState.update {
                it.copy(
                    isSwitching = false,
                    lastError = trigger.errorMessage ?: "Не найден Clash Mi",
                )
            }
            return false
        }

        val clientName = trigger.clientLabel ?: "Clash Mi"
        settingsStore.updateClashWifiBypassState(bypassed = false)

        // Wait briefly for Clash Mi VpnService to bring TUN up, then restore our window if needed
        var isActiveNow = false
        repeat(2) { attempt ->
            delay(if (attempt == 0) 450L else 500L)
            isActiveNow = networkInspector.isAnyVpnSlotActive()
            if (isActiveNow) return@repeat
        }
        if (trigger.dispatched && wasInForeground && !appForegroundTracker.isAppInForeground) {
            vpnSlotController.bringAppToFront()
        }
        if (!isActiveNow) {
            delay(700L)
            isActiveNow = networkInspector.isAnyVpnSlotActive()
        }
        val nextMode = if (settings.rules.isEmpty()) ClashMode.NORMAL else ClashMode.STANDBY

        if (isActiveNow) {
            _pendingVpnQuickAction.value = null
            _runtimeState.update {
                it.copy(
                    activeMode = nextMode,
                    isSwitching = false,
                    lastSwitchAtMs = System.currentTimeMillis(),
                    lastSwitchSummary = "$reasonPrefix → Слот VPN включён ($clientName)",
                    lastError = null,
                )
            }
            return true
        } else {
            _pendingVpnQuickAction.value = SilentNotificationHelper.VpnQuickAction(
                label = "Вкл VPN",
                intent = trigger.resolvedIntent,
                expectSlotActiveAfterTap = true,
            )
            _runtimeState.update {
                it.copy(
                    activeMode = nextMode,
                    isSwitching = false,
                    lastSwitchAtMs = System.currentTimeMillis(),
                    lastSwitchSummary = "$reasonPrefix → Запрос включения ($clientName)",
                    lastError = "Если слот VPN не поднялся из фона — нажмите «Вкл VPN» в уведомлении",
                )
            }
            return false
        }
    }

    private suspend fun enableDirectModeLocked(
        settings: ClashMiSettings,
        reasonPrefix: String,
        alsoSwitchRulesToNormal: Boolean,
    ) {
        _runtimeState.update {
            it.copy(
                isSwitching = true,
                lastError = null,
                pendingMode = null,
                pendingStreak = 0,
                requiredDebounce = settings.debounceCount,
            )
        }

        val modeToRemember = when (val currentModeRes = apiClient.fetchCoreMode(settings.apiUrl, settings.secret)) {
            is ClashMiApiClient.ApiResult.Success -> {
                val raw = currentModeRes.data.lowercase()
                if (raw == "rule" || raw == "global") raw else settings.savedCoreModeBeforeWifi
            }
            is ClashMiApiClient.ApiResult.Failure -> settings.savedCoreModeBeforeWifi
        }

        when (val patchRes = apiClient.setCoreMode(settings.apiUrl, settings.secret, ClashMiSettings.DIRECT_CORE_MODE)) {
            is ClashMiApiClient.ApiResult.Failure -> {
                _runtimeState.update {
                    it.copy(
                        isSwitching = false,
                        lastError = "Direct (Wi-Fi): ${patchRes.message}",
                    )
                }
                return
            }
            is ClashMiApiClient.ApiResult.Success -> {
                settingsStore.updateClashWifiBypassState(
                    bypassed = true,
                    savedCoreMode = modeToRemember,
                )
            }
        }

        if (alsoSwitchRulesToNormal && settings.rules.isNotEmpty()) {
            for (rule in settings.rules) {
                apiClient.switchProxy(settings.apiUrl, settings.secret, rule.groupName, rule.normalProxy)
            }
        }

        var connectionsDropped = false
        if (settings.closeConnectionsOnSwitch) {
            val closeRes = apiClient.closeAllConnections(settings.apiUrl, settings.secret)
            connectionsDropped = closeRes is ClashMiApiClient.ApiResult.Success
        }

        val connSuffix = if (connectionsDropped) " · сокеты сброшены" else ""
        _pendingVpnQuickAction.value = null
        _runtimeState.update {
            it.copy(
                activeMode = ClashMode.DIRECT_WIFI,
                pendingMode = null,
                pendingStreak = 0,
                isSwitching = false,
                lastSwitchAtMs = System.currentTimeMillis(),
                lastSwitchSummary = "$reasonPrefix → Без VPN (Direct)$connSuffix",
                lastError = null,
            )
        }
    }

    private suspend fun restoreCoreModeLocked(
        settings: ClashMiSettings,
        reasonPrefix: String,
        closeConnections: Boolean,
    ): Boolean {
        _runtimeState.update {
            it.copy(
                isSwitching = true,
                lastError = null,
            )
        }

        val restoreMode = ClashMiSettings.sanitizeRestoreCoreMode(settings.savedCoreModeBeforeWifi)
        when (val patchRes = apiClient.setCoreMode(settings.apiUrl, settings.secret, restoreMode)) {
            is ClashMiApiClient.ApiResult.Failure -> {
                _runtimeState.update {
                    it.copy(
                        isSwitching = false,
                        lastError = "Возврат VPN ($restoreMode): ${patchRes.message}",
                    )
                }
                return false
            }
            is ClashMiApiClient.ApiResult.Success -> {
                settingsStore.updateClashWifiBypassState(bypassed = false)
            }
        }

        var connectionsDropped = false
        if (closeConnections) {
            val closeRes = apiClient.closeAllConnections(settings.apiUrl, settings.secret)
            connectionsDropped = closeRes is ClashMiApiClient.ApiResult.Success
        }

        val connSuffix = if (connectionsDropped) " · сокеты сброшены" else ""
        val nextMode = if (settings.rules.isEmpty()) ClashMode.NORMAL else ClashMode.STANDBY
        _pendingVpnQuickAction.value = null
        _runtimeState.update {
            it.copy(
                activeMode = nextMode,
                pendingMode = null,
                pendingStreak = 0,
                isSwitching = false,
                lastSwitchAtMs = System.currentTimeMillis(),
                lastSwitchSummary = "$reasonPrefix → VPN вкл ($restoreMode)$connSuffix",
                lastError = null,
            )
        }
        return true
    }

    private suspend fun executeSwitchLocked(
        settings: ClashMiSettings,
        targetMode: ClashMode,
        reasonPrefix: String,
    ) {
        _runtimeState.update {
            it.copy(
                isSwitching = true,
                lastError = null,
                pendingMode = null,
                pendingStreak = 0,
                requiredDebounce = settings.debounceCount,
            )
        }

        var succeededCount = 0
        val errors = mutableListOf<String>()

        for (rule in settings.rules) {
            val targetProxy = when (targetMode) {
                ClashMode.NORMAL -> rule.normalProxy
                ClashMode.WHITELIST -> rule.whitelistProxy
                ClashMode.DIRECT_WIFI,
                ClashMode.VPN_SLOT_OFF,
                ClashMode.STANDBY,
                -> continue
            }
            when (val res = apiClient.switchProxy(settings.apiUrl, settings.secret, rule.groupName, targetProxy)) {
                is ClashMiApiClient.ApiResult.Success -> succeededCount++
                is ClashMiApiClient.ApiResult.Failure -> errors.add("${rule.groupName}: ${res.message}")
            }
        }

        var connectionsDropped = false
        if (succeededCount > 0 && settings.closeConnectionsOnSwitch) {
            val closeRes = apiClient.closeAllConnections(settings.apiUrl, settings.secret)
            connectionsDropped = closeRes is ClashMiApiClient.ApiResult.Success
        }

        val now = System.currentTimeMillis()
        val modeLabel = if (targetMode == ClashMode.WHITELIST) "Режим БС" else "Обычный режим"

        if (succeededCount == settings.rules.size) {
            val connSuffix = if (connectionsDropped) " · сокеты сброшены" else ""
            _runtimeState.update {
                it.copy(
                    activeMode = targetMode,
                    pendingMode = null,
                    pendingStreak = 0,
                    isSwitching = false,
                    lastSwitchAtMs = now,
                    lastSwitchSummary = "$reasonPrefix → $modeLabel ($succeededCount/${settings.rules.size})$connSuffix",
                    lastError = null,
                )
            }
        } else if (succeededCount > 0) {
            _runtimeState.update {
                it.copy(
                    activeMode = targetMode,
                    pendingMode = null,
                    pendingStreak = 0,
                    isSwitching = false,
                    lastSwitchAtMs = now,
                    lastSwitchSummary = "$reasonPrefix → $modeLabel ($succeededCount/${settings.rules.size})",
                    lastError = errors.firstOrNull(),
                )
            }
        } else {
            _runtimeState.update {
                it.copy(
                    isSwitching = false,
                    lastError = errors.firstOrNull() ?: "Не удалось переключить группы",
                )
            }
        }
    }

    enum class WifiVpnAction {
        ENABLE_DIRECT,
        RESTORE_VPN,
        NONE,
    }

    data class DebounceDecision(
        val nextPendingMode: ClashMode?,
        val nextPendingStreak: Int,
        val modeToSwitchNow: ClashMode?,
    )

    companion object {
        fun isWifiTransport(
            transport: NetworkTransport,
            probeStatus: WhitelistStatus,
        ): Boolean {
            return transport == NetworkTransport.WIFI ||
                (probeStatus == WhitelistStatus.WIFI_STANDBY && transport != NetworkTransport.ETHERNET)
        }

        fun evaluateWifiVpnBypass(
            transport: NetworkTransport,
            probeStatus: WhitelistStatus,
            disableVpnOnWifi: Boolean,
            isCurrentlyBypassed: Boolean,
        ): WifiVpnAction {
            val onWifi = isWifiTransport(transport, probeStatus)
            return when {
                onWifi -> when {
                    disableVpnOnWifi && !isCurrentlyBypassed -> WifiVpnAction.ENABLE_DIRECT
                    !disableVpnOnWifi && isCurrentlyBypassed -> WifiVpnAction.RESTORE_VPN
                    else -> WifiVpnAction.NONE
                }

                transport == NetworkTransport.CELLULAR || transport == NetworkTransport.ETHERNET -> {
                    if (isCurrentlyBypassed) WifiVpnAction.RESTORE_VPN else WifiVpnAction.NONE
                }

                else -> WifiVpnAction.NONE
            }
        }

        fun evaluateDebounceStep(
            probeStatus: WhitelistStatus,
            currentActiveMode: ClashMode,
            currentPendingMode: ClashMode?,
            currentPendingStreak: Int,
            debounceCount: Int,
            switchToNormalOnWifi: Boolean,
        ): DebounceDecision {
            val required = debounceCount.coerceIn(
                ClashMiSettings.MIN_DEBOUNCE,
                ClashMiSettings.MAX_DEBOUNCE,
            )

            return when (probeStatus) {
                WhitelistStatus.WHITELIST_ACTIVE -> handleDebouncedTarget(
                    desiredMode = ClashMode.WHITELIST,
                    currentActiveMode = currentActiveMode,
                    currentPendingMode = currentPendingMode,
                    currentPendingStreak = currentPendingStreak,
                    required = required,
                )

                WhitelistStatus.NO_WHITELIST -> handleDebouncedTarget(
                    desiredMode = ClashMode.NORMAL,
                    currentActiveMode = currentActiveMode,
                    currentPendingMode = currentPendingMode,
                    currentPendingStreak = currentPendingStreak,
                    required = required,
                )

                WhitelistStatus.WIFI_STANDBY -> {
                    if (switchToNormalOnWifi && currentActiveMode != ClashMode.NORMAL) {
                        DebounceDecision(
                            nextPendingMode = null,
                            nextPendingStreak = 0,
                            modeToSwitchNow = ClashMode.NORMAL,
                        )
                    } else {
                        DebounceDecision(
                            nextPendingMode = null,
                            nextPendingStreak = 0,
                            modeToSwitchNow = null,
                        )
                    }
                }

                WhitelistStatus.INTERNET_DOWN,
                WhitelistStatus.NO_NETWORK,
                WhitelistStatus.CHECKING,
                WhitelistStatus.IDLE,
                -> DebounceDecision(
                    nextPendingMode = null,
                    nextPendingStreak = 0,
                    modeToSwitchNow = null,
                )
            }
        }

        private fun handleDebouncedTarget(
            desiredMode: ClashMode,
            currentActiveMode: ClashMode,
            currentPendingMode: ClashMode?,
            currentPendingStreak: Int,
            required: Int,
        ): DebounceDecision {
            if (currentActiveMode == desiredMode) {
                return DebounceDecision(
                    nextPendingMode = null,
                    nextPendingStreak = 0,
                    modeToSwitchNow = null,
                )
            }
            val nextStreak = if (currentPendingMode == desiredMode) currentPendingStreak + 1 else 1
            return if (nextStreak >= required) {
                DebounceDecision(
                    nextPendingMode = null,
                    nextPendingStreak = 0,
                    modeToSwitchNow = desiredMode,
                )
            } else {
                DebounceDecision(
                    nextPendingMode = desiredMode,
                    nextPendingStreak = nextStreak,
                    modeToSwitchNow = null,
                )
            }
        }
    }
}
