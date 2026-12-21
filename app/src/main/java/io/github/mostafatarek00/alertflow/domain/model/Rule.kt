package io.github.mostafatarek00.alertflow.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class SoundSourceType {
    DEFAULT_RINGTONE,
    DEFAULT_ALARM,
    DEFAULT_NOTIFICATION,
    CUSTOM_URI,
}

@Serializable
enum class PlaybackMode {
    LOOP_UNTIL_STOPPED,
    REPEAT_N_TIMES,
    PLAY_ONCE,
    SILENT,
}

@Serializable
enum class AlertAudioStream {
    ALARM,
    RINGTONE,
    MEDIA,
}

@Serializable
enum class VibrationPattern {
    NONE,
    SHORT_PULSE,
    DOUBLE_PULSE,
    LONG_CONTINUOUS,
}

@Serializable
data class SoundConfig(
    val sourceType: SoundSourceType = SoundSourceType.DEFAULT_RINGTONE,
    val customUri: String? = null,
    val customDisplayName: String? = null,
    val playbackMode: PlaybackMode = PlaybackMode.LOOP_UNTIL_STOPPED,
    val repeatCount: Int = 3,
    val pauseBetweenPlaysSec: Int = 2,
    val audioStream: AlertAudioStream = AlertAudioStream.ALARM,
    val bypassSilentAndDnd: Boolean = false,
    val overrideVolumePercent: Int? = null,
    val vibration: VibrationPattern = VibrationPattern.DOUBLE_PULSE,
)

@Serializable
data class NotificationConfig(
    val enabled: Boolean = true,
    val titleTemplate: String = "{sim} — Signal Lost",
    val bodyTemplate: String = "Cellular & VoWiFi unavailable",
    val showStopAction: Boolean = true,
    val autoDismissSec: Int = 0,
    val fullScreenLockAlert: Boolean = false,
)

@Serializable
data class DeliveryOptions(
    val debounceSec: Int = 2,
    val airplaneModeDelaySec: Int = 3,
    val reNotifyOnWifiReconnect: Boolean = true,
    val cooldownSec: Int = 5,
    val resetDebounceSec: Int = 2,
    val autoStopWhenConditionClears: Boolean = false,
)

@Serializable
enum class RuleRole {
    ALERT,
    RESTORE,
}

@Serializable
data class Rule(
    val id: String,
    val name: String,
    val enabled: Boolean = true,
    val role: RuleRole = RuleRole.ALERT,
    val conditionGroup: ConditionGroup = ConditionGroup(),
    val sound: SoundConfig = SoundConfig(),
    val notification: NotificationConfig = NotificationConfig(),
    val delivery: DeliveryOptions = DeliveryOptions(),
    val linkedCancelRuleIds: List<String> = emptyList(),
)
