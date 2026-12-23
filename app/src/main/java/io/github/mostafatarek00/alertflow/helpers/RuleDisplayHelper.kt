package io.github.mostafatarek00.alertflow.helpers

import androidx.compose.runtime.Composable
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
import io.github.mostafatarek00.alertflow.domain.model.RuleRole
import io.github.mostafatarek00.alertflow.domain.model.SimSelector
import io.github.mostafatarek00.alertflow.domain.model.SimTargetType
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
    fun roleLabel(role: RuleRole): String = when (role) {
        RuleRole.ALERT -> stringResource(R.string.role_alert)
        RuleRole.RESTORE -> stringResource(R.string.role_restore)
    }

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
        BatteryChargingFilter.DISCHARGING -> stringResource(R.string.bat_discharging)
        BatteryChargingFilter.CHARGING -> stringResource(R.string.bat_charging)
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

    @Composable
    fun soundSourceLabel(source: SoundSourceType): String = when (source) {
        SoundSourceType.DEFAULT_RINGTONE -> stringResource(R.string.sound_default_ringtone)
        SoundSourceType.DEFAULT_ALARM -> stringResource(R.string.sound_default_alarm)
        SoundSourceType.DEFAULT_NOTIFICATION -> stringResource(R.string.sound_default_notification)
        SoundSourceType.CUSTOM_URI -> stringResource(R.string.sound_custom_file)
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

    @Composable
    fun summarizeConditionTree(node: ConditionNode): String = when (node) {
        is ConditionGroup -> {
            if (node.children.isEmpty()) {
                "—"
            } else {
                val sep = if (node.operator == LogicalOperator.AND) {
                    " ${stringResource(R.string.logic_and_short)} "
                } else {
                    " ${stringResource(R.string.logic_or_short)} "
                }
                node.children.map { child ->
                    val text = summarizeConditionTree(child)
                    if (child is ConditionGroup) "($text)" else text
                }.joinToString(sep)
            }
        }
        is AirplaneModeCondition -> {
            val state = if (node.expectedOn) stringResource(R.string.toggle_state_on) else stringResource(R.string.toggle_state_off)
            "${stringResource(R.string.cond_airplane)}: $state"
        }
        is WifiStateCondition -> {
            val suffix = if (node.ssidFilter.isNotBlank()) " (${node.ssidFilter})" else ""
            "${stringResource(R.string.cond_wifi)}: ${wifiModeLabel(node.match)}$suffix"
        }
        is CellularStateCondition -> {
            val extra = if (node.match == CellularMatchMode.SIGNAL_AT_LEAST) " >=${node.minSignalBars}/4" else ""
            "${simLabel(node.sim)} • ${cellularModeLabel(node.match)}$extra"
        }
        is VolteStateCondition -> {
            val cap = if (node.expectedActive) stringResource(R.string.cap_active) else stringResource(R.string.cap_inactive)
            "${simLabel(node.sim)} • VoLTE $cap"
        }
        is VowifiStateCondition -> {
            val cap = if (node.expectedActive) stringResource(R.string.cap_active) else stringResource(R.string.cap_inactive)
            "${simLabel(node.sim)} • VoWiFi $cap"
        }
        is BatteryLevelCondition -> {
            val op = opSymbol(node.operator)
            "${stringResource(R.string.cond_battery_level)} $op ${node.thresholdPercent}% (${batteryFilterLabel(node.chargingFilter)})"
        }
        is BatteryTemperatureCondition -> {
            val op = opSymbol(node.operator)
            "${stringResource(R.string.cond_battery_temp)} $op ${node.thresholdCelsius}°C (${batteryFilterLabel(node.chargingFilter)})"
        }
        is ChargingStateCondition -> chargingTargetLabel(node.expected)
        is AppNotificationCondition -> {
            val kw = if (node.includeKeywords.isNotEmpty()) " [${node.includeKeywords.joinToString(", ")}]" else ""
            val pkg = node.packageName.ifBlank { "*" }
            "${stringResource(R.string.cond_app_notification)}: $pkg$kw"
        }
        is BluetoothCondition -> {
            val dev = if (node.deviceNameFilter.isNotBlank()) " (${node.deviceNameFilter})" else ""
            "${stringResource(R.string.cond_bluetooth)}: ${bluetoothModeLabel(node.match)}$dev"
        }
        is TimeWindowCondition -> {
            val s = ScheduleEvaluator.formatMinutesOfDay(node.startMinutesOfDay)
            val e = ScheduleEvaluator.formatMinutesOfDay(node.endMinutesOfDay)
            "${stringResource(R.string.cond_time_window)}: $s–$e"
        }
    }

    private fun opSymbol(op: ComparisonOperator): String = when (op) {
        ComparisonOperator.LTE -> "<="
        ComparisonOperator.GTE -> ">="
        ComparisonOperator.EQ -> "=="
    }
}
