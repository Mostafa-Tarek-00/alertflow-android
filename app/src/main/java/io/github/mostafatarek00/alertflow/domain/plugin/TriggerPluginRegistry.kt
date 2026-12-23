package io.github.mostafatarek00.alertflow.domain.plugin

import io.github.mostafatarek00.alertflow.domain.engine.BatteryHysteresis
import io.github.mostafatarek00.alertflow.domain.engine.ScheduleEvaluator
import io.github.mostafatarek00.alertflow.domain.engine.SimMatcher
import io.github.mostafatarek00.alertflow.domain.model.AirplaneModeCondition
import io.github.mostafatarek00.alertflow.domain.model.AppNotificationCondition
import io.github.mostafatarek00.alertflow.domain.model.BatteryLevelCondition
import io.github.mostafatarek00.alertflow.domain.model.BatteryTemperatureCondition
import io.github.mostafatarek00.alertflow.domain.model.BluetoothCondition
import io.github.mostafatarek00.alertflow.domain.model.BluetoothMatchMode
import io.github.mostafatarek00.alertflow.domain.model.CellularMatchMode
import io.github.mostafatarek00.alertflow.domain.model.CellularServiceState
import io.github.mostafatarek00.alertflow.domain.model.CellularStateCondition
import io.github.mostafatarek00.alertflow.domain.model.ChargingEventTarget
import io.github.mostafatarek00.alertflow.domain.model.ChargingStateCondition
import io.github.mostafatarek00.alertflow.domain.model.ChargingStatus
import io.github.mostafatarek00.alertflow.domain.model.Condition
import io.github.mostafatarek00.alertflow.domain.model.DeviceSnapshot
import io.github.mostafatarek00.alertflow.domain.model.NotificationMatchField
import io.github.mostafatarek00.alertflow.domain.model.TimeWindowCondition
import io.github.mostafatarek00.alertflow.domain.model.VolteStateCondition
import io.github.mostafatarek00.alertflow.domain.model.VowifiStateCondition
import io.github.mostafatarek00.alertflow.domain.model.WifiMatchMode
import io.github.mostafatarek00.alertflow.domain.model.WifiStateCondition
import java.util.TimeZone
import kotlin.reflect.KClass

enum class TriggerCategory {
    CONNECTIVITY,
    BATTERY,
    EXTENSIONS,
}

data class ConditionEvalContext(
    val conditionKey: Int,
    val batteryArmed: Map<Int, Boolean>,
    val nowMs: Long = System.currentTimeMillis(),
    val timeZone: TimeZone = TimeZone.getDefault(),
)

data class ConditionPluginResult(
    val matched: Boolean,
    val updatedBatteryArmed: Pair<Int, Boolean>? = null,
)

interface ConditionPlugin<T : Condition> {
    val pluginId: String
    val category: TriggerCategory
    val conditionClass: KClass<T>
    fun createDefault(): T
    fun evaluate(condition: T, snapshot: DeviceSnapshot, context: ConditionEvalContext): ConditionPluginResult
}

class TriggerPluginRegistry(
    initialPlugins: List<ConditionPlugin<out Condition>> = defaultPlugins(),
) {
    private val pluginsById = LinkedHashMap<String, ConditionPlugin<out Condition>>()

    init {
        initialPlugins.forEach { register(it) }
    }

    fun register(plugin: ConditionPlugin<out Condition>) {
        pluginsById[plugin.pluginId] = plugin
    }

    fun allPlugins(): List<ConditionPlugin<out Condition>> = pluginsById.values.toList()

    fun pluginsInCategory(category: TriggerCategory): List<ConditionPlugin<out Condition>> =
        pluginsById.values.filter { it.category == category }

    @Suppress("UNCHECKED_CAST")
    fun evaluate(
        condition: Condition,
        snapshot: DeviceSnapshot,
        context: ConditionEvalContext,
    ): ConditionPluginResult {
        val plugin = pluginsById[condition.pluginId] as? ConditionPlugin<Condition>
            ?: return ConditionPluginResult(matched = false)
        return plugin.evaluate(condition, snapshot, context)
    }

    companion object {
        const val SELF_PACKAGE_ID = "io.github.mostafatarek00.alertflow"

        fun defaultPlugins(): List<ConditionPlugin<out Condition>> = listOf(
            AirplaneModePlugin,
            WifiStatePlugin,
            CellularStatePlugin,
            VolteStatePlugin,
            VowifiStatePlugin,
            BatteryLevelPlugin,
            BatteryTemperaturePlugin,
            ChargingStatePlugin,
            AppNotificationPlugin,
            BluetoothPlugin,
            TimeWindowPlugin,
        )
    }
}

