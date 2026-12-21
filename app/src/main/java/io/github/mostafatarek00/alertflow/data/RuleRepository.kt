package io.github.mostafatarek00.alertflow.data

import android.content.Context
import io.github.mostafatarek00.alertflow.domain.codec.RuleBundleCodec
import io.github.mostafatarek00.alertflow.domain.model.Rule
import io.github.mostafatarek00.alertflow.domain.plugin.RuleTemplate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class RuleRepository(private val context: Context) {

    private val mutex = Mutex()
    private val file: File by lazy { File(context.filesDir, "rules_v1.json") }
    private val _rules = MutableStateFlow<List<Rule>>(emptyList())
    val rules: StateFlow<List<Rule>> = _rules.asStateFlow()

    suspend fun load() {
        mutex.withLock {
            val loaded = withContext(Dispatchers.IO) {
                if (!file.exists()) {
                    emptyList()
                } else {
                    RuleBundleCodec.decodeRulesList(file.readText(Charsets.UTF_8))
                }
            }
            _rules.value = loaded
        }
    }

    suspend fun upsert(rule: Rule) {
        val clean = RuleBundleCodec.sanitizeRule(rule)
        update { current ->
            val index = current.indexOfFirst { it.id == clean.id }
            if (index >= 0) {
                current.toMutableList().apply { this[index] = clean }
            } else {
                current + clean
            }
        }
    }

    suspend fun delete(ruleId: String) {
        update { current ->
            current
                .filterNot { it.id == ruleId }
                .map { rule ->
                    if (ruleId in rule.linkedCancelRuleIds) {
                        rule.copy(linkedCancelRuleIds = rule.linkedCancelRuleIds - ruleId)
                    } else {
                        rule
                    }
                }
        }
    }

    suspend fun setEnabled(ruleId: String, enabled: Boolean) {
        update { current ->
            current.map { if (it.id == ruleId) it.copy(enabled = enabled) else it }
        }
    }

    suspend fun addTemplate(template: RuleTemplate): List<Rule> {
        val idMap = template.rules.associate { it.id to "rule-${UUID.randomUUID().toString().take(8)}" }
        val instantiated = template.rules.map { rule ->
            val newId = idMap.getValue(rule.id)
            val remappedLinks = rule.linkedCancelRuleIds.map { oldId -> idMap[oldId] ?: oldId }
            RuleBundleCodec.sanitizeRule(
                rule.copy(
                    id = newId,
                    linkedCancelRuleIds = remappedLinks,
                ),
            )
        }
        update { current -> current + instantiated }
        return instantiated
    }

    suspend fun importRules(rawJson: String, replaceExisting: Boolean): Int {
        val imported = RuleBundleCodec.importBundle(rawJson)
        update { current ->
            if (replaceExisting) {
                imported
            } else {
                val existingIds = current.map { it.id }.toMutableSet()
                val remapped = imported.map { rule ->
                    val uniqueId = if (existingIds.add(rule.id)) {
                        rule.id
                    } else {
                        "rule-${UUID.randomUUID().toString().take(8)}".also { existingIds.add(it) }
                    }
                    rule.copy(id = uniqueId)
                }
                current + remapped
            }
        }
        return imported.size
    }

    fun exportJson(): String = RuleBundleCodec.exportBundle(_rules.value)

    private suspend fun update(transform: (List<Rule>) -> List<Rule>) {
        mutex.withLock {
            val next = transform(_rules.value)
            withContext(Dispatchers.IO) {
                val tmp = File(file.parentFile, "${file.name}.tmp")
                tmp.writeText(RuleBundleCodec.exportBundle(next), Charsets.UTF_8)
                if (!tmp.renameTo(file)) {
                    file.writeText(RuleBundleCodec.exportBundle(next), Charsets.UTF_8)
                    tmp.delete()
                }
            }
            _rules.value = next
        }
    }
}
