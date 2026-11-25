package com.ciyi.app.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager

class LearningJournalTest {
    private lateinit var connection: Connection
    private lateinit var db: JournalDatabase
    private lateinit var journal: LearningJournal
    private val writes = mutableListOf<ProgressSnapshot?>()

    @Before fun setup() {
        connection = DriverManager.getConnection("jdbc:sqlite::memory:")
        db = object : JournalDatabase {
            override val inTransaction get() = !connection.autoCommit
            override fun execute(sql: String, args: List<Any?>) {
                connection.prepareStatement(sql).use { s ->
                    args.forEachIndexed { i, value -> s.setObject(i + 1, value) }
                    s.executeUpdate()
                }
            }
            override fun query(sql: String, args: List<Any?>): List<Map<String, Any?>> =
                connection.prepareStatement(sql).use { s ->
                    // 与 AndroidJournalDatabase 一致：设备端 rawQuery 的选择参数一律是文本。
                    args.forEachIndexed { i, value -> s.setString(i + 1, value?.toString()) }
                    s.executeQuery().use { r -> buildList {
                        while (r.next()) add((1..r.metaData.columnCount).associate { r.metaData.getColumnName(it) to r.getObject(it) })
                    } }
                }
        }
        (MigrationV2.CREATE_V2 + MigrationV3.CREATE_V3 + MigrationV4.CREATE_V4 + MigrationV5.CREATE_V5).forEach { db.execute(it) }
        db.execute("INSERT INTO banks(id,code,name,created_at) VALUES(2,'test','Test',1)")
        db.execute("INSERT INTO lexicon(id,headword) VALUES(7,'word')")
        db.execute("INSERT INTO review_log(lexicon_id,bank_id,grade,at) VALUES(7,2,5,99)")
        MigrationV6.CREATE_V6.forEach { db.execute(it) }
        MigrationV9.CREATE_V9.forEach { db.execute(it) }
        db.execute("CREATE TABLE test_snapshots(word INTEGER PRIMARY KEY,state TEXT NOT NULL)")
        writes.clear()
        journal = LearningJournal(db, ::snapshot) { id, state ->
            writes.add(state)
            db.execute("INSERT OR REPLACE INTO test_snapshots(word,state) VALUES(?,?)", listOf(id, ReviewHistory.encode(state)))
        }
    }

    @After fun close() { connection.close() }

    private fun snapshot(id: Long) = db.query("SELECT state FROM test_snapshots WHERE word=?", listOf(id))
        .singleOrNull()?.let { ReviewHistory.decode(it.getValue("state") as String) }
    private fun count(table: String) = (db.query("SELECT count(*) AS n FROM $table").single()["n"] as Number).toInt()
    private fun <T> transaction(block: () -> T): T {
        connection.autoCommit = false
        try { return block().also { connection.commit() } }
        catch (e: Exception) { connection.rollback(); throw e }
        finally { connection.autoCommit = true }
    }
    private fun mark(key: String, grade: Int = 5, at: Long = 1700000000000L, practice: Boolean = false, fsrs: Boolean = false) =
        journal.mark(key, 7, 2, grade, at, fsrs, practice)
    private fun entry(e: ReviewHistory.Event) = UndoEntry(e.wordId, e.bankId, e.logId ?: -e.id, e.at, "word", e.before, e.key)

    @Test fun migrationPreservesLegacyRowsAndIsIdempotent() {
        MigrationV6.CREATE_V6.forEach { db.execute(it) }
        assertEquals(1, count("review_log"))
        assertEquals(1, count("card_folders"))
        assertEquals(0, count("learning_events"))
    }

