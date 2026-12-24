package io.github.mostafatarek00.alertflow.domain.codec

import io.github.mostafatarek00.alertflow.domain.model.AppNotificationCondition
import io.github.mostafatarek00.alertflow.domain.model.BatteryLevelCondition
import io.github.mostafatarek00.alertflow.domain.model.BatteryTemperatureCondition
import io.github.mostafatarek00.alertflow.domain.model.BluetoothCondition
import io.github.mostafatarek00.alertflow.domain.model.CellularStateCondition
import io.github.mostafatarek00.alertflow.domain.model.ConditionGroup
import io.github.mostafatarek00.alertflow.domain.model.ConditionNode
import io.github.mostafatarek00.alertflow.domain.model.Rule
import io.github.mostafatarek00.alertflow.domain.model.SoundSourceType
import io.github.mostafatarek00.alertflow.domain.model.TimeWindowCondition
import io.github.mostafatarek00.alertflow.domain.model.WifiStateCondition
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

    private const val MAX_JSON_CHARS = 2_000_000
    private const val MAX_RULES_PER_BUNDLE = 200
    private const val MAX_GROUP_DEPTH = 4
    private const val MAX_NAME_LEN = 120
    private const val MAX_TITLE_LEN = 250
    private const val MAX_BODY_LEN = 500
    private const val MAX_SSID_LEN = 64
    private const val MAX_URI_LEN = 1024

    val json: Json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
        classDiscriminator = "type"
    }

    fun exportBundle(rules: List<Rule>, exportedAtEpochMs: Long = System.currentTimeMillis()): String {
        val sanitized = rules.take(MAX_RULES_PER_BUNDLE).map { sanitizeRule(it) }
        return json.encodeToString(
            RuleBundle(
                version = RuleBundle.CURRENT_VERSION,
                exportedAtEpochMs = exportedAtEpochMs,
                rules = sanitized,
            ),
        )
    }

    fun importBundle(rawJson: String): List<Rule> {
        require(rawJson.length <= MAX_JSON_CHARS) { "Import JSON exceeds maximum allowed size" }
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

        require(rawRules.size <= MAX_RULES_PER_BUNDLE) {
            "Bundle contains too many rules (max $MAX_RULES_PER_BUNDLE)"
        }

        val seenIds = mutableSetOf<String>()
        return rawRules.map { rule ->
            val sanitized = sanitizeRule(rule)
            val uniqueId = if (seenIds.add(sanitized.id)) {
                sanitized.id
            } else {
                "rule-${UUID.randomUUID().toString().take(8)}".also { seenIds.add(it) }
            }
            sanitized.copy(id = uniqueId)
        }
    }

    fun encodeRulesList(rules: List<Rule>): String =
        json.encodeToString(rules.take(MAX_RULES_PER_BUNDLE).map { sanitizeRule(it) })

    /** Null when the text is damaged, which is not the same as a saved list without rules. */
    fun decodeRulesOrNull(rawJson: String): List<Rule>? = runCatching { importBundle(rawJson) }.getOrNull()

    fun sanitizeRule(rule: Rule): Rule {
        val cleanId = rule.id.trim().take(64).ifEmpty { "rule-${UUID.randomUUID().toString().take(8)}" }
        val cleanName = rule.name.trim().take(MAX_NAME_LEN).ifEmpty { "Alert Rule" }

        val safeCustomUri = sanitizeAudioUri(rule.sound.customUri)
        val safeSourceType = if (rule.sound.sourceType == SoundSourceType.CUSTOM_URI && safeCustomUri == null) {
            SoundSourceType.DEFAULT_NOTIFICATION
        } else {
            rule.sound.sourceType
        }

        return rule.copy(
            id = cleanId,
            name = cleanName,
            conditionGroup = sanitizeNode(rule.conditionGroup, depth = 0) as ConditionGroup,
            sound = rule.sound.copy(
                sourceType = safeSourceType,
                customUri = safeCustomUri,
                customDisplayName = rule.sound.customDisplayName?.trim()?.take(MAX_NAME_LEN),
                systemToneUri = sanitizeAudioUri(rule.sound.systemToneUri),
                systemToneTitle = rule.sound.systemToneTitle?.trim()?.take(MAX_NAME_LEN),
                repeatCount = rule.sound.repeatCount.coerceIn(1, 20),
                pauseBetweenPlaysSec = rule.sound.pauseBetweenPlaysSec.coerceIn(0, 30),
                overrideVolumePercent = rule.sound.overrideVolumePercent?.coerceIn(5, 100),
                maxRingDurationSec = rule.sound.maxRingDurationSec.coerceIn(0, 3600),
                crescendoSec = rule.sound.crescendoSec.coerceIn(0, 30),
            ),
            quietHours = rule.quietHours.copy(
                startMinutesOfDay = rule.quietHours.startMinutesOfDay.coerceIn(0, 1439),
                endMinutesOfDay = rule.quietHours.endMinutesOfDay.coerceIn(0, 1439),
                daysOfWeek = rule.quietHours.daysOfWeek.filter { it in 1..7 }.toSet(),
            ),
            notification = rule.notification.copy(
                titleTemplate = rule.notification.titleTemplate.trim().take(MAX_TITLE_LEN),
                bodyTemplate = rule.notification.bodyTemplate.trim().take(MAX_BODY_LEN),
                autoDismissSec = rule.notification.autoDismissSec.coerceIn(0, 300),
            ),
            delivery = rule.delivery.copy(
                debounceSec = rule.delivery.debounceSec.coerceIn(0, 60),
                airplaneModeDelaySec = rule.delivery.airplaneModeDelaySec.coerceIn(0, 60),
                cooldownSec = rule.delivery.cooldownSec.coerceIn(0, 3600),
                resetDebounceSec = rule.delivery.resetDebounceSec.coerceIn(0, 60),
            ),
            linkedCancelRuleIds = rule.linkedCancelRuleIds
                .map { it.trim().take(64) }
                .filter { it.isNotEmpty() && it != cleanId }
                .distinct()
                .take(30),
        )
    }

    /**
     * Allow only safe local Android content/resource URIs for custom audio files.
     * Blocks `file://`, `http://`, `https://`, or malformed schemes from imported JSON.
     */
    fun sanitizeAudioUri(raw: String?): String? {
        val trimmed = raw?.trim()?.take(MAX_URI_LEN) ?: return null
        if (trimmed.isEmpty()) return null
        val lower = trimmed.lowercase()
        val allowed = lower.startsWith("content://") || lower.startsWith("android.resource://")
        return if (allowed) trimmed else null
    }

    private fun sanitizeNode(node: ConditionNode, depth: Int): ConditionNode = when (node) {
        is ConditionGroup -> {
            val sanitizedChildren = if (depth >= MAX_GROUP_DEPTH) {
                // Flatten/drop overly deep sub-groups to prevent stack overflow DoS
                node.children.filterNot { it is ConditionGroup }.take(20).map { sanitizeNode(it, depth + 1) }
            } else {
                node.children.take(20).map { sanitizeNode(it, depth + 1) }
            }
            node.copy(children = sanitizedChildren)
        }
        is BatteryLevelCondition -> node.copy(
            thresholdPercent = node.thresholdPercent.coerceIn(1, 100),
            hysteresisPercent = node.hysteresisPercent.coerceIn(0, 20),
        )
        is BatteryTemperatureCondition -> node.copy(
            thresholdCelsius = node.thresholdCelsius.coerceIn(0, 75),
            hysteresisCelsius = node.hysteresisCelsius.coerceIn(0, 15),
        )
        is CellularStateCondition -> node.copy(
            minSignalBars = node.minSignalBars.coerceIn(1, 4),
        )
        is WifiStateCondition -> node.copy(
            ssidFilter = node.ssidFilter.trim().take(MAX_SSID_LEN),
        )
        is AppNotificationCondition -> node.copy(
            packageName = node.packageName.trim().take(128),
            includeKeywords = node.includeKeywords.map { it.trim().take(80) }.filter { it.isNotEmpty() }.distinct().take(30),
            excludeKeywords = node.excludeKeywords.map { it.trim().take(80) }.filter { it.isNotEmpty() }.distinct().take(30),
        )
        is BluetoothCondition -> node.copy(
            deviceNameFilter = node.deviceNameFilter.trim().take(80),
        )
        is TimeWindowCondition -> node.copy(
            startMinutesOfDay = node.startMinutesOfDay.coerceIn(0, 1439),
            endMinutesOfDay = node.endMinutesOfDay.coerceIn(0, 1439),
            daysOfWeek = node.daysOfWeek.filter { it in 1..7 }.toSet(),
        )
        else -> node
    }
}
