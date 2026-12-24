package io.github.mostafatarek00.alertflow.helpers

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AirplanemodeActive
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.Power
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiCalling3
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import io.github.mostafatarek00.alertflow.R
import io.github.mostafatarek00.alertflow.domain.engine.ScheduleEvaluator
import io.github.mostafatarek00.alertflow.domain.model.AirplaneModeCondition
import io.github.mostafatarek00.alertflow.domain.model.AlertAudioStream
import io.github.mostafatarek00.alertflow.domain.model.AlertEventKind
import io.github.mostafatarek00.alertflow.domain.model.AppNotificationCondition
import io.github.mostafatarek00.alertflow.domain.model.BatteryChargingFilter
import io.github.mostafatarek00.alertflow.domain.model.BatteryLevelCondition
import io.github.mostafatarek00.alertflow.domain.model.BatteryTemperatureCondition
import io.github.mostafatarek00.alertflow.domain.model.BluetoothCondition
import io.github.mostafatarek00.alertflow.domain.model.BluetoothMatchMode
import io.github.mostafatarek00.alertflow.domain.model.CellularMatchMode
import io.github.mostafatarek00.alertflow.domain.model.CellularStateCondition
import io.github.mostafatarek00.alertflow.domain.model.ChargingEventTarget
import io.github.mostafatarek00.alertflow.domain.model.ChargingStateCondition
import io.github.mostafatarek00.alertflow.domain.model.ComparisonOperator
import io.github.mostafatarek00.alertflow.domain.model.Condition
import io.github.mostafatarek00.alertflow.domain.model.ConditionGroup
import io.github.mostafatarek00.alertflow.domain.model.ConditionNode
import io.github.mostafatarek00.alertflow.domain.model.InCallAudioBehavior
import io.github.mostafatarek00.alertflow.domain.model.LogicalOperator
import io.github.mostafatarek00.alertflow.domain.model.NotificationMatchField
import io.github.mostafatarek00.alertflow.domain.model.PlaybackMode
import io.github.mostafatarek00.alertflow.domain.model.QuietHoursBehavior
import io.github.mostafatarek00.alertflow.domain.model.RuleLifecyclePhase
import io.github.mostafatarek00.alertflow.domain.model.SimSelector
import io.github.mostafatarek00.alertflow.domain.model.SimTargetType
import io.github.mostafatarek00.alertflow.domain.model.SoundConfig
import io.github.mostafatarek00.alertflow.domain.model.SoundSourceType
import io.github.mostafatarek00.alertflow.domain.model.TimeWindowCondition
import io.github.mostafatarek00.alertflow.domain.model.VibrationPattern
import io.github.mostafatarek00.alertflow.domain.model.VolteStateCondition
import io.github.mostafatarek00.alertflow.domain.model.VowifiStateCondition
import io.github.mostafatarek00.alertflow.domain.model.WifiMatchMode
import io.github.mostafatarek00.alertflow.domain.model.WifiStateCondition

/**
 * Localized Compose display labels and human-readable summaries for rules, conditions,
 * audio/schedule configuration, lifecycle phases, and alert events.
 */
object RuleDisplayHelper {

    @Composable
    fun phaseLabel(phase: RuleLifecyclePhase): String = when (phase) {
        RuleLifecyclePhase.IDLE -> stringResource(R.string.phase_idle)
        RuleLifecyclePhase.DEBOUNCING -> stringResource(R.string.phase_debouncing)
        RuleLifecyclePhase.ACTIVE -> stringResource(R.string.phase_active)
        RuleLifecyclePhase.ACKNOWLEDGED -> stringResource(R.string.phase_acknowledged)
    }

    @Composable
    fun simLabel(selector: SimSelector): String = when (selector.targetType) {
        SimTargetType.SIM_1 -> stringResource(R.string.sim_target_1)
        SimTargetType.SIM_2 -> stringResource(R.string.sim_target_2)
        SimTargetType.ESIM -> stringResource(R.string.sim_target_esim)
        SimTargetType.ANY_ACTIVE_SIM -> stringResource(R.string.sim_target_any)
        SimTargetType.ALL_ACTIVE_SIMS -> stringResource(R.string.sim_target_all)
        SimTargetType.SPECIFIC_SUBSCRIPTION -> "SIM #${selector.subscriptionId ?: "?"}"
    }

