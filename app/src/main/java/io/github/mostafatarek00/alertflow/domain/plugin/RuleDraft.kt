package io.github.mostafatarek00.alertflow.domain.plugin

import io.github.mostafatarek00.alertflow.domain.engine.SimMatcher
import io.github.mostafatarek00.alertflow.domain.model.AirplaneModeCondition
import io.github.mostafatarek00.alertflow.domain.model.AppNotificationCondition
import io.github.mostafatarek00.alertflow.domain.model.BatteryLevelCondition
import io.github.mostafatarek00.alertflow.domain.model.BatteryTemperatureCondition
import io.github.mostafatarek00.alertflow.domain.model.BluetoothCondition
import io.github.mostafatarek00.alertflow.domain.model.CellularStateCondition
import io.github.mostafatarek00.alertflow.domain.model.ChargingStateCondition
import io.github.mostafatarek00.alertflow.domain.model.ConditionGroup
import io.github.mostafatarek00.alertflow.domain.model.ConditionNode
import io.github.mostafatarek00.alertflow.domain.model.NotificationConfig
import io.github.mostafatarek00.alertflow.domain.model.Rule
import io.github.mostafatarek00.alertflow.domain.model.TimeWindowCondition
import io.github.mostafatarek00.alertflow.domain.model.VolteStateCondition
import io.github.mostafatarek00.alertflow.domain.model.VowifiStateCondition
import io.github.mostafatarek00.alertflow.domain.model.WifiStateCondition
import kotlinx.serialization.Serializable

/**
 * A rule being edited but not saved yet. [companions] are rules created together with it, such as
 * the "signal is back" rule that stops a "signal lost" alarm.
 */
@Serializable
data class RuleDraft(
    val rule: Rule,
    val companions: List<Rule> = emptyList(),
    val includeCompanions: Boolean = true,
    val isNew: Boolean = false,
) {
    /** Changes the conditions and keeps an untouched suggested notification text in step with them. */
    fun withConditions(group: ConditionGroup): RuleDraft {
        val body = rule.notification.bodyTemplate
        val nextBody = if (body == suggestedBody(rule.conditionGroup)) suggestedBody(group) else body
        return copy(
            rule = rule.copy(
                conditionGroup = group,
                notification = rule.notification.copy(bodyTemplate = nextBody),
            ),
        )
    }

    /** Rules to store, with companions watching the same SIM as the edited rule. */
    fun rulesToSave(): List<Rule> {
        if (!includeCompanions) return listOf(rule)
        val sim = SimMatcher.firstSimSelector(rule.conditionGroup)
        return listOf(rule) + companions.map { companion ->
            if (sim == null) {
                companion
            } else {
                companion.copy(conditionGroup = SimMatcher.withSim(companion.conditionGroup, sim))
            }
        }
    }

    companion object {
        fun blank(newId: () -> String): RuleDraft = RuleDraft(
            rule = Rule(
                id = newId(),
                name = "",
                notification = NotificationConfig(
                    titleTemplate = RULE_NAME_TOKEN,
                    bodyTemplate = "",
                ),
            ),
            isNew = true,
        )

        fun fromTemplate(template: RuleTemplate, newId: () -> String): RuleDraft {
            val ids = template.rules.associate { it.id to newId() }
            val rules = template.rules.map { rule ->
                rule.copy(
                    id = ids.getValue(rule.id),
                    linkedCancelRuleIds = rule.linkedCancelRuleIds.map { ids[it] ?: it },
                )
            }
            return RuleDraft(rule = rules.first(), companions = rules.drop(1), isNew = true)
        }

        fun edit(rule: Rule): RuleDraft = RuleDraft(rule = rule)

        /** Notification text that fits what the rule watches, used until the user writes their own. */
        fun suggestedBody(group: ConditionGroup): String =
            leaves(group).map { bodyFor(it) }.filter { it.isNotEmpty() }.distinct().joinToString(" | ")

        private fun leaves(node: ConditionNode): List<ConditionNode> = when (node) {
            is ConditionGroup -> node.children.flatMap { leaves(it) }
            else -> listOf(node)
        }

        private fun bodyFor(node: ConditionNode): String = when (node) {
            is BatteryLevelCondition, is ChargingStateCondition -> "{battery} ({charging})"
            is BatteryTemperatureCondition -> "{temp}"
            is CellularStateCondition -> "{sim}: {service}"
            is VolteStateCondition -> "VoLTE: {volte}"
            is VowifiStateCondition -> "VoWiFi: {vowifi}"
            is WifiStateCondition -> "Wi-Fi: {wifi}"
            is AirplaneModeCondition -> "Airplane: {airplane}"
            is AppNotificationCondition -> "{notif_title}: {notif_body}"
            is BluetoothCondition -> "Bluetooth: {bt}"
            is TimeWindowCondition, is ConditionGroup -> ""
        }

        private const val RULE_NAME_TOKEN = "{rule}"
    }
}
