package io.github.mostafatarek00.alertflow.service

import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.github.mostafatarek00.alertflow.AlertFlowApp
import io.github.mostafatarek00.alertflow.R
import kotlinx.coroutines.launch

/**
 * Quick Settings Tile providing one-tap control from the notification shade (including lock screen):
 * - When any alert is active: taps immediately silence & clear all active alerts.
 * - Otherwise: toggles AlertFlow background monitoring ON / OFF.
 */
class AlertFlowTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        updateTileState()
    }

    override fun onClick() {
        super.onClick()
        val app = application as? AlertFlowApp ?: return
        val coordinator = app.coordinator

        if (coordinator.activeAlerts.value.isNotEmpty()) {
            coordinator.stopAllActiveAlerts()
        } else {
            val nextEnabled = !coordinator.isMonitoringActive.value
            app.appScope.launch {
                app.settingsRepository.setMonitoringEnabled(nextEnabled)
                if (nextEnabled) {
                    MonitoringService.start(app)
                } else {
                    MonitoringService.stop(app)
                }
                updateTileState()
            }
        }
        updateTileState()
    }

    private fun updateTileState() {
        val tile = qsTile ?: return
        val app = application as? AlertFlowApp ?: return
        val activeAlerts = app.coordinator.activeAlerts.value
        val monitoring = app.coordinator.isMonitoringActive.value

        when {
            activeAlerts.isNotEmpty() -> {
                tile.state = Tile.STATE_ACTIVE
                tile.label = getString(R.string.qs_tile_stop_alert)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = activeAlerts.values.first().title
                }
            }
            monitoring -> {
                tile.state = Tile.STATE_ACTIVE
                tile.label = getString(R.string.app_name)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = getString(R.string.qs_tile_monitoring_on)
                }
            }
            else -> {
                tile.state = Tile.STATE_INACTIVE
                tile.label = getString(R.string.app_name)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    tile.subtitle = getString(R.string.qs_tile_monitoring_off)
                }
            }
        }
        runCatching { tile.updateTile() }
    }

    companion object {
        fun requestRefresh(context: Context) {
            runCatching {
                requestListeningState(
                    context,
                    ComponentName(context, AlertFlowTileService::class.java),
                )
            }
        }
    }
}