    @Composable
    fun conditionTypeLabel(condition: Condition): String = when (condition) {
        is AirplaneModeCondition -> stringResource(R.string.cond_airplane)
        is WifiStateCondition -> stringResource(R.string.cond_wifi)
        is CellularStateCondition -> stringResource(R.string.cond_cellular)
        is VolteStateCondition -> stringResource(R.string.cond_volte)
        is VowifiStateCondition -> stringResource(R.string.cond_vowifi)
        is BatteryLevelCondition -> stringResource(R.string.cond_battery_level)
        is BatteryTemperatureCondition -> stringResource(R.string.cond_battery_temp)
        is ChargingStateCondition -> stringResource(R.string.cond_charging_state)
        is AppNotificationCondition -> stringResource(R.string.cond_app_notification)
        is BluetoothCondition -> stringResource(R.string.cond_bluetooth)
        is TimeWindowCondition -> stringResource(R.string.cond_time_window)
    }

    @Composable
    fun conditionTypeHint(condition: Condition): String = when (condition) {
        is AirplaneModeCondition -> stringResource(R.string.cond_airplane_hint)
        is WifiStateCondition -> stringResource(R.string.cond_wifi_hint)
        is CellularStateCondition -> stringResource(R.string.cond_cellular_hint)
        is VolteStateCondition -> stringResource(R.string.cond_volte_hint)
        is VowifiStateCondition -> stringResource(R.string.cond_vowifi_hint)
        is BatteryLevelCondition -> stringResource(R.string.cond_battery_level_hint)
        is BatteryTemperatureCondition -> stringResource(R.string.cond_battery_temp_hint)
        is ChargingStateCondition -> stringResource(R.string.cond_charging_state_hint)
        is AppNotificationCondition -> stringResource(R.string.cond_app_notification_hint)
        is BluetoothCondition -> stringResource(R.string.cond_bluetooth_hint)
        is TimeWindowCondition -> stringResource(R.string.cond_time_window_hint)
    }

    @Composable
    fun wifiModeLabel(mode: WifiMatchMode): String = when (mode) {
        WifiMatchMode.ENABLED -> stringResource(R.string.wifi_enabled)
        WifiMatchMode.DISABLED -> stringResource(R.string.wifi_disabled)
        WifiMatchMode.CONNECTED -> stringResource(R.string.wifi_connected)
        WifiMatchMode.DISCONNECTED -> stringResource(R.string.wifi_disconnected)
    }

    @Composable
    fun cellularModeLabel(mode: CellularMatchMode): String = when (mode) {
        CellularMatchMode.IN_SERVICE -> stringResource(R.string.cell_in_service)
        CellularMatchMode.OUT_OF_SERVICE -> stringResource(R.string.cell_out_of_service)
        CellularMatchMode.EMERGENCY_ONLY -> stringResource(R.string.cell_emergency)
        CellularMatchMode.NO_SIGNAL -> stringResource(R.string.cell_no_signal)
        CellularMatchMode.POWER_OFF -> stringResource(R.string.cell_power_off)
        CellularMatchMode.UNAVAILABLE -> stringResource(R.string.cell_unavailable)
        CellularMatchMode.SIGNAL_AT_LEAST -> stringResource(R.string.cell_signal_min)
    }

    @Composable
    fun batteryFilterLabel(filter: BatteryChargingFilter): String = when (filter) {
        BatteryChargingFilter.DISCHARGING -> stringResource(R.string.bat_filter_unplugged)
        BatteryChargingFilter.CHARGING -> stringResource(R.string.bat_filter_charging)
        BatteryChargingFilter.ANY -> stringResource(R.string.bat_either)
    }

    @Composable
    fun chargingTargetLabel(target: ChargingEventTarget): String = when (target) {
        ChargingEventTarget.PLUGGED -> stringResource(R.string.charging_plugged)
        ChargingEventTarget.UNPLUGGED -> stringResource(R.string.charging_unplugged)
        ChargingEventTarget.FULL -> stringResource(R.string.charging_full)
    }

