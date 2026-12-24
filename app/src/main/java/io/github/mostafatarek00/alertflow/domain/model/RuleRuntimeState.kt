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
    /** The conditions this state belongs to, so that editing a rule restarts it. */
    val evaluatedConditions: ConditionGroup? = null,
    /** Messages matched by the latest evaluation, and messages the user was already alerted about. */
    val matchedMessageIds: Set<String> = emptySet(),
    val handledMessageIds: Set<String> = emptySet(),
    /** When a newer message may alert again after the cooldown. */
    val followUpReadyAtMs: Long? = null,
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
