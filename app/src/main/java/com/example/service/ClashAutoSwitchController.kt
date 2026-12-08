package com.example.service

import com.example.data.model.ClashMiSettings
import com.example.data.model.ClashMode
import com.example.data.model.ClashRuntimeState
import com.example.data.model.ProbeResult
import com.example.data.model.WhitelistStatus
import com.example.data.prefs.SettingsStore
import com.example.network.ClashMiApiClient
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
) {
    private val switchMutex = Mutex()

    private val _runtimeState = MutableStateFlow(ClashRuntimeState())
    val runtimeState: StateFlow<ClashRuntimeState> = _runtimeState.asStateFlow()

    suspend fun onProbeResult(result: ProbeResult) {
        switchMutex.withLock {
            val settings = settingsStore.clashSettingsFlow.first()
            val debounce = settings.debounceCount.coerceIn(
                ClashMiSettings.MIN_DEBOUNCE,
                ClashMiSettings.MAX_DEBOUNCE,
            )

            if (!settings.enabled || settings.rules.isEmpty()) {
                _runtimeState.update {
                    it.copy(
                        pendingMode = null,
                        pendingStreak = 0,
                        requiredDebounce = debounce,
                    )
                }
                return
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
        }
    }

    suspend fun switchManually(targetMode: ClashMode) {
        if (targetMode == ClashMode.STANDBY) return
        switchMutex.withLock {
            val settings = settingsStore.clashSettingsFlow.first()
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
                ClashMode.STANDBY -> continue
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

    data class DebounceDecision(
        val nextPendingMode: ClashMode?,
        val nextPendingStreak: Int,
        val modeToSwitchNow: ClashMode?,
    )

    companion object {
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