    @Composable
    fun notificationMatchFieldLabel(field: NotificationMatchField): String = when (field) {
        NotificationMatchField.TITLE -> stringResource(R.string.notif_match_title)
        NotificationMatchField.BODY -> stringResource(R.string.notif_match_body)
        NotificationMatchField.BOTH -> stringResource(R.string.notif_match_both)
    }

    @Composable
    fun bluetoothModeLabel(mode: BluetoothMatchMode): String = when (mode) {
        BluetoothMatchMode.CONNECTED -> stringResource(R.string.bt_connected)
        BluetoothMatchMode.DISCONNECTED -> stringResource(R.string.bt_disconnected)
        BluetoothMatchMode.ADAPTER_OFF -> stringResource(R.string.bt_off)
    }

    @Composable
    fun playbackModeLabel(mode: PlaybackMode): String = when (mode) {
        PlaybackMode.LOOP_UNTIL_STOPPED -> stringResource(R.string.playback_loop)
        PlaybackMode.REPEAT_N_TIMES -> stringResource(R.string.playback_repeat_n)
        PlaybackMode.PLAY_ONCE -> stringResource(R.string.playback_once)
        PlaybackMode.SILENT -> stringResource(R.string.playback_silent)
    }

    /** Tab titles for the phone tone categories. */
    @Composable
    fun soundSourceLabel(source: SoundSourceType): String = when (source) {
        SoundSourceType.DEFAULT_RINGTONE -> stringResource(R.string.sound_tab_ringtones)
        SoundSourceType.DEFAULT_ALARM -> stringResource(R.string.sound_tab_alarms)
        SoundSourceType.DEFAULT_NOTIFICATION -> stringResource(R.string.sound_tab_notifications)
        SoundSourceType.CUSTOM_URI -> stringResource(R.string.sound_tab_file)
    }

    @Composable
    fun audioStreamLabel(stream: AlertAudioStream): String = when (stream) {
        AlertAudioStream.ALARM -> stringResource(R.string.stream_alarm)
        AlertAudioStream.RINGTONE -> stringResource(R.string.stream_ringtone)
        AlertAudioStream.MEDIA -> stringResource(R.string.stream_media)
    }

    @Composable
    fun vibrationLabel(pattern: VibrationPattern): String = when (pattern) {
        VibrationPattern.NONE -> stringResource(R.string.vib_none)
        VibrationPattern.SHORT_PULSE -> stringResource(R.string.vib_short)
        VibrationPattern.DOUBLE_PULSE -> stringResource(R.string.vib_double)
        VibrationPattern.LONG_CONTINUOUS -> stringResource(R.string.vib_long)
    }

    @Composable
    fun inCallBehaviorLabel(behavior: InCallAudioBehavior): String = when (behavior) {
        InCallAudioBehavior.MUTE_AUDIO -> stringResource(R.string.incall_mute)
        InCallAudioBehavior.VIBRATE_ONLY -> stringResource(R.string.incall_vibrate)
        InCallAudioBehavior.ALLOW_PLAYBACK -> stringResource(R.string.incall_allow)
    }

    @Composable
    fun quietHoursBehaviorLabel(behavior: QuietHoursBehavior): String = when (behavior) {
        QuietHoursBehavior.SILENCE_AUDIO_ONLY -> stringResource(R.string.quiet_silence_audio)
        QuietHoursBehavior.SUPPRESS_ALL -> stringResource(R.string.quiet_suppress_all)
    }

    @Composable
    fun eventKindLabel(kind: AlertEventKind): String = when (kind) {
        AlertEventKind.TRIGGERED -> stringResource(R.string.event_triggered)
        AlertEventKind.WIFI_RENOTIFIED -> stringResource(R.string.event_wifi_renotified)
        AlertEventKind.STOPPED_BY_USER -> stringResource(R.string.event_stopped_user)
        AlertEventKind.STOPPED_BY_RESTORE -> stringResource(R.string.event_stopped_restore)
        AlertEventKind.AUTO_RESET -> stringResource(R.string.event_auto_reset)
        AlertEventKind.ERROR -> stringResource(R.string.event_error)
    }

