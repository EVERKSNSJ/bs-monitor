package com.example

import android.app.Application
import com.example.data.MonitorRepository
import com.example.data.local.AppDatabase
import com.example.data.prefs.SettingsStore
import com.example.network.ClashMiApiClient
import com.example.network.DirectProbeEngine
import com.example.network.GitHubUpdateChecker
import com.example.network.NetworkInspector
import com.example.service.AppForegroundTracker
import com.example.service.ClashAutoSwitchController
import com.example.service.ClashVpnSlotController
import com.example.service.SilentNotificationHelper

class AppContainer(application: Application) {
    val appForegroundTracker: AppForegroundTracker = AppForegroundTracker()
    val database: AppDatabase = AppDatabase.getInstance(application)
    val settingsStore: SettingsStore = SettingsStore(application)
    val networkInspector: NetworkInspector = NetworkInspector(application)
    val probeEngine: DirectProbeEngine = DirectProbeEngine(networkInspector)
    val updateChecker: GitHubUpdateChecker = GitHubUpdateChecker()
    val clashApiClient: ClashMiApiClient = ClashMiApiClient()
    val clashVpnSlotController: ClashVpnSlotController = ClashVpnSlotController(application)
    val clashAutoSwitchController: ClashAutoSwitchController = ClashAutoSwitchController(
        settingsStore = settingsStore,
        apiClient = clashApiClient,
        vpnSlotController = clashVpnSlotController,
        networkInspector = networkInspector,
        appForegroundTracker = appForegroundTracker,
    )
    val notificationHelper: SilentNotificationHelper = SilentNotificationHelper(application)
    val repository: MonitorRepository = MonitorRepository(
        checkLogDao = database.checkLogDao(),
        settingsStore = settingsStore,
    )

    init {
        application.registerActivityLifecycleCallbacks(appForegroundTracker)
    }
}

class BsMonitorApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.notificationHelper.ensureSilentChannel()
    }
}
