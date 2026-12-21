package io.github.mostafatarek00.alertflow.domain

import io.github.mostafatarek00.alertflow.domain.codec.RuleBundleCodec
import io.github.mostafatarek00.alertflow.domain.engine.TemplateFormatter
import io.github.mostafatarek00.alertflow.domain.model.BatterySnapshot
import io.github.mostafatarek00.alertflow.domain.model.CapabilityReading
import io.github.mostafatarek00.alertflow.domain.model.CapabilityState
import io.github.mostafatarek00.alertflow.domain.model.CellularServiceState
import io.github.mostafatarek00.alertflow.domain.model.ChargingStatus
import io.github.mostafatarek00.alertflow.domain.model.DeviceSnapshot
import io.github.mostafatarek00.alertflow.domain.model.NotificationConfig
import io.github.mostafatarek00.alertflow.domain.model.Rule
import io.github.mostafatarek00.alertflow.domain.model.SimSnapshot
import io.github.mostafatarek00.alertflow.domain.model.SoundConfig
import io.github.mostafatarek00.alertflow.domain.model.WifiSnapshot
import io.github.mostafatarek00.alertflow.domain.plugin.BuiltinTemplates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleBundleCodecAndFormatterTest {

    @Test
    fun exportAndImportAllBuiltinTemplatesRoundTrip() {
        val original = BuiltinTemplates.allTemplates().flatMap { it.rules }
        val exportedJson = RuleBundleCodec.exportBundle(original, exportedAtEpochMs = 123_456L)
        val imported = RuleBundleCodec.importBundle(exportedJson)

        assertEquals(original.size, imported.size)
        assertEquals(original.map { it.name }, imported.map { it.name })
        assertEquals(original.map { it.conditionGroup }, imported.map { it.conditionGroup })
    }

    @Test
    fun importSanitizesOutOfBoundsValuesAndDuplicateIds() {
        val raw = Rule(
            id = "dup-id",
            name = "   ",
            sound = SoundConfig(repeatCount = 999, pauseBetweenPlaysSec = -5, overrideVolumePercent = 200),
            notification = NotificationConfig(autoDismissSec = 9999),
            linkedCancelRuleIds = listOf("dup-id", "other-rule"),
        )
        val json = RuleBundleCodec.encodeRulesList(listOf(raw, raw))
        val imported = RuleBundleCodec.importBundle(json)

        assertEquals(2, imported.size)
        assertTrue(imported[0].id != imported[1].id)
        assertEquals("Alert Rule", imported[0].name)
        assertEquals(20, imported[0].sound.repeatCount)
        assertEquals(0, imported[0].sound.pauseBetweenPlaysSec)
        assertEquals(100, imported[0].sound.overrideVolumePercent)
        assertEquals(300, imported[0].notification.autoDismissSec)
        assertEquals(listOf("other-rule"), imported[0].linkedCancelRuleIds)
    }

    @Test(expected = IllegalArgumentException::class)
    fun importRejectsCorruptJson() {
        RuleBundleCodec.importBundle("{ not valid json")
    }

    @Test
    fun templateFormatterSanitizesTitleForGsConnectParsing() {
        val snapshot = DeviceSnapshot(
            sims = listOf(
                SimSnapshot(
                    subscriptionId = 1,
                    slotIndex = 0,
                    displayName = "Carrier A",
                    serviceState = CellularServiceState.OUT_OF_SERVICE,
                    signalLevel = 0,
                    volte = CapabilityReading(state = CapabilityState.INACTIVE),
                    vowifi = CapabilityReading(state = CapabilityState.INACTIVE),
                ),
            ),
            wifi = WifiSnapshot(enabled = true, connected = true, validated = true, ssid = "MyWiFi"),
            airplaneModeOn = false,
            battery = BatterySnapshot(levelPercent = 42, chargingStatus = ChargingStatus.DISCHARGING),
        )

        val rule = Rule(
            id = "r1",
            name = "Test",
            notification = NotificationConfig(
                titleTemplate = "{sim}: Signal Lost",
                bodyTemplate = "Cell: {service}, VoWiFi: {vowifi}, Bat: {battery}",
            ),
        )

        val formatted = TemplateFormatter.format(rule, snapshot)
        assertFalse("Title must not contain ': ' so GSConnect splits cleanly", formatted.title.contains(": "))
        assertTrue(formatted.title.contains("SIM 1 (Carrier A)"))
        assertTrue(formatted.body.contains("Out of Service"))
        assertTrue(formatted.body.contains("42%"))
    }
}
