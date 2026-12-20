package com.ciyi.app.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.Assert.assertThrows
import java.sql.Connection
import java.sql.DriverManager

/**
 * v14 -> v15：词级标签表。复合主键去重、trim 后非空约束、标签频次/按标签查词的形状。
 */
class MigrationV15Test {

    private lateinit var conn: Connection

    @Before
    fun setUp() {
        Class.forName("org.sqlite.JDBC")
        conn = DriverManager.getConnection("jdbc:sqlite::memory:")
        // T-05：夹具改为完整链 V2..V14 + 代表性旧数据，再执行 V15。
        MigrationChainFixtures.installUpTo(conn, 14)
        MigrationChainFixtures.exec(conn, listOf(
            "INSERT INTO lexicon(id,headword,meaning) VALUES(10,'alpha','a')",
            "INSERT INTO lexicon(id,headword,meaning) VALUES(11,'beta','b')",
            "INSERT INTO bank_words(bank_id,lexicon_id,ord) VALUES(1,10,1)",
            "INSERT INTO progress(lexicon_id,state,ease,interval_days,reps,lapses,due_at) VALUES(10,2,2.5,4,2,0,5000)",
            "INSERT INTO review_log(id,lexicon_id,bank_id,grade,at) VALUES(1,10,1,3,1000)",
            "INSERT INTO learning_events(event_key,lexicon_id,bank_id,kind,grade,at,use_fsrs,log_id,before_json,after_json) " +
                "VALUES('k1',10,1,'REVIEW',3,1000,0,1,'null','null')",
            "INSERT INTO undo_stack(lexicon_id,bank_id,log_id,at,headword,event_key,before_json) " +
                "VALUES(10,1,1,1000,'alpha','k1','null')",
            "INSERT INTO folder_items(folder_id,lexicon_id,created_at) VALUES(1,11,1000)"
        ))
        conn.createStatement().use { st -> MigrationV15.CREATE_V15.forEach { st.execute(it) } }
    }

    @After
    fun tearDown() { conn.close() }

    private fun exec(sql: String) = conn.createStatement().use { it.execute(sql) }
    private fun count(sql: String): Int = conn.createStatement().use { st ->
        st.executeQuery(sql).use { rs -> rs.next(); rs.getInt(1) }
    }

    @Test fun migrationIsIdempotent() {
        // CREATE TABLE IF NOT EXISTS：再跑一遍不报错、不重建。
        conn.createStatement().use { st -> MigrationV15.CREATE_V15.forEach { st.execute(it) } }
        assertEquals(1, count("SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name='word_tags'"))
    }

    @Test fun duplicateLexiconTagIsRejectedByPrimaryKey() {
        exec("INSERT INTO word_tags(lexicon_id,tag) VALUES(10,'高频')")
        assertThrows(java.sql.SQLException::class.java) {
            exec("INSERT INTO word_tags(lexicon_id,tag) VALUES(10,'高频')")
        }
        // 同词不同标签、同标签不同词都允许
        exec("INSERT INTO word_tags(lexicon_id,tag) VALUES(10,'易混')")
        exec("INSERT INTO word_tags(lexicon_id,tag) VALUES(11,'高频')")
        assertEquals(3, count("SELECT COUNT(*) FROM word_tags"))
    }

    @Test fun ignoreConflictSupportsBatchAdd() {
        exec("INSERT OR IGNORE INTO word_tags(lexicon_id,tag) VALUES(10,'t')")
        exec("INSERT OR IGNORE INTO word_tags(lexicon_id,tag) VALUES(10,'t')")
        assertEquals(1, count("SELECT COUNT(*) FROM word_tags"))
    }

    @Test fun blankOrWhitespaceTagIsRejected() {
        assertThrows(java.sql.SQLException::class.java) {
            exec("INSERT INTO word_tags(lexicon_id,tag) VALUES(10,'')")
        }
        assertThrows(java.sql.SQLException::class.java) {
            exec("INSERT INTO word_tags(lexicon_id,tag) VALUES(10,'   ')")
        }
    }

    @Test fun tagsOrderedByFrequencyThenName() {
        exec("INSERT INTO word_tags(lexicon_id,tag) VALUES(10,'常')")
        exec("INSERT INTO word_tags(lexicon_id,tag) VALUES(11,'常')")
        exec("INSERT INTO word_tags(lexicon_id,tag) VALUES(10,'罕')")
        // allTags 的形状：GROUP BY tag ORDER BY COUNT(*) DESC, tag
        val ordered = conn.createStatement().use { st ->
            st.executeQuery("SELECT tag FROM word_tags GROUP BY tag ORDER BY COUNT(*) DESC, tag")
                .use { rs -> generateSequence { if (rs.next()) rs.getString(1) else null }.toList() }
        }
        assertEquals(listOf("常", "罕"), ordered)
    }

    @Test fun wordsUnderTagOrderedByHeadword() {
        exec("INSERT INTO lexicon(id,headword,meaning) VALUES(12,'zebra','z')")
        exec("INSERT INTO lexicon(id,headword,meaning) VALUES(13,'apple','a')")
        exec("INSERT INTO word_tags(lexicon_id,tag) VALUES(12,'x')")
        exec("INSERT INTO word_tags(lexicon_id,tag) VALUES(13,'x')")
        // lexiconIdsByTag 的形状：JOIN lexicon ORDER BY headword
        val ids = conn.createStatement().use { st ->
            val ps = st.connection.prepareStatement(
                "SELECT wt.lexicon_id FROM word_tags wt JOIN lexicon l ON l.id=wt.lexicon_id WHERE wt.tag=? ORDER BY l.headword"
            )
            ps.setString(1, "x")
            ps.executeQuery().use { rs -> generateSequence { if (rs.next()) rs.getLong(1) else null }.toList() }
        }
        assertEquals(listOf(13L, 12L), ids)
    }

    @Test fun v15OnCompleteChainKeepsExistingRowsUntouched() {
        assertEquals(2, count("SELECT COUNT(*) FROM lexicon"))
        assertEquals(1, count("SELECT COUNT(*) FROM progress"))
        assertEquals(1, count("SELECT COUNT(*) FROM review_log"))
        assertEquals(1, count("SELECT COUNT(*) FROM learning_events"))
        assertEquals(1, count("SELECT COUNT(*) FROM undo_stack"))
        assertEquals(1, count("SELECT COUNT(*) FROM folder_items"))
        assertEquals(0, count("SELECT COUNT(*) FROM word_tags"))
        assertEquals(5000L, (scalar("SELECT due_at FROM progress WHERE lexicon_id=10") as Number).toLong())
        assertEquals("alpha", scalar("SELECT headword FROM lexicon WHERE id=10"))
        assertEquals(1, count("SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name='word_tags'"))
    }

    private fun scalar(sql: String): Any? = conn.createStatement().use { st ->
        st.executeQuery(sql).use { rs -> rs.next(); rs.getObject(1) }
    }

    @Test fun tagIndexExists() {
        assertEquals(1, count("SELECT COUNT(*) FROM sqlite_master WHERE type='index' AND name='idx_word_tags_tag'"))
    }
}
