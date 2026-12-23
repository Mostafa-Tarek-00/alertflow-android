package io.github.mostafatarek00.alertflow.domain.engine

import io.github.mostafatarek00.alertflow.domain.model.BatteryLevelCondition
import io.github.mostafatarek00.alertflow.domain.model.BatteryTemperatureCondition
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
)

class ConditionEvaluator(
    private val registry: TriggerPluginRegistry = TriggerPluginRegistry(),
) {
    fun evaluate(
        root: ConditionGroup,
        snapshot: DeviceSnapshot,
        batteryArmed: Map<Int, Boolean> = emptyMap(),
        nowMs: Long = snapshot.timestampMs.takeIf { it > 0L } ?: System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
    ): GroupEvaluationResult {
        val nextArmed = batteryArmed.toMutableMap()
        val batteryKeys = mutableSetOf<Int>()
        val counter = intArrayOf(0)
        val matched = evaluateNode(root, snapshot, batteryArmed, nextArmed, batteryKeys, counter, nowMs, timeZone)
        return GroupEvaluationResult(
            matched = matched,
            updatedBatteryArmed = nextArmed,
            batteryConditionKeys = batteryKeys,
        )
    }

    private fun evaluateNode(
        node: ConditionNode,
        snapshot: DeviceSnapshot,
        currentArmed: Map<Int, Boolean>,
        nextArmed: MutableMap<Int, Boolean>,
        batteryKeys: MutableSet<Int>,
        counter: IntArray,
        nowMs: Long,
        timeZone: TimeZone,
    ): Boolean = when (node) {
        is ConditionGroup -> {
            if (node.children.isEmpty()) {
                false
            } else {
                // Evaluate all children so battery hysteresis state updates even under short-circuit logic.
                val childResults = node.children.map { child ->
                    evaluateNode(child, snapshot, currentArmed, nextArmed, batteryKeys, counter, nowMs, timeZone)
                }
                when (node.operator) {
                    LogicalOperator.AND -> childResults.all { it }
                    LogicalOperator.OR -> childResults.any { it }
                }
            }
        }
        is Condition -> {
            val key = counter[0]++
            if (node is BatteryLevelCondition || node is BatteryTemperatureCondition) {
                batteryKeys.add(key)
            }
            val result = registry.evaluate(
                condition = node,
                snapshot = snapshot,
                context = ConditionEvalContext(
                    conditionKey = key,
                    batteryArmed = currentArmed,
                    nowMs = nowMs,
                    timeZone = timeZone,
                ),
            )
            result.updatedBatteryArmed?.let { (k, armed) -> nextArmed[k] = armed }
            result.matched
        }
    }
}
