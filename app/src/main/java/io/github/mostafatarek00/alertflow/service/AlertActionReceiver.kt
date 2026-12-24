package io.github.mostafatarek00.alertflow.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.mostafatarek00.alertflow.AlertFlowApp

/**
 * Handles lock-screen Swipe-to-Stop (`deleteIntent`) and `Stop` notification action buttons
 * without requiring the device to be unlocked, and the alarms that wake the phone for timed rules.
 */
class AlertActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? AlertFlowApp ?: return
        when (intent.action) {
            ACTION_STOP_ALERT -> {
                val ruleId = intent.getStringExtra(EXTRA_RULE_ID)
                val notifId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1).takeIf { it >= 0 }
                if (ruleId != null) {
                    app.coordinator.stopAlertByUser(ruleId, notifId)
                } else {
                    app.coordinator.stopAllActiveAlerts()
                }
            }
            ACTION_STOP_ALL -> app.coordinator.stopAllActiveAlerts()
            ACTION_EVALUATE -> app.coordinator.onWakeupAlarm()
        }
    }

    companion object {
        const val ACTION_STOP_ALERT = "io.github.mostafatarek00.alertflow.action.STOP_ALERT"
        const val ACTION_STOP_ALL = "io.github.mostafatarek00.alertflow.action.STOP_ALL"
        const val ACTION_EVALUATE = "io.github.mostafatarek00.alertflow.action.EVALUATE"
        const val EXTRA_RULE_ID = "extra_rule_id"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"

        fun stopIntent(context: Context, ruleId: String, notificationId: Int): Intent =
            Intent(context, AlertActionReceiver::class.java).apply {
                action = ACTION_STOP_ALERT
                putExtra(EXTRA_RULE_ID, ruleId)
                putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            }

        fun evaluateIntent(context: Context): Intent =
            Intent(context, AlertActionReceiver::class.java).apply { action = ACTION_EVALUATE }
    }
}
