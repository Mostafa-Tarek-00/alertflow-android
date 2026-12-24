package io.github.mostafatarek00.alertflow.domain.plugin

import io.github.mostafatarek00.alertflow.domain.model.AirplaneModeCondition
import io.github.mostafatarek00.alertflow.domain.model.AlertAudioStream
import io.github.mostafatarek00.alertflow.domain.model.AppNotificationCondition
import io.github.mostafatarek00.alertflow.domain.model.BatteryChargingFilter
import io.github.mostafatarek00.alertflow.domain.model.BatteryLevelCondition
import io.github.mostafatarek00.alertflow.domain.model.BatteryTemperatureCondition
import io.github.mostafatarek00.alertflow.domain.model.BluetoothCondition
import io.github.mostafatarek00.alertflow.domain.model.BluetoothMatchMode
import io.github.mostafatarek00.alertflow.domain.model.CellularMatchMode
import io.github.mostafatarek00.alertflow.domain.model.CellularStateCondition
import io.github.mostafatarek00.alertflow.domain.model.ComparisonOperator
import io.github.mostafatarek00.alertflow.domain.model.ConditionGroup
import io.github.mostafatarek00.alertflow.domain.model.DeliveryOptions
import io.github.mostafatarek00.alertflow.domain.model.LogicalOperator
import io.github.mostafatarek00.alertflow.domain.model.NotificationConfig
import io.github.mostafatarek00.alertflow.domain.model.NotificationMatchField
import io.github.mostafatarek00.alertflow.domain.model.PlaybackMode
import io.github.mostafatarek00.alertflow.domain.model.Rule
import io.github.mostafatarek00.alertflow.domain.model.RuleRole
import io.github.mostafatarek00.alertflow.domain.model.SimSelector
import io.github.mostafatarek00.alertflow.domain.model.SimTargetType
import io.github.mostafatarek00.alertflow.domain.model.SoundConfig
import io.github.mostafatarek00.alertflow.domain.model.SoundSourceType
import io.github.mostafatarek00.alertflow.domain.model.VibrationPattern
import io.github.mostafatarek00.alertflow.domain.model.VolteStateCondition
import io.github.mostafatarek00.alertflow.domain.model.VowifiStateCondition

enum class TemplateCategory {
    BATTERY,
    NETWORK,
    PHONE_AND_APPS,
}

data class RuleTemplate(
    val templateId: String,
    val category: TemplateCategory,
    val title: String,
    val description: String,
    val rules: List<Rule>,
)

object BuiltinTemplates {

    const val TEMPLATE_SIM1_SIGNAL_LOST_ID = "tpl-sim1-signal-lost"
    const val TEMPLATE_SIM1_SIGNAL_RESTORED_ID = "tpl-sim1-signal-restored"

    fun allTemplates(): List<RuleTemplate> = listOf(
        batteryLowTemplate(),
        batteryCharged80Template(),
        batteryFull100Template(),
        batteryOverheatingTemplate(),
        sim1SignalPairTemplate(),
        sim2OrEsimSignalLostTemplate(),
        sim1CellularAndVowifiLostTemplate(),
        sim1VolteDropWhileInServiceTemplate(),
        sim1FullConnectivityReadyTemplate(),
        vipAppNotificationTemplate(),
        bluetoothDisconnectTemplate(),
    )

