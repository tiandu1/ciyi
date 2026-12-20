package com.ciyi.app.ui

import com.ciyi.app.data.JdbcJournalDatabase
import com.ciyi.app.data.JournalDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.nio.file.Files
import java.nio.file.Path
import java.sql.DriverManager
import java.sql.SQLException

/**
 * DF-06（1.28.8(85)）：协程内目标进度/成就刷新遇 DB 写锁（SQLITE_BUSY）不再未捕获崩溃。
 * 用真实 JdbcJournalDatabase 注入「database is locked (code 5 SQLITE_BUSY)」等价失败，验证：
 * 降级保留旧值 + 既有 message 通道提示 + CancellationException 重抛；并守护 MainViewModel 三处接线与守卫源码。
 */
class ProgressRefreshGuardTest {

    /** 包一层真实 JDBC JournalDatabase：locked=true 时任何读写都抛 SQLITE_BUSY 等价异常。 */
    private class LockProbe(private val delegate: JournalDatabase) : JournalDatabase {
        var locked = false
        override val inTransaction: Boolean get() = delegate.inTransaction
        override fun query(sql: String, args: List<Any?>): List<Map<String, Any?>> {
            if (locked) throw SQLException("database is locked (code 5 SQLITE_BUSY)")
            return delegate.query(sql, args)
        }
        override fun execute(sql: String, args: List<Any?>) {
            if (locked) throw SQLException("database is locked (code 5 SQLITE_BUSY)")
            delegate.execute(sql, args)
        }
    }

    @Test fun lockFailureKeepsPreviousGoalViewAndReportsFriendlyMessage() = runBlocking {
        val conn = DriverManager.getConnection("jdbc:sqlite::memory:")
        try {
            val jdbc = JdbcJournalDatabase(conn)
            jdbc.schema()
            jdbc.execute("INSERT INTO banks(id,code,name,created_at) VALUES(1,'cet4','四级',1000)")
            val probe = LockProbe(jdbc)

            var current = listOf("旧进度" to 3)
            val messages = mutableListOf<String>()
            var failures = 0

            // 成功路径：新读数应用到状态，不提示失败。
            val applied = guardProgressRefresh<List<Pair<String, Int>>>(
                failureMessage = ProgressRefreshMessages.REFRESH_FAILED,
                onFailure = { _, msg -> failures++; messages += msg },
                compute = {
                    val n = (probe.query("SELECT COUNT(*) AS n FROM banks").single()["n"] as Number).toInt()
                    assertEquals(1, n)
                    listOf("新进度" to n)
                },
                apply = { current = it }
            )
            assertTrue(applied)
            assertEquals(listOf("新进度" to 1), current)
            assertEquals(0, failures)
            assertTrue(messages.isEmpty())

            // 锁失败（等价于 refreshAchievements.beginTransaction 抛 SQLiteDatabaseLockedException）：
            // compute 抛异常 → apply 不执行、旧值保留、message 通道写入失败提示。
            probe.locked = true
            val degraded = guardProgressRefresh<List<Pair<String, Int>>>(
                failureMessage = ProgressRefreshMessages.REFRESH_FAILED,
                onFailure = { _, msg -> failures++; messages += msg },
                compute = {
                    // 真实 JDBC 查询被锁探针拦下（与 DB 写锁下 beginTransaction/查询失败同路径）。
                    probe.query("SELECT COUNT(*) AS n FROM banks").single()
                    listOf("不应到达" to 0)
                },
                apply = { current = it }
            )
            assertFalse(degraded)
            assertEquals("失败必须保留上次值，不能应用半成品", listOf("新进度" to 1), current)
            assertEquals(1, failures)
            assertEquals(listOf(ProgressRefreshMessages.REFRESH_FAILED), messages)
        } finally {
            conn.close()
        }
    }

    @Test fun cancellationIsRethrownWithoutApplyingOrReportingFailure() = runBlocking {
        var current = "旧值"
        var failures = 0
        val messages = mutableListOf<String>()
        var cancelled = false
        try {
            guardProgressRefresh<String>(
                failureMessage = ProgressRefreshMessages.REFRESH_FAILED,
                onFailure = { _, msg -> failures++; messages += msg },
                compute = { throw CancellationException("job cancelled") },
                apply = { current = it }
            )
            fail("CancellationException 必须原样重抛，不得当作普通失败吞掉")
        } catch (e: CancellationException) {
            cancelled = true
            assertEquals("job cancelled", e.message)
        }
        assertTrue(cancelled)
        assertEquals("旧值", current)
        assertEquals(0, failures)
        assertTrue(messages.isEmpty())
    }

