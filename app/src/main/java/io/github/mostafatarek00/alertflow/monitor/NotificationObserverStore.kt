package io.github.mostafatarek00.alertflow.monitor

import io.github.mostafatarek00.alertflow.domain.model.PostedNotificationSnapshot
import io.github.mostafatarek00.alertflow.domain.plugin.TriggerPluginRegistry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Thread-safe in-memory store populated by [io.github.mostafatarek00.alertflow.service.AlertFlowNotificationListenerService].
 * Strictly ignores AlertFlow's own notifications to guarantee zero alert feedback loops.
 */
object NotificationObserverStore {

    private const val MAX_TRACKED_NOTIFICATIONS = 40

    private val lock = Any()
    private val byKey = LinkedHashMap<String, PostedNotificationSnapshot>()
    private val _activeNotifications = MutableStateFlow<List<PostedNotificationSnapshot>>(emptyList())
    val activeNotifications: StateFlow<List<PostedNotificationSnapshot>> = _activeNotifications.asStateFlow()

    fun replaceAll(items: List<PostedNotificationSnapshot>) {
        synchronized(lock) {
            byKey.clear()
            items
                .filterNot { it.packageName.equals(TriggerPluginRegistry.SELF_PACKAGE_ID, ignoreCase = true) }
                .takeLast(MAX_TRACKED_NOTIFICATIONS)
                .forEach { byKey[it.key] = it }
            _activeNotifications.value = byKey.values.toList()
        }
    }

    fun onPosted(item: PostedNotificationSnapshot) {
        if (item.packageName.equals(TriggerPluginRegistry.SELF_PACKAGE_ID, ignoreCase = true)) return
        synchronized(lock) {
            byKey.remove(item.key)
            byKey[item.key] = item
            while (byKey.size > MAX_TRACKED_NOTIFICATIONS) {
                val oldestKey = byKey.keys.firstOrNull() ?: break
                byKey.remove(oldestKey)
            }
            _activeNotifications.value = byKey.values.toList()
        }
    }

    fun onRemoved(key: String) {
        synchronized(lock) {
            if (byKey.remove(key) != null) {
                _activeNotifications.value = byKey.values.toList()
            }
        }
    }

    fun clear() {
        synchronized(lock) {
            byKey.clear()
            _activeNotifications.value = emptyList()
        }
    }
}