    fun sim1SignalPairTemplate(): RuleTemplate {
        val alertRule = Rule(
            id = TEMPLATE_SIM1_SIGNAL_LOST_ID,
            name = "SIM 1 — Signal Lost",
            enabled = true,
            role = RuleRole.ALERT,
            conditionGroup = ConditionGroup(
                operator = LogicalOperator.OR,
                children = listOf(
                    CellularStateCondition(
                        sim = SimSelector(SimTargetType.SIM_1),
                        match = CellularMatchMode.UNAVAILABLE,
                    ),
                    AirplaneModeCondition(expectedOn = true),
                ),
            ),
            sound = SoundConfig(
                sourceType = SoundSourceType.DEFAULT_RINGTONE,
                playbackMode = PlaybackMode.LOOP_UNTIL_STOPPED,
                pauseBetweenPlaysSec = 2,
                audioStream = AlertAudioStream.ALARM,
                bypassSilentAndDnd = true,
                vibration = VibrationPattern.DOUBLE_PULSE,
            ),
            notification = NotificationConfig(
                enabled = true,
                titleTemplate = "{sim} — Signal Lost",
                bodyTemplate = "Cellular: {service} | VoWiFi: {vowifi} | Airplane: {airplane}",
                showStopAction = true,
                fullScreenLockAlert = false,
            ),
            delivery = DeliveryOptions(
                debounceSec = 2,
                airplaneModeDelaySec = 3,
                reNotifyOnWifiReconnect = true,
                cooldownSec = 5,
                resetDebounceSec = 2,
            ),
        )

        val restoreRule = Rule(
            id = TEMPLATE_SIM1_SIGNAL_RESTORED_ID,
            name = "SIM 1 — Signal Restored",
            enabled = true,
            role = RuleRole.RESTORE,
            conditionGroup = ConditionGroup(
                operator = LogicalOperator.AND,
                children = listOf(
                    CellularStateCondition(
                        sim = SimSelector(SimTargetType.SIM_1),
                        match = CellularMatchMode.IN_SERVICE,
                    ),
                    AirplaneModeCondition(expectedOn = false),
                ),
            ),
            sound = SoundConfig(
                sourceType = SoundSourceType.DEFAULT_NOTIFICATION,
                playbackMode = PlaybackMode.REPEAT_N_TIMES,
                repeatCount = 3,
                pauseBetweenPlaysSec = 2,
                audioStream = AlertAudioStream.ALARM,
                vibration = VibrationPattern.SHORT_PULSE,
            ),
            notification = NotificationConfig(
                enabled = true,
                titleTemplate = "{sim} — Signal Restored",
                bodyTemplate = "Back in service ({signal}) | VoLTE: {volte}",
                showStopAction = true,
                autoDismissSec = 10,
            ),
            delivery = DeliveryOptions(
                debounceSec = 2,
                airplaneModeDelaySec = 0,
                reNotifyOnWifiReconnect = false,
                cooldownSec = 5,
                resetDebounceSec = 2,
            ),
            linkedCancelRuleIds = listOf(TEMPLATE_SIM1_SIGNAL_LOST_ID),
        )

        return RuleTemplate(
            templateId = "pair-sim1-signal",
            category = TemplateCategory.NETWORK,
            title = "SIM 1 Signal Lost + Auto-Restore Pair",
            description = "Rings continuously on SIM 1 outage or Airplane Mode, re-notifies once Wi-Fi reconnects, and auto-stops with 3 chimes when service returns.",
            rules = listOf(alertRule, restoreRule),
        )
    }

    fun sim1CellularAndVowifiLostTemplate(): RuleTemplate = RuleTemplate(
        templateId = "sim1-cell-and-vowifi-lost",
        category = TemplateCategory.NETWORK,
        title = "SIM 1 Cellular & VoWiFi Both Unavailable",
        description = "Alerts only when BOTH cellular signal AND Wi-Fi Calling (VoWiFi) are unavailable on SIM 1.",
        rules = listOf(
            Rule(
                id = "tpl-sim1-cell-vowifi-lost",
                name = "SIM 1 — No Cellular or VoWiFi",
                role = RuleRole.ALERT,
                conditionGroup = ConditionGroup(
                    operator = LogicalOperator.AND,
                    children = listOf(
                        CellularStateCondition(
                            sim = SimSelector(SimTargetType.SIM_1),
                            match = CellularMatchMode.UNAVAILABLE,
                        ),
                        VowifiStateCondition(
                            sim = SimSelector(SimTargetType.SIM_1),
                            expectedActive = false,
                            treatUnknownAsInactive = true,
                        ),
                    ),
                ),
                notification = NotificationConfig(
                    titleTemplate = "{sim} — Completely Unreachable",
                    bodyTemplate = "Cellular ({service}) and VoWiFi ({vowifi}) unavailable",
                ),
            ),
        ),
    )

    fun sim1VolteDropWhileInServiceTemplate(): RuleTemplate = RuleTemplate(
        templateId = "sim1-volte-inactive",
        category = TemplateCategory.NETWORK,
        title = "SIM 1 VoLTE Dropped While In Service",
        description = "Notifies when SIM 1 has cellular signal but VoLTE drops to legacy voice.",
        rules = listOf(
            Rule(
                id = "tpl-sim1-volte-drop",
                name = "SIM 1 — VoLTE Inactive",
                role = RuleRole.ALERT,
                conditionGroup = ConditionGroup(
                    operator = LogicalOperator.AND,
                    children = listOf(
                        CellularStateCondition(
                            sim = SimSelector(SimTargetType.SIM_1),
                            match = CellularMatchMode.IN_SERVICE,
                        ),
                        VolteStateCondition(
                            sim = SimSelector(SimTargetType.SIM_1),
                            expectedActive = false,
                            treatUnknownAsInactive = false,
                        ),
                    ),
                ),
                sound = SoundConfig(
                    sourceType = SoundSourceType.DEFAULT_NOTIFICATION,
                    playbackMode = PlaybackMode.PLAY_ONCE,
                    audioStream = AlertAudioStream.MEDIA,
                    vibration = VibrationPattern.SHORT_PULSE,
                ),
                notification = NotificationConfig(
                    titleTemplate = "{sim} — VoLTE Inactive",
                    bodyTemplate = "Cellular is {service}, but VoLTE is {volte}",
                    autoDismissSec = 30,
                ),
            ),
        ),
    )

