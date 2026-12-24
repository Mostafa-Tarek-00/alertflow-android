package io.github.mostafatarek00.alertflow.domain

import io.github.mostafatarek00.alertflow.domain.engine.EngineCommand
import io.github.mostafatarek00.alertflow.domain.engine.EngineStepResult
import io.github.mostafatarek00.alertflow.domain.engine.RuleStateMachine
import io.github.mostafatarek00.alertflow.domain.engine.ScheduleEvaluator
import io.github.mostafatarek00.alertflow.domain.model.AirplaneModeCondition
import io.github.mostafatarek00.alertflow.domain.model.AppNotificationCondition
import io.github.mostafatarek00.alertflow.domain.model.BatterySnapshot
import io.github.mostafatarek00.alertflow.domain.model.BatteryLevelCondition
import io.github.mostafatarek00.alertflow.domain.model.BluetoothCondition
import io.github.mostafatarek00.alertflow.domain.model.BluetoothMatchMode
import io.github.mostafatarek00.alertflow.domain.model.BluetoothSnapshot
import io.github.mostafatarek00.alertflow.domain.model.CellularMatchMode
import io.github.mostafatarek00.alertflow.domain.model.CellularServiceState
import io.github.mostafatarek00.alertflow.domain.model.CellularStateCondition
import io.github.mostafatarek00.alertflow.domain.model.ChargingStatus
import io.github.mostafatarek00.alertflow.domain.model.ConditionGroup
import io.github.mostafatarek00.alertflow.domain.model.ConditionNode
import io.github.mostafatarek00.alertflow.domain.model.DeliveryOptions
import io.github.mostafatarek00.alertflow.domain.model.DeviceSnapshot
import io.github.mostafatarek00.alertflow.domain.model.LogicalOperator
import io.github.mostafatarek00.alertflow.domain.model.NotificationConfig
import io.github.mostafatarek00.alertflow.domain.model.NotificationMatchField
import io.github.mostafatarek00.alertflow.domain.model.PostedNotificationSnapshot
import io.github.mostafatarek00.alertflow.domain.model.QuietHoursBehavior
import io.github.mostafatarek00.alertflow.domain.model.QuietHoursConfig
import io.github.mostafatarek00.alertflow.domain.model.Rule
import io.github.mostafatarek00.alertflow.domain.model.RuleLifecyclePhase
import io.github.mostafatarek00.alertflow.domain.model.RuleRole
import io.github.mostafatarek00.alertflow.domain.model.RuleRuntimeState
import io.github.mostafatarek00.alertflow.domain.model.SimSelector
import io.github.mostafatarek00.alertflow.domain.model.SimSnapshot
import io.github.mostafatarek00.alertflow.domain.model.SimTargetType
import io.github.mostafatarek00.alertflow.domain.model.TimeWindowCondition
import io.github.mostafatarek00.alertflow.domain.model.WifiMatchMode
import io.github.mostafatarek00.alertflow.domain.model.WifiSnapshot
import io.github.mostafatarek00.alertflow.domain.model.WifiStateCondition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/** Alerts that must not be missed, repeated, or raised by mistake. */
class AlertReliabilityTest {

    private val utc = TimeZone.getTimeZone("UTC")

    /** Feeds snapshots through the state machine the way the coordinator does. */
    private inner class Phone(var rules: List<Rule>, private val bootSettleUntilMs: Long? = null) {
        val machine = RuleStateMachine()
        var states = emptyMap<String, RuleRuntimeState>()
        var previous: DeviceSnapshot? = null
        var lastStep: EngineStepResult? = null

        constructor(rule: Rule) : this(listOf(rule))

        fun at(nowMs: Long, snapshot: DeviceSnapshot): List<EngineCommand> {
            val step = machine.evaluate(rules, states, previous, snapshot, nowMs, utc, bootSettleUntilMs)
            states = step.runtimeStates
            previous = snapshot
            lastStep = step
            return step.commands
        }

        fun stop(rule: Rule, nowMs: Long) {
            states = machine.onUserStop(rule.id, rule.name, states, nowMs).runtimeStates
        }

        fun phase(rule: Rule) = states.getValue(rule.id).phase
    }

