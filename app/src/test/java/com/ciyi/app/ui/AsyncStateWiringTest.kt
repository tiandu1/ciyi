package com.ciyi.app.ui

import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AsyncStateWiringTest {
    private val source = run {
        val relative = "src/main/java/com/ciyi/app/ui/MainViewModel.kt"
        val root = generateSequence(Path.of("").toAbsolutePath()) { it.parent }.take(4)
            .firstOrNull { Files.exists(it.resolve(relative)) || Files.exists(it.resolve("app/$relative")) }
            ?: error("MainViewModel.kt not found")
        val path = root.resolve(relative).takeIf(Files::exists) ?: root.resolve("app/$relative")
        Files.readString(path)
    }

    @Test
    fun scannerRejectsControlTextThatNeverExisted() {
        assertFalse(source.contains("__CIYI_ASYNC_STATE_CONTROL_NEVER_EXISTS__"))
    }

    @Test
    fun lockedOperationsCleanupOutsideTheLock() {
        listOf(
            "persistStudy" to "studyWrites--",
            "saveSpellState" to "spellSaving = false",
            "updateSettings" to "changingAlgorithm = false",
            "resetWord" to "rebuildFeed(); reloadSpelling()",
            "deleteBank" to "rebuildFeed(); reloadSpelling()",
            "resetCurrentBank" to "rebuildFeed(); reloadSpelling()"
        ).forEach { (name, cleanup) ->
            val body = functionBody(name)
            assertTrue(name, body.contains("markMutex.withLockAndCleanup"))
            assertTrue(name, body.contains(cleanup))
        }
    }

    @Test
    fun asynchronousFlagsAlwaysReset() {
        listOf(
            "loadMore" to listOf("finally", "loadingMore = false", "loadMoreInFlight = false"),
            "startSpell" to listOf("finally", "spellLoading = false"),
            "confirmRestore" to listOf("finally", "restoring = false"),
            "confirmImport" to listOf("finally", "importing = false"),
            "confirmPack" to listOf("finally", "packing = false")
        ).forEach { (name, required) ->
            val body = functionBody(name)
            required.forEach { snippet -> assertTrue("$name: $snippet", body.contains(snippet)) }
        }
    }

    @Test
    fun coroutineRepositoryCallsDoNotUseRunCatching() {
        assertFalse(Regex("""runCatching\s*\{\s*repo\.""").containsMatchIn(source))
    }

    @Test
    fun fileIoDoesNotSwallowCancellation() {
        listOf("exportCsv", "fileDisplayName").forEach { name ->
            val body = functionBody(name)
            assertFalse(name, body.contains("runCatching"))
            assertTrue(name, body.contains("resultUnlessCancelled"))
        }
    }

    @Test
    fun committedWritesHandoffWithoutCancellation() {
        listOf("confirmRestore", "confirmPack", "confirmImport", "deleteBank", "resetWord", "resetCurrentBank")
            .forEach { name -> assertTrue(name, functionBody(name).contains("nonCancellableResult")) }
    }

    @Test
    fun packBatchCommitHandoffIsOutsideCancellableDispatch() {
        val body = functionBody("confirmPack")
        assertTrue(body.contains("val outcomesResult = nonCancellableResult"))
        assertTrue(body.contains("preview.packs.map { pack -> pack to resultUnlessCancelled"))
    }

    @Test
    fun restoreAcknowledgementWaitsForSessionCleanup() {
        val synchronize = functionBody("synchronizeRestoredUi")
        val cleanup = synchronize.indexOf("clearRestoredSessionPrefs()")
        val acknowledge = synchronize.indexOf("repo.acknowledgeImportedSettings")
        assertTrue(cleanup >= 0)
        assertTrue(acknowledge > cleanup)
        val recovery = source.indexOf("is PendingSettingsStore.Recovery.Apply ->")
        assertTrue(recovery >= 0)
        val startupCleanup = source.indexOf("clearRestoredSessionPrefs()", recovery)
        val startupAcknowledge = source.indexOf("repo.acknowledgeImportedSettings", recovery)
        assertTrue(startupCleanup > recovery)
        assertTrue(startupAcknowledge > startupCleanup)
        assertTrue(functionBody("clearRestoredSessionPrefs").trim().endsWith(".commit()"))
    }

    @Test
    fun restoreSyncFailureKeepsRetryWithoutReplayingTransaction() {
        val confirm = functionBody("confirmRestore")
        assertTrue(confirm.contains("committedRestore?.let { retryRestoreSync(); return }"))
        assertTrue(confirm.contains("repo.restore"))
        val retry = functionBody("retryRestoreSync")
        assertTrue(retry.contains("finishCommittedRestore"))
        assertFalse(retry.contains("repo.restore"))
        val finish = functionBody("finishCommittedRestore")
        assertTrue(finish.contains("数据已恢复，但界面刷新失败"))
        assertTrue(finish.contains("currentBankId = -1L"))
        assertTrue(finish.contains("rebuildFeed()"))
        val synchronize = functionBody("synchronizeRestoredUi")
        assertTrue(synchronize.contains("currentBankId = -1L"))
        assertTrue(synchronize.contains("repo.banks()"))
    }

    private fun functionBody(name: String): String {
        val start = source.indexOf("fun $name(")
        assertTrue("missing function $name", start >= 0)
        val next = Regex("\n    (?:private |internal |public )?(?:suspend )?fun ")
            .find(source, start + 1)?.range?.first ?: source.length
        return source.substring(start, next)
    }
}