    @Test fun idempotentRetryAndCorrectionKeepOriginalRowAndTimestamp() {
        val first = transaction { mark("session/a") }
        transaction { mark("session/b", at = first.at + 86400000) }
        val before = snapshot(7)
        val retry = transaction { mark("session/a", at = first.at + 123456) }
        assertEquals(first, retry)
        assertEquals(before, snapshot(7))
        val corrected = transaction { mark("session/a", grade = 1, at = first.at + 987654) }
        assertEquals(first.id, corrected.id)
        assertEquals(first.logId, corrected.logId)
        assertEquals(first.at, corrected.at)
        assertEquals(3, count("review_log"))
        assertEquals(2, count("learning_events"))
        assertEquals(1, JSONArray(corrected.audit).length())
        assertNotEquals(before, snapshot(7))
        assertEquals(first.at + 86400000, snapshot(7)!!.lastReviewAt)
        val actual = db.query("SELECT grade,at FROM review_log WHERE id=?", listOf(first.logId)).single()
        assertEquals(1, (actual["grade"] as Number).toInt())
        assertEquals(first.at, (actual["at"] as Number).toLong())
    }

    @Test fun undoAfterCorrectionRestoresThatCorrectionNotTheWholeStudy() {
        val first = transaction { mark("a", 5) }
        val logs = count("review_log")
        val corrected = transaction { mark("a", 1) }
        assertEquals(1, JSONArray(corrected.audit).length())
        // 撤销要打在「刚才那次更正」上：档位回到熟词，学习记录与评分行都还在。
        val outcome = transaction { journal.undoOf(entry(first)) }
        assertEquals(5, outcome.restoredGrade)
        val restored = journal.events("event_key=?", arrayOf("a")).single()
        assertEquals(5, restored.grade)
        assertFalse(restored.revoked)
        assertEquals(first.at, restored.at)
        assertEquals(logs, count("review_log"))
        // 再撤一次才是整条撤销——那次评分仍然欠着这一下。
        transaction { journal.undo(entry(first)) }
        assertTrue(journal.events("event_key=?", arrayOf("a")).single().revoked)
        assertEquals(logs - 1, count("review_log"))
    }

    @Test fun undoingARestoredRevokedRecordIsRejectedInsteadOfEatingAStep() {
        // 1.19.6 的两级阶梯开出的可达路径：曾撤销 → 改判改回来 → 撤一级恢复成已撤销 → 再撤。
        val first = transaction { mark("a", 5) }
        transaction { journal.undo(entry(first)) }
        transaction { mark("a", 1) }                       // 改判把已撤销记录改回来（wasRevoked=true）
        val restored = transaction { journal.undoOf(entry(first)) }
        assertTrue(restored.event.revoked)                 // 撤一级：回到「已撤销」
        assertEquals(5, restored.event.grade)
        try {
            transaction { journal.undoOf(entry(first)) }   // 撤二级：没有可再撤的评分
            fail("must reject undoing an already-revoked record")
        } catch (_: IllegalStateException) { }
        val row = journal.events("event_key=?", arrayOf("a")).single()
        assertTrue(row.revoked)
        assertEquals(5, row.grade)
        assertEquals(3, JSONArray(row.audit).length())     // 撤销 / 改判 / 回档 三条痕迹，没被多吃一步
    }

    @Test fun sameGradeResubmitWritesNothingAndReportsItUnchanged() {
        // 同档重复提交若被当成写过，就会把这条老记录的凭据搬到栈顶，撤销打不到刚标记的那张卡。
        val first = transaction { journal.markEntry("a", 7, 2, 5, 1700000000000L, false, false) }
        assertTrue(first.changed)
        val again = transaction { journal.markEntry("a", 7, 2, 5, 1700000000999L, false, false) }
        assertFalse(again.changed)
        assertEquals(first.event, again.event)
        assertEquals("[]", again.event.audit)
        assertTrue(transaction { journal.markEntry("a", 7, 2, 1, 1700000001999L, false, false) }.changed)
        assertEquals(1, JSONArray(journal.events("event_key=?", arrayOf("a")).single().audit).length())
    }

