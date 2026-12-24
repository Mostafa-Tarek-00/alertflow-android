package io.github.mostafatarek00.alertflow.domain.engine

import io.github.mostafatarek00.alertflow.domain.model.AlertEvent
import io.github.mostafatarek00.alertflow.domain.model.AlertEventKind
import io.github.mostafatarek00.alertflow.domain.model.ConditionGroup
import io.github.mostafatarek00.alertflow.domain.model.ConditionNode
import io.github.mostafatarek00.alertflow.domain.model.DeviceSnapshot
import io.github.mostafatarek00.alertflow.domain.model.QuietHoursBehavior
import io.github.mostafatarek00.alertflow.domain.model.Rule
import io.github.mostafatarek00.alertflow.domain.model.RuleLifecyclePhase
import io.github.mostafatarek00.alertflow.domain.model.RuleRole
import io.github.mostafatarek00.alertflow.domain.model.RuleRuntimeState
import io.github.mostafatarek00.alertflow.domain.model.TimeWindowCondition
import java.util.TimeZone

sealed interface EngineCommand {
    data class TriggerRule(
        val rule: Rule,
        val title: String,
        val body: String,
        val notificationId: Int,
        val previousNotificationId: Int? = null,
        val isWifiRenotify: Boolean = false,
        val suppressAudio: Boolean = false,
        /** A newer message arrived while this rule was still alerting. */
        val isFollowUp: Boolean = false,
    ) : EngineCommand

    data class CancelRuleAlert(
        val ruleId: String,
        val notificationId: Int?,
        val reason: AlertEventKind,
    ) : EngineCommand

    data class RecordEvent(val event: AlertEvent) : EngineCommand
}

data class EngineStepResult(
    val runtimeStates: Map<String, RuleRuntimeState>,
    val commands: List<EngineCommand>,
    val nextWakeupAtMs: Long?,
)

