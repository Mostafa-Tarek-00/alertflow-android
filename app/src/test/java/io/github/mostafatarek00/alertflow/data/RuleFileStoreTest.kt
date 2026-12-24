package io.github.mostafatarek00.alertflow.data

import io.github.mostafatarek00.alertflow.domain.codec.RuleBundleCodec
import io.github.mostafatarek00.alertflow.domain.plugin.BuiltinTemplates
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RuleFileStoreTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val store by lazy { RuleFileStore(folder.root) }
    private val main by lazy { File(folder.root, "rules_v1.json") }
    private val backup by lazy { File(folder.root, "rules_v1.backup.json") }
    private val damaged by lazy { File(folder.root, "rules_v1.damaged.json") }

    private val rules = BuiltinTemplates.sim1SignalPairTemplate().rules

    @Test
    fun `a new install has no alerts and no problem`() = runTest {
        assertEquals(RuleFileStore.Loaded(emptyList()), store.load())
    }

    @Test
    fun `saved alerts are written to both files`() = runTest {
        store.save(rules)

        assertEquals(RuleFileStore.Loaded(rules), store.load())
        assertEquals(main.readText(), backup.readText())
    }

    @Test
    fun `an install from before the backup gets one on the first load`() = runTest {
        main.writeText(RuleBundleCodec.exportBundle(rules))

        assertEquals(RuleFileStore.Loaded(rules), store.load())
        assertEquals(main.readText(), backup.readText())
    }

    @Test
    fun `a damaged, empty, or missing main file is restored from the backup`() = runTest {
        val breakages = listOf<() -> Unit>(
            { main.writeText(main.readText().dropLast(40)) },
            { main.writeText("") },
            { main.delete() },
        )
        for (breakMainFile in breakages) {
            store.save(rules)
            breakMainFile()

            assertEquals(RuleFileStore.Loaded(rules, RuleFileProblem.RESTORED_FROM_BACKUP), store.load())
            assertEquals(RuleFileStore.Loaded(rules), store.load())
        }
    }

    @Test
    fun `the next save does not destroy alerts that could not be read`() = runTest {
        main.writeText("{ broken main")
        backup.writeText("{ broken backup")

        assertEquals(RuleFileStore.Loaded(emptyList(), RuleFileProblem.UNREADABLE), store.load())
        store.save(rules)

        assertEquals("{ broken main", damaged.readText())
        assertEquals(RuleFileStore.Loaded(rules), store.load())
    }

    @Test
    fun `deleting every alert is not mistaken for damage`() = runTest {
        store.save(rules)
        store.save(emptyList())

        val loaded = store.load()
        assertTrue(loaded.rules.isEmpty())
        assertNull(loaded.problem)
        assertFalse(damaged.exists())
    }

    @Test
    fun `a backup that cannot be written does not fail the save`() = runTest {
        assertTrue(File(backup, "in the way").mkdirs())

        store.save(rules)

        assertEquals(rules, store.load().rules)
    }
}
