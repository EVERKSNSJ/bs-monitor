package com.example.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.BsMonitorApplication
import com.example.data.MonitorRepository
import com.example.data.model.MonitorSettings
import com.example.data.model.NetworkTransport
import com.example.network.DirectProbeEngine
import com.example.network.NetworkInspector
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

class MonitoringService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val probeMutex = Mutex()
    private val wakeTrigger = Channel<Unit>(Channel.CONFLATED)

    private lateinit var repository: MonitorRepository
    private lateinit var probeEngine: DirectProbeEngine
    private lateinit var networkInspector: NetworkInspector
    private lateinit var notificationHelper: SilentNotificationHelper
    private lateinit var clashController: ClashAutoSwitchController

    private var monitoringJob: Job? = null
    private var networkCallbackRegistered = false
    @Volatile
    private var ignoreVpnChangeUntilMs: Long = 0L

    private data class ProbeCycleSummary(
        val probeTransport: NetworkTransport,
        val vpnStartedOrRestored: Boolean,
    )

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            onNetworkChanged()
        }

        override fun onLost(network: Network) {
            onNetworkChanged()
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            onNetworkChanged()
        }
    }

    override fun onCreate() {
        super.onCreate()
        val container = (application as BsMonitorApplication).container
        repository = container.repository
        probeEngine = container.probeEngine
        networkInspector = container.networkInspector
        notificationHelper = container.notificationHelper
        clashController = container.clashAutoSwitchController
        notificationHelper.ensureSilentChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopMonitoring()
                return START_NOT_STICKY
            }
            ACTION_REPOST_NOTIFICATION -> {
                if (monitoringJob?.isActive == true) {
                    val lastResult = repository.liveState.value.lastResult
                    if (lastResult != null) {
                        notificationHelper.postSilentUpdate(
                            result = lastResult,
                            vpnQuickAction = clashController.pendingVpnQuickAction.value,
                        )
                    } else {
                        notificationHelper.postStartingNotification()
                    }
                }
                return START_STICKY
            }
            ACTION_CHECK_NOW -> {
                if (monitoringJob?.isActive == true) {
                    wakeTrigger.trySend(Unit)
                } else {
                    startMonitoring()
                }
            }
            else -> {
                startMonitoring()
            }
        }
        return START_STICKY
    }

    private fun startMonitoring() {
        val lastResult = repository.liveState.value.lastResult
        val initialNotification = if (lastResult != null) {
            notificationHelper.buildStatusNotification(lastResult)
        } else {
            notificationHelper.buildStartingNotification()
        }

        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }

        ServiceCompat.startForeground(
            this,
            SilentNotificationHelper.NOTIFICATION_ID,
            initialNotification,
            serviceType,
        )

        repository.setServiceRunning(true)
        BsMonitorTileService.requestTileSync(this)

        if (!networkCallbackRegistered) {
            networkInspector.registerNetworkCallback(networkCallback)
            networkCallbackRegistered = true
        }

        if (monitoringJob?.isActive == true) {
            wakeTrigger.trySend(Unit)
            return
        }

        monitoringJob = serviceScope.launch {
            var isFollowUpCycle = false
            while (isActive) {
                val settings = repository.settingsFlow.first()
                val transportBeforeCycle = networkInspector.currentSnapshot().transport
                val previousTransport = repository.liveState.value.lastResult?.transport

                val cycleSummary = executeProbeCycle(settings)
                val scheduleFollowUp = shouldScheduleMobileFollowUpCheck(
                    previousTransport = previousTransport,
                    currentTransport = cycleSummary.probeTransport,
                    vpnRestoredThisCycle = cycleSummary.vpnStartedOrRestored,
                    isFollowUpCycle = isFollowUpCycle,
                )

                // Drain wake signals triggered by our own VPN slot start/stop during executeProbeCycle
                while (wakeTrigger.tryReceive().isSuccess) {}
                val transportAfterCycle = networkInspector.currentSnapshot().transport

                val waitMs = when {
                    transportAfterCycle != transportBeforeCycle -> 0L
                    scheduleFollowUp -> FOLLOW_UP_MOBILE_CHECK_DELAY_MS
                    else -> settings.intervalSeconds.coerceIn(15, 600) * 1_000L
                }

                if (waitMs == 0L) {
                    isFollowUpCycle = false
                    continue
                }

                isFollowUpCycle = scheduleFollowUp
                val nextAt = System.currentTimeMillis() + waitMs
                repository.updateNextCheckAt(nextAt)

                // Wait for the configured interval (or 3s mobile follow-up), or wake immediately
                // if user taps "Check now" or switches network transport.
                val wokenEarly = withTimeoutOrNull(waitMs) {
                    wakeTrigger.receive()
                } != null
                if (wokenEarly) {
                    isFollowUpCycle = false
                }
            }
        }
    }

    private suspend fun executeProbeCycle(settings: MonitorSettings): ProbeCycleSummary {
        return probeMutex.withLock {
            repository.updateNetworkSnapshot(networkInspector.currentSnapshot())
            repository.setCheckingNow(true)
            val result = probeEngine.runProbe(settings)
            repository.recordProbeResult(result)
            repository.updateNetworkSnapshot(networkInspector.currentSnapshot())
            val actionBefore = clashController.pendingVpnQuickAction.value
            notificationHelper.postSilentUpdate(result, actionBefore)
            BsMonitorTileService.requestTileSync(this)
            val outcome = clashController.onProbeResult(result)
            if (outcome.vpnToggled || outcome.vpnStartedOrRestored) {
                ignoreVpnChangeUntilMs = System.currentTimeMillis() + 4_000L
            }
            repository.updateNetworkSnapshot(networkInspector.currentSnapshot())
            val actionAfter = clashController.pendingVpnQuickAction.value
            if (actionAfter != actionBefore) {
                notificationHelper.postSilentUpdate(result, actionAfter)
            }
            ProbeCycleSummary(
                probeTransport = result.transport,
                vpnStartedOrRestored = outcome.vpnStartedOrRestored,
            )
        }
    }

    private fun onNetworkChanged() {
        val previous = repository.liveState.value.currentNetwork
        val updated = networkInspector.currentSnapshot()
        repository.updateNetworkSnapshot(updated)

        val transportChanged = previous.transport != updated.transport
        val vpnChanged = previous.isVpnActiveForApp != updated.isVpnActiveForApp &&
            System.currentTimeMillis() >= ignoreVpnChangeUntilMs

        if (transportChanged || vpnChanged) {
            wakeTrigger.trySend(Unit)
        }
    }

    private fun stopMonitoring() {
        monitoringJob?.cancel()
        monitoringJob = null
        if (networkCallbackRegistered) {
            networkInspector.unregisterNetworkCallback(networkCallback)
            networkCallbackRegistered = false
        }
        repository.setServiceRunning(false)
        BsMonitorTileService.requestTileSync(this)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (networkCallbackRegistered) {
            networkInspector.unregisterNetworkCallback(networkCallback)
            networkCallbackRegistered = false
        }
        repository.setServiceRunning(false)
        BsMonitorTileService.requestTileSync(this)
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.example.action.START_MONITORING"
        const val ACTION_STOP = "com.example.action.STOP_MONITORING"
        const val ACTION_CHECK_NOW = "com.example.action.CHECK_NOW"
        const val ACTION_REPOST_NOTIFICATION = "com.example.action.REPOST_NOTIFICATION"
        const val FOLLOW_UP_MOBILE_CHECK_DELAY_MS = 3_000L

        fun shouldScheduleMobileFollowUpCheck(
            previousTransport: NetworkTransport?,
            currentTransport: NetworkTransport,
            vpnRestoredThisCycle: Boolean,
            isFollowUpCycle: Boolean,
        ): Boolean {
            if (isFollowUpCycle) return false
            if (currentTransport != NetworkTransport.CELLULAR) return false
            return previousTransport != NetworkTransport.CELLULAR || vpnRestoredThisCycle
        }

        fun start(context: Context) {
            val intent = Intent(context, MonitoringService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun checkNow(context: Context) {
            val intent = Intent(context, MonitoringService::class.java).apply {
                action = ACTION_CHECK_NOW
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, MonitoringService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
