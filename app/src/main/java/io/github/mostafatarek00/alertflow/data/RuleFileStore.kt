package io.github.mostafatarek00.alertflow.data

import io.github.mostafatarek00.alertflow.domain.codec.RuleBundleCodec
import io.github.mostafatarek00.alertflow.domain.model.Rule
import io.github.mostafatarek00.alertflow.utils.AtomicFileStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

enum class RuleFileProblem {
    /** The main file was damaged and the backup copy replaced it. */
    RESTORED_FROM_BACKUP,

    /** Neither copy could be read. */
    UNREADABLE,
}

/** Saves the alerts twice, so that one damaged file does not lose them. */
class RuleFileStore(directory: File) {

    private val mainFile = File(directory, "rules_v1.json")
    private val backupFile = File(directory, "rules_v1.backup.json")
    private val damagedFile = File(directory, "rules_v1.damaged.json")

    data class Loaded(val rules: List<Rule>, val problem: RuleFileProblem? = null)

    suspend fun load(): Loaded {
        val mainText = AtomicFileStore.readTextOrNull(mainFile)
        val backupText = AtomicFileStore.readTextOrNull(backupFile)

        val mainRules = mainText?.let { RuleBundleCodec.decodeRulesOrNull(it) }
        if (mainRules != null) {
            if (backupText != mainText) writeIfPossible(backupFile, mainText)
            return Loaded(mainRules)
        }
        if (!mainFile.exists() && !backupFile.exists()) return Loaded(emptyList())

        // The next save replaces the main file, so what is left of it is set aside first.
        keepDamagedFile()
        val backupRules = backupText?.let { RuleBundleCodec.decodeRulesOrNull(it) }
            ?: return Loaded(emptyList(), RuleFileProblem.UNREADABLE)
        writeIfPossible(mainFile, backupText)
        return Loaded(backupRules, RuleFileProblem.RESTORED_FROM_BACKUP)
    }

    suspend fun save(rules: List<Rule>) {
        val text = RuleBundleCodec.exportBundle(rules)
        AtomicFileStore.writeTextAtomic(mainFile, text)
        writeIfPossible(backupFile, text)
    }

    /** For writes that only add safety: failing them must not fail the load or save around them. */
    private suspend fun writeIfPossible(file: File, text: String) {
        try {
            AtomicFileStore.writeTextAtomic(file, text)
        } catch (_: IOException) {
            // Usually a full disk. The next load or save tries again.
        }
    }

    private suspend fun keepDamagedFile() = withContext(Dispatchers.IO) {
        try {
            if (mainFile.exists()) mainFile.copyTo(damagedFile, overwrite = true)
        } catch (_: IOException) {
            // The file cannot be read at all.
        }
    }
}
