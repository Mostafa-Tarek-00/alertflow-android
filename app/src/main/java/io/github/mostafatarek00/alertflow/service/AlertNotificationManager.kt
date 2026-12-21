package io.github.mostafatarek00.alertflow.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import io.github.mostafatarek00.alertflow.R
import io.github.mostafatarek00.alertflow.domain.model.Rule
import io.github.mostafatarek00.alertflow.ui.MainActivity
import io.github.mostafatarek00.alertflow.ui.alert.LockScreenAlertActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Manages AlertFlow's dual-channel notification strategy:
 *
 * 1. `alertflow_monitor_service`: silent, low-priority, ongoing channel for the persistent
 *    Foreground Service (intentionally ignored by KDE Connect / GSConnect).
 * 2. `alertflow_alerts`: high-priority, `VISIBILITY_PUBLIC`, CLEARABLE (`setOngoing(false)`)
 *    channel for triggered alerts so both the lock screen and KDE Connect/GSConnect receive
 *    every alert reliably, with Swipe-to-Stop (`deleteIntent`), direct `Stop` button, and
 *    optional lock-screen full-screen overlay.
 */
class AlertNotificationManager(
    private val context: Context,
    private val scope: CoroutineScope,
) {
    private val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val autoDismissJobs = ConcurrentHashMap<Int, Job>()

    fun ensureChannels() {
        val monitorChannel = NotificationChannel(
            CHANNEL_MONITOR_SERVICE,
            context.getString(R.string.channel_monitor_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.channel_monitor_desc)
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_SECRET
        }

        val alertsChannel = NotificationChannel(
            CHANNEL_ALERTS,
            context.getString(R.string.channel_alerts_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.channel_alerts_desc)
            // Audio and vibration are managed by AlertAudioPlayer + VibrationController
            // so looping, default ringtone, stream selection, and volume restore work cleanly.
            setSound(null, null)
            enableVibration(false)
            setShowBadge(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        manager.createNotificationChannel(monitorChannel)
        manager.createNotificationChannel(alertsChannel)
    }

    fun buildMonitorServiceNotification(enabledRuleCount: Int, activeAlertCount: Int): Notification {
        ensureChannels()
        val openIntent = PendingIntent.getActivity(
            context,
            REQ_OPEN_APP,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val contentText = if (activeAlertCount > 0) {
            context.getString(R.string.monitor_notif_active_alerts, activeAlertCount)
        } else {
            context.getString(R.string.monitor_notif_watching_rules, enabledRuleCount)
        }

        return NotificationCompat.Builder(context, CHANNEL_MONITOR_SERVICE)
            .setSmallIcon(R.drawable.ic_stat_alertflow)
            .setContentTitle(context.getString(R.string.monitor_notif_title))
            .setContentText(contentText)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setContentIntent(openIntent)
            .build()
    }

    fun postRuleAlert(
        rule: Rule,
        title: String,
        body: String,
        notificationId: Int,
        previousNotificationId: Int? = null,
    ) {
        ensureChannels()
        if (!canPostNotifications()) return

        // Always cancel any prior notification ID first so neither Android nor KDE Connect drops a fresh re-alert.
        previousNotificationId?.let { cancelNotification(it) }
        cancelNotification(notificationId)

        val openAppIntent = PendingIntent.getActivity(
            context,
            notificationId * 10 + 1,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = PendingIntent.getBroadcast(
            context,
            notificationId * 10 + 2,
            AlertActionReceiver.stopIntent(context, rule.id, notificationId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val swipeDeleteIntent = PendingIntent.getBroadcast(
            context,
            notificationId * 10 + 3,
            AlertActionReceiver.stopIntent(context, rule.id, notificationId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_alertflow)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setOngoing(false) // CRITICAL: Must stay clearable so KDE Connect/GSConnect forwards it!
            .setAutoCancel(false)
            .setOnlyAlertOnce(false)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openAppIntent)
            .setDeleteIntent(swipeDeleteIntent) // Lock-screen swipe immediately stops alarm!
            .setWhen(System.currentTimeMillis())
            .setShowWhen(true)

        if (rule.notification.showStopAction) {
            builder.addAction(
                R.drawable.ic_stat_stop,
                context.getString(R.string.action_stop),
                stopIntent,
            )
        }

        if (rule.notification.fullScreenLockAlert && canUseFullScreenIntent()) {
            val fullScreenIntent = PendingIntent.getActivity(
                context,
                notificationId * 10 + 4,
                LockScreenAlertActivity.createIntent(
                    context = context,
                    ruleId = rule.id,
                    ruleName = rule.name,
                    title = title,
                    body = body,
                    notificationId = notificationId,
                ),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.setFullScreenIntent(fullScreenIntent, true)
        }

        runCatching { manager.notify(notificationId, builder.build()) }

        val autoDismissSec = rule.notification.autoDismissSec
        if (autoDismissSec > 0) {
            autoDismissJobs[notificationId] = scope.launch {
                delay(autoDismissSec * 1000L)
                cancelNotification(notificationId)
            }
        }
    }

    fun cancelNotification(notificationId: Int) {
        autoDismissJobs.remove(notificationId)?.cancel()
        runCatching { manager.cancel(notificationId) }
    }

    fun postBootResumePrompt() {
        ensureChannels()
        if (!canPostNotifications()) return
        val openIntent = PendingIntent.getActivity(
            context,
            REQ_BOOT_RESUME,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_alertflow)
            .setContentTitle(context.getString(R.string.boot_resume_title))
            .setContentText(context.getString(R.string.boot_resume_body))
            .setOngoing(false)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openIntent)
            .build()
        runCatching { manager.notify(BOOT_RESUME_NOTIFICATION_ID, notification) }
    }

    fun canPostNotifications(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun canUseFullScreenIntent(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            manager.canUseFullScreenIntent()
        } else {
            true
        }
    }

    companion object {
        const val CHANNEL_MONITOR_SERVICE = "alertflow_monitor_service"
        const val CHANNEL_ALERTS = "alertflow_alerts"
        const val MONITOR_NOTIFICATION_ID = 1001
        private const val BOOT_RESUME_NOTIFICATION_ID = 1002
        private const val REQ_OPEN_APP = 100
        private const val REQ_BOOT_RESUME = 101
    }
}
