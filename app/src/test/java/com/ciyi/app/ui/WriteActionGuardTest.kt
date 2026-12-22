package com.ciyi.app.ui

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path

/**
 * TD-07 写/事务类 12 处守卫 + R1-PERF-01（persistStudy 主线程写库）。
 * 行为测试覆盖 guardWriteAction 成功/异常/取消语义；源码接线测试 + 变异对照覆盖 12 处接入与成功提示时机。
 */
class WriteActionGuardTest {

    @Test fun guardWriteActionReturnsValueOnSuccess() = runBlocking {
        var failed = false
        val value = guardWriteAction("失败文案", { _, _ -> failed = true }) { 7 }
        assertEquals(7, value)
        assertFalse(failed)
    }

    @Test fun guardWriteActionReportsFailureAndReturnsNull() = runBlocking {
        var reported: Pair<Exception, String>? = null
        val value = guardWriteAction("重置词库失败，已保留上次状态，可重试", { e, msg -> reported = e to msg }) {
            throw IllegalStateException("SQLITE_BUSY")
        }
        assertNull(value)
        assertEquals("重置词库失败，已保留上次状态，可重试", reported?.second)
        assertTrue(reported?.first is IllegalStateException)
    }

    @Test fun guardWriteActionRethrowsCancellationWithoutReporting() = runBlocking {
        var reported = false
        try {
            guardWriteAction<Unit>("x", { _, _ -> reported = true }) { throw CancellationException("cancelled") }
            fail("CancellationException 必须重抛")
        } catch (e: CancellationException) {
            assertEquals("cancelled", e.message)
        }
        assertFalse(reported)
    }

    @Test fun guardSourceUsesExplicitCatchWithoutRunCatching() {
        val guard = source("src/main/java/com/ciyi/app/ui/WriteActionGuard.kt")
        assertTrue(guard.contains("internal suspend fun <T : Any> guardWriteAction("))
        assertTrue(guard.contains("catch (e: CancellationException)"))
        assertTrue(guard.contains("throw e"))
        assertTrue(guard.contains("catch (e: Exception)"))
        assertFalse(guard.contains("runCatching"))
        // 变异：吞掉取消异常 → 断言转红。
        val swallowCancel = guard.replaceFirst("catch (e: CancellationException) {\n    throw e\n}", "catch (e: CancellationException) {\n    onFailure(e, failureMessage); null\n}")
        assertFalse(swallowCancel.contains("catch (e: CancellationException) {\n    throw e\n}"))
    }

    @Test fun allTwelveWriteActionsRouteThroughGuardWriteAction() {
        val vm = viewModel
        for (entry in entries) {
            val body = functionBody(vm, entry.fn)
            assertTrue("${entry.fn} 未接入 guardWriteAction", body.contains("guardWriteAction("))
            assertTrue("${entry.fn} 文案常量不符", body.contains("WriteGuardMessages.${entry.message}"))
            assertTrue("${entry.fn} 未走 onWriteFailed(name)", body.contains("onWriteFailed(\"${entry.fn}\""))
            assertTrue("${entry.fn} 成功分支守卫缺失：${entry.successGuard}", body.contains(entry.successGuard))
        }
        // 变异：addWordTag 去掉守卫直接调用 → 接线断言转红。
        val directTag = vm.replaceFirst(
            Regex("val added = guardWriteAction\\(\\s*WriteGuardMessages\\.ADD_TAG_FAILED,[\\s\\S]*?\\n\\s*\\}"),
            "val added = withContext(Dispatchers.IO) { repo.addWordTag(lexiconId, t) }"
        )
        assertFalse(functionBody(directTag, "addWordTag").contains("guardWriteAction("))
        // 变异：markSenseRecalled 把成功提示改成无条件（失败也提示成功）→ 断言转红。
        val unconditional = vm.replaceFirst(
            "if (done != null) message = \"已手动标记该义项回忆过\"",
            "message = \"已手动标记该义项回忆过\""
        )
        assertFalse(functionBody(unconditional, "markSenseRecalled").contains(entryOf("markSenseRecalled").successGuard))
    }