    private fun List<EngineCommand>.triggers() = filterIsInstance<EngineCommand.TriggerRule>()
    private fun List<EngineCommand>.cancels() = filterIsInstance<EngineCommand.CancelRuleAlert>()

    private fun rule(
        id: String,
        condition: ConditionNode,
        delivery: DeliveryOptions = instant,
        role: RuleRole = RuleRole.ALERT,
        notification: NotificationConfig = NotificationConfig(),
        links: List<String> = emptyList(),
    ) = Rule(
        id = id,
        name = id,
        role = role,
        conditionGroup = ConditionGroup(LogicalOperator.AND, listOf(condition)),
        delivery = delivery,
        notification = notification,
        linkedCancelRuleIds = links,
    )

    private val instant = DeliveryOptions(
        debounceSec = 0,
        airplaneModeDelaySec = 0,
        reNotifyOnWifiReconnect = false,
        cooldownSec = 0,
        resetDebounceSec = 0,
    )

    private val sim1 = SimSelector(SimTargetType.SIM_1)

    private fun sim(service: CellularServiceState) = DeviceSnapshot(
        timestampMs = 1L,
        sims = listOf(SimSnapshot(subscriptionId = 1, slotIndex = 0, displayName = "Primary", serviceState = service)),
    )

    private val inService = sim(CellularServiceState.IN_SERVICE)
    private val noService = sim(CellularServiceState.OUT_OF_SERVICE)

    // --- Stop and re-arm ---

    @Test
    fun stoppingTheSoundAfterTheOutageEndedDoesNotSwallowTheNextOutage() {
        val rule = rule("lost", CellularStateCondition(sim1, CellularMatchMode.UNAVAILABLE))
        val phone = Phone(rule)
        phone.at(0, inService)
        assertEquals(1, phone.at(1_000, noService).triggers().size)

        // Signal is back but the alarm keeps ringing until the user stops it.
        phone.at(2_000, inService)
        phone.stop(rule, 3_000)
        assertEquals(RuleLifecyclePhase.IDLE, phone.phase(rule))

        assertEquals(1, phone.at(4_000, noService).triggers().size)
    }

    @Test
    fun stoppingDuringTheOutageStaysSilentUntilItEnds() {
        val rule = rule("lost", CellularStateCondition(sim1, CellularMatchMode.UNAVAILABLE))
        val phone = Phone(rule)
        phone.at(0, inService)
        phone.at(1_000, noService)
        phone.stop(rule, 2_000)
        assertTrue(phone.at(3_000, noService).triggers().isEmpty())
    }

    @Test
    fun disablingARuleStopsItsAlarmEvenAfterTheConditionCleared() {
        val rule = rule("lost", CellularStateCondition(sim1, CellularMatchMode.UNAVAILABLE))
        val phone = Phone(rule)
        phone.at(0, inService)
        val fired = phone.at(1_000, noService).triggers().single()
        phone.at(2_000, inService)
        assertEquals(RuleLifecyclePhase.IDLE, phone.phase(rule))

        phone.rules = listOf(rule.copy(enabled = false))
        assertEquals(fired.notificationId, phone.at(3_000, inService).cancels().single().notificationId)
        assertTrue(phone.at(4_000, inService).cancels().isEmpty())
    }

    @Test
    fun deletingARingingRuleStopsIt() {
        val rule = rule("lost", CellularStateCondition(sim1, CellularMatchMode.UNAVAILABLE))
        val phone = Phone(rule)
        phone.at(0, inService)
        phone.at(1_000, noService)
        phone.rules = emptyList()
        assertEquals(1, phone.at(2_000, noService).cancels().size)
        assertTrue(phone.states.isEmpty())
    }

    // --- Startup ---