private object AirplaneModePlugin : ConditionPlugin<AirplaneModeCondition> {
    override val pluginId = AirplaneModeCondition.PLUGIN_ID
    override val category = TriggerCategory.CONNECTIVITY
    override val conditionClass = AirplaneModeCondition::class
    override fun createDefault() = AirplaneModeCondition()
    override fun evaluate(
        condition: AirplaneModeCondition,
        snapshot: DeviceSnapshot,
        context: ConditionEvalContext,
    ) = ConditionPluginResult(matched = snapshot.airplaneModeOn == condition.expectedOn)
}

private object WifiStatePlugin : ConditionPlugin<WifiStateCondition> {
    override val pluginId = WifiStateCondition.PLUGIN_ID
    override val category = TriggerCategory.CONNECTIVITY
    override val conditionClass = WifiStateCondition::class
    override fun createDefault() = WifiStateCondition()
    override fun evaluate(
        condition: WifiStateCondition,
        snapshot: DeviceSnapshot,
        context: ConditionEvalContext,
    ): ConditionPluginResult {
        val wifi = snapshot.wifi
        val ssidFilter = condition.ssidFilter.trim()
        val matched = when (condition.match) {
            WifiMatchMode.ENABLED -> wifi.enabled
            WifiMatchMode.DISABLED -> !wifi.enabled
            WifiMatchMode.CONNECTED ->
                wifi.connected && (ssidFilter.isEmpty() || wifi.ssid.equals(ssidFilter, ignoreCase = true))
            WifiMatchMode.DISCONNECTED ->
                if (ssidFilter.isEmpty()) !wifi.connected else !wifi.connected || !wifi.ssid.equals(ssidFilter, ignoreCase = true)
        }
        return ConditionPluginResult(matched = matched)
    }
}

private object CellularStatePlugin : ConditionPlugin<CellularStateCondition> {
    override val pluginId = CellularStateCondition.PLUGIN_ID
    override val category = TriggerCategory.CONNECTIVITY
    override val conditionClass = CellularStateCondition::class
    override fun createDefault() = CellularStateCondition()
    override fun evaluate(
        condition: CellularStateCondition,
        snapshot: DeviceSnapshot,
        context: ConditionEvalContext,
    ): ConditionPluginResult {
        val minBars = condition.minSignalBars.coerceIn(1, 4)
        val matched = SimMatcher.evaluate(condition.sim, snapshot.sims) { sim ->
            when (condition.match) {
                CellularMatchMode.IN_SERVICE -> sim.serviceState == CellularServiceState.IN_SERVICE
                CellularMatchMode.OUT_OF_SERVICE ->
                    sim.serviceState == CellularServiceState.OUT_OF_SERVICE ||
                        sim.serviceState == CellularServiceState.POWER_OFF
                CellularMatchMode.EMERGENCY_ONLY -> sim.serviceState == CellularServiceState.EMERGENCY_ONLY
                CellularMatchMode.NO_SIGNAL ->
                    sim.serviceState != CellularServiceState.IN_SERVICE || sim.signalLevel == 0
                CellularMatchMode.POWER_OFF -> sim.serviceState == CellularServiceState.POWER_OFF
                CellularMatchMode.UNAVAILABLE -> sim.isCellularUnavailable
                CellularMatchMode.SIGNAL_AT_LEAST ->
                    sim.serviceState == CellularServiceState.IN_SERVICE && sim.signalLevel >= minBars
            }
        }
        return ConditionPluginResult(matched = matched)
    }
}

