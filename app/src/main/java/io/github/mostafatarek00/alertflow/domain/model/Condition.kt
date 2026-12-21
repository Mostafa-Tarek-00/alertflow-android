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

    companion object {
        const val PLUGIN_ID = "battery.level"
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
