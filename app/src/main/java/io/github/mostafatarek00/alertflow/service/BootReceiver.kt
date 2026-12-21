package io.github.mostafatarek00.alertflow.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.mostafatarek00.alertflow.AlertFlowApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }

        val app = context.applicationContext as? AlertFlowApp ?: return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = app.settingsRepository.currentSettings()
                if (settings.monitoringEnabled) {
                    val started = MonitoringService.start(context)
                    if (!started) {
                        app.coordinator.notificationManager.postBootResumePrompt()
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }
}