class RuleStateMachine(
    private val evaluator: ConditionEvaluator = ConditionEvaluator(),
    initialNotificationId: Int = 2000,
) {
    private var notificationCounter = initialNotificationId
    private var eventCounter = 0L
    private var airplaneModeTurnedOnAtMs: Long? = null

    fun evaluate(
        rules: List<Rule>,
        currentStates: Map<String, RuleRuntimeState>,
        previousSnapshot: DeviceSnapshot?,
        snapshot: DeviceSnapshot,
        nowMs: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
        radioSettleUntilMs: Long? = null,
    ): EngineStepResult {
        if (snapshot.airplaneModeOn && previousSnapshot?.airplaneModeOn != true) {
            airplaneModeTurnedOnAtMs = nowMs
        } else if (!snapshot.airplaneModeOn) {
            airplaneModeTurnedOnAtMs = null
        }

        val wifiJustDropped = previousSnapshot?.wifi?.connected == true && !snapshot.wifi.connected
        val wifiReadyNow = snapshot.wifi.connected && (snapshot.wifi.validated || previousSnapshot?.wifi?.connected == false)

        // Right after boot the SIMs are still registering, which is not an outage.
        val radioSettling = radioSettleUntilMs != null &&
            nowMs < radioSettleUntilMs &&
            (snapshot.sims.isEmpty() || snapshot.sims.any { !it.isCellularInService })

        val states = currentStates.toMutableMap()
        val commands = mutableListOf<EngineCommand>()
        val ruleById = rules.associateBy { it.id }

        // Clean up states for deleted or disabled rules.
        val enabledIds = rules.filter { it.enabled }.map { it.id }.toSet()
        for ((ruleId, state) in states.toMap()) {
            if (ruleId !in enabledIds) {
                // The alarm can outlive the ACTIVE phase when the condition clears without auto-stop.
                if (state.phase == RuleLifecyclePhase.ACTIVE || state.activeNotificationId != null) {
                    commands.add(
                        EngineCommand.CancelRuleAlert(
                            ruleId = ruleId,
                            notificationId = state.activeNotificationId,
                            reason = AlertEventKind.AUTO_RESET,
                        ),
                    )
                }
                if (ruleId !in ruleById) {
                    states.remove(ruleId)
                } else {
                    states[ruleId] = RuleRuntimeState()
                }
            }
        }

        for (rule in rules) {
            if (!rule.enabled) continue
            var state = states[rule.id] ?: RuleRuntimeState()
            if (state.evaluatedConditions != rule.conditionGroup) {
                state = state.restartedFor(rule.conditionGroup)
            }

            val dependsOnSim = SimMatcher.dependsOnSim(rule.conditionGroup)
            if (dependsOnSim && radioSettling) {
                states[rule.id] = state
                continue
            }

            val eval = evaluator.evaluate(
                root = rule.conditionGroup,
                snapshot = snapshot,
                batteryArmed = state.batteryArmed,
                nowMs = nowMs,
                timeZone = timeZone,
            )
            state = state.copy(batteryArmed = eval.updatedBatteryArmed)

            if (state.phase == RuleLifecyclePhase.ACTIVE && wifiJustDropped && rule.delivery.reNotifyOnWifiReconnect) {
                state = state.copy(pendingWifiRenotify = true)
            }

            val inQuietHours = rule.quietHours.enabled && ScheduleEvaluator.isInsideWindow(
                epochMs = nowMs,
                startMinutesOfDay = rule.quietHours.startMinutesOfDay,
                endMinutesOfDay = rule.quietHours.endMinutesOfDay,
                daysOfWeek = rule.quietHours.daysOfWeek,
                timeZone = timeZone,
            )

            val suppressedByQuiet = inQuietHours && rule.quietHours.behavior == QuietHoursBehavior.SUPPRESS_ALL

            if (eval.matched && !suppressedByQuiet) {
                state = handleMatched(
                    rule = rule,
                    state = state,
                    eval = eval,
                    snapshot = snapshot,
                    nowMs = nowMs,
                    timeZone = timeZone,
                    quietAudioSilenced = inQuietHours && rule.quietHours.behavior == QuietHoursBehavior.SILENCE_AUDIO_ONLY,
                    states = states,
                    commands = commands,
                )
            } else {
                state = handleUnmatched(
                    rule = rule,
                    state = state,
                    nowMs = nowMs,
                    commands = commands,
                )
            }
            // A snapshot without SIM data says nothing about a SIM rule, so it cannot be its baseline.
            if (!state.hasSeenBaseline && (!dependsOnSim || snapshot.hasSimReading)) {
                state = state.copy(hasSeenBaseline = true)
            }

            // Re-post clearable alert notification once Wi-Fi reconnects after a drop/bounce.
            if (state.phase == RuleLifecyclePhase.ACTIVE &&
                state.pendingWifiRenotify &&
                wifiReadyNow &&
                rule.delivery.reNotifyOnWifiReconnect &&
                rule.notification.enabled
            ) {
                val formatted = TemplateFormatter.format(rule, snapshot)
                val previousId = state.activeNotificationId
                val nextId = allocateNotificationId()
                state = state.copy(
                    pendingWifiRenotify = false,
                    activeNotificationId = nextId,
                )
                commands.add(
                    EngineCommand.TriggerRule(
                        rule = rule,
                        title = formatted.title,
                        body = formatted.body,
                        notificationId = nextId,
                        previousNotificationId = previousId,
                        isWifiRenotify = true,
                    ),
                )
                commands.add(
                    EngineCommand.RecordEvent(
                        newEvent(
                            nowMs = nowMs,
                            rule = rule,
                            kind = AlertEventKind.WIFI_RENOTIFIED,
                            title = formatted.title,
                            detail = "Re-posted notification after Wi-Fi reconnected",
                        ),
                    ),
                )
            }

            states[rule.id] = state
        }

        val nextWakeup = computeNextWakeupMs(
            rules = rules,
            states = states,
            nowMs = nowMs,
            timeZone = timeZone,
            radioSettleUntilMs = radioSettleUntilMs.takeIf { radioSettling },
        )
        return EngineStepResult(
            runtimeStates = states,
            commands = commands,
            nextWakeupAtMs = nextWakeup,
        )
    }

    fun onUserStop(
        ruleId: String,
        ruleName: String,
        currentStates: Map<String, RuleRuntimeState>,
        nowMs: Long,
    ): EngineStepResult {
        val states = currentStates.toMutableMap()
        val state = states[ruleId] ?: return EngineStepResult(states, emptyList(), null)
        val notifId = state.activeNotificationId
        states[ruleId] = state.copy(
            // Only an ongoing condition needs silencing. Once it cleared, the rule is already re-armed
            // and acknowledging it here would swallow the next outage.
            phase = if (state.phase == RuleLifecyclePhase.ACTIVE) RuleLifecyclePhase.ACKNOWLEDGED else state.phase,
            pendingWifiRenotify = false,
            activeNotificationId = null,
            lastEpisodeEndedMs = nowMs,
            handledMessageIds = rememberHandled(state.handledMessageIds, state.matchedMessageIds),
            followUpReadyAtMs = null,
        )
        val commands = listOf(
            EngineCommand.CancelRuleAlert(
                ruleId = ruleId,
                notificationId = notifId,
                reason = AlertEventKind.STOPPED_BY_USER,
            ),
            EngineCommand.RecordEvent(
                AlertEvent(
                    id = nextEventId(nowMs),
                    timestampMs = nowMs,
                    ruleId = ruleId,
                    ruleName = ruleName,
                    kind = AlertEventKind.STOPPED_BY_USER,
                    detail = "Silenced by user",
                ),
            ),
        )
        return EngineStepResult(states, commands, null)
    }

    private fun handleMatched(
        rule: Rule,
        state: RuleRuntimeState,
        eval: GroupEvaluationResult,
        snapshot: DeviceSnapshot,
        nowMs: Long,
        timeZone: TimeZone,
        quietAudioSilenced: Boolean,
        states: MutableMap<String, RuleRuntimeState>,
        commands: MutableList<EngineCommand>,
    ): RuleRuntimeState {
        var updated = state.copy(conditionFalseSinceMs = null, matchedMessageIds = eval.matchedMessageIds)

        // Prevent Restore rules, and rules about an event such as "headset disconnected", from firing
        // just because monitoring started while the condition was already true.
        val isStartupOnly = !updated.hasSeenBaseline && (
            rule.role == RuleRole.RESTORE ||
                !evaluator.evaluate(
                    root = rule.conditionGroup,
                    snapshot = snapshot,
                    batteryArmed = state.batteryArmed,
                    nowMs = nowMs,
                    timeZone = timeZone,
                    ignoreTransitions = true,
                ).matched
            )
        if (isStartupOnly) {
            val hasLinkedActiveAlert = rule.linkedCancelRuleIds.any { targetId ->
                val targetPhase = states[targetId]?.phase
                targetPhase == RuleLifecyclePhase.ACTIVE || targetPhase == RuleLifecyclePhase.ACKNOWLEDGED
            }
            if (!hasLinkedActiveAlert) {
                return updated.copy(
                    phase = RuleLifecyclePhase.ACKNOWLEDGED,
                    hasSeenBaseline = true,
                    handledMessageIds = rememberHandled(updated.handledMessageIds, eval.matchedMessageIds),
                )
            }
        }

        val cooldownMs = rule.delivery.cooldownSec.coerceAtLeast(0) * 1000L

        // The condition stays true while an older message sits unread, so a newer message has to
        // re-alert on its own instead of waiting for the condition to clear.
        val isOngoing = updated.phase == RuleLifecyclePhase.ACTIVE || updated.phase == RuleLifecyclePhase.ACKNOWLEDGED
        if (isOngoing) {
            val hasNewMessage = (eval.matchedMessageIds - updated.handledMessageIds).isNotEmpty()
            val readyAtMs = maxOf(updated.lastTriggeredMs, updated.lastEpisodeEndedMs) + cooldownMs
            if (hasNewMessage && nowMs >= readyAtMs) {
                return fire(
                    rule = rule,
                    state = updated.copy(conditionTrueSinceMs = nowMs),
                    eval = eval,
                    snapshot = snapshot,
                    nowMs = nowMs,
                    quietAudioSilenced = quietAudioSilenced,
                    states = states,
                    commands = commands,
                    isFollowUp = updated.phase == RuleLifecyclePhase.ACTIVE,
                )
            }
            updated = updated.copy(followUpReadyAtMs = readyAtMs.takeIf { hasNewMessage })
        }

        when (updated.phase) {
            RuleLifecyclePhase.ACTIVE -> return updated
            RuleLifecyclePhase.ACKNOWLEDGED -> {
                // Allow a Restore rule to re-fire if a linked Alert rule became active again.
                val linkedActive = rule.role == RuleRole.RESTORE && rule.linkedCancelRuleIds.any { targetId ->
                    states[targetId]?.phase == RuleLifecyclePhase.ACTIVE
                }
                if (!linkedActive) return updated
                updated = updated.copy(phase = RuleLifecyclePhase.IDLE, conditionTrueSinceMs = nowMs)
            }

            RuleLifecyclePhase.IDLE,
            RuleLifecyclePhase.DEBOUNCING,
            -> Unit
        }

        if (updated.lastEpisodeEndedMs > 0L && (nowMs - updated.lastEpisodeEndedMs) < cooldownMs) {
            return updated.copy(
                phase = RuleLifecyclePhase.DEBOUNCING,
                conditionTrueSinceMs = updated.conditionTrueSinceMs ?: nowMs,
            )
        }

        val trueSince = updated.conditionTrueSinceMs ?: nowMs
        val readyAtMs = triggerReadyAtMs(rule, trueSince)
        if (nowMs < readyAtMs) {
            return updated.copy(
                phase = RuleLifecyclePhase.DEBOUNCING,
                conditionTrueSinceMs = trueSince,
            )
        }

        return fire(
            rule = rule,
            state = updated.copy(conditionTrueSinceMs = trueSince),
            eval = eval,
            snapshot = snapshot,
            nowMs = nowMs,
            quietAudioSilenced = quietAudioSilenced,
            states = states,
            commands = commands,
        )
    }

    private fun fire(
        rule: Rule,
        state: RuleRuntimeState,
        eval: GroupEvaluationResult,
        snapshot: DeviceSnapshot,
        nowMs: Long,
        quietAudioSilenced: Boolean,
        states: MutableMap<String, RuleRuntimeState>,
        commands: MutableList<EngineCommand>,
        isFollowUp: Boolean = false,
    ): RuleRuntimeState {
        val formatted = TemplateFormatter.format(rule, snapshot)
        val previousId = state.activeNotificationId
        val nextId = allocateNotificationId()

        // Disarm battery hysteresis keys once the rule actually fires.
        val disarmedBattery = state.batteryArmed.toMutableMap()
        eval.batteryConditionKeys.forEach { key -> disarmedBattery[key] = false }

        val needsWifiSync = rule.delivery.reNotifyOnWifiReconnect &&
            rule.notification.enabled &&
            (!snapshot.wifi.connected || !snapshot.wifi.validated)

        val updated = state.copy(
            phase = RuleLifecyclePhase.ACTIVE,
            hasSeenBaseline = true,
            lastTriggeredMs = nowMs,
            activeNotificationId = nextId,
            pendingWifiRenotify = needsWifiSync,
            batteryArmed = disarmedBattery,
            handledMessageIds = rememberHandled(state.handledMessageIds, eval.matchedMessageIds),
            followUpReadyAtMs = null,
        )

        cancelLinkedRules(rule, states, commands, nowMs)

        commands.add(
            EngineCommand.TriggerRule(
                rule = rule,
                title = formatted.title,
                body = formatted.body,
                notificationId = nextId,
                previousNotificationId = previousId,
                isWifiRenotify = false,
                suppressAudio = quietAudioSilenced,
                isFollowUp = isFollowUp,
            ),
        )
        commands.add(
            EngineCommand.RecordEvent(
                newEvent(
                    nowMs = nowMs,
                    rule = rule,
                    kind = AlertEventKind.TRIGGERED,
                    title = formatted.title,
                    detail = formatted.body,
                ),
            ),
        )
        return updated
    }

    private fun cancelLinkedRules(
        rule: Rule,
        states: MutableMap<String, RuleRuntimeState>,
        commands: MutableList<EngineCommand>,
        nowMs: Long,
    ) {
        for (targetId in rule.linkedCancelRuleIds) {
            if (targetId == rule.id) continue
            val targetState = states[targetId] ?: continue
            if (targetState.phase == RuleLifecyclePhase.ACTIVE || targetState.activeNotificationId != null) {
                commands.add(
                    EngineCommand.CancelRuleAlert(
                        ruleId = targetId,
                        notificationId = targetState.activeNotificationId,
                        reason = AlertEventKind.STOPPED_BY_RESTORE,
                    ),
                )
                commands.add(
                    EngineCommand.RecordEvent(
                        AlertEvent(
                            id = nextEventId(nowMs),
                            timestampMs = nowMs,
                            ruleId = targetId,
                            ruleName = targetId,
                            kind = AlertEventKind.STOPPED_BY_RESTORE,
                            detail = "Cleared by restore rule: ${rule.name}",
                        ),
                    ),
                )
            }
            states[targetId] = RuleRuntimeState(
                phase = RuleLifecyclePhase.IDLE,
                hasSeenBaseline = true,
                lastEpisodeEndedMs = nowMs,
                batteryArmed = targetState.batteryArmed,
                evaluatedConditions = targetState.evaluatedConditions,
                handledMessageIds = rememberHandled(targetState.handledMessageIds, targetState.matchedMessageIds),
            )
        }
    }

    /**
     * An edited rule starts over. Otherwise a battery alert that just fired at 20% would stay
     * disarmed after being changed to 19% and miss it.
     */
    private fun RuleRuntimeState.restartedFor(conditions: ConditionGroup): RuleRuntimeState =
        if (evaluatedConditions == null) {
            copy(evaluatedConditions = conditions)
        } else {
            RuleRuntimeState(
                evaluatedConditions = conditions,
                activeNotificationId = activeNotificationId,
                handledMessageIds = handledMessageIds,
            )
        }

    private fun rememberHandled(handled: Set<String>, matched: Set<String>): Set<String> =
        (handled - matched + matched).toList().takeLast(MAX_HANDLED_MESSAGES).toSet()

    private fun handleUnmatched(
        rule: Rule,
        state: RuleRuntimeState,
        nowMs: Long,
        commands: MutableList<EngineCommand>,
    ): RuleRuntimeState {
        val updated = state.copy(
            conditionTrueSinceMs = null,
            matchedMessageIds = emptySet(),
            followUpReadyAtMs = null,
        )

        return when (updated.phase) {
            RuleLifecyclePhase.IDLE -> updated.copy(conditionFalseSinceMs = null)
            RuleLifecyclePhase.DEBOUNCING -> updated.copy(
                phase = RuleLifecyclePhase.IDLE,
                conditionFalseSinceMs = null,
            )
            RuleLifecyclePhase.ACKNOWLEDGED -> {
                val falseSince = updated.conditionFalseSinceMs ?: nowMs
                val resetMs = rule.delivery.resetDebounceSec.coerceAtLeast(0) * 1000L
                if ((nowMs - falseSince) >= resetMs) {
                    commands.add(
                        EngineCommand.RecordEvent(
                            newEvent(
                                nowMs = nowMs,
                                rule = rule,
                                kind = AlertEventKind.AUTO_RESET,
                                title = rule.name,
                                detail = "Condition cleared — rule re-armed",
                            ),
                        ),
                    )
                    updated.copy(
                        phase = RuleLifecyclePhase.IDLE,
                        conditionFalseSinceMs = null,
                        pendingWifiRenotify = false,
                    )
                } else {
                    updated.copy(conditionFalseSinceMs = falseSince)
                }
            }
            RuleLifecyclePhase.ACTIVE -> {
                val falseSince = updated.conditionFalseSinceMs ?: nowMs
                val resetMs = rule.delivery.resetDebounceSec.coerceAtLeast(0) * 1000L
                if ((nowMs - falseSince) >= resetMs) {
                    if (rule.delivery.autoStopWhenConditionClears) {
                        commands.add(
                            EngineCommand.CancelRuleAlert(
                                ruleId = rule.id,
                                notificationId = updated.activeNotificationId,
                                reason = AlertEventKind.AUTO_RESET,
                            ),
                        )
                        updated.copy(
                            phase = RuleLifecyclePhase.IDLE,
                            conditionFalseSinceMs = null,
                            pendingWifiRenotify = false,
                            activeNotificationId = null,
                            lastEpisodeEndedMs = nowMs,
                        )
                    } else {
                        // Condition cleared while active without auto-stop: allow future re-trigger once stopped/finished,
                        // and clear any stale Wi-Fi re-notify so we don't fire after recovery.
                        updated.copy(
                            phase = RuleLifecyclePhase.IDLE,
                            conditionFalseSinceMs = null,
                            pendingWifiRenotify = false,
                            lastEpisodeEndedMs = nowMs,
                        )
                    }
                } else {
                    updated.copy(conditionFalseSinceMs = falseSince)
                }
            }
        }
    }

    private fun triggerReadyAtMs(rule: Rule, trueSinceMs: Long): Long {
        val debounceReadyAt = trueSinceMs + rule.delivery.debounceSec.coerceAtLeast(0) * 1000L
        val airplaneStart = airplaneModeTurnedOnAtMs ?: return debounceReadyAt
        val airplaneReadyAt = airplaneStart + rule.delivery.airplaneModeDelaySec.coerceAtLeast(0) * 1000L
        return maxOf(debounceReadyAt, airplaneReadyAt)
    }

    private fun computeNextWakeupMs(
        rules: List<Rule>,
        states: Map<String, RuleRuntimeState>,
        nowMs: Long,
        timeZone: TimeZone,
        radioSettleUntilMs: Long?,
    ): Long? {
        var earliest: Long? = null
        fun consider(targetMs: Long) {
            if (targetMs > nowMs && (earliest == null || targetMs < earliest!!)) {
                earliest = targetMs
            }
        }

        radioSettleUntilMs?.let { consider(it) }

        for (rule in rules) {
            if (!rule.enabled) continue
            nextScheduleBoundaryMs(rule, nowMs, timeZone)?.let { consider(it) }
            val state = states[rule.id] ?: continue
            state.followUpReadyAtMs?.let { consider(it) }
            when (state.phase) {
                RuleLifecyclePhase.DEBOUNCING -> {
                    val trueSince = state.conditionTrueSinceMs ?: nowMs
                    val debounceAt = triggerReadyAtMs(rule, trueSince)
                    val cooldownAt = if (state.lastEpisodeEndedMs > 0L) {
                        state.lastEpisodeEndedMs + rule.delivery.cooldownSec.coerceAtLeast(0) * 1000L
                    } else {
                        0L
                    }
                    consider(maxOf(debounceAt, cooldownAt))
                }
                RuleLifecyclePhase.ACTIVE,
                RuleLifecyclePhase.ACKNOWLEDGED,
                -> {
                    val falseSince = state.conditionFalseSinceMs
                    if (falseSince != null) {
                        consider(falseSince + rule.delivery.resetDebounceSec.coerceAtLeast(0) * 1000L)
                    }
                }
                RuleLifecyclePhase.IDLE -> Unit
            }
        }
        return earliest
    }

    private fun nextScheduleBoundaryMs(rule: Rule, nowMs: Long, timeZone: TimeZone): Long? {
        val quietHoursBoundary = rule.quietHours
            .takeIf { it.enabled && it.behavior == QuietHoursBehavior.SUPPRESS_ALL }
            ?.let {
                ScheduleEvaluator.nextBoundaryMs(nowMs, it.startMinutesOfDay, it.endMinutesOfDay, it.daysOfWeek, timeZone)
            }
        return (timeWindows(rule.conditionGroup).mapNotNull {
            ScheduleEvaluator.nextBoundaryMs(nowMs, it.startMinutesOfDay, it.endMinutesOfDay, it.daysOfWeek, timeZone)
        } + listOfNotNull(quietHoursBoundary)).minOrNull()
    }

    private fun timeWindows(node: ConditionNode): List<TimeWindowCondition> = when (node) {
        is ConditionGroup -> node.children.flatMap { timeWindows(it) }
        is TimeWindowCondition -> listOf(node)
        else -> emptyList()
    }

    private fun allocateNotificationId(): Int {
        notificationCounter += 1
        if (notificationCounter > 900_000) notificationCounter = 2000
        return notificationCounter
    }

    private fun newEvent(
        nowMs: Long,
        rule: Rule,
        kind: AlertEventKind,
        title: String,
        detail: String,
    ) = AlertEvent(
        id = nextEventId(nowMs),
        timestampMs = nowMs,
        ruleId = rule.id,
        ruleName = rule.name,
        kind = kind,
        title = title,
        detail = detail,
    )

    private fun nextEventId(nowMs: Long): String {
        eventCounter += 1
        return "evt-$nowMs-$eventCounter"
    }

    private companion object {
        const val MAX_HANDLED_MESSAGES = 200
    }
}