    @Test fun transactionFailureRollsBackScoreEventProgressAndResumeTogether() {
        db.execute("INSERT INTO study_resume(scope,state) VALUES('s','before')")
        db.execute("CREATE TRIGGER fail_event BEFORE INSERT ON learning_events BEGIN SELECT RAISE(ABORT,'injected'); END")
        try {
            transaction {
                db.execute("UPDATE study_resume SET state='after' WHERE scope='s'")
                mark("failed")
            }
            fail("expected injected failure")
        } catch (e: java.sql.SQLException) { assertTrue(e.message!!.contains("injected")) }
        assertEquals(1, count("review_log"))
        assertEquals(0, count("learning_events"))
        assertNull(snapshot(7))
        assertEquals("before", db.query("SELECT state FROM study_resume").single()["state"])
    }

    @Test fun undoOldEventReplaysLaterAndRetryIsHarmless() {
        val first = transaction { mark("a", 1) }
        val second = transaction { mark("b", 5, first.at + 86400000) }
        transaction { journal.undo(entry(first)) }
        val expected = ReviewHistory.schedule(null, 5, second.at, false)
        assertEquals(expected, snapshot(7))
        assertEquals(2, count("review_log"))
        transaction { journal.undo(entry(first)) }
        assertEquals(expected, snapshot(7))
        assertEquals(second.logId, journal.events("event_key=?", arrayOf("b")).single().logId)
    }

    @Test fun practiceAndItsCorrectionsDoNotChangeProgressOrReviewCounts() {
        transaction { mark("daily") }
        val before = snapshot(7)
        val practice = transaction { mark("folder/a", 1, practice = true) }
        transaction { mark("folder/a", 3, practice = true) }
        transaction { journal.undo(entry(practice)) }
        assertEquals(before, snapshot(7))
        assertEquals(2, count("review_log"))
        assertEquals(2, count("learning_events"))
    }

    @Test fun switchedAndResetTimelinesSurviveOldCorrections() {
        val first = transaction { mark("a") }
        transaction { journal.append(7, -1, ReviewHistory.Kind.SWITCH, useFsrs = true) }
        transaction { mark("b", 3, first.at + 86400000, fsrs = true) }
        transaction { journal.append(7, -1, ReviewHistory.Kind.RESET) }
        transaction { mark("c", 5, first.at + 2 * 86400000, fsrs = true) }
        val afterReset = snapshot(7)
        transaction { mark("a", 1) }
        assertEquals(afterReset, snapshot(7))
        assertEquals(4, count("review_log"))
        assertEquals(5, count("learning_events"))
    }

    @Test fun untrackedExternalChangeAndLegacyUndoAreRejectedWithoutWrites() {
        val first = transaction { mark("a") }
        db.execute("UPDATE test_snapshots SET state='null' WHERE word=7")
        try { transaction { mark("a", 1) }; fail("must reject stale timeline") }
        catch (_: IllegalStateException) { }
        assertNull(snapshot(7))
        assertEquals(first, journal.events("event_key=?", arrayOf("a")).single())
        try { transaction { journal.undo(UndoEntry(7, 2, 1, 99, "legacy", null)) }; fail("must reject legacy undo") }
        catch (_: IllegalStateException) { }
        assertEquals(2, count("review_log"))
    }

    @Test fun writeWithoutTransactionIsRejected() {
        try { mark("a"); fail("must require transaction") }
        catch (_: IllegalStateException) { }
        assertEquals(1, count("review_log"))
    }

    @Test fun mergingBackupThatIsAlreadyAppliedAddsNoBaselineAnchors() {
        val first = transaction { mark("a") }
        val second = transaction { mark("b", 5, first.at + 86400000) }
        val rows = JSONArray(db.query("SELECT * FROM learning_events").map { JSONObject(it) })
        val lex = mapOf(7L to 7L)
        val banks = mapOf(2L to 2L)
        val logMap = mapOf(first.logId!! to first.logId!!, second.logId!! to second.logId!!)
        val before = count("learning_events")
        transaction { journal.restore(rows, lex, banks, logMap, true) }
        assertEquals(before, count("learning_events"))
        db.execute("UPDATE test_snapshots SET state='null' WHERE word=7")
        transaction { journal.restore(rows, lex, banks, logMap, true) }
        assertEquals(before + 1, count("learning_events"))
        transaction { journal.restore(rows, lex, banks, logMap, true) }
        assertEquals(before + 1, count("learning_events"))
        assertEquals(ReviewHistory.Kind.BASELINE, journal.events("lexicon_id=?", arrayOf("7")).last().kind)
    }

