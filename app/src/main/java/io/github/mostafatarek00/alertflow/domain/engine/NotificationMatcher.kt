package io.github.mostafatarek00.alertflow.domain.engine

import io.github.mostafatarek00.alertflow.domain.model.AppNotificationCondition
import io.github.mostafatarek00.alertflow.domain.model.NotificationMatchField
import io.github.mostafatarek00.alertflow.domain.model.PostedNotificationSnapshot
import io.github.mostafatarek00.alertflow.domain.plugin.TriggerPluginRegistry

/**
 * Single definition of "this notification satisfies that condition", shared by rule evaluation
 * and by the {notif_*} placeholders so an alert always names the message that caused it.
 */
object NotificationMatcher {

    fun matches(condition: AppNotificationCondition, notification: PostedNotificationSnapshot): Boolean {
        val pkgFilter = condition.packageName.trim().lowercase()
        val includes = condition.includeKeywords.normalized()

        // Prevent accidental wildcard rules matching every notification on the phone.
        if (pkgFilter.isEmpty() && includes.isEmpty()) return false

        val pkg = notification.packageName.lowercase()
        // Never trigger on AlertFlow's own notifications (prevents infinite alert loops).
        if (pkg == TriggerPluginRegistry.SELF_PACKAGE_ID) return false
        if (!pkg.contains(pkgFilter)) return false

        val fullText = "${notification.title} ${notification.body}".lowercase()
        if (condition.excludeKeywords.normalized().any { fullText.contains(it) }) return false
        if (includes.isEmpty()) return true

        val haystack = when (condition.matchField) {
            NotificationMatchField.TITLE -> notification.title.lowercase()
            NotificationMatchField.BODY -> notification.body.lowercase()
            NotificationMatchField.BOTH -> fullText
        }
        return includes.any { haystack.contains(it) }
    }

    private fun List<String>.normalized(): List<String> =
        map { it.trim().lowercase() }.filter { it.isNotEmpty() }
}