private object VolteStatePlugin : ConditionPlugin<VolteStateCondition> {
    override val pluginId = VolteStateCondition.PLUGIN_ID
    override val category = TriggerCategory.CONNECTIVITY
    override val conditionClass = VolteStateCondition::class
    override fun createDefault() = VolteStateCondition()
    override fun evaluate(
        condition: VolteStateCondition,
        snapshot: DeviceSnapshot,
        context: ConditionEvalContext,
    ): ConditionPluginResult {
        val matched = SimMatcher.evaluate(condition.sim, snapshot.sims) { sim ->
            sim.volte.matches(
                expectedActive = condition.expectedActive,
                treatUnknownAsInactive = condition.treatUnknownAsInactive,
            )
        }
        return ConditionPluginResult(matched = matched)
    }
}

private object VowifiStatePlugin : ConditionPlugin<VowifiStateCondition> {
    override val pluginId = VowifiStateCondition.PLUGIN_ID
    override val category = TriggerCategory.CONNECTIVITY
    override val conditionClass = VowifiStateCondition::class
    override fun createDefault() = VowifiStateCondition()
    override fun evaluate(
        condition: VowifiStateCondition,
        snapshot: DeviceSnapshot,
        context: ConditionEvalContext,
    ): ConditionPluginResult {
        val matched = SimMatcher.evaluate(condition.sim, snapshot.sims) { sim ->
            sim.vowifi.matches(
                expectedActive = condition.expectedActive,
                treatUnknownAsInactive = condition.treatUnknownAsInactive,
            )
        }
        return ConditionPluginResult(matched = matched)
    }
}

private object BatteryLevelPlugin : ConditionPlugin<BatteryLevelCondition> {
    override val pluginId = BatteryLevelCondition.PLUGIN_ID
    override val category = TriggerCategory.BATTERY
    override val conditionClass = BatteryLevelCondition::class
    override fun createDefault() = BatteryLevelCondition()
    override fun evaluate(
        condition: BatteryLevelCondition,
        snapshot: DeviceSnapshot,
        context: ConditionEvalContext,
    ): ConditionPluginResult {
        val currentlyArmed = context.batteryArmed[context.conditionKey] ?: true
        val outcome = BatteryHysteresis.evaluate(condition, snapshot.battery, currentlyArmed)
        return ConditionPluginResult(
            matched = outcome.matched,
            updatedBatteryArmed = context.conditionKey to outcome.nextArmed,
        )
    }
}

private object BatteryTemperaturePlugin : ConditionPlugin<BatteryTemperatureCondition> {
    override val pluginId = BatteryTemperatureCondition.PLUGIN_ID
    override val category = TriggerCategory.BATTERY
    override val conditionClass = BatteryTemperatureCondition::class
    override fun createDefault() = BatteryTemperatureCondition()
    override fun evaluate(
        condition: BatteryTemperatureCondition,
        snapshot: DeviceSnapshot,
        context: ConditionEvalContext,
    ): ConditionPluginResult {
        val currentlyArmed = context.batteryArmed[context.conditionKey] ?: true
        val outcome = BatteryHysteresis.evaluateTemperature(condition, snapshot.battery, currentlyArmed)
        return ConditionPluginResult(
            matched = outcome.matched,
            updatedBatteryArmed = context.conditionKey to outcome.nextArmed,
        )
    }
}

private object ChargingStatePlugin : ConditionPlugin<ChargingStateCondition> {
    override val pluginId = ChargingStateCondition.PLUGIN_ID
    override val category = TriggerCategory.BATTERY
    override val conditionClass = ChargingStateCondition::class
    override fun createDefault() = ChargingStateCondition()
    override fun evaluate(
        condition: ChargingStateCondition,
        snapshot: DeviceSnapshot,
        context: ConditionEvalContext,
    ): ConditionPluginResult {
        val battery = snapshot.battery
        val matched = when (condition.expected) {
            ChargingEventTarget.PLUGGED -> battery.isChargingOrFull
            ChargingEventTarget.UNPLUGGED -> battery.isDischarging
            ChargingEventTarget.FULL ->
                battery.chargingStatus == ChargingStatus.FULL ||
                    (battery.isChargingOrFull && battery.levelPercent >= 100)
        }
        return ConditionPluginResult(matched = matched)
    }
}

