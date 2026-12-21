package io.github.mostafatarek00.alertflow.domain.model

import kotlinx.serialization.Serializable

enum class RuleLifecyclePhase {
    IDLE,
    DEBOUNCING,
    ACTIVE,
    ACKNOWLEDGED,
}

data class RuleRuntimeState(
    val phase: RuleLifecyclePhase = RuleLifecyclePhase.IDLE,
    val hasSeenBaseline: Boolean = false,
    val conditionTrueSinceMs: Long? = null,
    val conditionFalseSinceMs: Long? = null,
    val lastTriggeredMs: Long = 0L,
    val lastEpisodeEndedMs: Long = 0L,
    val pendingWifiRenotify: Boolean = false,
    val activeNotificationId: Int? = null,
    val batteryArmed: Map<Int, Boolean> = emptyMap(),
)

@Serializable
enum class AlertEventKind {
    TRIGGERED,
    WIFI_RENOTIFIED,
    STOPPED_BY_USER,
    STOPPED_BY_RESTORE,
    AUTO_RESET,
    ERROR,
}

@Serializable
data class AlertEvent(
    val id: String,
    val timestampMs: Long,
    val ruleId: String,
    val ruleName: String,
    val kind: AlertEventKind,
    val title: String = "",
    val detail: String = "",
)