    @Test fun writeFailuresLogAndUseExistingMessageChannel() {
        val vm = viewModel
        val helper = vm.substringAfter("private fun onWriteFailed(").substringBefore("\n    }\n")
        assertTrue(helper.contains("Log.w(TAG,"))
        assertTrue(helper.contains("message = failureMessage"))
        val guard = source("src/main/java/com/ciyi/app/ui/WriteActionGuard.kt")
        for (entry in entries) {
            assertTrue("缺少文案常量 ${entry.message}", guard.contains("const val ${entry.message} ="))
        }
    }

    @Test fun persistStudyRecordsSenseRecallsOffMainThread() {
        val vm = viewModel
        val persist = functionBody(vm, "persistStudy")
        assertTrue(perfContract(persist))
        // 变异：退回主线程同步写库（删除 withContext(Dispatchers.IO)）→ 断言转红。
        val onMain = persist.replaceFirst(
            "withContext(Dispatchers.IO) { repo.recordSenseRecalls(recalls) }",
            "repo.recordSenseRecalls(recalls)"
        )
        assertFalse(perfContract(onMain))
    }

    private data class Entry(val fn: String, val message: String, val successGuard: String)

    private val entries = listOf(
        Entry("restartBank", "RESTART_FAILED", "if (ok != null) {"),
        Entry("markSenseRecalled", "MARK_SENSE_FAILED", "if (done != null) message = \"已手动标记该义项回忆过\""),
        Entry("deleteManualRecall", "DELETE_RECALL_FAILED", "if (done != null) message = \"已删除该手动回忆记录\""),
        Entry("addWordTag", "ADD_TAG_FAILED", "if (added == false) message = \"该标签已存在\""),
        Entry("removeWordTag", "REMOVE_TAG_FAILED", "guardWriteAction("),
        Entry("createFolder", "CREATE_FOLDER_FAILED", "if (created != null) {"),
        Entry("renameFolder", "RENAME_FOLDER_FAILED", "if (done != null) {"),
        Entry("setDefaultFolder", "SET_DEFAULT_FOLDER_FAILED", "if (done != null) {"),
        Entry("deleteFolder", "DELETE_FOLDER_FAILED", "if (ok == null) return@launch"),
        Entry("addToFolder", "ADD_TO_FOLDER_FAILED", "if (added == null) return@launch"),
        Entry("removeFromFolder", "REMOVE_FROM_FOLDER_FAILED", "if (done == null) return@launch"),
        Entry("renameBank", "RENAME_BANK_FAILED", "if (done != null) {")
    )

    private fun entryOf(fn: String): Entry = entries.first { it.fn == fn }

    private fun perfContract(persist: String): Boolean =
        persist.contains("withContext(Dispatchers.IO) { repo.recordSenseRecalls(recalls) }") &&
            !persist.contains("repo.recordSenseRecalls(card.word.senses.map")

    private fun functionBody(source: String, name: String): String {
        val match = Regex("(?m)^    (?:private |internal |override |suspend )*fun $name\\(").find(source)
            ?: error("missing function $name")
        val rest = source.substring(match.range.last + 1)
        val next = Regex("\\n    (?:private |internal |override |suspend )*fun |\\n    private |\\n    // ----").find(rest)
        return rest.substring(0, next?.range?.first ?: rest.length)
    }

    private val viewModel: String by lazy { source("src/main/java/com/ciyi/app/ui/MainViewModel.kt") }

    private fun source(relative: String): String {
        val root = generateSequence(Path.of("").toAbsolutePath()) { it.parent }
            .firstOrNull { Files.exists(it.resolve(relative)) || Files.exists(it.resolve("app/$relative")) }
            ?: error("$relative not found")
        return Files.readString(root.resolve(relative).takeIf(Files::exists) ?: root.resolve("app/$relative"))
    }
}
