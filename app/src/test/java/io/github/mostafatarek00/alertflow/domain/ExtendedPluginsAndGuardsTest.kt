package io.github.mostafatarek00.alertflow.domain

import io.github.mostafatarek00.alertflow.domain.codec.RuleBundleCodec
import io.github.mostafatarek00.alertflow.domain.engine.ConditionEvaluator
import io.github.mostafatarek00.alertflow.domain.engine.EngineCommand
import io.github.mostafatarek00.alertflow.domain.engine.RuleStateMachine
import io.github.mostafatarek00.alertflow.domain.engine.ScheduleEvaluator
import io.github.mostafatarek00.alertflow.domain.model.AirplaneModeCondition
import io.github.mostafatarek00.alertflow.domain.model.AppNotificationCondition
import io.github.mostafatarek00.alertflow.domain.model.BatteryChargingFilter
import io.github.mostafatarek00.alertflow.domain.model.BatterySnapshot
import io.github.mostafatarek00.alertflow.domain.model.BatteryTemperatureCondition
import io.github.mostafatarek00.alertflow.domain.model.BluetoothCondition
import io.github.mostafatarek00.alertflow.domain.model.BluetoothMatchMode
import io.github.mostafatarek00.alertflow.domain.model.BluetoothSnapshot
import io.github.mostafatarek00.alertflow.domain.model.ChargingStatus
import io.github.mostafatarek00.alertflow.domain.model.ComparisonOperator
import io.github.mostafatarek00.alertflow.domain.model.ConditionGroup
import io.github.mostafatarek00.alertflow.domain.model.DeliveryOptions
import io.github.mostafatarek00.alertflow.domain.model.DeviceSnapshot
import io.github.mostafatarek00.alertflow.domain.model.InCallAudioBehavior
import io.github.mostafatarek00.alertflow.domain.model.NotificationMatchField
import io.github.mostafatarek00.alertflow.domain.model.PostedNotificationSnapshot
import io.github.mostafatarek00.alertflow.domain.model.PowerSource
import io.github.mostafatarek00.alertflow.domain.model.QuietHoursBehavior
import io.github.mostafatarek00.alertflow.domain.model.QuietHoursConfig
import io.github.mostafatarek00.alertflow.domain.model.Rule
import io.github.mostafatarek00.alertflow.domain.model.RuleRuntimeState
import io.github.mostafatarek00.alertflow.domain.model.SoundConfig
import io.github.mostafatarek00.alertflow.domain.model.TimeWindowCondition
import io.github.mostafatarek00.alertflow.domain.plugin.TriggerPluginRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ExtendedPluginsAndGuardsTest {

    private val utc = TimeZone.getTimeZone("UTC")
    private val evaluator = ConditionEvaluator()

    private fun utcMillis(year: Int, monthZeroBased: Int, day: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance(utc).apply {
            set(year, monthZeroBased, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    @Test
    fun batteryTemperatureHysteresisFiresOnceAndRearmsAfterCooling() {
        val machine = RuleStateMachine()
        val rule = Rule(
            id = "temp-hot",
            name = "Battery Hot",
            conditionGroup = ConditionGroup(
                children = listOf(
                    BatteryTemperatureCondition(
                        operator = ComparisonOperator.GTE,
                        thresholdCelsius = 42,
                        chargingFilter = BatteryChargingFilter.CHARGING,
                        hysteresisCelsius = 2,
                    ),
                ),
            ),
            delivery = DeliveryOptions(debounceSec = 0, cooldownSec = 0, resetDebounceSec = 0),
        )

        var states = emptyMap<String, RuleRuntimeState>()
        var prev: DeviceSnapshot? = null

        fun step(tempTenths: Int, charging: Boolean, ts: Long): List<EngineCommand.TriggerRule> {
            val snap = DeviceSnapshot(
                timestampMs = ts,
                battery = BatterySnapshot(
                    levelPercent = 65,
                    chargingStatus = if (charging) ChargingStatus.CHARGING else ChargingStatus.DISCHARGING,
                    powerSource = if (charging) PowerSource.AC else PowerSource.NONE,
                    temperatureTenthsC = tempTenths,
                ),
            )
            val res = machine.evaluate(listOf(rule), states, prev, snap, ts, utc)
            states = res.runtimeStates
            prev = snap
            return res.commands.filterIsInstance<EngineCommand.TriggerRule>()
        }

        // Cool -> no alert
        assertTrue(step(380, true, 1_000L).isEmpty())
        // Reaches 42.0°C while charging -> fires once
        assertEquals(1, step(420, true, 2_000L).size)
        // Stays hot (43°C, 41°C inside hysteresis) -> no spam
        assertTrue(step(430, true, 3_000L).isEmpty())
        assertTrue(step(410, true, 4_000L).isEmpty())
        assertTrue(step(420, true, 5_000L).isEmpty())
        // Cools to 40.0°C (42 - 2 = 40) -> re-arms!
        assertTrue(step(400, true, 6_000L).isEmpty())
        // Heats back up to 42.0°C -> fires cleanly again
        assertEquals(1, step(420, true, 7_000L).size)
    }

    @Test
    fun vipAppNotificationMatchesAndPreventsSelfLoopAndWildcard() {
        val vipRule = ConditionGroup(
            children = listOf(
                AppNotificationCondition(
                    packageName = "com.whatsapp",
                    matchField = NotificationMatchField.TITLE,
                    includeKeywords = listOf("Family", "Urgent"),
                    excludeKeywords = listOf("Muted"),
                ),
            ),
        )

        val matchingSnap = DeviceSnapshot(
            timestampMs = 1_000L,
            activeNotifications = listOf(
                PostedNotificationSnapshot("k1", "com.whatsapp", "Family Group", "Call me", 1_000L),
            ),
        )
        assertTrue(evaluator.evaluate(vipRule, matchingSnap).matched)

        // Exclude keyword blocks trigger
        val excludedSnap = DeviceSnapshot(
            timestampMs = 1_000L,
            activeNotifications = listOf(
                PostedNotificationSnapshot("k2", "com.whatsapp", "Family Group", "Muted update", 1_000L),
            ),
        )
        assertFalse(evaluator.evaluate(vipRule, excludedSnap).matched)

        // Self-package notifications NEVER trigger (prevents infinite feedback loop!)
        val selfRule = ConditionGroup(
            children = listOf(
                AppNotificationCondition(
                    packageName = TriggerPluginRegistry.SELF_PACKAGE_ID,
                    includeKeywords = listOf("Signal"),
                ),
            ),
        )
        val selfSnap = DeviceSnapshot(
            timestampMs = 1_000L,
            activeNotifications = listOf(
                PostedNotificationSnapshot("k3", TriggerPluginRegistry.SELF_PACKAGE_ID, "Signal Lost", "Body", 1_000L),
            ),
        )
        assertFalse(evaluator.evaluate(selfRule, selfSnap).matched)

        // Empty package + empty keywords rejected (no wildcard spam!)
        val wildcard = ConditionGroup(
            children = listOf(AppNotificationCondition(packageName = "", includeKeywords = emptyList())),
        )
        assertFalse(evaluator.evaluate(wildcard, matchingSnap).matched)
    }

    @Test
    fun bluetoothConditionMatchesDevicesAndAdapterState() {
        val btConnected = ConditionGroup(
            children = listOf(BluetoothCondition(BluetoothMatchMode.CONNECTED, deviceNameFilter = "Watch")),
        )
        val btDisconnected = ConditionGroup(
            children = listOf(BluetoothCondition(BluetoothMatchMode.DISCONNECTED, deviceNameFilter = "Watch")),
        )
        val btOff = ConditionGroup(
            children = listOf(BluetoothCondition(BluetoothMatchMode.ADAPTER_OFF)),
        )

        val withWatch = DeviceSnapshot(
            timestampMs = 1_000L,
            bluetooth = BluetoothSnapshot(adapterEnabled = true, connectedDeviceNames = setOf("My Smart Watch")),
        )
        assertTrue(evaluator.evaluate(btConnected, withWatch).matched)
        assertFalse(evaluator.evaluate(btDisconnected, withWatch).matched)
        assertFalse(evaluator.evaluate(btOff, withWatch).matched)

        val offSnap = DeviceSnapshot(
            timestampMs = 1_000L,
            bluetooth = BluetoothSnapshot(adapterEnabled = false, connectedDeviceNames = emptySet()),
        )
        assertFalse(evaluator.evaluate(btConnected, offSnap).matched)
        assertTrue(evaluator.evaluate(btDisconnected, offSnap).matched)
        assertTrue(evaluator.evaluate(btOff, offSnap).matched)
    }

    @Test
    fun scheduleEvaluatorHandlesOvernightAndDayOfWeekWindows() {
        // 2026-12-21 is Monday (ISO day = 1); 2026-12-22 is Tuesday (ISO day = 2)
        val mon2330 = utcMillis(2026, Calendar.DECEMBER, 21, 23, 30)
        val tue0200 = utcMillis(2026, Calendar.DECEMBER, 22, 2, 0)
        val tue1200 = utcMillis(2026, Calendar.DECEMBER, 22, 12, 0)

        // Overnight window 23:00 -> 07:00 on Monday night (extends into Tuesday morning!)
        assertTrue(ScheduleEvaluator.isInsideWindow(mon2330, 23 * 60, 7 * 60, setOf(1), utc))
        assertTrue(ScheduleEvaluator.isInsideWindow(tue0200, 23 * 60, 7 * 60, setOf(1), utc))
        assertFalse(ScheduleEvaluator.isInsideWindow(tue1200, 23 * 60, 7 * 60, setOf(1), utc))

        // TimeWindowCondition inside ConditionEvaluator
        val daytimeRule = ConditionGroup(
            children = listOf(TimeWindowCondition(startMinutesOfDay = 9 * 60, endMinutesOfDay = 17 * 60)),
        )
        assertTrue(evaluator.evaluate(daytimeRule, DeviceSnapshot(timestampMs = tue1200), nowMs = tue1200, timeZone = utc).matched)
        assertFalse(evaluator.evaluate(daytimeRule, DeviceSnapshot(timestampMs = tue0200), nowMs = tue0200, timeZone = utc).matched)
    }

    @Test
    fun inCallGuardAndQuietHoursControlAudioAndSuppression() {
        val nightMs = utcMillis(2026, Calendar.DECEMBER, 22, 1, 30)
        val dayMs = utcMillis(2026, Calendar.DECEMBER, 22, 14, 0)

        // 1. Quiet Hours: SUPPRESS_ALL blocks alert at 01:30, allows at 14:00
        val suppressRule = Rule(
            id = "q-suppress",
            name = "Quiet Suppress",
            conditionGroup = ConditionGroup(children = listOf(AirplaneModeCondition(expectedOn = true))),
            delivery = DeliveryOptions(debounceSec = 0, airplaneModeDelaySec = 0, cooldownSec = 0),
            quietHours = QuietHoursConfig(
                enabled = true,
                startMinutesOfDay = 23 * 60,
                endMinutesOfDay = 7 * 60,
                behavior = QuietHoursBehavior.SUPPRESS_ALL,
            ),
        )
        val machine1 = RuleStateMachine()
        val nightSnap = DeviceSnapshot(timestampMs = nightMs, airplaneModeOn = true)
        assertTrue(
            machine1.evaluate(listOf(suppressRule), emptyMap(), null, nightSnap, nightMs, utc)
                .commands.filterIsInstance<EngineCommand.TriggerRule>().isEmpty(),
        )
        val daySnap = DeviceSnapshot(timestampMs = dayMs, airplaneModeOn = true)
        assertEquals(
            1,
            machine1.evaluate(listOf(suppressRule), emptyMap(), null, daySnap, dayMs, utc)
                .commands.filterIsInstance<EngineCommand.TriggerRule>().size,
        )

        // 2. Quiet Hours: SILENCE_AUDIO_ONLY fires notification with suppressAudio=true
        val quietAudioRule = suppressRule.copy(
            id = "q-audio",
            quietHours = suppressRule.quietHours.copy(behavior = QuietHoursBehavior.SILENCE_AUDIO_ONLY),
        )
        val quietTrig = RuleStateMachine()
            .evaluate(listOf(quietAudioRule), emptyMap(), null, nightSnap, nightMs, utc)
            .commands.filterIsInstance<EngineCommand.TriggerRule>().single()
        assertTrue(quietTrig.suppressAudio)

        // 3. In-Call Guard: VIBRATE_ONLY during active phone call sets suppressAudio=true & vibrateOnly=true
        val inCallRule = Rule(
            id = "incall-vib",
            name = "InCall Test",
            conditionGroup = ConditionGroup(children = listOf(AirplaneModeCondition(expectedOn = true))),
            sound = SoundConfig(inCallBehavior = InCallAudioBehavior.VIBRATE_ONLY),
            delivery = DeliveryOptions(debounceSec = 0, airplaneModeDelaySec = 0),
        )
        val callSnap = DeviceSnapshot(timestampMs = dayMs, airplaneModeOn = true, isPhoneCallActive = true)
        val callTrig = RuleStateMachine()
            .evaluate(listOf(inCallRule), emptyMap(), null, callSnap, dayMs, utc)
            .commands.filterIsInstance<EngineCommand.TriggerRule>().single()
        assertTrue(callTrig.suppressAudio)
        assertTrue(callTrig.vibrateOnly)
    }

    @Test
    fun codecRoundTripsNewAudioQuietAndPluginFields() {
        val rule = Rule(
            id = "full-ext",
            name = "Full Extended Rule",
            conditionGroup = ConditionGroup(
                children = listOf(
                    BatteryTemperatureCondition(thresholdCelsius = 44, hysteresisCelsius = 3),
                    AppNotificationCondition(packageName = "com.whatsapp", includeKeywords = listOf("VIP")),
                    BluetoothCondition(BluetoothMatchMode.DISCONNECTED, deviceNameFilter = "Buds"),
                    TimeWindowCondition(startMinutesOfDay = 8 * 60, endMinutesOfDay = 20 * 60, daysOfWeek = setOf(1, 2, 3)),
                ),
            ),
            sound = SoundConfig(
                inCallBehavior = InCallAudioBehavior.VIBRATE_ONLY,
                maxRingDurationSec = 180,
                crescendoSec = 10,
                forceSpeakerOutput = true,
            ),
            quietHours = QuietHoursConfig(
                enabled = true,
                startMinutesOfDay = 22 * 60,
                endMinutesOfDay = 6 * 60,
                behavior = QuietHoursBehavior.SILENCE_AUDIO_ONLY,
            ),
        )

        val encoded = RuleBundleCodec.exportBundle(listOf(rule), exportedAtEpochMs = 1L)
        val decoded = RuleBundleCodec.importBundle(encoded).single()
        assertEquals(rule, decoded)
    }
}
