package com.ciyi.app.data

import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager

/**
 * T9（K-06）：恢复后设置链——ImportedSettings.merge + PendingSettingsStore.stage/acknowledge/recovery。
 * 覆盖「已提交未 ack → 重启 recovery 返回待办 → 再次 ack 成功」以及 ack 失败不影响待办。
 */
class RestoreSettingsChainTest {

    private lateinit var conn: Connection
    private lateinit var db: JdbcJournalDatabase

    @Before fun setUp() {
        conn = DriverManager.getConnection("jdbc:sqlite::memory:")
        db = JdbcJournalDatabase(conn)
        db.schema()
    }

    @After fun tearDown() { conn.close() }

    private fun pending(id: String = "p1", limit: Int = 9) =
        PendingImportedSettings.create(id, JSONObject().put("dailyNewLimit", limit), -1L)

    @Test fun stagedPendingIsAppliedUntilAcknowledgedWithMatchingRaw() {
        val pending = pending()
        db.tx { PendingSettingsStore(db).stage(pending) }

        val apply = PendingSettingsStore(db).recovery(null)
        assertTrue(apply is PendingSettingsStore.Recovery.Apply)
        assertEquals("p1", (apply as PendingSettingsStore.Recovery.Apply).pending.id)
        assertEquals(pending.raw, apply.pending.raw)

        assertTrue(PendingSettingsStore(db).recovery("p1") is PendingSettingsStore.Recovery.Acknowledge)

        val stale = PendingSettingsStore(db).acknowledge(pending(id = "p1", limit = 10))
        assertFalse("原始载荷不匹配时 acknowledge 失败，待办必须保留", stale)
        assertTrue(PendingSettingsStore(db).recovery(null) is PendingSettingsStore.Recovery.Apply)

        assertTrue(db.tx { PendingSettingsStore(db).acknowledge(pending) })
        assertTrue(PendingSettingsStore(db).recovery(null) is PendingSettingsStore.Recovery.None)
    }

    @Test fun ackFailureThenRetrySucceedsLikeRestartRecovery() {
        val pending = pending()
        db.tx { PendingSettingsStore(db).stage(pending) }
        // 第一次 ack 失败（例如进程被杀前未修复的场景用错载荷模拟）
        assertFalse(PendingSettingsStore(db).acknowledge(pending(id = "other")))
        // 重启后 recovery 仍返回待办，应用同一份 pending 设置再 ack 成功
        val recovery = PendingSettingsStore(db).recovery(appliedId = "wrong-applied-id")
        assertTrue(recovery is PendingSettingsStore.Recovery.Apply)
        val retry = (recovery as PendingSettingsStore.Recovery.Apply).pending
        val merged = ImportedSettings.merge(Settings(), retry.settings)
        assertEquals(9, merged.dailyNewLimit)
        assertTrue(db.tx { PendingSettingsStore(db).acknowledge(retry) })
        assertTrue(PendingSettingsStore(db).recovery(null) is PendingSettingsStore.Recovery.None)
    }

    @Test fun importedSettingsMergeKeepsLocalOnlyFieldsAndAppliesBackupFields() {
        val current = Settings()
        val imported = ImportedSettings.merge(
            current,
            JSONObject()
                .put("dailyNewLimit", 9)
                .put("coreOnly", true)
                .put("algoMode", "FSRS")
                .put("themeMode", "DARK")
        )
        assertEquals(9, imported.dailyNewLimit)
        assertTrue(imported.coreOnly)
        assertEquals(AlgoMode.FSRS, imported.algoMode)
        assertEquals("主题是本机状态，不被 JSON 覆盖", current.themeMode, imported.themeMode)
        assertEquals(current.accentMode, imported.accentMode)
        assertEquals("mergeRecovery 不覆盖当前算法", current.algoMode, ImportedSettings.mergeRecovery(current, JSONObject().put("algoMode", "FSRS")).algoMode)
        assertEquals(AlgoMode.SM2, ImportedSettings.algorithm(JSONObject(), AlgoMode.SM2))
    }

    @Test fun challengeStartDayOnlyStartsWhenChallengeTurnsOn() {
        val off = Settings(challengeEnabled = false)
        val on = Settings(challengeEnabled = true)
        assertEquals(1234L, ImportedSettings.challengeStartDay(off, on) { 1234L })
        assertEquals(-1L, ImportedSettings.challengeStartDay(on, on) { 1234L })
        assertEquals(-1L, ImportedSettings.challengeStartDay(off, off) { 1234L })
    }

    @Test fun stageRequiresTransaction() {
        val error = runCatching { PendingSettingsStore(db).stage(pending()) }.exceptionOrNull()
        assertTrue("stage 必须在事务内调用", error is IllegalStateException)
        assertTrue(PendingSettingsStore(db).recovery(null) is PendingSettingsStore.Recovery.None)
    }
}
