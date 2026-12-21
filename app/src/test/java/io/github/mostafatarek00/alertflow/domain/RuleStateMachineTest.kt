package io.github.mostafatarek00.alertflow.domain

import io.github.mostafatarek00.alertflow.domain.engine.EngineCommand
import io.github.mostafatarek00.alertflow.domain.engine.RuleStateMachine
import io.github.mostafatarek00.alertflow.domain.model.AirplaneModeCondition
import io.github.mostafatarek00.alertflow.domain.model.AlertEventKind
import io.github.mostafatarek00.alertflow.domain.model.CellularMatchMode
import io.github.mostafatarek00.alertflow.domain.model.CellularServiceState
import io.github.mostafatarek00.alertflow.domain.model.CellularStateCondition
import io.github.mostafatarek00.alertflow.domain.model.ConditionGroup
import io.github.mostafatarek00.alertflow.domain.model.DeliveryOptions
import io.github.mostafatarek00.alertflow.domain.model.DeviceSnapshot
import io.github.mostafatarek00.alertflow.domain.model.LogicalOperator
import io.github.mostafatarek00.alertflow.domain.model.Rule
import io.github.mostafatarek00.alertflow.domain.model.RuleLifecyclePhase
import io.github.mostafatarek00.alertflow.domain.model.RuleRole
import io.github.mostafatarek00.alertflow.domain.model.RuleRuntimeState
import io.github.mostafatarek00.alertflow.domain.model.SimSelector
import io.github.mostafatarek00.alertflow.domain.model.SimSnapshot
import io.github.mostafatarek00.alertflow.domain.model.SimTargetType
import io.github.mostafatarek00.alertflow.domain.model.WifiSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleStateMachineTest {

    private fun snapshot(
        ts: Long,
        sim1Service: CellularServiceState = CellularServiceState.IN_SERVICE,
        airplaneOn: Boolean = false,
        wifiConnected: Boolean = true,
        wifiValidated: Boolean = true,
    ): DeviceSnapshot = DeviceSnapshot(
        timestampMs = ts,
        sims = listOf(
            SimSnapshot(
                subscriptionId = 1,
                slotIndex = 0,
                displayName = "Primary",
                serviceState = sim1Service,
                signalLevel = if (sim1Service == CellularServiceState.IN_SERVICE) 4 else 0,
            ),
        ),
        wifi = WifiSnapshot(
            enabled = wifiConnected,
            connected = wifiConnected,
            validated = wifiValidated,
        ),
        airplaneModeOn = airplaneOn,
    )

    private fun signalAlertRule() = Rule(
        id = "alert-sim1",
        name = "SIM 1 Signal Lost",
        role = RuleRole.ALERT,
        conditionGroup = ConditionGroup(
            operator = LogicalOperator.OR,
            children = listOf(
                CellularStateCondition(SimSelector(SimTargetType.SIM_1), CellularMatchMode.UNAVAILABLE),
                AirplaneModeCondition(expectedOn = true),
            ),
        ),
        delivery = DeliveryOptions(
            debounceSec = 2,
            airplaneModeDelaySec = 3,
            reNotifyOnWifiReconnect = true,
            cooldownSec = 5,
            resetDebounceSec = 2,
        ),
    )

    private fun signalRestoreRule() = Rule(
        id = "restore-sim1",
        name = "SIM 1 Signal Restored",
        role = RuleRole.RESTORE,
        conditionGroup = ConditionGroup(
            operator = LogicalOperator.AND,
            children = listOf(
                CellularStateCondition(SimSelector(SimTargetType.SIM_1), CellularMatchMode.IN_SERVICE),
                AirplaneModeCondition(expectedOn = false),
            ),
        ),
        delivery = DeliveryOptions(
            debounceSec = 1,
            airplaneModeDelaySec = 0,
            reNotifyOnWifiReconnect = false,
            cooldownSec = 2,
            resetDebounceSec = 1,
        ),
        linkedCancelRuleIds = listOf("alert-sim1"),
    )

    @Test
    fun airplaneModeWifiBounceReNotifiesOnceWifiReconnects() {
        val machine = RuleStateMachine()
        val rule = signalAlertRule()
        val rules = listOf(rule)

        var states = emptyMap<String, RuleRuntimeState>()
        var prev: DeviceSnapshot? = null

        fun eval(snap: DeviceSnapshot): List<EngineCommand> {
            val res = machine.evaluate(rules, states, prev, snap, snap.timestampMs)
            states = res.runtimeStates
            prev = snap
            return res.commands
        }

        // Healthy baseline
        assertTrue(eval(snapshot(0L)).isEmpty())

        // Airplane mode turns ON and Wi-Fi drops momentarily at t=1s
        val t1 = eval(snapshot(1_000L, sim1Service = CellularServiceState.POWER_OFF, airplaneOn = true, wifiConnected = false, wifiValidated = false))
        assertTrue(t1.isEmpty())
        assertEquals(RuleLifecyclePhase.DEBOUNCING, states[rule.id]?.phase)

        // At t=3s (2s elapsed < 3s airplaneModeDelaySec) -> still debouncing
        assertTrue(eval(snapshot(3_000L, sim1Service = CellularServiceState.POWER_OFF, airplaneOn = true, wifiConnected = false, wifiValidated = false)).isEmpty())

        // At t=4.2s (3.2s elapsed >= 3s) -> alert triggers locally, and marks pendingWifiRenotify = true
        val t4 = eval(snapshot(4_200L, sim1Service = CellularServiceState.POWER_OFF, airplaneOn = true, wifiConnected = false, wifiValidated = false))
        val firstTrigger = t4.filterIsInstance<EngineCommand.TriggerRule>().single()
        assertEquals(false, firstTrigger.isWifiRenotify)
        assertTrue(states[rule.id]?.pendingWifiRenotify == true)

        // At t=6s Wi-Fi reconnects while Airplane Mode is still ON -> cleanly re-posts clearable notification with fresh ID!
        val t6 = eval(snapshot(6_000L, sim1Service = CellularServiceState.POWER_OFF, airplaneOn = true, wifiConnected = true, wifiValidated = true))
        val renotify = t6.filterIsInstance<EngineCommand.TriggerRule>().single()
        assertTrue(renotify.isWifiRenotify)
        assertEquals(firstTrigger.notificationId, renotify.previousNotificationId)
        assertNotEquals(firstTrigger.notificationId, renotify.notificationId)
        assertEquals(false, states[rule.id]?.pendingWifiRenotify)
    }

    @Test
    fun userStopNeverGetsStuckInSilencedStateAfterConditionClears() {
        val machine = RuleStateMachine()
        val rule = signalAlertRule()
        val rules = listOf(rule)

        var states = emptyMap<String, RuleRuntimeState>()
        var prev: DeviceSnapshot? = null

        fun eval(snap: DeviceSnapshot): List<EngineCommand> {
            val res = machine.evaluate(rules, states, prev, snap, snap.timestampMs)
            states = res.runtimeStates
            prev = snap
            return res.commands
        }

        // Outage starts & triggers
        eval(snapshot(1_000L, sim1Service = CellularServiceState.OUT_OF_SERVICE))
        val triggered = eval(snapshot(3_500L, sim1Service = CellularServiceState.OUT_OF_SERVICE))
        assertEquals(1, triggered.filterIsInstance<EngineCommand.TriggerRule>().size)

        // User swipes notification / taps Stop on lock screen -> ACKNOWLEDGED
        val stopRes = machine.onUserStop(rule.id, rule.name, states, 4_000L)
        states = stopRes.runtimeStates
        assertEquals(RuleLifecyclePhase.ACKNOWLEDGED, states[rule.id]?.phase)
        assertEquals(1, stopRes.commands.filterIsInstance<EngineCommand.CancelRuleAlert>().size)

        // While outage continues -> stays silent
        assertTrue(eval(snapshot(10_000L, sim1Service = CellularServiceState.OUT_OF_SERVICE)).isEmpty())

        // Service returns (NO separate restore rule configured!) -> auto-resets ACKNOWLEDGED -> IDLE after resetDebounceSec
        eval(snapshot(15_000L, sim1Service = CellularServiceState.IN_SERVICE))
        eval(snapshot(17_500L, sim1Service = CellularServiceState.IN_SERVICE))
        assertEquals(RuleLifecyclePhase.IDLE, states[rule.id]?.phase)

        // Second outage occurs later -> fires cleanly (proving zero stuck silence flag!)
        eval(snapshot(25_000L, sim1Service = CellularServiceState.OUT_OF_SERVICE))
        val secondOutage = eval(snapshot(27_500L, sim1Service = CellularServiceState.OUT_OF_SERVICE))
        assertEquals(1, secondOutage.filterIsInstance<EngineCommand.TriggerRule>().size)
    }

    @Test
    fun linkedRestoreRuleCancelsActiveAlertAndResetsState() {
        val machine = RuleStateMachine()
        val alert = signalAlertRule()
        val restore = signalRestoreRule()
        val rules = listOf(alert, restore)

        var states = emptyMap<String, RuleRuntimeState>()
        var prev: DeviceSnapshot? = null

        fun eval(snap: DeviceSnapshot): List<EngineCommand> {
            val res = machine.evaluate(rules, states, prev, snap, snap.timestampMs)
            states = res.runtimeStates
            prev = snap
            return res.commands
        }

        // Start in outage -> alert fires
        eval(snapshot(1_000L, sim1Service = CellularServiceState.OUT_OF_SERVICE))
        val alertFire = eval(snapshot(3_500L, sim1Service = CellularServiceState.OUT_OF_SERVICE))
            .filterIsInstance<EngineCommand.TriggerRule>()
        assertEquals(1, alertFire.size)
        assertEquals(alert.id, alertFire.single().rule.id)

        // Signal returns -> restore rule debounces (1s) and fires, cancelling the active alert!
        eval(snapshot(5_000L, sim1Service = CellularServiceState.IN_SERVICE))
        val restoreCommands = eval(snapshot(6_200L, sim1Service = CellularServiceState.IN_SERVICE))

        val cancelCmd = restoreCommands.filterIsInstance<EngineCommand.CancelRuleAlert>()
            .firstOrNull { it.ruleId == alert.id }
        assertNotNull(cancelCmd)
        assertEquals(AlertEventKind.STOPPED_BY_RESTORE, cancelCmd?.reason)
        assertEquals(RuleLifecyclePhase.IDLE, states[alert.id]?.phase)

        val restoreTrigger = restoreCommands.filterIsInstance<EngineCommand.TriggerRule>()
            .firstOrNull { it.rule.id == restore.id }
        assertNotNull(restoreTrigger)
    }

    @Test
    fun restoreRuleDoesNotFireSpuriouslyOnHealthyStartupBaseline() {
        val machine = RuleStateMachine()
        val alert = signalAlertRule()
        val restore = signalRestoreRule()
        val rules = listOf(alert, restore)

        var states = emptyMap<String, RuleRuntimeState>()
        var prev: DeviceSnapshot? = null

        fun eval(snap: DeviceSnapshot): List<EngineCommand> {
            val res = machine.evaluate(rules, states, prev, snap, snap.timestampMs)
            states = res.runtimeStates
            prev = snap
            return res.commands
        }

        // Monitoring starts while phone already has healthy signal -> Restore rule must NOT fire!
        assertTrue(eval(snapshot(1_000L, sim1Service = CellularServiceState.IN_SERVICE)).isEmpty())
        assertTrue(eval(snapshot(5_000L, sim1Service = CellularServiceState.IN_SERVICE)).isEmpty())
        assertEquals(RuleLifecyclePhase.ACKNOWLEDGED, states[restore.id]?.phase)

        // Now a real outage happens -> alert fires, restore resets to IDLE
        eval(snapshot(10_000L, sim1Service = CellularServiceState.OUT_OF_SERVICE))
        val alertFire = eval(snapshot(12_500L, sim1Service = CellularServiceState.OUT_OF_SERVICE))
            .filterIsInstance<EngineCommand.TriggerRule>()
        assertEquals(1, alertFire.size)
        assertEquals(alert.id, alertFire.single().rule.id)

        // Service returns -> Restore rule DOES fire now and cancels the active alert!
        eval(snapshot(20_000L, sim1Service = CellularServiceState.IN_SERVICE))
        val restoreCommands = eval(snapshot(21_500L, sim1Service = CellularServiceState.IN_SERVICE))
        assertNotNull(
            restoreCommands.filterIsInstance<EngineCommand.CancelRuleAlert>()
                .firstOrNull { it.ruleId == alert.id },
        )
        assertNotNull(
            restoreCommands.filterIsInstance<EngineCommand.TriggerRule>()
                .firstOrNull { it.rule.id == restore.id },
        )
    }
}
