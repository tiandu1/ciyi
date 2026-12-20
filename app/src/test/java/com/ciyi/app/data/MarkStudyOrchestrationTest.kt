package com.ciyi.app.data

import com.ciyi.app.core.Sm2
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager

/**
 * T9（U-01/U-02）：WordRepository.saveStudy / undoLatestMark / discardLatestMark /
 * importLegacyUndoStack 的编排语义（seam：MarkStudyStore，接收 JournalDatabase 真实 SQLite）。
 */
class MarkStudyOrchestrationTest {

    private lateinit var conn: Connection
    private lateinit var db: JdbcJournalDatabase
    private lateinit var store: MarkStudyStore

    @Before fun setUp() {
        conn = DriverManager.getConnection("jdbc:sqlite::memory:")
        db = JdbcJournalDatabase(conn)
        db.schema()
        db.execute("INSERT INTO lexicon(id,headword,meaning) VALUES(10,'alpha','a')")
        db.execute("INSERT INTO bank_words(bank_id,lexicon_id,ord) VALUES(1,10,1)")
        db.execute("INSERT INTO learning_meta(key,value) VALUES('algorithm','SM2')")
        store = MarkStudyStore(db)
    }

    @After fun tearDown() { conn.close() }

    private fun mark(key: String = "k1", grade: Int = Sm2.GRADE_GOOD, at: Long = 1000L) =
        WordRepository.CardMark(key, 10L, 1L, grade, at, practice = false)

    private fun events() = journalOf(db).events("lexicon_id=?", arrayOf("10"))

    @Test fun saveStudyFirstMarkWritesEventResumeAndUndoEntry() {
        val returned = db.tx { store.saveStudy("s1", "{\"p\":1}", listOf(mark())) }
        assertEquals(1, returned.size)
        assertEquals("k1", returned.single().key)
        assertEquals(1, db.int("SELECT COUNT(*) AS n FROM learning_events"))
        assertEquals(1, db.int("SELECT COUNT(*) AS n FROM review_log"))
        val entry = UndoStack(db).peek()!!
        assertEquals(10L, entry.lexiconId)
        assertEquals(1L, entry.bankId)
        assertEquals(returned.single().logId, entry.logId)
        assertEquals(1000L, entry.at)
        assertEquals("alpha", entry.headword)
        assertEquals("k1", entry.eventKey)
        assertNull(entry.before)
        assertEquals(
            "{\"p\":1}",
            db.query("SELECT state FROM study_resume WHERE scope=?", listOf("s1")).single()["state"]
        )
        assertEquals(1, db.int("SELECT COUNT(*) AS n FROM progress WHERE lexicon_id=CAST(? AS INTEGER)", 10L))
    }

    @Test fun duplicateSameGradeSubmissionDoesNotPushAnotherCredential() {
        db.tx { store.saveStudy("s1", "A", listOf(mark(at = 1000L))) }
        val second = db.tx { store.saveStudy("s1", "B", listOf(mark(at = 2000L))) }
        assertEquals("同档重复提交返回旧的已提交事件", 1000L, second.single().at)
        assertEquals(1, db.int("SELECT COUNT(*) AS n FROM learning_events"))
        assertEquals(1, UndoStack(db).count())
        val top = UndoStack(db).peek()!!
        assertEquals("k1", top.eventKey)
        assertEquals("凭据仍指向真正写库的那次", 1000L, top.at)
        assertEquals(
            "续读状态仍更新",
            "B",
            db.query("SELECT state FROM study_resume WHERE scope=?", listOf("s1")).single()["state"]
        )
    }

    @Test fun undoLatestMarkRevokesEventRestoresProgressAndClearsCredential() {
        db.tx { store.saveStudy("s1", "A", listOf(mark())) }
        val result = db.tx { store.undoLatestMark() }!!
        assertNull("整条撤销没有回档档位", result.restoredGrade)
        assertEquals("k1", result.entry.eventKey)
        assertEquals(0, UndoStack(db).count())
        val event = events().single()
        assertTrue(event.revoked)
        assertNull(event.logId)
        assertEquals(0, db.int("SELECT COUNT(*) AS n FROM review_log"))
        assertEquals(0, db.int("SELECT COUNT(*) AS n FROM progress"))
        assertNull("空栈返回 null", db.tx { store.undoLatestMark() })
    }

    @Test fun correctionUndoRevertsOnlyThatCorrectionAndKeepsCredentialThenWholeUndo() {
        db.tx { store.saveStudy("s1", "A", listOf(mark(grade = Sm2.GRADE_HARD, at = 1000L))) }
        val corrected = db.tx { store.saveStudy("s1", "B", listOf(mark(grade = Sm2.GRADE_GOOD, at = 2000L))) }
        assertEquals("改判保留原事件时间，只把审计时间记为 2000", 1000L, corrected.single().at)
        assertTrue(corrected.single().audit.contains("\"at\":2000"))
        assertEquals(1, events().size)
        assertEquals(Sm2.GRADE_GOOD, events().single().grade)
        assertEquals("同一事件的凭据只保留栈顶一份", 1, UndoStack(db).count())

        val firstUndo = db.tx { store.undoLatestMark() }!!
        assertEquals("撤回改判只回到改判前档位", Sm2.GRADE_HARD, firstUndo.restoredGrade)
        assertEquals(Sm2.GRADE_HARD, events().single().grade)
        assertFalse(events().single().revoked)
        assertEquals("原凭据仍欠一次整条撤销", 1, UndoStack(db).count())
        assertEquals("k1", UndoStack(db).peek()!!.eventKey)

        val secondUndo = db.tx { store.undoLatestMark() }!!
        assertNull("再撤一次才是整条撤销", secondUndo.restoredGrade)
        assertTrue(events().single().revoked)
        assertEquals(0, UndoStack(db).count())
    }