    @Test
    fun restoreRuleStaysQuietWhenSimsAreReportedLateOnAHealthyPhone() {
        val lost = rule("lost", CellularStateCondition(sim1, CellularMatchMode.UNAVAILABLE))
        val back = rule(
            id = "back",
            condition = CellularStateCondition(sim1, CellularMatchMode.IN_SERVICE),
            role = RuleRole.RESTORE,
            links = listOf("lost"),
        )
        val phone = Phone(listOf(lost, back))
        assertTrue(phone.at(0, DeviceSnapshot(timestampMs = 1L)).triggers().isEmpty())
        assertTrue(phone.at(500, inService).triggers().isEmpty())

        assertEquals("lost", phone.at(5_000, noService).triggers().single().rule.id)
        assertEquals("back", phone.at(9_000, inService).triggers().single().rule.id)
    }

    @Test
    fun simRulesWaitWhileThePhoneRegistersAfterBoot() {
        val lost = rule("lost", CellularStateCondition(sim1, CellularMatchMode.UNAVAILABLE))
        val phone = Phone(listOf(lost), bootSettleUntilMs = 60_000)
        assertTrue(phone.at(5_000, noService).triggers().isEmpty())
        assertEquals(60_000L, phone.lastStep?.nextWakeupAtMs)

        // Still no service once the grace period is over, so this is a real outage.
        assertEquals(1, phone.at(60_000, noService).triggers().size)
    }

    @Test
    fun rulesWithoutASimDoNotWaitForTheRadioAfterBoot() {
        val battery = rule("battery", BatteryLevelCondition(thresholdPercent = 20))
        val phone = Phone(listOf(battery), bootSettleUntilMs = 60_000)
        val low = DeviceSnapshot(
            timestampMs = 1L,
            battery = BatterySnapshot(levelPercent = 15, chargingStatus = ChargingStatus.DISCHARGING),
        )
        assertEquals(1, phone.at(5_000, low).triggers().size)
    }

    @Test
    fun bluetoothDisconnectNeedsARealDisconnection() {
        val rule = rule("buds", BluetoothCondition(BluetoothMatchMode.DISCONNECTED, deviceNameFilter = "Buds"))
        fun bluetooth(vararg devices: String, known: Boolean = true) = DeviceSnapshot(
            timestampMs = 1L,
            bluetooth = BluetoothSnapshot(
                adapterEnabled = true,
                connectedDeviceNames = devices.toSet(),
                devicesKnown = known,
            ),
        )

        val phone = Phone(rule)
        assertTrue("Unknown is not disconnected", phone.at(0, bluetooth(known = false)).triggers().isEmpty())
        assertTrue(phone.at(1_000, bluetooth("Buds")).triggers().isEmpty())
        assertEquals(1, phone.at(2_000, bluetooth()).triggers().size)

        val notWearingThem = Phone(rule)
        assertTrue("Never connected since start", notWearingThem.at(0, bluetooth()).triggers().isEmpty())
        assertTrue(notWearingThem.at(1_000, bluetooth()).triggers().isEmpty())
    }

    // --- Editing ---

    @Test
    fun loweringABatteryThresholdRearmsTheRule() {
        fun battery(percent: Int) = DeviceSnapshot(
            timestampMs = 1L,
            battery = BatterySnapshot(levelPercent = percent, chargingStatus = ChargingStatus.DISCHARGING),
        )

        val at20 = rule("low", BatteryLevelCondition(thresholdPercent = 20))
        val at19 = at20.copy(
            conditionGroup = ConditionGroup(children = listOf(BatteryLevelCondition(thresholdPercent = 19))),
        )
        val phone = Phone(at20)
        phone.at(0, battery(21))
        assertEquals(1, phone.at(1_000, battery(20)).triggers().size)
        phone.stop(at20, 2_000)

        phone.rules = listOf(at19)
        assertTrue(phone.at(3_000, battery(20)).triggers().isEmpty())
        assertEquals(1, phone.at(4_000, battery(19)).triggers().size)
    }

