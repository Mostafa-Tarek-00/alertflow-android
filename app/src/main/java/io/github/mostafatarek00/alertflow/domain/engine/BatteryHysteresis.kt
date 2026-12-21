package io.github.mostafatarek00.alertflow.domain.engine

import io.github.mostafatarek00.alertflow.domain.model.BatteryChargingFilter
import io.github.mostafatarek00.alertflow.domain.model.BatteryLevelCondition
import io.github.mostafatarek00.alertflow.domain.model.BatterySnapshot
import io.github.mostafatarek00.alertflow.domain.model.ComparisonOperator
import kotlin.math.abs

data class BatteryEvaluationResult(
    val matched: Boolean,
    val nextArmed: Boolean,
)

object BatteryHysteresis {

    fun evaluate(
        condition: BatteryLevelCondition,
        battery: BatterySnapshot,
        currentlyArmed: Boolean,
    ): BatteryEvaluationResult {
        val level = battery.levelPercent
        if (level !in 0..100) {
            return BatteryEvaluationResult(matched = false, nextArmed = currentlyArmed)
        }

        val threshold = condition.thresholdPercent.coerceIn(1, 100)
        val hysteresis = condition.hysteresisPercent.coerceIn(0, 20)
        val chargingMatches = matchesChargingFilter(condition.chargingFilter, battery)

        if (currentlyArmed) {
            val thresholdMet = when (condition.operator) {
                ComparisonOperator.LTE -> level <= threshold
                ComparisonOperator.GTE -> level >= threshold
                ComparisonOperator.EQ -> level == threshold
            }
            return BatteryEvaluationResult(
                matched = chargingMatches && thresholdMet,
                nextArmed = true,
            )
        }

        val shouldRearm = !chargingMatches || crossedResetBoundary(
            level = level,
            operator = condition.operator,
            threshold = threshold,
            hysteresis = hysteresis,
        )
        return BatteryEvaluationResult(
            matched = false,
            nextArmed = shouldRearm,
        )
    }

    private fun matchesChargingFilter(
        filter: BatteryChargingFilter,
        battery: BatterySnapshot,
    ): Boolean = when (filter) {
        BatteryChargingFilter.CHARGING -> battery.isChargingOrFull
        BatteryChargingFilter.DISCHARGING -> battery.isDischarging
        BatteryChargingFilter.ANY -> true
    }

    private fun crossedResetBoundary(
        level: Int,
        operator: ComparisonOperator,
        threshold: Int,
        hysteresis: Int,
    ): Boolean = when (operator) {
        ComparisonOperator.LTE -> {
            val resetLevel = (threshold + hysteresis).coerceAtMost(100)
            if (resetLevel == threshold) level > threshold else level >= resetLevel
        }
        ComparisonOperator.GTE -> {
            val resetLevel = (threshold - hysteresis).coerceAtLeast(0)
            if (resetLevel == threshold) level < threshold else level <= resetLevel
        }
        ComparisonOperator.EQ -> abs(level - threshold) >= hysteresis.coerceAtLeast(1)
    }
}
