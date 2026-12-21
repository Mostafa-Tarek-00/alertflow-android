package io.github.mostafatarek00.alertflow.domain.codec

import io.github.mostafatarek00.alertflow.domain.model.BatteryLevelCondition
import io.github.mostafatarek00.alertflow.domain.model.CellularStateCondition
import io.github.mostafatarek00.alertflow.domain.model.ConditionGroup
import io.github.mostafatarek00.alertflow.domain.model.ConditionNode
import io.github.mostafatarek00.alertflow.domain.model.Rule
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.util.UUID

@Serializable
data class RuleBundle(
    val version: Int = CURRENT_VERSION,
    val exportedAtEpochMs: Long = 0L,
    val rules: List<Rule> = emptyList(),
) {
    companion object {
        const val CURRENT_VERSION = 1
    }
}

object RuleBundleCodec {

    val json: Json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
        classDiscriminator = "type"
    }

    fun exportBundle(rules: List<Rule>, exportedAtEpochMs: Long = System.currentTimeMillis()): String {
        val sanitized = rules.map { sanitizeRule(it) }
        return json.encodeToString(
            RuleBundle(
                version = RuleBundle.CURRENT_VERSION,
                exportedAtEpochMs = exportedAtEpochMs,
                rules = sanitized,
            ),
        )
    }

    fun importBundle(rawJson: String): List<Rule> {
        val trimmed = rawJson.trim()
        require(trimmed.isNotEmpty()) { "Import JSON is empty" }

        val element = runCatching { json.parseToJsonElement(trimmed) }
            .getOrElse { throw IllegalArgumentException("Invalid JSON format: ${it.message}", it) }

        val rawRules = when (element) {
            is JsonObject -> {
                val bundle = runCatching { json.decodeFromJsonElement(RuleBundle.serializer(), element) }
                    .getOrElse { throw IllegalArgumentException("Invalid AlertFlow rule bundle: ${it.message}", it) }
                bundle.rules
            }
            is JsonArray -> {
                runCatching { json.decodeFromString<List<Rule>>(trimmed) }
                    .getOrElse { throw IllegalArgumentException("Invalid rules list: ${it.message}", it) }
            }
            else -> throw IllegalArgumentException("Expected a JSON object or rules array")
        }

        val seenIds = mutableSetOf<String>()
        return rawRules.map { rule ->
            val sanitized = sanitizeRule(rule)
            val uniqueId = if (seenIds.add(sanitized.id)) {
                sanitized.id
            } else {
                "rule-${UUID.randomUUID().toString().take(8)}"
            }
            sanitized.copy(id = uniqueId)
        }
    }

    fun encodeRulesList(rules: List<Rule>): String =
        json.encodeToString(rules.map { sanitizeRule(it) })

    fun decodeRulesList(rawJson: String): List<Rule> {
        if (rawJson.isBlank()) return emptyList()
        return runCatching { importBundle(rawJson) }.getOrDefault(emptyList())
    }

    fun sanitizeRule(rule: Rule): Rule {
        val cleanId = rule.id.trim().ifEmpty { "rule-${UUID.randomUUID().toString().take(8)}" }
        val cleanName = rule.name.trim().ifEmpty { "Alert Rule" }
        return rule.copy(
            id = cleanId,
            name = cleanName,
            conditionGroup = sanitizeNode(rule.conditionGroup) as ConditionGroup,
            sound = rule.sound.copy(
                repeatCount = rule.sound.repeatCount.coerceIn(1, 20),
                pauseBetweenPlaysSec = rule.sound.pauseBetweenPlaysSec.coerceIn(0, 30),
                overrideVolumePercent = rule.sound.overrideVolumePercent?.coerceIn(5, 100),
            ),
            notification = rule.notification.copy(
                titleTemplate = rule.notification.titleTemplate.trim(),
                bodyTemplate = rule.notification.bodyTemplate.trim(),
                autoDismissSec = rule.notification.autoDismissSec.coerceIn(0, 300),
            ),
            delivery = rule.delivery.copy(
                debounceSec = rule.delivery.debounceSec.coerceIn(0, 60),
                airplaneModeDelaySec = rule.delivery.airplaneModeDelaySec.coerceIn(0, 60),
                cooldownSec = rule.delivery.cooldownSec.coerceIn(0, 3600),
                resetDebounceSec = rule.delivery.resetDebounceSec.coerceIn(0, 60),
            ),
            linkedCancelRuleIds = rule.linkedCancelRuleIds
                .map { it.trim() }
                .filter { it.isNotEmpty() && it != cleanId }
                .distinct(),
        )
    }

    private fun sanitizeNode(node: ConditionNode): ConditionNode = when (node) {
        is ConditionGroup -> node.copy(children = node.children.map { sanitizeNode(it) })
        is BatteryLevelCondition -> node.copy(
            thresholdPercent = node.thresholdPercent.coerceIn(1, 100),
            hysteresisPercent = node.hysteresisPercent.coerceIn(0, 20),
        )
        is CellularStateCondition -> node.copy(
            minSignalBars = node.minSignalBars.coerceIn(1, 4),
        )
        else -> node
    }
}
