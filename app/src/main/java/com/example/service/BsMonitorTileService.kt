package com.example.service

import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.example.BsMonitorApplication
import com.example.R
import com.example.data.model.MonitorLiveState
import com.example.data.model.WhitelistStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class BsMonitorTileService : TileService() {

    private val tileScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var collectJob: Job? = null

    override fun onTileAdded() {
        super.onTileAdded()
        syncTileWithCurrentState()
    }

    override fun onStartListening() {
        super.onStartListening()
        val app = application as? BsMonitorApplication ?: return
        collectJob?.cancel()
        collectJob = tileScope.launch {
            app.container.repository.liveState.collect { liveState ->
                applyStateToTile(liveState)
            }
        }
    }

    override fun onStopListening() {
        collectJob?.cancel()
        collectJob = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val app = application as? BsMonitorApplication ?: return
        val isRunning = app.container.repository.liveState.value.isServiceRunning
        if (isRunning) {
            MonitoringService.stop(this)
            qsTile?.apply {
                state = Tile.STATE_INACTIVE
                label = getString(R.string.app_name)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    subtitle = getString(R.string.qs_tile_off)
                }
                icon = Icon.createWithResource(this@BsMonitorTileService, R.drawable.ic_qs_tile)
                updateTile()
            }
        } else {
            runCatching { MonitoringService.start(this) }
            qsTile?.apply {
                state = Tile.STATE_ACTIVE
                label = getString(R.string.app_name)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    subtitle = getString(R.string.status_checking)
                }
                icon = Icon.createWithResource(this@BsMonitorTileService, R.drawable.ic_qs_tile)
                updateTile()
            }
        }
    }

    override fun onDestroy() {
        tileScope.cancel()
        super.onDestroy()
    }

    private fun syncTileWithCurrentState() {
        val app = application as? BsMonitorApplication ?: return
        applyStateToTile(app.container.repository.liveState.value)
    }

    private fun applyStateToTile(liveState: MonitorLiveState) {
        val tile = qsTile ?: return
        val isRunning = liveState.isServiceRunning
        val status = liveState.lastResult?.status

        tile.state = if (isRunning) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.app_name)

        val iconRes = if (!isRunning) {
            R.drawable.ic_qs_tile
        } else {
            when (status) {
                WhitelistStatus.NO_WHITELIST -> R.drawable.ic_notif_clear
                WhitelistStatus.WHITELIST_ACTIVE -> R.drawable.ic_notif_blocked
                WhitelistStatus.INTERNET_DOWN -> R.drawable.ic_notif_offline
                else -> R.drawable.ic_qs_tile
            }
        }
        tile.icon = Icon.createWithResource(this, iconRes)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = if (!isRunning) {
                getString(R.string.qs_tile_off)
            } else {
                when (status) {
                    WhitelistStatus.NO_WHITELIST -> getString(R.string.status_no_whitelist)
                    WhitelistStatus.WHITELIST_ACTIVE -> getString(R.string.status_whitelist_active)
                    WhitelistStatus.INTERNET_DOWN -> getString(R.string.status_internet_down)
                    WhitelistStatus.WIFI_STANDBY -> getString(R.string.label_network_wifi)
                    WhitelistStatus.NO_NETWORK -> getString(R.string.status_no_network)
                    else -> getString(R.string.status_checking)
                }
            }
        }

        tile.updateTile()
    }

    companion object {
        fun requestTileSync(context: Context) {
            runCatching {
                requestListeningState(
                    context.applicationContext,
                    ComponentName(context.applicationContext, BsMonitorTileService::class.java),
                )
            }
        }
    }
}
