package io.github.mostafatarek00.alertflow.domain.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class LogicalOperator {
    AND,
    OR,
}

@Serializable
sealed interface ConditionNode

@Serializable
@SerialName("group")
data class ConditionGroup(
    val operator: LogicalOperator = LogicalOperator.AND,
    val children: List<ConditionNode> = emptyList(),
) : ConditionNode

@Serializable
sealed interface Condition : ConditionNode {
    val pluginId: String
}

@Serializable
@SerialName("airplane_mode")
data class AirplaneModeCondition(
    val expectedOn: Boolean = true,
) : Condition {
    override val pluginId: String get() = PLUGIN_ID

    companion object {
        const val PLUGIN_ID = "connectivity.airplane_mode"
    }
}

@Serializable
enum class WifiMatchMode {
    ENABLED,
    DISABLED,
    CONNECTED,
    DISCONNECTED,
}

@Serializable
@SerialName("wifi_state")
data class WifiStateCondition(
    val match: WifiMatchMode = WifiMatchMode.DISCONNECTED,
    val ssidFilter: String = "",
) : Condition {
    override val pluginId: String get() = PLUGIN_ID

    companion object {
        const val PLUGIN_ID = "connectivity.wifi"
    }
}

@Serializable
enum class CellularMatchMode {
    IN_SERVICE,
    OUT_OF_SERVICE,
    EMERGENCY_ONLY,
    NO_SIGNAL,
    POWER_OFF,
    UNAVAILABLE,
    SIGNAL_AT_LEAST,
}

@Serializable
@SerialName("cellular_state")
data class CellularStateCondition(
    val sim: SimSelector = SimSelector(),
    val match: CellularMatchMode = CellularMatchMode.UNAVAILABLE,
    val minSignalBars: Int = 1,
) : Condition {
    override val pluginId: String get() = PLUGIN_ID

    companion object {
        const val PLUGIN_ID = "connectivity.cellular"
    }
}

@Serializable
@SerialName("volte_state")
data class VolteStateCondition(
    val sim: SimSelector = SimSelector(),
    val expectedActive: Boolean = false,
    val treatUnknownAsInactive: Boolean = false,
) : Condition {
    override val pluginId: String get() = PLUGIN_ID

    companion object {
        const val PLUGIN_ID = "connectivity.volte"
    }
}

@Serializable
@SerialName("vowifi_state")
data class VowifiStateCondition(
    val sim: SimSelector = SimSelector(),
    val expectedActive: Boolean = false,
    val treatUnknownAsInactive: Boolean = false,
) : Condition {
    override val pluginId: String get() = PLUGIN_ID

    companion object {
        const val PLUGIN_ID = "connectivity.vowifi"
    }
}

@Serializable
enum class ComparisonOperator {
    LTE,
    GTE,
    EQ,
}

@Serializable
enum class BatteryChargingFilter {
    CHARGING,
    DISCHARGING,
    ANY,
}

@Serializable
@SerialName("battery_level")
data class BatteryLevelCondition(
    val operator: ComparisonOperator = ComparisonOperator.LTE,
    val thresholdPercent: Int = 20,
    val chargingFilter: BatteryChargingFilter = BatteryChargingFilter.DISCHARGING,
    val hysteresisPercent: Int = 2,
) : Condition {
    override val pluginId: String get() = PLUGIN_ID

    /**
     * Switches between "drops to" and "rises to". A charge limit is pointless while the battery
     * drains, so values still at the usual setting for the old direction move to the new one.
     */
    fun withOperator(next: ComparisonOperator): BatteryLevelCondition {
        val from = usualValues(operator)
        val to = usualValues(next)
        if (from == null || to == null) return copy(operator = next)
        return copy(
            operator = next,
            thresholdPercent = if (thresholdPercent == from.first) to.first else thresholdPercent,
            chargingFilter = if (chargingFilter == from.second) to.second else chargingFilter,
        )
    }

    companion object {
        const val PLUGIN_ID = "battery.level"

        private fun usualValues(operator: ComparisonOperator): Pair<Int, BatteryChargingFilter>? = when (operator) {
            ComparisonOperator.LTE -> 20 to BatteryChargingFilter.DISCHARGING
            ComparisonOperator.GTE -> 80 to BatteryChargingFilter.CHARGING
            ComparisonOperator.EQ -> null
        }
    }
}

@Serializable
@SerialName("battery_temperature")
data class BatteryTemperatureCondition(
    val operator: ComparisonOperator = ComparisonOperator.GTE,
    val thresholdCelsius: Int = 42,
    val chargingFilter: BatteryChargingFilter = BatteryChargingFilter.ANY,
    val hysteresisCelsius: Int = 2,
) : Condition {
    override val pluginId: String get() = PLUGIN_ID

    companion object {
        const val PLUGIN_ID = "battery.temperature"
    }
}

@Serializable
enum class ChargingEventTarget {
    PLUGGED,
    UNPLUGGED,
    FULL,
}

@Serializable
@SerialName("charging_state")
data class ChargingStateCondition(
    val expected: ChargingEventTarget = ChargingEventTarget.PLUGGED,
) : Condition {
    override val pluginId: String get() = PLUGIN_ID

    companion object {
        const val PLUGIN_ID = "battery.charging_state"
    }
}

@Serializable
enum class NotificationMatchField {
    TITLE,
    BODY,
    BOTH,
}

@Serializable
@SerialName("app_notification")
data class AppNotificationCondition(
    val packageName: String = "com.whatsapp",
    val matchField: NotificationMatchField = NotificationMatchField.BOTH,
    val includeKeywords: List<String> = emptyList(),
    val excludeKeywords: List<String> = emptyList(),
) : Condition {
    override val pluginId: String get() = PLUGIN_ID

    companion object {
        const val PLUGIN_ID = "extension.app_notification"
    }
}

@Serializable
enum class BluetoothMatchMode {
    CONNECTED,
    DISCONNECTED,
    ADAPTER_OFF,
}

@Serializable
@SerialName("bluetooth_state")
data class BluetoothCondition(
    val match: BluetoothMatchMode = BluetoothMatchMode.DISCONNECTED,
    val deviceNameFilter: String = "",
) : Condition {
    override val pluginId: String get() = PLUGIN_ID

    companion object {
        const val PLUGIN_ID = "extension.bluetooth"
    }
}

@Serializable
@SerialName("time_window")
data class TimeWindowCondition(
    val startMinutesOfDay: Int = 8 * 60,
    val endMinutesOfDay: Int = 22 * 60,
    /** ISO-8601 day-of-week integers: 1 = Monday .. 7 = Sunday; empty = every day. */
    val daysOfWeek: Set<Int> = emptySet(),
) : Condition {
    override val pluginId: String get() = PLUGIN_ID

    companion object {
        const val PLUGIN_ID = "extension.time_window"
    }
}