    fun sim1FullConnectivityReadyTemplate(): RuleTemplate = RuleTemplate(
        templateId = "sim1-all-three-active",
        category = TemplateCategory.NETWORK,
        title = "SIM 1 Full Voice Ready (Cellular + VoLTE + VoWiFi)",
        description = "Compound rule matching when Cellular, VoLTE, and VoWiFi are all active together.",
        rules = listOf(
            Rule(
                id = "tpl-sim1-all-active",
                name = "SIM 1 — Cellular + VoLTE + VoWiFi Active",
                role = RuleRole.RESTORE,
                conditionGroup = ConditionGroup(
                    operator = LogicalOperator.AND,
                    children = listOf(
                        CellularStateCondition(SimSelector(SimTargetType.SIM_1), CellularMatchMode.IN_SERVICE),
                        VolteStateCondition(SimSelector(SimTargetType.SIM_1), expectedActive = true),
                        VowifiStateCondition(SimSelector(SimTargetType.SIM_1), expectedActive = true),
                    ),
                ),
                sound = SoundConfig(
                    sourceType = SoundSourceType.DEFAULT_NOTIFICATION,
                    playbackMode = PlaybackMode.PLAY_ONCE,
                    vibration = VibrationPattern.SHORT_PULSE,
                ),
                notification = NotificationConfig(
                    titleTemplate = "{sim} — Full Voice Ready",
                    bodyTemplate = "Cellular {service} | VoLTE {volte} | VoWiFi {vowifi}",
                    autoDismissSec = 15,
                ),
            ),
        ),
    )

    fun sim2OrEsimSignalLostTemplate(): RuleTemplate = RuleTemplate(
        templateId = "sim2-signal-lost",
        category = TemplateCategory.NETWORK,
        title = "SIM 2 / eSIM Signal Lost",
        description = "Alerts when SIM 2 (or eSIM) loses cellular signal.",
        rules = listOf(
            Rule(
                id = "tpl-sim2-signal-lost",
                name = "SIM 2 — Signal Lost",
                role = RuleRole.ALERT,
                conditionGroup = ConditionGroup(
                    operator = LogicalOperator.AND,
                    children = listOf(
                        CellularStateCondition(
                            sim = SimSelector(SimTargetType.SIM_2),
                            match = CellularMatchMode.UNAVAILABLE,
                        ),
                    ),
                ),
                notification = NotificationConfig(
                    titleTemplate = "{sim} — Signal Lost",
                    bodyTemplate = "Cellular: {service} | VoWiFi: {vowifi}",
                ),
            ),
        ),
    )

    fun batteryLowTemplate(): RuleTemplate = RuleTemplate(
        templateId = "battery-low-20",
        category = TemplateCategory.BATTERY,
        title = "Battery Low (<= 20% Discharging)",
        description = "Plays a chime once when battery drops to 20% while discharging, with 2% hysteresis.",
        rules = listOf(
            Rule(
                id = "tpl-battery-low-20",
                name = "Battery Low",
                role = RuleRole.ALERT,
                conditionGroup = ConditionGroup(
                    operator = LogicalOperator.AND,
                    children = listOf(
                        BatteryLevelCondition(
                            operator = ComparisonOperator.LTE,
                            thresholdPercent = 20,
                            chargingFilter = BatteryChargingFilter.DISCHARGING,
                            hysteresisPercent = 2,
                        ),
                    ),
                ),
                sound = SoundConfig(
                    sourceType = SoundSourceType.DEFAULT_NOTIFICATION,
                    playbackMode = PlaybackMode.REPEAT_N_TIMES,
                    repeatCount = 2,
                    pauseBetweenPlaysSec = 2,
                    audioStream = AlertAudioStream.ALARM,
                    vibration = VibrationPattern.DOUBLE_PULSE,
                ),
                notification = NotificationConfig(
                    titleTemplate = "Battery Low — {battery}",
                    bodyTemplate = "Status: {charging}. Connect charger soon.",
                    autoDismissSec = 0,
                ),
                delivery = DeliveryOptions(
                    debounceSec = 0,
                    airplaneModeDelaySec = 0,
                    reNotifyOnWifiReconnect = false,
                    cooldownSec = 5,
                    resetDebounceSec = 1,
                ),
            ),
        ),
    )

