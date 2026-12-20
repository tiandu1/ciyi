package com.ciyi.app.data

import com.ciyi.app.core.BatchKind
import com.ciyi.app.core.BatchRequest
import com.ciyi.app.core.Sm2
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager

/**
 * T9（U-05）：撤销与周边状态交叉——今日目标/今日次数回退、算法切换锚点、批量槽与评分栈互不清除。
 */
class UndoCrossStateTest {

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

    private fun mark(key: String, grade: Int, at: Long) =
        WordRepository.CardMark(key, 10L, 1L, grade, at, practice = false)

    private fun todayWordIds(): Set<Long> =
        DailyGoalStore(db).wordIdsByDay(0, 0L, Long.MAX_VALUE).values.flatten().toSet()

    private fun todayCounts(bankId: Long, now: Long): Pair<Int, Int> {
        val row = db.query(TodayCountsQuery.sql(false), TodayCountsQuery.args(bankId, 0, now).toList()).single()
        val values = row.values.toList()
        return ((values[0] as? Number)?.toInt() ?: 0) to ((values[1] as? Number)?.toInt() ?: 0)
    }

    @Test fun undoLatestMarkRollsBackTodayGoalAndTodayCounts() {
        val now = 1_700_000_000_000L
        db.tx { store.saveStudy("s1", "A", listOf(mark("k1", Sm2.GRADE_GOOD, now))) }
        assertTrue("标记后今日目标计入该词", 10L in todayWordIds())
        assertEquals(1 to 0, todayCounts(1L, now))

        db.tx { store.undoLatestMark() }
        assertFalse("撤销后今日已学回退", 10L in todayWordIds())
        assertEquals("撤销后今日计数回退", 0 to 0, todayCounts(1L, now))
        assertEquals(0, UndoStack(db).count())
    }

    @Test fun undoOfOldReviewKeepsSwitchAnchorAndAlgorithm() {
        val t = 1_000_000L
        db.tx { store.saveStudy("s1", "A", listOf(mark("k1", Sm2.GRADE_GOOD, t))) }
        db.tx {
            db.execute("INSERT OR REPLACE INTO learning_meta(key,value) VALUES('algorithm','FSRS')")
            journalOf(db).append(10L, -1L, ReviewHistory.Kind.SWITCH, useFsrs = true, at = t + 1000)
        }
        assertEquals(2, db.int("SELECT COUNT(*) AS n FROM learning_events"))

        val result = db.tx { store.undoLatestMark() }!!
        assertNull(result.restoredGrade)
        val events = journalOf(db).events("lexicon_id=?", arrayOf("10"))
        assertEquals("事件流保留 SWITCH 锚点", 2, events.size)
        assertEquals(ReviewHistory.Kind.REVIEW, events.first().kind)
        assertTrue("旧 REVIEW 被撤销", events.first().revoked)
        assertEquals(ReviewHistory.Kind.SWITCH, events.last().kind)
        assertFalse("SWITCH 锚点不受撤销影响", events.last().revoked)
        assertEquals(
            "算法切换不回退",
            "FSRS",
            db.query("SELECT value FROM learning_meta WHERE key='algorithm'").single()["value"]
        )
        assertEquals(0, db.int("SELECT COUNT(*) AS n FROM review_log"))
        assertEquals("进度等于重放尾部状态", events.last().after, snapshotOfProgress(db, 10L))
        assertEquals(0, UndoStack(db).count())
    }

    @Test fun markUndoStackAndBatchUndoSlotAreIndependent() {
        db.tx {
            store.saveStudy("s1", "A", listOf(mark("k1", Sm2.GRADE_GOOD, 1000L)))
            BatchEditStore(db).apply(BatchRequest(BatchKind.TAG_ADD, listOf(10L), tag = "t"))
        }
        assertEquals(1, UndoStack(db).count())
        assertTrue(BatchEditStore(db).hasPendingUndo())

        db.tx { store.undoLatestMark() }
        assertEquals(0, UndoStack(db).count())
        assertTrue("评分撤销不清批量槽", BatchEditStore(db).hasPendingUndo())

        db.tx { store.saveStudy("s1", "B", listOf(mark("k2", Sm2.GRADE_GOOD, 2000L))) }
        db.tx { BatchEditStore(db).undoLast() }
        assertEquals("批量撤销不清评分撤销栈", 1, UndoStack(db).count())
        assertFalse(BatchEditStore(db).hasPendingUndo())
    }
}
