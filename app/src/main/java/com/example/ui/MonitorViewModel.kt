package com.example.ui

import android.app.Application
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.viewModelScope
import com.example.BsMonitorApplication
import com.example.data.MonitorRepository
import com.example.data.local.CheckLogEntity
import com.example.data.model.AppTheme
import com.example.data.model.MonitorLiveState
import com.example.data.model.MonitorSettings
import com.example.network.DirectProbeEngine
import com.example.network.NetworkInspector
import com.example.service.MonitoringService
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MonitorViewModel(
    application: Application,
    private val repository: MonitorRepository,
    private val probeEngine: DirectProbeEngine,
    private val networkInspector: NetworkInspector,
) : AndroidViewModel(application) {

    val liveState: StateFlow<MonitorLiveState> = repository.liveState

    val settings: StateFlow<MonitorSettings> = repository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MonitorSettings(),
    )

    val recentLogs: StateFlow<List<CheckLogEntity>> = repository.recentLogsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList(),
    )

    private val uiNetworkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = refreshNetworkSnapshot()
        override fun onLost(network: Network) = refreshNetworkSnapshot()
        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) =
            refreshNetworkSnapshot()
    }

    init {
        refreshNetworkSnapshot()
        networkInspector.registerNetworkCallback(uiNetworkCallback)
    }

    fun refreshNetworkSnapshot() {
        repository.updateNetworkSnapshot(networkInspector.currentSnapshot())
    }

    fun startMonitoring() {
        MonitoringService.start(getApplication())
    }

    fun stopMonitoring() {
        MonitoringService.stop(getApplication())
    }

    fun checkNow() {
        if (liveState.value.isServiceRunning) {
            MonitoringService.checkNow(getApplication())
        } else {
            viewModelScope.launch {
                repository.updateNetworkSnapshot(networkInspector.currentSnapshot())
                repository.setCheckingNow(true)
                val currentSettings = repository.settingsFlow.first()
                val result = probeEngine.runProbe(currentSettings)
                repository.recordProbeResult(result)
                repository.updateNetworkSnapshot(networkInspector.currentSnapshot())
            }
        }
    }

    fun updateTargetHost(host: String) {
        viewModelScope.launch {
            repository.updateTargetHost(host)
            if (liveState.value.isServiceRunning) {
                MonitoringService.checkNow(getApplication())
            }
        }
    }

    fun updateBaselineHost(host: String) {
        viewModelScope.launch {
            repository.updateBaselineHost(host)
            if (liveState.value.isServiceRunning) {
                MonitoringService.checkNow(getApplication())
            }
        }
    }

    fun updateIntervalSeconds(seconds: Int) {
        viewModelScope.launch {
            repository.updateIntervalSeconds(seconds)
            if (liveState.value.isServiceRunning) {
                MonitoringService.checkNow(getApplication())
            }
        }
    }

    fun updateTimeoutSeconds(seconds: Int) {
        viewModelScope.launch {
            repository.updateTimeoutSeconds(seconds)
        }
    }

    fun updateMobileOnly(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateMobileOnly(enabled)
            if (liveState.value.isServiceRunning) {
                MonitoringService.checkNow(getApplication())
            }
        }
    }

    fun updateAutoStartOnBoot(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateAutoStartOnBoot(enabled)
        }
    }

    fun updateLoggingEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateLoggingEnabled(enabled)
        }
    }

    fun updateAppTheme(theme: AppTheme) {
        viewModelScope.launch {
            repository.updateAppTheme(theme)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
        }
    }

    override fun onCleared() {
        networkInspector.unregisterNetworkCallback(uiNetworkCallback)
        super.onCleared()
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as BsMonitorApplication
                val container = app.container
                MonitorViewModel(
                    application = app,
                    repository = container.repository,
                    probeEngine = container.probeEngine,
                    networkInspector = container.networkInspector,
                )
            }
        }
    }
}