    fun batteryCharged80Template(): RuleTemplate = RuleTemplate(
        templateId = "battery-charged-80",
        category = TemplateCategory.BATTERY,
        title = "Battery Charged (>= 80% Charging)",
        description = "Notifies once at 80% while charging to help protect battery health.",
        rules = listOf(
            Rule(
                id = "tpl-battery-80",
                name = "Battery Charged",
                role = RuleRole.ALERT,
                conditionGroup = ConditionGroup(
                    operator = LogicalOperator.AND,
                    children = listOf(
                        BatteryLevelCondition(
                            operator = ComparisonOperator.GTE,
                            thresholdPercent = 80,
                            chargingFilter = BatteryChargingFilter.CHARGING,
                            hysteresisPercent = 2,
                        ),
                    ),
                ),
                sound = SoundConfig(
                    sourceType = SoundSourceType.DEFAULT_NOTIFICATION,
                    playbackMode = PlaybackMode.PLAY_ONCE,
                    audioStream = AlertAudioStream.MEDIA,
                    vibration = VibrationPattern.SHORT_PULSE,
                ),
                notification = NotificationConfig(
                    titleTemplate = "Battery Charged — {battery}",
                    bodyTemplate = "Target charge limit reached ({charging}).",
                    autoDismissSec = 60,
                ),
                delivery = DeliveryOptions(
                    debounceSec = 0,
                    airplaneModeDelaySec = 0,
                    reNotifyOnWifiReconnect = false,
                    cooldownSec = 5,
                    resetDebounceSec = 1,
                ),
            ),
        ),
    )

    fun batteryFull100Template(): RuleTemplate = RuleTemplate(
        templateId = "battery-full-100",
        category = TemplateCategory.BATTERY,
        title = "Battery Full (100% Charging)",
        description = "Alerts when battery reaches 100% while plugged in.",
        rules = listOf(
            Rule(
                id = "tpl-battery-100",
                name = "Battery Full",
                role = RuleRole.ALERT,
                conditionGroup = ConditionGroup(
                    operator = LogicalOperator.AND,
                    children = listOf(
                        BatteryLevelCondition(
                            operator = ComparisonOperator.GTE,
                            thresholdPercent = 100,
                            chargingFilter = BatteryChargingFilter.CHARGING,
                            hysteresisPercent = 2,
                        ),
                    ),
                ),
                sound = SoundConfig(
                    sourceType = SoundSourceType.DEFAULT_NOTIFICATION,
                    playbackMode = PlaybackMode.REPEAT_N_TIMES,
                    repeatCount = 2,
                    pauseBetweenPlaysSec = 2,
                    audioStream = AlertAudioStream.ALARM,
                    vibration = VibrationPattern.SHORT_PULSE,
                ),
                notification = NotificationConfig(
                    titleTemplate = "Battery Full — {battery}",
                    bodyTemplate = "Unplug charger ({charging}).",
                    autoDismissSec = 0,
                ),
                delivery = DeliveryOptions(
                    debounceSec = 0,
                    airplaneModeDelaySec = 0,
                    reNotifyOnWifiReconnect = false,
                    cooldownSec = 5,
                    resetDebounceSec = 1,
                ),
            ),
        ),
    )