private object AppNotificationPlugin : ConditionPlugin<AppNotificationCondition> {
    override val pluginId = AppNotificationCondition.PLUGIN_ID
    override val category = TriggerCategory.EXTENSIONS
    override val conditionClass = AppNotificationCondition::class
    override fun createDefault() = AppNotificationCondition()
    override fun evaluate(
        condition: AppNotificationCondition,
        snapshot: DeviceSnapshot,
        context: ConditionEvalContext,
    ): ConditionPluginResult {
        val pkgFilter = condition.packageName.trim().lowercase()
        val includes = condition.includeKeywords.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        val excludes = condition.excludeKeywords.map { it.trim().lowercase() }.filter { it.isNotEmpty() }

        // Prevent accidental wildcard rules matching every notification on the phone.
        if (pkgFilter.isEmpty() && includes.isEmpty()) {
            return ConditionPluginResult(matched = false)
        }

        val matched = snapshot.activeNotifications.any { notif ->
            val pkg = notif.packageName.lowercase()
            // Never trigger on AlertFlow's own notifications (prevents infinite alert loops).
            if (pkg == TriggerPluginRegistry.SELF_PACKAGE_ID) return@any false
            if (pkgFilter.isNotEmpty() && pkg != pkgFilter && !pkg.contains(pkgFilter)) return@any false

            val fullText = "${notif.title} ${notif.body}".lowercase()
            if (excludes.any { fullText.contains(it) }) return@any false
            if (includes.isEmpty()) return@any true

            val haystack = when (condition.matchField) {
                NotificationMatchField.TITLE -> notif.title.lowercase()
                NotificationMatchField.BODY -> notif.body.lowercase()
                NotificationMatchField.BOTH -> fullText
            }
            includes.any { haystack.contains(it) }
        }
        return ConditionPluginResult(matched = matched)
    }
}

private object BluetoothPlugin : ConditionPlugin<BluetoothCondition> {
    override val pluginId = BluetoothCondition.PLUGIN_ID
    override val category = TriggerCategory.EXTENSIONS
    override val conditionClass = BluetoothCondition::class
    override fun createDefault() = BluetoothCondition()
    override fun evaluate(
        condition: BluetoothCondition,
        snapshot: DeviceSnapshot,
        context: ConditionEvalContext,
    ): ConditionPluginResult {
        val bt = snapshot.bluetooth
        val filter = condition.deviceNameFilter.trim()
        val hasTargetDevice = if (filter.isEmpty()) {
            bt.hasAnyConnectedDevice
        } else {
            bt.connectedDeviceNames.any { it.contains(filter, ignoreCase = true) }
        }
        val matched = when (condition.match) {
            BluetoothMatchMode.ADAPTER_OFF -> !bt.adapterEnabled
            BluetoothMatchMode.CONNECTED -> bt.adapterEnabled && hasTargetDevice
            BluetoothMatchMode.DISCONNECTED -> !bt.adapterEnabled || !hasTargetDevice
        }
        return ConditionPluginResult(matched = matched)
    }
}

private object TimeWindowPlugin : ConditionPlugin<TimeWindowCondition> {
    override val pluginId = TimeWindowCondition.PLUGIN_ID
    override val category = TriggerCategory.EXTENSIONS
    override val conditionClass = TimeWindowCondition::class
    override fun createDefault() = TimeWindowCondition()
    override fun evaluate(
        condition: TimeWindowCondition,
        snapshot: DeviceSnapshot,
        context: ConditionEvalContext,
    ): ConditionPluginResult {
        val ts = if (snapshot.timestampMs > 0L) snapshot.timestampMs else context.nowMs
        val matched = ScheduleEvaluator.isInsideWindow(
            epochMs = ts,
            startMinutesOfDay = condition.startMinutesOfDay,
            endMinutesOfDay = condition.endMinutesOfDay,
            daysOfWeek = condition.daysOfWeek,
            timeZone = context.timeZone,
        )
        return ConditionPluginResult(matched = matched)
    }
}