    /** 备份只是本机历史的前缀：之后本机又学过，事件流已自己追平进度，不该再补一条重复状态的锚点。 */
    @Test fun mergingOlderBackupAfterNewerLocalStudyAddsNoAnchors() {
        val first = transaction { mark("a") }
        val rows = JSONArray(db.query("SELECT * FROM learning_events").map { JSONObject(it) })
        val lex = mapOf(7L to 7L)
        val banks = mapOf(2L to 2L)
        val logMap = mapOf(first.logId!! to first.logId!!)
        transaction { mark("b", 5, first.at + 86400000) }
        val before = count("learning_events")
        val logs = count("review_log")
        val progress = snapshot(7)
        transaction { journal.restore(rows, lex, banks, logMap, true) }
        assertEquals(before, count("learning_events"))
        assertEquals(before, journal.events("lexicon_id=?", arrayOf("7")).size)
        assertEquals(logs, count("review_log"))
        assertEquals(progress, snapshot(7))
    }

    /** 合并补进来的旧历史只做记账：锚点不能把本机更前的排期写回备份里的旧状态。 */
    @Test fun mergingForeignHistoryNeverWritesOlderSchedule() {
        val first = transaction { mark("a", 1) }
        val older = snapshot(7)
        transaction { mark("b", 5, first.at + 86400000) }
        val current = snapshot(7)
        assertNotEquals(older, current)
        val rows = JSONArray(db.query("SELECT * FROM learning_events WHERE event_key='a'").map { JSONObject(it) })
            .put(JSONObject().put("id", 999).put("event_key", "foreign").put("lexicon_id", 7).put("bank_id", 2)
                .put("kind", "REVIEW").put("grade", 3).put("at", first.at + 3600000).put("use_fsrs", 0)
                .put("log_id", JSONObject.NULL).put("before_json", ReviewHistory.encode(older))
                .put("after_json", ReviewHistory.encode(older)).put("audit", "[]").put("revoked", 0))
        val before = writes.toList()
        transaction { journal.restore(rows, mapOf(7L to 7L), mapOf(2L to 2L), emptyMap(), true) }
        assertEquals(before, writes)
        assertEquals(current, snapshot(7))
        assertEquals(current, journal.events("lexicon_id=?", arrayOf("7")).last().after)
        assertEquals(1, journal.events("event_key=?", arrayOf("foreign")).size)
    }

    @Test fun restoredEventsRemapIdentitiesAndPreserveAudit() {
        val first = transaction { mark("a") }
        val corrected = transaction { mark("a", 1) }
        val rows = JSONArray(db.query("SELECT * FROM learning_events").map { JSONObject(it) })
        val selected = snapshot(7)
        transaction {
            db.execute("DELETE FROM learning_events")
            db.execute("INSERT INTO lexicon(id,headword) VALUES(77,'restored')")
            db.execute("INSERT INTO banks(id,code,name,created_at) VALUES(22,'restored','Restored',1)")
            db.execute("INSERT INTO review_log(id,lexicon_id,bank_id,grade,at) VALUES(88,77,22,1,?)", listOf(first.at))
            db.execute("INSERT INTO test_snapshots(word,state) VALUES(77,?)", listOf(ReviewHistory.encode(selected)))
            journal.restore(rows, mapOf(7L to 77L), mapOf(2L to 22L), mapOf(first.logId!! to 88L), false)
        }
        val restored = journal.events("event_key=?", arrayOf("a")).single()
        assertEquals(77, restored.wordId)
        assertEquals(22, restored.bankId)
        assertEquals(88L, restored.logId)
        assertEquals(corrected.audit, restored.audit)
        assertEquals(corrected.at, restored.at)
        assertEquals(selected, snapshot(77))
    }

