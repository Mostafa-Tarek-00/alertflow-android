package io.github.mostafatarek00.alertflow.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import io.github.mostafatarek00.alertflow.BuildConfig
import io.github.mostafatarek00.alertflow.domain.model.PostedNotificationSnapshot
import io.github.mostafatarek00.alertflow.monitor.NotificationObserverStore

/**
 * Strictly opt-in NotificationListenerService enabling VIP App Notification triggers
 * (e.g., WhatsApp / Telegram / Messaging VIP contacts or keywords).
 * Never runs unless explicitly enabled by the user in Android's Notification Access settings.
 */
class AlertFlowNotificationListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        val snapshots = runCatching { activeNotifications?.toList().orEmpty() }
            .getOrDefault(emptyList())
            .mapNotNull { toSnapshotOrNull(it) }
        NotificationObserverStore.replaceAll(snapshots)
    }

    override fun onListenerDisconnected() {
        NotificationObserverStore.clear()
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val snapshot = sbn?.let { toSnapshotOrNull(it) } ?: return
        NotificationObserverStore.onPosted(snapshot)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        val key = sbn?.key ?: return
        NotificationObserverStore.onRemoved(key)
    }

    private fun toSnapshotOrNull(sbn: StatusBarNotification): PostedNotificationSnapshot? {
        val pkg = sbn.packageName ?: return null
        if (pkg.equals(BuildConfig.APPLICATION_ID, ignoreCase = true)) return null
        val notif = sbn.notification ?: return null
        if ((notif.flags and Notification.FLAG_ONGOING_EVENT) != 0) return null
        if ((notif.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return null

        val extras = notif.extras ?: return null
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = (
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
                ?: extras.getCharSequence(Notification.EXTRA_TEXT)
            )?.toString()?.trim().orEmpty()

        if (title.isEmpty() && text.isEmpty()) return null

        return PostedNotificationSnapshot(
            key = sbn.key,
            packageName = pkg,
            title = title.take(200),
            body = text.take(500),
            postedAtMs = sbn.postTime,
            messageTimestampMs = latestReceivedMessageMs(notif),
        )
    }

    /** Chat apps re-post one notification per conversation, so the message time tells a new message apart. */
    private fun latestReceivedMessageMs(notification: Notification): Long? = runCatching {
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
        style?.messages
            ?.lastOrNull { it.person != null && it.person?.name != style.user.name }
            ?.timestamp
    }.getOrNull()
}
