package com.ciyi.app.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager

/**
 * T-08：带真实数据的 v11 库逐级升级到 v15 后，直接调用产品查询代码（不重打 SQL）：
 * snapshotOfProgress / LearningJournal.events / UndoStack.count / DailyGoalStore / AlgorithmState / PendingSettingsStore。
 */
class MigrationProductQueryTest {

    private lateinit var conn: Connection

    private val afterSnapshot = ProgressSnapshot(
        state = 2, ease = 2.5, intervalDays = 3, reps = 2, lapses = 0,
        dueAt = 5000, lastReviewAt = 4000, lastGrade = 3,
        fsrsState = 2, fsrsStability = 4.5, fsrsDifficulty = 5.5, fsrsIntervalDays = 3,
        fsrsLastReviewAt = 4000, sm2State = 2, sm2IntervalDays = 3
    )

    @Before fun setUp() {
        conn = DriverManager.getConnection("jdbc:sqlite::memory:")
        MigrationChainFixtures.installUpTo(conn, 11)
        val afterJson = ReviewHistory.encode(afterSnapshot)
        MigrationChainFixtures.exec(conn, listOf(
            "INSERT INTO banks(id,code,name,builtin,version,created_at) VALUES(1,'cet4','四级',1,1,1000)",
            "INSERT INTO lexicon(id,headword,phonetic,pos,meaning,example,example_zh,mnemonic,tier) " +
                "VALUES(10,'alpha','/a/','n.','释义','example','例句','记忆',1)",
            "INSERT INTO bank_words(bank_id,lexicon_id,ord) VALUES(1,10,1)",
            "INSERT INTO progress(lexicon_id,state,ease,interval_days,reps,lapses,due_at,last_review_at,last_grade," +
                "fsrs_state,fsrs_stability,fsrs_difficulty,fsrs_interval_days,fsrs_last_review_at,sm2_state,sm2_interval_days) " +
                "VALUES(10,2,2.5,3,2,0,5000,4000,3,2,4.5,5.5,3,4000,2,3)",
            "INSERT INTO review_log(id,lexicon_id,bank_id,grade,prev_state,prev_interval,new_interval,ease,at) " +
                "VALUES(1,10,1,3,0,0,3,2.5,4000)",
            "INSERT INTO learning_meta(key,value) VALUES('algorithm','SM2')",
            "INSERT INTO learning_events(id,event_key,lexicon_id,bank_id,kind,grade,at,use_fsrs,log_id," +
                "before_json,after_json,audit,revoked,duration_ms) " +
                "VALUES(1,'k1',10,1,'REVIEW',3,4000,0,1,'null','$afterJson','[]',0,NULL)",
            "INSERT INTO undo_stack(lexicon_id,bank_id,log_id,at,headword,event_key,before_json) " +
                "VALUES(10,1,1,4000,'alpha','k1','null')",
            "INSERT INTO spell_log(attempt_key,lexicon_id,bank_id,correct,revealed,elapsed_ms,at) " +
                "VALUES('a1',10,1,1,0,600,4100)"
        ))
        conn.autoCommit = false
        try {
            MigrationRunner.upgrade(11, 15, { MigrationChainFixtures.exec(conn, it) })
            MigrationChainFixtures.setUserVersion(conn, 15)
            conn.commit()
        } catch (e: Throwable) {
            conn.rollback()
            throw e
        } finally {
            conn.autoCommit = true
        }
    }

    @After fun tearDown() { conn.close() }

    @Test fun upgradedDatabaseSupportsProductQueriesOutOfTheBox() {
        val db = JdbcJournalDatabase(conn)
        assertEquals(15, MigrationChainFixtures.userVersion(conn))
        assertEquals(afterSnapshot, snapshotOfProgress(db, 10L))
        val events = journalOf(db).events("lexicon_id=?", arrayOf("10"))
        assertEquals(1, events.size)
        assertEquals("k1", events.single().key)
        assertEquals(3, events.single().grade)
        assertEquals(4000L, events.single().at)
        assertEquals(afterSnapshot, events.single().after)
        assertEquals(1, UndoStack(db).count())
        assertEquals(AlgoMode.SM2, AlgorithmState.of(db))
        assertTrue(PendingSettingsStore(db).recovery(null) is PendingSettingsStore.Recovery.None)
        val dayWords = DailyGoalStore(db).wordIdsByDay(0, 0L, Long.MAX_VALUE)
        assertEquals(1, dayWords.values.count { 10L in it })
    }

    @Test fun newV15TablesAreWritableThroughProductStoresAfterUpgrade() {
        val db = JdbcJournalDatabase(conn)
        db.tx {
            db.execute("INSERT OR IGNORE INTO word_tags(lexicon_id,tag) VALUES(?,?)", listOf(10L, "高频"))
            BatchEditStore(db).apply(com.ciyi.app.core.BatchRequest(
                com.ciyi.app.core.BatchKind.TAG_ADD, listOf(10L), tag = "易混"
            ))
            PendingSettingsStore(db).stage(
                PendingImportedSettings.create("p1", org.json.JSONObject().put("coreOnly", true), -1L)
            )
        }
        assertEquals(1, db.int("SELECT COUNT(*) AS n FROM word_tags WHERE lexicon_id=CAST(? AS INTEGER) AND tag=?", 10, "高频"))
        assertEquals(1, db.int("SELECT COUNT(*) AS n FROM word_tags WHERE lexicon_id=CAST(? AS INTEGER) AND tag=?", 10, "易混"))
        val recovery = PendingSettingsStore(db).recovery(null)
        assertTrue(recovery is PendingSettingsStore.Recovery.Apply)
    }
}