    @Test fun restoreRejectsDifferentDurationForSameEventKey() {
        val first = transaction {
            journal.mark("a", 7, 2, 5, 1700000000000L, false, false, durationMs = 42_000)
        }
        val rows = JSONArray(db.query("SELECT * FROM learning_events").map { JSONObject(it) })
        rows.getJSONObject(0).put("duration_ms", 43_000)
        org.junit.Assert.assertThrows(IllegalStateException::class.java) {
            transaction {
                journal.restore(rows, mapOf(7L to 7L), mapOf(2L to 2L), mapOf(first.logId!! to first.logId!!), true)
            }
        }
        assertEquals(42_000L, journal.events("event_key=?", arrayOf("a")).single().durationMs)
        rows.getJSONObject(0).put("duration_ms", 42_000)
        val before = count("learning_events")
        transaction {
            journal.restore(rows, mapOf(7L to 7L), mapOf(2L to 2L), mapOf(first.logId!! to first.logId!!), true)
        }
        assertEquals(before, count("learning_events"))
    }

    @Test fun durationSurvivesCorrectionAndUndo() {
        val first = transaction { journal.mark("a", 7, 2, 5, 1700000000000L, false, false, durationMs = 42_000) }
        assertEquals(42_000L, first.durationMs)
        val corrected = transaction { journal.mark("a", 7, 2, 1, 1700000000999L, false, false, durationMs = 9_000) }
        // 改判只改评分，时长仍是当初那次学习的读数，不重新计时也不清零。
        assertEquals(42_000L, corrected.durationMs)
        val undone = transaction { journal.undo(entry(first)) }
        assertEquals(42_000L, undone.durationMs)
        assertEquals(42_000L, journal.events("event_key=?", arrayOf("a")).single().durationMs)
    }

    @Test fun unrecordedDurationStaysNull() {
        val event = transaction { mark("a") }
        assertNull(event.durationMs)
        assertNull(journal.events("event_key=?", arrayOf("a")).single().durationMs)
        assertNull(db.query("SELECT duration_ms FROM learning_events").single()["duration_ms"])
    }

    @Test fun restoreCarriesDurationAndTreatsMissingColumnAsUnrecorded() {
        val first = transaction { journal.mark("a", 7, 2, 5, 1700000000000L, false, false, durationMs = 42_000) }
        val rows = JSONArray(db.query("SELECT * FROM learning_events").map { JSONObject(it) })
        val selected = snapshot(7)
        transaction {
            db.execute("DELETE FROM learning_events")
            db.execute("INSERT INTO lexicon(id,headword) VALUES(77,'restored')")
            db.execute("INSERT INTO banks(id,code,name,created_at) VALUES(22,'restored','Restored',1)")
            db.execute("INSERT INTO review_log(id,lexicon_id,bank_id,grade,at) VALUES(88,77,22,5,?)", listOf(first.at))
            db.execute("INSERT INTO test_snapshots(word,state) VALUES(77,?)", listOf(ReviewHistory.encode(selected)))
            journal.restore(rows, mapOf(7L to 77L), mapOf(2L to 22L), mapOf(first.logId!! to 88L), false)
        }
        assertEquals(42_000L, journal.events("event_key=?", arrayOf("a")).single().durationMs)
        // 1.13 之前的备份没有这一列：恢复后仍是「未记录」，不是零秒。
        rows.getJSONObject(0).remove("duration_ms")
        transaction {
            db.execute("DELETE FROM learning_events")
            journal.restore(rows, mapOf(7L to 77L), mapOf(2L to 22L), mapOf(first.logId!! to 88L), false)
        }
        assertNull(journal.events("event_key=?", arrayOf("a")).single().durationMs)
    }
}