    /** Plain-language description of the conditions, also used to name alerts. */
    @Composable
    fun summarizeConditionTree(node: ConditionNode): String = when (node) {
        is ConditionGroup -> {
            val separator = stringResource(
                if (node.operator == LogicalOperator.AND) R.string.logic_and_short else R.string.logic_or_short,
            )
            node.children
                .map { child ->
                    val text = summarizeConditionTree(child)
                    if (child is ConditionGroup) "($text)" else text
                }
                .joinToString(" $separator ")
        }
        is AirplaneModeCondition ->
            stringResource(if (node.expectedOn) R.string.sum_airplane_on else R.string.sum_airplane_off)
        is WifiStateCondition -> wifiSummary(node)
        is CellularStateCondition -> cellularSummary(node)
        is VolteStateCondition -> capabilitySummary("VoLTE", node.expectedActive, node.sim)
        is VowifiStateCondition -> capabilitySummary("VoWiFi", node.expectedActive, node.sim)
        is BatteryLevelCondition -> withCharging(
            node.chargingFilter,
            stringResource(
                when {
                    node.operator == ComparisonOperator.LTE -> R.string.sum_battery_lte
                    // Nothing is above 100%.
                    node.operator == ComparisonOperator.GTE && node.thresholdPercent < 100 -> R.string.sum_battery_gte
                    else -> R.string.sum_battery_eq
                },
                "${node.thresholdPercent}%",
            ),
        )
        is BatteryTemperatureCondition -> withCharging(
            node.chargingFilter,
            stringResource(
                when (node.operator) {
                    ComparisonOperator.LTE -> R.string.sum_temp_lte
                    ComparisonOperator.GTE -> R.string.sum_temp_gte
                    ComparisonOperator.EQ -> R.string.sum_temp_eq
                },
                "${node.thresholdCelsius}°C",
            ),
        )
        is ChargingStateCondition -> chargingTargetLabel(node.expected)
        is AppNotificationCondition -> {
            val app = if (node.packageName.isBlank()) stringResource(R.string.any_app) else appName(node.packageName)
            val keywords = node.includeKeywords.joinToString(stringResource(R.string.list_separator))
            if (keywords.isEmpty()) {
                stringResource(R.string.sum_notification, app)
            } else {
                stringResource(R.string.sum_notification_keywords, app, keywords)
            }
        }
        is BluetoothCondition -> {
            val device = node.deviceNameFilter.ifBlank { stringResource(R.string.bt_any_device) }
            when (node.match) {
                BluetoothMatchMode.CONNECTED -> stringResource(R.string.sum_bt_connected, device)
                BluetoothMatchMode.DISCONNECTED -> stringResource(R.string.sum_bt_disconnected, device)
                BluetoothMatchMode.ADAPTER_OFF -> stringResource(R.string.bt_off)
            }
        }
        is TimeWindowCondition -> stringResource(
            R.string.sum_time_window,
            ScheduleEvaluator.formatMinutesOfDay(node.startMinutesOfDay),
            ScheduleEvaluator.formatMinutesOfDay(node.endMinutesOfDay),
        )
    }

    @Composable
    private fun wifiSummary(node: WifiStateCondition): String = when (node.match) {
        WifiMatchMode.ENABLED -> stringResource(R.string.sum_wifi_on)
        WifiMatchMode.DISABLED -> stringResource(R.string.sum_wifi_off)
        WifiMatchMode.CONNECTED ->
            if (node.ssidFilter.isBlank()) {
                stringResource(R.string.sum_wifi_connected)
            } else {
                stringResource(R.string.sum_wifi_connected_to, node.ssidFilter)
            }
        WifiMatchMode.DISCONNECTED ->
            if (node.ssidFilter.isBlank()) {
                stringResource(R.string.sum_wifi_disconnected)
            } else {
                stringResource(R.string.sum_wifi_disconnected_from, node.ssidFilter)
            }
    }

