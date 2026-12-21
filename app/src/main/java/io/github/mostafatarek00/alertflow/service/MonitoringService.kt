package io.github.mostafatarek00.alertflow.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import io.github.mostafatarek00.alertflow.AlertFlowApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class MonitoringService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var statusUpdateJob: Job? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as AlertFlowApp
        if (intent?.action == ACTION_STOP) {
            app.coordinator.stopRuleEvaluation()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val initialNotif = app.coordinator.notificationManager.buildMonitorServiceNotification(
            enabledRuleCount = app.ruleRepository.rules.value.count { it.enabled },
            activeAlertCount = app.coordinator.activeAlerts.value.size,
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                AlertNotificationManager.MONITOR_NOTIFICATION_ID,
                initialNotif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(AlertNotificationManager.MONITOR_NOTIFICATION_ID, initialNotif)
        }

        app.coordinator.startRuleEvaluation()
        observeMonitorNotification(app)
        return START_STICKY
    }

    private fun observeMonitorNotification(app: AlertFlowApp) {
        statusUpdateJob?.cancel()
        statusUpdateJob = serviceScope.launch {
            combine(
                app.ruleRepository.rules,
                app.coordinator.activeAlerts,
            ) { rules, alerts ->
                rules.count { it.enabled } to alerts.size
            }.collect { (enabledCount, activeCount) ->
                val updated = app.coordinator.notificationManager.buildMonitorServiceNotification(
                    enabledRuleCount = enabledCount,
                    activeAlertCount = activeCount,
                )
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
                runCatching { nm.notify(AlertNotificationManager.MONITOR_NOTIFICATION_ID, updated) }
            }
        }
    }

    override fun onDestroy() {
        statusUpdateJob?.cancel()
        (application as? AlertFlowApp)?.coordinator?.stopRuleEvaluation()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val ACTION_START = "io.github.mostafatarek00.alertflow.service.START"
        private const val ACTION_STOP = "io.github.mostafatarek00.alertflow.service.STOP"

        fun start(context: Context): Boolean = runCatching {
            val intent = Intent(context, MonitoringService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
            true
        }.getOrDefault(false)

        fun stop(context: Context) {
            val intent = Intent(context, MonitoringService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }
}
