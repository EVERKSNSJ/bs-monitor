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
            while (isActive) {
                val settings = repository.settingsFlow.first()
                executeProbeCycle(settings)

                val waitMs = settings.intervalSeconds.coerceIn(15, 600) * 1_000L
                val nextAt = System.currentTimeMillis() + waitMs
                repository.updateNextCheckAt(nextAt)

                // Wait for the configured interval, or wake immediately if user taps "Check now"
                // or switches network transport.
                withTimeoutOrNull(waitMs) {
                    wakeTrigger.receive()
                }
            }
        }
    }

    private suspend fun executeProbeCycle(settings: MonitorSettings) {
        probeMutex.withLock {
            repository.updateNetworkSnapshot(networkInspector.currentSnapshot())
            repository.setCheckingNow(true)
            val result = probeEngine.runProbe(settings)
            repository.recordProbeResult(result)
            repository.updateNetworkSnapshot(networkInspector.currentSnapshot())
            val actionBefore = clashController.pendingVpnQuickAction.value
            notificationHelper.postSilentUpdate(result, actionBefore)
            BsMonitorTileService.requestTileSync(this)
            clashController.onProbeResult(result)
            val actionAfter = clashController.pendingVpnQuickAction.value
            if (actionAfter != actionBefore) {
                notificationHelper.postSilentUpdate(result, actionAfter)
            }
        }
    }

    private fun onNetworkChanged() {
        val previous = repository.liveState.value.currentNetwork
        val updated = networkInspector.currentSnapshot()
        repository.updateNetworkSnapshot(updated)

        if (previous.transport != updated.transport ||
            previous.isVpnActiveForApp != updated.isVpnActiveForApp
        ) {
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