    @Composable
    private fun cellularSummary(node: CellularStateCondition): String {
        val sim = simLabel(node.sim)
        return when (node.match) {
            CellularMatchMode.IN_SERVICE -> stringResource(R.string.sum_cell_in_service, sim)
            CellularMatchMode.OUT_OF_SERVICE -> stringResource(R.string.sum_cell_out_of_service, sim)
            CellularMatchMode.EMERGENCY_ONLY -> stringResource(R.string.sum_cell_emergency, sim)
            CellularMatchMode.NO_SIGNAL -> stringResource(R.string.sum_cell_no_signal, sim)
            CellularMatchMode.POWER_OFF -> stringResource(R.string.sum_cell_power_off, sim)
            CellularMatchMode.UNAVAILABLE -> stringResource(R.string.sum_cell_unavailable, sim)
            CellularMatchMode.SIGNAL_AT_LEAST ->
                stringResource(R.string.sum_cell_signal_min, sim, "${node.minSignalBars}/4")
        }
    }

    @Composable
    private fun capabilitySummary(name: String, active: Boolean, sim: SimSelector): String =
        stringResource(if (active) R.string.sum_cap_active else R.string.sum_cap_inactive, name, simLabel(sim))

    @Composable
    private fun withCharging(filter: BatteryChargingFilter, text: String): String = when (filter) {
        BatteryChargingFilter.CHARGING -> stringResource(R.string.sum_while_charging, text)
        BatteryChargingFilter.DISCHARGING -> stringResource(R.string.sum_while_unplugged, text)
        BatteryChargingFilter.ANY -> text
    }

    /** What the user will hear, such as "Sunrise · Until I stop it". */
    @Composable
    fun soundSummary(sound: SoundConfig): String =
        if (sound.playbackMode == PlaybackMode.SILENT) {
            playbackModeLabel(sound.playbackMode)
        } else {
            "${toneName(sound)} · ${playbackModeLabel(sound.playbackMode)}"
        }

    @Composable
    fun toneName(sound: SoundConfig): String {
        val chosen = if (sound.sourceType == SoundSourceType.CUSTOM_URI) {
            sound.customDisplayName
        } else {
            sound.systemToneTitle.takeIf { sound.systemToneUri != null }
        }
        return chosen?.takeIf { it.isNotBlank() } ?: defaultToneLabel(sound.sourceType)
    }

    @Composable
    private fun defaultToneLabel(source: SoundSourceType): String = when (source) {
        SoundSourceType.DEFAULT_RINGTONE -> stringResource(R.string.sound_default_ringtone)
        SoundSourceType.DEFAULT_ALARM -> stringResource(R.string.sound_default_alarm)
        SoundSourceType.DEFAULT_NOTIFICATION -> stringResource(R.string.sound_default_notification)
        SoundSourceType.CUSTOM_URI -> stringResource(R.string.sound_custom_file)
    }

    fun conditionIcon(node: ConditionNode): ImageVector = when (node) {
        is AirplaneModeCondition -> Icons.Default.AirplanemodeActive
        is WifiStateCondition -> Icons.Default.Wifi
        is CellularStateCondition -> Icons.Default.SignalCellularAlt
        is VolteStateCondition -> Icons.Default.PhoneInTalk
        is VowifiStateCondition -> Icons.Default.WifiCalling3
        is BatteryLevelCondition -> Icons.Default.BatteryStd
        is BatteryTemperatureCondition -> Icons.Default.Thermostat
        is ChargingStateCondition -> Icons.Default.Power
        is AppNotificationCondition -> Icons.AutoMirrored.Filled.Chat
        is BluetoothCondition -> Icons.Default.Bluetooth
        is TimeWindowCondition -> Icons.Default.Schedule
        is ConditionGroup -> node.children.firstOrNull()?.let { conditionIcon(it) } ?: Icons.Default.Notifications
    }

    fun appName(packageName: String): String = KNOWN_APPS[packageName] ?: packageName

    /** Apps offered as one-tap choices, by package name. */
    val KNOWN_APPS: Map<String, String> = linkedMapOf(
        "com.whatsapp" to "WhatsApp",
        "org.telegram.messenger" to "Telegram",
        "com.google.android.apps.messaging" to "Messages",
        "com.google.android.gm" to "Gmail",
    )
}
