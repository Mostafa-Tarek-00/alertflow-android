package io.github.mostafatarek00.alertflow.domain.engine

import io.github.mostafatarek00.alertflow.domain.model.BatteryLevelCondition
import io.github.mostafatarek00.alertflow.domain.model.BatteryTemperatureCondition
import io.github.mostafatarek00.alertflow.domain.model.BluetoothCondition
import io.github.mostafatarek00.alertflow.domain.model.BluetoothMatchMode
import io.github.mostafatarek00.alertflow.domain.model.ChargingEventTarget
import io.github.mostafatarek00.alertflow.domain.model.ChargingStateCondition
import io.github.mostafatarek00.alertflow.domain.model.Condition
import io.github.mostafatarek00.alertflow.domain.model.ConditionGroup
import io.github.mostafatarek00.alertflow.domain.model.ConditionNode
import io.github.mostafatarek00.alertflow.domain.model.DeviceSnapshot
import io.github.mostafatarek00.alertflow.domain.model.LogicalOperator
import io.github.mostafatarek00.alertflow.domain.plugin.ConditionEvalContext
import io.github.mostafatarek00.alertflow.domain.plugin.TriggerPluginRegistry
import java.util.TimeZone

data class GroupEvaluationResult(
    val matched: Boolean,
    val updatedBatteryArmed: Map<Int, Boolean>,
    val batteryConditionKeys: Set<Int>,
    val matchedMessageIds: Set<String> = emptySet(),
)

/**
 * Conditions that describe something happening (a device disconnects, the charger is unplugged)
 * rather than a state worth reporting when monitoring starts.
 */
private val Condition.describesTransition: Boolean
    get() = when (this) {
        is BluetoothCondition -> match != BluetoothMatchMode.ADAPTER_OFF
        is ChargingStateCondition -> expected != ChargingEventTarget.FULL
        else -> false
    }

class ConditionEvaluator(
    private val registry: TriggerPluginRegistry = TriggerPluginRegistry(),
) {
    fun evaluate(
        root: ConditionGroup,
        snapshot: DeviceSnapshot,
        batteryArmed: Map<Int, Boolean> = emptyMap(),
        nowMs: Long = snapshot.timestampMs.takeIf { it > 0L } ?: System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
        ignoreTransitions: Boolean = false,
    ): GroupEvaluationResult {
        val pass = EvaluationPass(snapshot, batteryArmed, nowMs, timeZone, ignoreTransitions)
        val matched = evaluateNode(root, pass)
        return GroupEvaluationResult(
            matched = matched,
            updatedBatteryArmed = pass.nextArmed,
            batteryConditionKeys = pass.batteryKeys,
            matchedMessageIds = pass.messageIds,
        )
    }

    private class EvaluationPass(
        val snapshot: DeviceSnapshot,
        val currentArmed: Map<Int, Boolean>,
        val nowMs: Long,
        val timeZone: TimeZone,
        val ignoreTransitions: Boolean,
    ) {
        val nextArmed: MutableMap<Int, Boolean> = currentArmed.toMutableMap()
        val batteryKeys = mutableSetOf<Int>()
        val messageIds = mutableSetOf<String>()
        var conditionCounter = 0
    }

    private fun evaluateNode(node: ConditionNode, pass: EvaluationPass): Boolean = when (node) {
        is ConditionGroup -> {
            if (node.children.isEmpty()) {
                false
            } else {
                // Evaluate all children so battery hysteresis state updates even under short-circuit logic.
                val childResults = node.children.map { child -> evaluateNode(child, pass) }
                when (node.operator) {
                    LogicalOperator.AND -> childResults.all { it }
                    LogicalOperator.OR -> childResults.any { it }
                }
            }
        }
        is Condition -> {
            val key = pass.conditionCounter++
            if (node is BatteryLevelCondition || node is BatteryTemperatureCondition) {
                pass.batteryKeys.add(key)
            }
            val result = registry.evaluate(
                condition = node,
                snapshot = pass.snapshot,
                context = ConditionEvalContext(
                    conditionKey = key,
                    batteryArmed = pass.currentArmed,
                    nowMs = pass.nowMs,
                    timeZone = pass.timeZone,
                ),
            )
            result.updatedBatteryArmed?.let { (k, armed) -> pass.nextArmed[k] = armed }
            pass.messageIds.addAll(result.matchedMessageIds)
            result.matched && !(pass.ignoreTransitions && node.describesTransition)
        }
    }
}
