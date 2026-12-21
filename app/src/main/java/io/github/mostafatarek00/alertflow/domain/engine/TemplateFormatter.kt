package io.github.mostafatarek00.alertflow.domain.engine

import io.github.mostafatarek00.alertflow.domain.model.CapabilityState
import io.github.mostafatarek00.alertflow.domain.model.CellularServiceState
import io.github.mostafatarek00.alertflow.domain.model.DeviceSnapshot
import io.github.mostafatarek00.alertflow.domain.model.Rule

data class FormattedNotificationContent(
    val title: String,
    val body: String,
)

object TemplateFormatter {

    fun format(rule: Rule, snapshot: DeviceSnapshot): FormattedNotificationContent {
        val primarySim = SimMatcher.primarySimForRule(rule, snapshot.sims)
        val simLabel = primarySim?.let { sim ->
            if (sim.displayName.isNotBlank()) "${sim.slotLabel} (${sim.displayName})" else sim.slotLabel
        } ?: "SIM"

        val replacements = mapOf(
            "{rule}" to rule.name,
            "{sim}" to simLabel,
            "{service}" to formatServiceState(primarySim?.serviceState ?: CellularServiceState.UNKNOWN),
            "{signal}" to (primarySim?.signalLevel?.takeIf { it >= 0 }?.let { "$it/4" } ?: "—"),
            "{volte}" to formatCapability(primarySim?.volte?.state ?: CapabilityState.UNKNOWN),
            "{vowifi}" to formatCapability(primarySim?.vowifi?.state ?: CapabilityState.UNKNOWN),
            "{wifi}" to when {
                snapshot.wifi.connected -> snapshot.wifi.ssid?.takeIf { it.isNotBlank() } ?: "Connected"
                snapshot.wifi.enabled -> "Disconnected"
                else -> "Off"
            },
            "{airplane}" to if (snapshot.airplaneModeOn) "ON" else "OFF",
            "{battery}" to if (snapshot.battery.levelPercent >= 0) "${snapshot.battery.levelPercent}%" else "—",
            "{charging}" to if (snapshot.battery.isChargingOrFull) "Charging" else "Discharging",
        )

        val rawTitle = applyTokens(
            rule.notification.titleTemplate.ifBlank { rule.name },
            replacements,
        )
        val rawBody = applyTokens(
            rule.notification.bodyTemplate.ifBlank { rule.name },
            replacements,
        )

        return FormattedNotificationContent(
            title = sanitizeGsConnectTitle(rawTitle),
            body = rawBody.trim(),
        )
    }

    /**
     * GSConnect mirrors Android notifications as `body = "<AndroidTitle>: <AndroidText>"`
     * and companion desktop matchers split on the first `": "`. Replacing `": "` inside the
     * Android title keeps title/body splitting deterministic and clean.
     */
    fun sanitizeGsConnectTitle(rawTitle: String): String =
        rawTitle.trim().replace(": ", " — ")

    private fun applyTokens(template: String, replacements: Map<String, String>): String {
        var result = template
        replacements.forEach { (token, value) ->
            result = result.replace(token, value)
        }
        return result
    }

    private fun formatServiceState(state: CellularServiceState): String = when (state) {
        CellularServiceState.IN_SERVICE -> "In Service"
        CellularServiceState.OUT_OF_SERVICE -> "Out of Service"
        CellularServiceState.EMERGENCY_ONLY -> "Emergency Only"
        CellularServiceState.POWER_OFF -> "Radio Off"
        CellularServiceState.UNKNOWN -> "Unknown"
    }

    private fun formatCapability(state: CapabilityState): String = when (state) {
        CapabilityState.ACTIVE -> "Active"
        CapabilityState.INACTIVE -> "Inactive"
        CapabilityState.UNKNOWN -> "Unknown"
    }
}
