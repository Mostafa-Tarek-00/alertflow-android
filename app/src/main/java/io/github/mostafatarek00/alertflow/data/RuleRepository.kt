package io.github.mostafatarek00.alertflow.data

import android.content.Context
import io.github.mostafatarek00.alertflow.domain.codec.RuleBundleCodec
import io.github.mostafatarek00.alertflow.domain.model.Rule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

class RuleRepository(context: Context) {

    private val mutex = Mutex()
    private val store by lazy { RuleFileStore(context.filesDir) }
    private val _rules = MutableStateFlow<List<Rule>>(emptyList())
    val rules: StateFlow<List<Rule>> = _rules.asStateFlow()

    private val _fileProblem = MutableStateFlow<RuleFileProblem?>(null)
    val fileProblem: StateFlow<RuleFileProblem?> = _fileProblem.asStateFlow()

    private var loaded = false

    suspend fun ensureLoaded() {
        // Checked under the lock: a second load would find the repaired file and drop the notice.
        mutex.withLock { if (!loaded) loadLocked() }
    }

    fun onFileProblemShown() {
        _fileProblem.value = null
    }

    private suspend fun loadLocked() {
        val result = store.load()
        _rules.value = result.rules
        _fileProblem.value = result.problem
        loaded = true
    }

    /** Adds new rules and replaces existing ones in a single write. */
    suspend fun upsert(rules: List<Rule>) {
        val changed = rules.map { RuleBundleCodec.sanitizeRule(it) }.associateBy { it.id }
        update { current ->
            val knownIds = current.map { it.id }.toSet()
            current.map { changed[it.id] ?: it } + changed.values.filter { it.id !in knownIds }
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
                        newRuleId().also { existingIds.add(it) }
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
            if (!loaded) loadLocked()
            val next = transform(_rules.value)
            store.save(next)
            _rules.value = next
        }
    }

    companion object {
        fun newRuleId(): String = "rule-${UUID.randomUUID().toString().take(8)}"
    }
}
