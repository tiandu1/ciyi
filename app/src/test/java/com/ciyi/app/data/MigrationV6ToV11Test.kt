package com.ciyi.app.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager
import java.sql.SQLException

/**
 * T-04：V6–V11 各自专属迁移测试（此前只有 V2/V3/V4/V5/V12/V13/V14/V15）。
 * 每个版本从 V(N-1) 的完整链起步，单独执行 V(N) DDL，断言表/列/索引/约束/默认值；
 * 另固化 V4/V9/V14 这类 ALTER ADD COLUMN 迁移不可重跑的明确预期（重跑报错，而非假幂等）。
 */
class MigrationV6ToV11Test {

    private val connections = mutableListOf<Connection>()

    @Before fun setUp() { connections.clear() }
    @After fun tearDown() { connections.forEach { it.close() } }

    private fun newDb(): Connection =
        DriverManager.getConnection("jdbc:sqlite::memory:").also { connections += it }

    private fun installUpTo(conn: Connection, version: Int) = MigrationChainFixtures.installUpTo(conn, version)

    private fun migrate(conn: Connection, version: Int) {
        MigrationChainFixtures.exec(conn, MigrationRunner.statementsFor(version))
        MigrationChainFixtures.setUserVersion(conn, version)
    }

    private fun exec(conn: Connection, sql: String) = MigrationChainFixtures.exec(conn, sql)
    private fun count(conn: Connection, sql: String) = MigrationChainFixtures.queryInt(conn, sql)
    private fun tables(conn: Connection): Set<String> = MigrationChainFixtures.schemaFingerprint(conn).keys

    private fun columns(conn: Connection, table: String): List<String> =
        conn.createStatement().use { st ->
            st.executeQuery("PRAGMA table_info($table)").use { rs ->
                buildList { while (rs.next()) add(rs.getString(2)) }
            }
        }

    @Test fun v6CreatesLearningEventsMetaSpellLogAndStudyResume() {
        val conn = newDb()
        installUpTo(conn, 5)
        migrate(conn, 6)
        assertTrue(
            tables(conn).containsAll(setOf("learning_events", "learning_meta", "spell_log", "study_resume"))
        )
        assertEquals(
            listOf("id", "event_key", "lexicon_id", "bank_id", "kind", "grade", "at",
                "use_fsrs", "log_id", "before_json", "after_json", "audit", "revoked"),
            columns(conn, "learning_events")
        )
        assertEquals(1, count(conn, "SELECT COUNT(*) FROM sqlite_master WHERE type='index' AND name='idx_learning_log'"))
        assertEquals(1, count(conn, "SELECT COUNT(*) FROM sqlite_master WHERE type='index' AND name='idx_learning_word'"))
        exec(
            conn,
            "INSERT INTO learning_events(event_key,lexicon_id,bank_id,kind,grade,at,use_fsrs,before_json,after_json) " +
                "VALUES('k1',10,1,'REVIEW',5,1000,0,'null','null')"
        )
        assertEquals("[]", MigrationChainFixtures.queryString(conn, "SELECT audit FROM learning_events WHERE event_key='k1'"))
        assertEquals(0, count(conn, "SELECT revoked FROM learning_events WHERE event_key='k1'"))
        assertThrows(SQLException::class.java) {
            exec(
                conn,
                "INSERT INTO learning_events(event_key,lexicon_id,bank_id,kind,grade,at,use_fsrs,before_json,after_json) " +
                    "VALUES('k1',10,1,'REVIEW',5,1000,0,'null','null')"
            )
        }
        exec(conn, "INSERT INTO learning_meta(key,value) VALUES('algorithm','SM2')")
        assertThrows(SQLException::class.java) {
            exec(conn, "INSERT INTO learning_meta(key,value) VALUES('algorithm','FSRS')")
        }
        exec(conn, "INSERT INTO study_resume(scope,state) VALUES('s1','{}')")
        assertThrows(SQLException::class.java) {
            exec(conn, "INSERT INTO study_resume(scope,state) VALUES('s1','{}')")
        }
        exec(conn, "INSERT INTO spell_log(attempt_key,lexicon_id,bank_id,correct,revealed,elapsed_ms,at) VALUES('a1',10,1,1,0,500,1000)")
        assertThrows(SQLException::class.java) {
            exec(conn, "INSERT INTO spell_log(attempt_key,lexicon_id,bank_id,correct,revealed,elapsed_ms,at) VALUES('a2',10,1,2,0,500,1000)")
        }
        assertThrows(SQLException::class.java) {
            exec(conn, "INSERT INTO spell_log(attempt_key,lexicon_id,bank_id,correct,revealed,elapsed_ms,at) VALUES('a3',10,1,1,0,-1,1000)")
        }
    }

    @Test fun v7CreatesUndoStackWithEventKeyIndex() {
        val conn = newDb()
        installUpTo(conn, 6)
        migrate(conn, 7)
        assertTrue(tables(conn).contains("undo_stack"))
        assertEquals(
            listOf("seq", "lexicon_id", "bank_id", "log_id", "at", "headword", "event_key", "before_json"),
            columns(conn, "undo_stack")
        )
        assertEquals(1, count(conn, "SELECT COUNT(*) FROM sqlite_master WHERE type='index' AND name='idx_undo_event'"))
        exec(conn, "INSERT INTO undo_stack(lexicon_id,bank_id,log_id,at,headword,event_key,before_json) VALUES(10,1,1,1000,'alpha','k1','null')")
        exec(conn, "INSERT INTO undo_stack(lexicon_id,bank_id,log_id,at,headword,event_key,before_json) VALUES(11,1,2,1001,'beta','k1','null')")
        assertEquals("event_key 索引非唯一，允许改判后新旧凭据短暂共存", 2, count(conn, "SELECT COUNT(*) FROM undo_stack"))
        assertThrows(SQLException::class.java) {
            exec(conn, "INSERT INTO undo_stack(lexicon_id,bank_id,log_id,at,headword,before_json) VALUES(10,1,1,1000,'alpha',NULL)")
        }
    }

