package com.example.data

import com.example.data.local.CheckLogDao
import com.example.data.local.CheckLogEntity
import com.example.data.model.AppTheme
import com.example.data.model.MonitorLiveState
import com.example.data.model.MonitorSettings
import com.example.data.model.NetworkSnapshot
import com.example.data.model.ProbeResult
import com.example.data.model.WhitelistStatus
import com.example.data.prefs.SettingsStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update

class MonitorRepository(
    private val checkLogDao: CheckLogDao,
    private val settingsStore: SettingsStore,
) {
    private val _liveState = MutableStateFlow(MonitorLiveState())
    val liveState: StateFlow<MonitorLiveState> = _liveState.asStateFlow()

    val settingsFlow: Flow<MonitorSettings> = settingsStore.settingsFlow
    val recentLogsFlow: Flow<List<CheckLogEntity>> = checkLogDao.observeRecentLogs(500)

    fun setServiceRunning(running: Boolean) {
        _liveState.update { current ->
            current.copy(
                isServiceRunning = running,
                nextCheckAtMs = if (running) current.nextCheckAtMs else null,
                isCheckingNow = if (running) current.isCheckingNow else false,
                checksInSession = if (running) current.checksInSession else 0,
            )
        }
    }

    fun setCheckingNow(checking: Boolean) {
        _liveState.update { it.copy(isCheckingNow = checking) }
    }

    fun updateNetworkSnapshot(snapshot: NetworkSnapshot) {
        _liveState.update { it.copy(currentNetwork = snapshot) }
    }

    fun updateNextCheckAt(timestampMs: Long?) {
        _liveState.update { it.copy(nextCheckAtMs = timestampMs) }
    }

    suspend fun recordProbeResult(result: ProbeResult) {
        val loggingEnabled = settingsStore.settingsFlow.first().loggingEnabled
        if (loggingEnabled) {
            val previousLog = checkLogDao.getLatestLog()
            val isChange = previousLog != null &&
                previousLog.status != result.status.name &&
                (result.status == WhitelistStatus.NO_WHITELIST ||
                    result.status == WhitelistStatus.WHITELIST_ACTIVE ||
                    result.status == WhitelistStatus.INTERNET_DOWN)

            checkLogDao.insertLog(
                CheckLogEntity(
                    timestampMs = result.timestampMs,
                    status = result.status.name,
                    transport = result.transport.name,
                    targetHost = result.targetHost,
                    latencyMs = result.latencyMs,
                    baselineHost = result.baselineHost,
                    baselineLatencyMs = result.baselineLatencyMs,
                    baselineReachable = result.baselineReachable,
                    isVpnDetected = result.isVpnActiveForApp,
                    isStatusChange = isChange,
                    detail = result.detail,
                )
            )
            checkLogDao.pruneOldLogs(500)
        }

        _liveState.update { current ->
            current.copy(
                isCheckingNow = false,
                lastResult = result,
                checksInSession = current.checksInSession + 1,
            )
        }
    }

    suspend fun clearHistory() {
        checkLogDao.clearAll()
    }

    suspend fun updateTargetHost(host: String) = settingsStore.updateTargetHost(host)
    suspend fun updateBaselineHost(host: String) = settingsStore.updateBaselineHost(host)
    suspend fun updateIntervalSeconds(seconds: Int) = settingsStore.updateIntervalSeconds(seconds)
    suspend fun updateTimeoutSeconds(seconds: Int) = settingsStore.updateTimeoutSeconds(seconds)
    suspend fun updateMobileOnly(enabled: Boolean) = settingsStore.updateMobileOnly(enabled)
    suspend fun updateAutoStartOnBoot(enabled: Boolean) = settingsStore.updateAutoStartOnBoot(enabled)
    suspend fun updateLoggingEnabled(enabled: Boolean) = settingsStore.updateLoggingEnabled(enabled)
    suspend fun updateAppTheme(theme: AppTheme) = settingsStore.updateAppTheme(theme)
    suspend fun updateAutoCheckUpdates(enabled: Boolean) = settingsStore.updateAutoCheckUpdates(enabled)
    suspend fun updateSkippedUpdateTag(tag: String?) = settingsStore.updateSkippedUpdateTag(tag)
}
