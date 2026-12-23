package io.github.mostafatarek00.alertflow.domain.engine

import io.github.mostafatarek00.alertflow.domain.model.BatteryChargingFilter
import io.github.mostafatarek00.alertflow.domain.model.BatteryLevelCondition
import io.github.mostafatarek00.alertflow.domain.model.BatterySnapshot
import io.github.mostafatarek00.alertflow.domain.model.BatteryTemperatureCondition
import io.github.mostafatarek00.alertflow.domain.model.ComparisonOperator
import kotlin.math.abs
import kotlin.math.roundToInt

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
        return evaluateMetric(
            currentValue = level,
            minBound = 0,
            maxBound = 100,
            operator = condition.operator,
            threshold = condition.thresholdPercent.coerceIn(1, 100),
            hysteresis = condition.hysteresisPercent.coerceIn(0, 20),
            chargingFilter = condition.chargingFilter,
            battery = battery,
            currentlyArmed = currentlyArmed,
        )
    }

    fun evaluateTemperature(
        condition: BatteryTemperatureCondition,
        battery: BatterySnapshot,
        currentlyArmed: Boolean,
    ): BatteryEvaluationResult {
        val tempC = battery.temperatureCelsius?.roundToInt()
            ?: return BatteryEvaluationResult(matched = false, nextArmed = currentlyArmed)
        return evaluateMetric(
            currentValue = tempC,
            minBound = -20,
            maxBound = 90,
            operator = condition.operator,
            threshold = condition.thresholdCelsius.coerceIn(0, 75),
            hysteresis = condition.hysteresisCelsius.coerceIn(0, 15),
            chargingFilter = condition.chargingFilter,
            battery = battery,
            currentlyArmed = currentlyArmed,
        )
    }

    private fun evaluateMetric(
        currentValue: Int,
        minBound: Int,
        maxBound: Int,
        operator: ComparisonOperator,
        threshold: Int,
        hysteresis: Int,
        chargingFilter: BatteryChargingFilter,
        battery: BatterySnapshot,
        currentlyArmed: Boolean,
    ): BatteryEvaluationResult {
        val chargingMatches = matchesChargingFilter(chargingFilter, battery)

        if (currentlyArmed) {
            val thresholdMet = when (operator) {
                ComparisonOperator.LTE -> currentValue <= threshold
                ComparisonOperator.GTE -> currentValue >= threshold
                ComparisonOperator.EQ -> currentValue == threshold
            }
            return BatteryEvaluationResult(
                matched = chargingMatches && thresholdMet,
                nextArmed = true,
            )
        }

        val shouldRearm = !chargingMatches || crossedResetBoundary(
            value = currentValue,
            minBound = minBound,
            maxBound = maxBound,
            operator = operator,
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
        value: Int,
        minBound: Int,
        maxBound: Int,
        operator: ComparisonOperator,
        threshold: Int,
        hysteresis: Int,
    ): Boolean = when (operator) {
        ComparisonOperator.LTE -> {
            val resetLevel = (threshold + hysteresis).coerceAtMost(maxBound)
            if (resetLevel == threshold) value > threshold else value >= resetLevel
        }
        ComparisonOperator.GTE -> {
            val resetLevel = (threshold - hysteresis).coerceAtLeast(minBound)
            if (resetLevel == threshold) value < threshold else value <= resetLevel
        }
        ComparisonOperator.EQ -> abs(value - threshold) >= hysteresis.coerceAtLeast(1)
    }
}