    @Test
    fun renamingARuleDoesNotRestartItsAlarm() {
        val rule = rule("lost", CellularStateCondition(sim1, CellularMatchMode.UNAVAILABLE))
        val phone = Phone(rule)
        phone.at(0, inService)
        phone.at(1_000, noService)
        phone.rules = listOf(rule.copy(name = "Renamed"))
        assertTrue(phone.at(2_000, noService).isEmpty())
    }

    // --- App messages ---

    private val vip = rule(
        id = "vip",
        condition = AppNotificationCondition(
            packageName = "com.example.chat",
            matchField = NotificationMatchField.TITLE,
            includeKeywords = listOf("Family", "Boss"),
        ),
        notification = NotificationConfig(titleTemplate = "VIP {notif_title}", bodyTemplate = "{notif_body}"),
    )

    private fun message(key: String, title: String, body: String, atMs: Long) =
        PostedNotificationSnapshot(key, "com.example.chat", title, body, postedAtMs = atMs)

    private fun inbox(vararg messages: PostedNotificationSnapshot) =
        DeviceSnapshot(timestampMs = 1L, activeNotifications = messages.toList())

    @Test
    fun aSecondVipMessageAlertsWhileTheFirstIsStillUnread() {
        val phone = Phone(vip)
        val first = message("a", "Family", "Hi", 1_000)
        val second = message("b", "Boss", "Call me", 5_000)
        phone.at(0, inbox())
        assertFalse(phone.at(1_000, inbox(first)).triggers().single().isFollowUp)
        assertTrue(phone.at(2_000, inbox(first)).triggers().isEmpty())

        val followUp = phone.at(5_000, inbox(first, second)).triggers().single()
        assertTrue(followUp.isFollowUp)
        assertEquals("VIP Boss", followUp.title)

        phone.stop(vip, 6_000)
        assertTrue(phone.at(7_000, inbox(first, second)).triggers().isEmpty())
        val third = message("b", "Boss", "Are you there?", 8_000)
        assertFalse(
            "A stopped alarm has to ring again, not just update",
            phone.at(8_000, inbox(first, third)).triggers().single().isFollowUp,
        )
    }

    @Test
    fun repostingTheSameMessageOrReadingOneStaysQuiet() {
        val phone = Phone(vip)
        val first = message("a", "Family", "Hi", 1_000)
        val second = message("b", "Boss", "Call me", 2_000)
        phone.at(0, inbox())
        phone.at(1_000, inbox(first))
        phone.at(2_000, inbox(first, second))
        phone.stop(vip, 3_000)
        assertTrue(phone.at(4_000, inbox(first.copy(postedAtMs = 4_000), second)).triggers().isEmpty())
        assertTrue(phone.at(5_000, inbox(second)).triggers().isEmpty())
    }

    @Test
    fun followUpMessagesRespectTheCooldownAndThenAlert() {
        val rule = vip.copy(delivery = instant.copy(cooldownSec = 10))
        val phone = Phone(rule)
        val first = message("a", "Family", "Hi", 1_000)
        val second = message("b", "Boss", "Call me", 4_000)
        phone.at(0, inbox())
        phone.at(1_000, inbox(first))
        assertTrue(phone.at(4_000, inbox(first, second)).triggers().isEmpty())
        assertEquals(11_000L, phone.lastStep?.nextWakeupAtMs)
        assertEquals(1, phone.at(11_000, inbox(first, second)).triggers().size)
    }

    @Test
    fun alertTextNamesTheMatchingSenderNotTheLatestOne() {
        val phone = Phone(vip)
        phone.at(0, inbox())
        val alert = phone.at(
            1_000,
            inbox(message("a", "Family", "Hi", 900), message("b", "Newsletter", "Sale", 1_000)),
        ).triggers().single()
        assertEquals("VIP Family", alert.title)
        assertEquals("Hi", alert.body)
    }

    // --- Wi-Fi name ---