    @Test fun makeupFailureMessagesAreDistinctAndExplainRetention() {
        assertEquals("进度刷新失败，已保留上次结果，可重试", ProgressRefreshMessages.REFRESH_FAILED)
        assertEquals("补签未完成，已保留上次结果，可重试", ProgressRefreshMessages.ADD_MAKEUP_FAILED)
        assertEquals("取消补签未完成，已保留上次结果，可重试", ProgressRefreshMessages.REMOVE_MAKEUP_FAILED)
        assertNotEquals(ProgressRefreshMessages.REFRESH_FAILED, ProgressRefreshMessages.ADD_MAKEUP_FAILED)
        assertNotEquals(ProgressRefreshMessages.ADD_MAKEUP_FAILED, ProgressRefreshMessages.REMOVE_MAKEUP_FAILED)
    }

    @Test fun mainViewModelRoutesEveryGoalProgressLaunchThroughTheGuard() {
        val vm = source("src/main/java/com/ciyi/app/ui/MainViewModel.kt")
        val guard = source("src/main/java/com/ciyi/app/ui/ProgressRefreshGuard.kt")

        val refresh = functionBody(vm, "refreshDailyProgress")
        assertTrue(refresh.isNotBlank())
        assertTrue(refresh.contains("guardProgressRefresh("))
        assertTrue(refresh.contains("computeGoalView()"))
        assertTrue(refresh.contains("applyGoalView(goal)"))
        assertTrue(refresh.contains("ProgressRefreshMessages.REFRESH_FAILED"))
        assertTrue("失败提示必须走既有 message 通道", refresh.contains("message = msg"))
        assertTrue("失败需记录日志", refresh.contains("Log.w("))
        assertFalse("协程禁用 runCatching", refresh.contains("runCatching"))

        val add = functionBody(vm, "addMakeup")
        assertTrue(add.contains("guardProgressRefresh("))
        assertTrue(add.contains("computeGoalView()"))
        assertTrue(add.contains("ProgressRefreshMessages.ADD_MAKEUP_FAILED"))
        assertTrue(add.contains("message = msg"))
        assertFalse(add.contains("runCatching"))

        val remove = functionBody(vm, "removeMakeup")
        assertTrue(remove.contains("guardProgressRefresh("))
        assertTrue(remove.contains("computeGoalView()"))
        assertTrue(remove.contains("ProgressRefreshMessages.REMOVE_MAKEUP_FAILED"))
        assertTrue(remove.contains("message = msg"))
        assertFalse(remove.contains("runCatching"))

        // 守卫本体：显式 try/catch（禁 runCatching），CancellationException 先重抛。
        val guardCode = guard.lines().filterNot { line ->
            val t = line.trim()
            t.startsWith("//") || t.startsWith("*") || t.startsWith("/*")
        }.joinToString("\n")
        assertFalse(guardCode.contains("runCatching"))
        val cancelAt = guardCode.indexOf("catch (e: CancellationException)")
        val exceptionAt = guardCode.indexOf("catch (e: Exception)")
        assertTrue(cancelAt >= 0 && exceptionAt > cancelAt)
        val cancelBlock = guardCode.substring(cancelAt, exceptionAt)
        assertTrue("取消分支必须 throw e", cancelBlock.contains("throw e"))
        assertTrue("apply 只能在 try 成功之后调用", guardCode.indexOf("apply(value)") > guardCode.indexOf("} catch (e: Exception)"))

        // 变异对照：接线缺失/吞取消/把 apply 提前，量具都必须失败。
        val missingGuard = refresh.replaceFirst("guardProgressRefresh(", "__CIYI_GUARD_MISSING__(")
        assertFalse(missingGuard.contains("guardProgressRefresh("))
        val swallowedCancel = guard.replaceFirst("throw e", "return false")
        val cancelAtMutant = swallowedCancel.indexOf("catch (e: CancellationException)")
        val exceptionAtMutant = swallowedCancel.indexOf("catch (e: Exception)")
        assertFalse(
            cancelAtMutant >= 0 && exceptionAtMutant > cancelAtMutant &&
                swallowedCancel.substring(cancelAtMutant, exceptionAtMutant).contains("throw e")
        )
        val unguardedAdd = add.replaceFirst("guardProgressRefresh(", "__CIYI_GUARD_MISSING__(")
        assertFalse(unguardedAdd.contains("guardProgressRefresh("))
    }

    private fun functionBody(source: String, name: String): String {
        val start = source.indexOf("fun $name(")
        assertTrue("missing function $name", start >= 0)
        val next = Regex("\n    (?:private |internal |public )?(?:suspend )?fun ")
            .find(source, start + 1)?.range?.first ?: source.length
        return source.substring(start, next)
    }

    private fun source(relative: String): String {
        val root = generateSequence(Path.of("").toAbsolutePath()) { it.parent }
            .firstOrNull { Files.exists(it.resolve(relative)) || Files.exists(it.resolve("app/$relative")) }
            ?: error("$relative not found")
        return Files.readString(root.resolve(relative).takeIf(Files::exists) ?: root.resolve("app/$relative"))
    }
}
