package io.github.mostafatarek00.alertflow.domain

import io.github.mostafatarek00.alertflow.domain.codec.RuleBundleCodec
import io.github.mostafatarek00.alertflow.domain.engine.SimMatcher
import io.github.mostafatarek00.alertflow.domain.engine.TemplateFormatter
import io.github.mostafatarek00.alertflow.domain.model.AirplaneModeCondition
import io.github.mostafatarek00.alertflow.domain.model.BatteryChargingFilter
import io.github.mostafatarek00.alertflow.domain.model.BatteryLevelCondition
import io.github.mostafatarek00.alertflow.domain.model.BatterySnapshot
import io.github.mostafatarek00.alertflow.domain.model.ChargingStatus
import io.github.mostafatarek00.alertflow.domain.model.ComparisonOperator
import io.github.mostafatarek00.alertflow.domain.model.ConditionGroup
import io.github.mostafatarek00.alertflow.domain.model.DeviceSnapshot
import io.github.mostafatarek00.alertflow.domain.model.Rule
import io.github.mostafatarek00.alertflow.domain.model.RuleRole
import io.github.mostafatarek00.alertflow.domain.model.SimSelector
import io.github.mostafatarek00.alertflow.domain.model.SimTargetType
import io.github.mostafatarek00.alertflow.domain.model.SoundConfig
import io.github.mostafatarek00.alertflow.domain.model.SoundSourceType
import io.github.mostafatarek00.alertflow.domain.plugin.BuiltinTemplates
import io.github.mostafatarek00.alertflow.domain.plugin.RuleDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleDraftTest {

    private var idCounter = 0
    private val newId: () -> String = { "new-${++idCounter}" }

    @Test
    fun templateDraftGetsFreshIdsAndKeepsItsLinks() {
        val draft = RuleDraft.fromTemplate(BuiltinTemplates.sim1SignalPairTemplate(), newId)
        assertEquals(RuleRole.ALERT, draft.rule.role)
        val restore = draft.companions.single()
        assertEquals(listOf(draft.rule.id), restore.linkedCancelRuleIds)
        assertTrue(draft.rulesToSave().all { it.id.startsWith("new-") })
        assertTrue(draft.isNew)
    }

    @Test
    fun companionRuleFollowsTheSimChosenInTheEditor() {
        val draft = RuleDraft.fromTemplate(BuiltinTemplates.sim1SignalPairTemplate(), newId)
        val sim2 = SimSelector(SimTargetType.SIM_2)
        val edited = draft.copy(
            rule = draft.rule.copy(conditionGroup = SimMatcher.withSim(draft.rule.conditionGroup, sim2)),
        )
        val saved = edited.rulesToSave()
        assertEquals(2, saved.size)
        assertTrue(saved.all { SimMatcher.firstSimSelector(it.conditionGroup) == sim2 })
        assertTrue("Other conditions stay", saved.all { r -> r.conditionGroup.children.any { it is AirplaneModeCondition } })

        assertEquals(listOf(edited.rule), edited.copy(includeCompanions = false).rulesToSave())
    }

    @Test
    fun customBatteryThresholdSurvivesSaving() {
        val draft = RuleDraft.fromTemplate(BuiltinTemplates.batteryCharged80Template(), newId)
        val condition = draft.rule.conditionGroup.children.single() as BatteryLevelCondition
        val edited = draft.rule.copy(
            conditionGroup = ConditionGroup(children = listOf(condition.copy(thresholdPercent = 75))),
        )
        val stored = RuleBundleCodec.importBundle(RuleBundleCodec.encodeRulesList(listOf(edited))).single()
        assertEquals(75, (stored.conditionGroup.children.single() as BatteryLevelCondition).thresholdPercent)
        assertFalse("The name must not promise the old threshold", stored.name.contains("80"))
    }

    @Test
    fun suggestedTextDescribesTheConditionInsteadOfASignalLoss() {
        val group = ConditionGroup(children = listOf(BatteryLevelCondition(thresholdPercent = 19)))
        val rule = RuleDraft.blank(newId).rule.let {
            it.copy(
                name = "Charge me",
                conditionGroup = group,
                notification = it.notification.copy(bodyTemplate = RuleDraft.suggestedBody(group)),
            )
        }
        val text = TemplateFormatter.format(
            rule,
            DeviceSnapshot(
                timestampMs = 1L,
                battery = BatterySnapshot(levelPercent = 19, chargingStatus = ChargingStatus.DISCHARGING),
            ),
        )
        assertEquals("Charge me", text.title)
        assertTrue(text.body, text.body.startsWith("19%"))
    }

    @Test
    fun suggestedTextFollowsTheConditionsUntilTheUserWritesTheirOwn() {
        val battery = ConditionGroup(children = listOf(BatteryLevelCondition()))
        val airplane = ConditionGroup(children = listOf(AirplaneModeCondition()))

        val suggested = RuleDraft.blank(newId).withConditions(battery)
        assertEquals("{battery} ({charging})", suggested.rule.notification.bodyTemplate)
        assertEquals("Airplane: {airplane}", suggested.withConditions(airplane).rule.notification.bodyTemplate)

        val ownText = suggested.rule.notification.copy(bodyTemplate = "Plug me in")
        val written = suggested.copy(rule = suggested.rule.copy(notification = ownText)).withConditions(airplane)
        assertEquals("Plug me in", written.rule.notification.bodyTemplate)
        assertEquals(airplane, written.rule.conditionGroup)
    }

    @Test
    fun switchingBatteryDirectionMovesUsualValuesButKeepsChosenOnes() {
        val usual = BatteryLevelCondition(
            operator = ComparisonOperator.LTE,
            thresholdPercent = 20,
            chargingFilter = BatteryChargingFilter.DISCHARGING,
        )
        val rises = usual.withOperator(ComparisonOperator.GTE)
        assertEquals(80, rises.thresholdPercent)
        assertEquals(BatteryChargingFilter.CHARGING, rises.chargingFilter)
        assertEquals(usual, rises.withOperator(ComparisonOperator.LTE))

        assertEquals(55, usual.copy(thresholdPercent = 55).withOperator(ComparisonOperator.GTE).thresholdPercent)
        assertEquals(20, usual.withOperator(ComparisonOperator.EQ).thresholdPercent)
    }

    @Test
    fun draftSurvivesBeingStoredAsJson() {
        val draft = RuleDraft.fromTemplate(BuiltinTemplates.sim1SignalPairTemplate(), newId)
        val raw = RuleBundleCodec.json.encodeToString(RuleDraft.serializer(), draft)
        assertEquals(draft, RuleBundleCodec.json.decodeFromString(RuleDraft.serializer(), raw))
    }

    @Test
    fun chosenPhoneToneIsStoredAndUnsafeOnesAreDropped() {
        val rule = Rule(
            id = "tone",
            name = "Tone",
            sound = SoundConfig(
                sourceType = SoundSourceType.DEFAULT_ALARM,
                systemToneUri = "content://media/internal/audio/media/42",
                systemToneTitle = "Sunrise",
            ),
        )
        val stored = RuleBundleCodec.importBundle(RuleBundleCodec.exportBundle(listOf(rule), 1L)).single()
        assertEquals(rule, stored)

        val unsafe = rule.copy(sound = rule.sound.copy(systemToneUri = "file:///sdcard/tone.mp3"))
        assertNull(RuleBundleCodec.sanitizeRule(unsafe).sound.systemToneUri)
    }

    @Test
    fun rulesSavedByOlderVersionsStillLoad() {
        val old = """[{"id":"r1","name":"Old","sound":{"sourceType":"CUSTOM_URI","customUri":"content://a/b"}}]"""
        val rule = RuleBundleCodec.importBundle(old).single()
        assertEquals("content://a/b", rule.sound.customUri)
        assertNull(rule.sound.systemToneUri)
    }

    @Test
    fun everyTemplateOpensAsAValidDraft() {
        for (template in BuiltinTemplates.allTemplates()) {
            val rules = RuleDraft.fromTemplate(template, newId).rulesToSave()
            assertEquals(template.templateId, rules, rules.map { RuleBundleCodec.sanitizeRule(it) })
        }
    }
}