    @Test
    fun hiddenNetworkNameIsNotTreatedAsLeavingThatNetwork() {
        val rule = rule("home", WifiStateCondition(WifiMatchMode.DISCONNECTED, ssidFilter = "Home"))
        fun wifi(connected: Boolean, ssid: String?) = DeviceSnapshot(
            timestampMs = 1L,
            wifi = WifiSnapshot(enabled = true, connected = connected, validated = connected, ssid = ssid),
        )

        val phone = Phone(rule)
        assertTrue(phone.at(0, wifi(connected = true, ssid = null)).triggers().isEmpty())
        assertTrue(phone.at(1_000, wifi(connected = true, ssid = "Home")).triggers().isEmpty())
        assertEquals(1, phone.at(2_000, wifi(connected = true, ssid = "Cafe")).triggers().size)
    }

    // --- Clock ---

    private fun utcMillis(hour: Int, minute: Int, day: Int = 21): Long =
        Calendar.getInstance(utc).apply {
            clear()
            set(2026, Calendar.DECEMBER, day, hour, minute, 0)
        }.timeInMillis

    @Test
    fun timeWindowUsesTheCurrentTimeNotTheLastDeviceEvent() {
        val rule = rule("evening", TimeWindowCondition(startMinutesOfDay = 20 * 60, endMinutesOfDay = 22 * 60))
        val idleSince = DeviceSnapshot(timestampMs = utcMillis(18, 0))
        val phone = Phone(rule)
        assertTrue(phone.at(utcMillis(18, 0), idleSince).triggers().isEmpty())
        assertEquals("Wakes at the start of the window", utcMillis(20, 0), phone.lastStep?.nextWakeupAtMs)
        assertEquals(1, phone.at(utcMillis(20, 0), idleSince).triggers().size)
        assertEquals("Wakes at the end of the window", utcMillis(22, 0), phone.lastStep?.nextWakeupAtMs)
    }

    @Test
    fun alertHeldBackByQuietHoursFiresWhenTheyEnd() {
        val rule = rule("airplane", AirplaneModeCondition(expectedOn = true)).copy(
            quietHours = QuietHoursConfig(
                enabled = true,
                startMinutesOfDay = 23 * 60,
                endMinutesOfDay = 7 * 60,
                behavior = QuietHoursBehavior.SUPPRESS_ALL,
            ),
        )
        val phone = Phone(rule)
        val airplane = DeviceSnapshot(timestampMs = 1L, airplaneModeOn = true)
        assertTrue(phone.at(utcMillis(23, 30), airplane).triggers().isEmpty())
        val end = utcMillis(7, 0, day = 22)
        assertEquals(end, phone.lastStep?.nextWakeupAtMs)
        assertEquals(1, phone.at(end, airplane).triggers().size)
    }

    @Test
    fun nextBoundaryCoversOvernightAllDayAndWeekdayWindows() {
        val eightPm = 20 * 60
        val sixAm = 6 * 60
        assertEquals(utcMillis(20, 0), ScheduleEvaluator.nextBoundaryMs(utcMillis(12, 0), eightPm, sixAm, emptySet(), utc))
        assertEquals(
            utcMillis(6, 0, day = 22),
            ScheduleEvaluator.nextBoundaryMs(utcMillis(20, 0), eightPm, sixAm, emptySet(), utc),
        )
        assertNull(ScheduleEvaluator.nextBoundaryMs(utcMillis(12, 0), 0, 0, emptySet(), utc))
        assertEquals(
            utcMillis(0, 0, day = 22),
            ScheduleEvaluator.nextBoundaryMs(utcMillis(12, 0), 0, 0, setOf(1), utc),
        )
    }

    @Test
    fun rulesWithoutPendingTimersDoNotAskForAWakeup() {
        val phone = Phone(rule("lost", CellularStateCondition(sim1, CellularMatchMode.UNAVAILABLE)))
        phone.at(0, inService)
        assertNull(phone.lastStep?.nextWakeupAtMs)
        phone.rules = listOf(phone.rules.single().copy(delivery = instant.copy(debounceSec = 3)))
        phone.at(1_000, noService)
        assertNotNull(phone.lastStep?.nextWakeupAtMs)
        assertEquals(4_000L, phone.lastStep?.nextWakeupAtMs)
    }
}