    @Test fun v8CreatesStreakMakeupsKeyedByDay() {
        val conn = newDb()
        installUpTo(conn, 7)
        migrate(conn, 8)
        assertTrue(tables(conn).contains("streak_makeups"))
        assertEquals(listOf("day", "created_at"), columns(conn, "streak_makeups"))
        exec(conn, "INSERT INTO streak_makeups(day,created_at) VALUES(20000,1000)")
        assertThrows(SQLException::class.java) {
            exec(conn, "INSERT INTO streak_makeups(day,created_at) VALUES(20000,2000)")
        }
        assertThrows(SQLException::class.java) {
            exec(conn, "INSERT INTO streak_makeups(day) VALUES(20001)")
        }
    }

    @Test fun v9AddsNullableDurationMsWithoutBackfillingOldEvents() {
        val conn = newDb()
        installUpTo(conn, 8)
        exec(
            conn,
            "INSERT INTO learning_events(event_key,lexicon_id,bank_id,kind,grade,at,use_fsrs,before_json,after_json) " +
                "VALUES('old',10,1,'REVIEW',3,1000,0,'null','null')"
        )
        migrate(conn, 9)
        assertTrue(columns(conn, "learning_events").contains("duration_ms"))
        assertNull(
            "旧事件保持 NULL，不伪造 0",
            MigrationChainFixtures.queryScalar(conn, "SELECT duration_ms FROM learning_events WHERE event_key='old'")
        )
        exec(
            conn,
            "INSERT INTO learning_events(event_key,lexicon_id,bank_id,kind,grade,at,use_fsrs,before_json,after_json,duration_ms) " +
                "VALUES('new',10,1,'REVIEW',3,2000,0,'null','null',1234)"
        )
        assertEquals(1234L, MigrationChainFixtures.queryLong(conn, "SELECT duration_ms FROM learning_events WHERE event_key='new'"))
    }

    @Test fun v10CreatesPersonalWordContentTable() {
        val conn = newDb()
        installUpTo(conn, 9)
        migrate(conn, 10)
        assertTrue(tables(conn).contains("personal_word_content"))
        assertEquals(
            listOf("lexicon_id", "meaning", "example", "example_zh", "mnemonic", "note", "updated_at"),
            columns(conn, "personal_word_content")
        )
        exec(conn, "INSERT INTO personal_word_content(lexicon_id,meaning,note,updated_at) VALUES(10,'我的释义','',5)")
        assertThrows(SQLException::class.java) {
            exec(conn, "INSERT INTO personal_word_content(lexicon_id,note,updated_at) VALUES(10,'',6)")
        }
        assertThrows(SQLException::class.java) {
            exec(conn, "INSERT INTO personal_word_content(lexicon_id,note,updated_at) VALUES(11,NULL,6)")
        }
    }

    @Test fun v11CreatesAchievementUnlocksWithConstraints() {
        val conn = newDb()
        installUpTo(conn, 10)
        migrate(conn, 11)
        assertTrue(tables(conn).contains("achievement_unlocks"))
        assertEquals(listOf("badge_id", "unlocked_at", "source"), columns(conn, "achievement_unlocks"))
        exec(conn, "INSERT INTO achievement_unlocks(badge_id,unlocked_at,source) VALUES('B1',1000,'LEARNING_HISTORY')")
        assertThrows(SQLException::class.java) {
            exec(conn, "INSERT INTO achievement_unlocks(badge_id,unlocked_at,source) VALUES('B1',2000,'PERSONAL_CHALLENGE')")
        }
        assertThrows(SQLException::class.java) {
            exec(conn, "INSERT INTO achievement_unlocks(badge_id,unlocked_at,source) VALUES('  ',1000,'LEARNING_HISTORY')")
        }
        assertThrows(SQLException::class.java) {
            exec(conn, "INSERT INTO achievement_unlocks(badge_id,unlocked_at,source) VALUES('B2',-1,'LEARNING_HISTORY')")
        }
        assertThrows(SQLException::class.java) {
            exec(conn, "INSERT INTO achievement_unlocks(badge_id,unlocked_at,source) VALUES('B3',1000,'OTHER')")
        }
    }

    @Test fun alterMigrationsRejectRerunInsteadOfPretendingIdempotent() {
        val v4 = newDb()
        installUpTo(v4, 4)
        assertThrows(SQLException::class.java) { exec(v4, MigrationV4.CREATE_V4[0]) }
        val v9 = newDb()
        installUpTo(v9, 9)
        assertThrows(SQLException::class.java) { exec(v9, MigrationV9.CREATE_V9[0]) }
        val v14 = newDb()
        installUpTo(v14, 14)
        assertThrows(SQLException::class.java) { exec(v14, MigrationV14.CREATE_V14[0]) }
    }
}