    fun batteryOverheatingTemplate(): RuleTemplate = RuleTemplate(
        templateId = "battery-overheat-42",
        category = TemplateCategory.BATTERY,
        title = "Battery Overheating (>= 42°C)",
        description = "Alerts if battery temperature reaches 42°C while charging, with 2°C hysteresis.",
        rules = listOf(
            Rule(
                id = "tpl-battery-temp-42",
                name = "Battery Overheating",
                role = RuleRole.ALERT,
                conditionGroup = ConditionGroup(
                    operator = LogicalOperator.AND,
                    children = listOf(
                        BatteryTemperatureCondition(
                            operator = ComparisonOperator.GTE,
                            thresholdCelsius = 42,
                            chargingFilter = BatteryChargingFilter.CHARGING,
                            hysteresisCelsius = 2,
                        ),
                    ),
                ),
                sound = SoundConfig(
                    sourceType = SoundSourceType.DEFAULT_ALARM,
                    playbackMode = PlaybackMode.REPEAT_N_TIMES,
                    repeatCount = 3,
                    pauseBetweenPlaysSec = 2,
                    audioStream = AlertAudioStream.ALARM,
                    vibration = VibrationPattern.DOUBLE_PULSE,
                ),
                notification = NotificationConfig(
                    titleTemplate = "Battery Hot — {temp}",
                    bodyTemplate = "Battery reached {temp} ({battery}, {charging}). Unplug to cool down.",
                    autoDismissSec = 0,
                ),
                delivery = DeliveryOptions(
                    debounceSec = 2,
                    airplaneModeDelaySec = 0,
                    reNotifyOnWifiReconnect = false,
                    cooldownSec = 30,
                    resetDebounceSec = 2,
                ),
            ),
        ),
    )

    fun vipAppNotificationTemplate(): RuleTemplate = RuleTemplate(
        templateId = "vip-whatsapp-ring",
        category = TemplateCategory.PHONE_AND_APPS,
        title = "VIP App Message Alert (WhatsApp)",
        description = "Rings continuously on notifications from VIP contacts or keywords (requires optional Notification Access).",
        rules = listOf(
            Rule(
                id = "tpl-vip-app-alert",
                name = "VIP Message Alert",
                role = RuleRole.ALERT,
                conditionGroup = ConditionGroup(
                    operator = LogicalOperator.AND,
                    children = listOf(
                        AppNotificationCondition(
                            packageName = "com.whatsapp",
                            matchField = NotificationMatchField.TITLE,
                            includeKeywords = listOf("Family", "Urgent"),
                        ),
                    ),
                ),
                sound = SoundConfig(
                    sourceType = SoundSourceType.DEFAULT_RINGTONE,
                    playbackMode = PlaybackMode.LOOP_UNTIL_STOPPED,
                    pauseBetweenPlaysSec = 2,
                    audioStream = AlertAudioStream.ALARM,
                    maxRingDurationSec = 180,
                    crescendoSec = 5,
                    vibration = VibrationPattern.DOUBLE_PULSE,
                ),
                notification = NotificationConfig(
                    titleTemplate = "VIP Alert — {notif_title}",
                    bodyTemplate = "{notif_body}",
                    showStopAction = true,
                    fullScreenLockAlert = false,
                ),
                delivery = DeliveryOptions(
                    debounceSec = 0,
                    airplaneModeDelaySec = 0,
                    reNotifyOnWifiReconnect = false,
                    cooldownSec = 10,
                    resetDebounceSec = 2,
                ),
            ),
        ),
    )

    fun bluetoothDisconnectTemplate(): RuleTemplate = RuleTemplate(
        templateId = "bluetooth-disconnected",
        category = TemplateCategory.PHONE_AND_APPS,
        title = "Bluetooth Device Disconnected",
        description = "Notifies when a Bluetooth wearable, headset, or car disconnects (requires optional Bluetooth permission).",
        rules = listOf(
            Rule(
                id = "tpl-bt-disconnect",
                name = "Bluetooth Disconnected",
                role = RuleRole.ALERT,
                conditionGroup = ConditionGroup(
                    operator = LogicalOperator.AND,
                    children = listOf(
                        BluetoothCondition(
                            match = BluetoothMatchMode.DISCONNECTED,
                            deviceNameFilter = "",
                        ),
                    ),
                ),
                sound = SoundConfig(
                    sourceType = SoundSourceType.DEFAULT_NOTIFICATION,
                    playbackMode = PlaybackMode.REPEAT_N_TIMES,
                    repeatCount = 2,
                    pauseBetweenPlaysSec = 1,
                    audioStream = AlertAudioStream.ALARM,
                    vibration = VibrationPattern.SHORT_PULSE,
                ),
                notification = NotificationConfig(
                    titleTemplate = "Bluetooth Disconnected",
                    bodyTemplate = "Bluetooth status: {bt}",
                    autoDismissSec = 30,
                ),
                delivery = DeliveryOptions(
                    debounceSec = 2,
                    airplaneModeDelaySec = 0,
                    reNotifyOnWifiReconnect = false,
                    cooldownSec = 10,
                    resetDebounceSec = 2,
                ),
            ),
        ),
    )
}
