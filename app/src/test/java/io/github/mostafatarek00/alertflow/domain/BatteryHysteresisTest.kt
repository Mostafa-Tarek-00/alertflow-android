package io.github.mostafatarek00.alertflow.domain

import io.github.mostafatarek00.alertflow.domain.engine.EngineCommand
import io.github.mostafatarek00.alertflow.domain.engine.RuleStateMachine
import io.github.mostafatarek00.alertflow.domain.model.BatteryChargingFilter
import io.github.mostafatarek00.alertflow.domain.model.BatteryLevelCondition
import io.github.mostafatarek00.alertflow.domain.model.BatterySnapshot
import io.github.mostafatarek00.alertflow.domain.model.ChargingStatus
import io.github.mostafatarek00.alertflow.domain.model.ComparisonOperator
import io.github.mostafatarek00.alertflow.domain.model.ConditionGroup
import io.github.mostafatarek00.alertflow.domain.model.DeliveryOptions
import io.github.mostafatarek00.alertflow.domain.model.DeviceSnapshot
import io.github.mostafatarek00.alertflow.domain.model.PowerSource
import io.github.mostafatarek00.alertflow.domain.model.Rule
import io.github.mostafatarek00.alertflow.domain.model.RuleRuntimeState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryHysteresisTest {

    private fun batterySnapshot(
        level: Int,
        charging: Boolean,
        ts: Long,
    ): DeviceSnapshot = DeviceSnapshot(
        timestampMs = ts,
        battery = BatterySnapshot(
            levelPercent = level,
            chargingStatus = when {
                charging && level >= 100 -> ChargingStatus.FULL
                charging -> ChargingStatus.CHARGING
                else -> ChargingStatus.DISCHARGING
            },
            powerSource = if (charging) PowerSource.AC else PowerSource.NONE,
        ),
    )

    @Test
    fun lowBatteryDischargingFiresOnceAndRearmsAfterHysteresisOrCharging() {
        val machine = RuleStateMachine()
        val rule = Rule(
            id = "bat-low",
            name = "Low Battery 20%",
            conditionGroup = ConditionGroup(
                children = listOf(
                    BatteryLevelCondition(
                        operator = ComparisonOperator.LTE,
                        thresholdPercent = 20,
                        chargingFilter = BatteryChargingFilter.DISCHARGING,
                        hysteresisPercent = 2,
                    ),
                ),
            ),
            delivery = DeliveryOptions(debounceSec = 2, cooldownSec = 0, resetDebounceSec = 0),
        )

        var states = emptyMap<String, RuleRuntimeState>()
        var prev: DeviceSnapshot? = null

        fun step(level: Int, charging: Boolean, ts: Long): List<EngineCommand> {
            val snap = batterySnapshot(level, charging, ts)
            val result = machine.evaluate(listOf(rule), states, prev, snap, ts)
            states = result.runtimeStates
            prev = snap
            return result.commands
        }

        // Above threshold -> nothing
        assertTrue(step(25, false, 0L).isEmpty())

        // Crosses to 20% -> enters debounce (does NOT disarm prematurely!)
        assertTrue(step(20, false, 1_000L).isEmpty())

        // After 2s debounce at 20% -> FIRES ONCE!
        val fired = step(20, false, 3_500L).filterIsInstance<EngineCommand.TriggerRule>()
        assertEquals(1, fired.size)

        // Drops further to 19%, 18%, 17% -> disarmed, zero spam!
        assertTrue(step(19, false, 10_000L).filterIsInstance<EngineCommand.TriggerRule>().isEmpty())
        assertTrue(step(18, false, 20_000L).filterIsInstance<EngineCommand.TriggerRule>().isEmpty())
        assertTrue(step(17, false, 30_000L).filterIsInstance<EngineCommand.TriggerRule>().isEmpty())

        // Plug in charger -> re-arms immediately, does not trigger while charging
        assertTrue(step(19, true, 40_000L).filterIsInstance<EngineCommand.TriggerRule>().isEmpty())
        assertTrue(step(25, true, 50_000L).filterIsInstance<EngineCommand.TriggerRule>().isEmpty())

        // Unplug and discharge down to 20% again -> fires cleanly again!
        assertTrue(step(20, false, 60_000L).filterIsInstance<EngineCommand.TriggerRule>().isEmpty())
        val firedAgain = step(20, false, 63_000L).filterIsInstance<EngineCommand.TriggerRule>()
        assertEquals(1, firedAgain.size)
    }

    @Test
    fun highBatteryCharging80And100Hysteresis() {
        val machine = RuleStateMachine()
        val rule80 = Rule(
            id = "bat-80",
            name = "Charged 80%",
            conditionGroup = ConditionGroup(
                children = listOf(
                    BatteryLevelCondition(
                        operator = ComparisonOperator.GTE,
                        thresholdPercent = 80,
                        chargingFilter = BatteryChargingFilter.CHARGING,
                        hysteresisPercent = 2,
                    ),
                ),
            ),
            delivery = DeliveryOptions(debounceSec = 0, cooldownSec = 0, resetDebounceSec = 0),
        )

        var states = emptyMap<String, RuleRuntimeState>()
        var prev: DeviceSnapshot? = null

        fun step(level: Int, charging: Boolean, ts: Long): List<EngineCommand.TriggerRule> {
            val snap = batterySnapshot(level, charging, ts)
            val res = machine.evaluate(listOf(rule80), states, prev, snap, ts)
            states = res.runtimeStates
            prev = snap
            return res.commands.filterIsInstance<EngineCommand.TriggerRule>()
        }

        // Discharging at 85% -> must not match CHARGING filter
        assertTrue(step(85, false, 1_000L).isEmpty())

        // Charging reaches 80% -> fires once
        assertEquals(1, step(80, true, 2_000L).size)

        // Continues to 81%, 90%, 100% -> never spams
        assertTrue(step(81, true, 3_000L).isEmpty())
        assertTrue(step(100, true, 4_000L).isEmpty())

        // Drops slightly to 79% while still charging -> inside 2% hysteresis, still disarmed
        assertTrue(step(79, true, 5_000L).isEmpty())
        assertTrue(step(80, true, 6_000L).isEmpty())

        // Drops to 78% -> crosses hysteresis boundary (80 - 2 = 78), re-arms!
        assertTrue(step(78, true, 7_000L).isEmpty())
        assertEquals(1, step(80, true, 8_000L).size)
    }
}