    @Test fun discardLatestMarkMovesOnlyTheCredential() {
        db.tx { store.saveStudy("s1", "A", listOf(mark())) }
        val entry = db.tx { store.discardLatestMark() }!!
        assertEquals("k1", entry.eventKey)
        assertEquals(0, UndoStack(db).count())
        assertEquals(1, events().size)
        assertFalse("丢弃不动事件评分", events().single().revoked)
        assertEquals(1, db.int("SELECT COUNT(*) AS n FROM review_log"))
        assertEquals(1, db.int("SELECT COUNT(*) AS n FROM progress"))
        assertNull(db.tx { store.discardLatestMark() })
    }

    @Test fun undoFailureRollsBackAndLeavesStackAndEventIntact() {
        db.tx { store.saveStudy("s1", "A", listOf(mark())) }
        // 模拟外部把进度改掉：撤销守卫应拒绝「进度已发生变化，请重新载入后再操作」。
        db.execute("UPDATE progress SET reps=reps+1 WHERE lexicon_id=?", listOf(10L))
        val before = UndoStack(db).peek()
        var message: String? = null
        db.rollbackAlways {
            try {
                store.undoLatestMark()
            } catch (e: IllegalStateException) {
                message = e.message
            }
        }
        assertEquals("进度已发生变化，请重新载入后再操作", message)
        assertEquals(1, UndoStack(db).count())
        assertEquals(before, UndoStack(db).peek())
        assertFalse(events().single().revoked)
        assertEquals(1, db.int("SELECT COUNT(*) AS n FROM review_log"))
    }

    @Test fun importLegacyUndoStackFillsOnlyEmptyStackAndKeepsLatestMax() {
        val legacy = JSONArray()
        for (i in 1..22) {
            legacy.put(
                JSONObject()
                    .put("lexicon_id", 10).put("bank_id", 1).put("log_id", i).put("at", i.toLong())
                    .put("headword", "w$i").put("before", JSONObject.NULL).put("event_key", JSONObject.NULL)
            )
        }
        val imported = db.tx { store.importLegacyUndoStack(legacy.toString()) }
        assertEquals(UndoStack.MAX, imported)
        assertEquals(20, UndoStack(db).count())
        assertEquals("takeLast(20) 保留最新 20 条", "w22", UndoStack(db).peek()!!.headword)

        val another = JSONArray().put(
            JSONObject()
                .put("lexicon_id", 10).put("bank_id", 1).put("log_id", 99).put("at", 99L)
                .put("headword", "other").put("before", JSONObject.NULL).put("event_key", JSONObject.NULL)
        )
        assertEquals("栈非空时不动", 0, db.tx { store.importLegacyUndoStack(another.toString()) })
        assertEquals(20, UndoStack(db).count())
        assertEquals("w22", UndoStack(db).peek()!!.headword)
        assertEquals(0, db.tx { store.importLegacyUndoStack("not json") })
        assertEquals(0, db.tx { store.importLegacyUndoStack(null) })
    }

    @Test fun importLegacyUndoStackImportsIntoEmptyStackAndPreservesSnapshot() {
        val legacy = JSONArray().put(
            JSONObject()
                .put("lexicon_id", 10).put("bank_id", 1).put("log_id", 5).put("at", 777L)
                .put("headword", "alpha").put("event_key", "legacy-k")
                .put(
                    "before",
                    JSONObject()
                        .put("state", 1).put("ease", 2.3).put("interval_days", 2).put("reps", 1)
                        .put("lapses", 0).put("due_at", 900L).put("last_review_at", 700L).put("last_grade", 1)
                )
        )
        assertEquals(1, db.tx { store.importLegacyUndoStack(legacy.toString()) })
        val entry = UndoStack(db).peek()!!
        assertEquals(10L, entry.lexiconId)
        assertEquals("legacy-k", entry.eventKey)
        assertEquals(1, entry.before!!.state)
        assertEquals(2, entry.before!!.intervalDays)
    }

    @Test fun orchestrationRequiresAnOpenTransaction() {
        assertThrows(IllegalStateException::class.java) { store.saveStudy("s1", "A", listOf(mark())) }
        assertThrows(IllegalStateException::class.java) { store.undoLatestMark() }
        assertThrows(IllegalStateException::class.java) { store.discardLatestMark() }
        val legacy = JSONArray().put(
            JSONObject()
                .put("lexicon_id", 10).put("bank_id", 1).put("log_id", 1).put("at", 1L)
                .put("headword", "alpha").put("before", JSONObject.NULL).put("event_key", JSONObject.NULL)
        )
        assertThrows(IllegalStateException::class.java) { store.importLegacyUndoStack(legacy.toString()) }
        assertEquals(0, db.int("SELECT COUNT(*) AS n FROM learning_events"))
    }
}
