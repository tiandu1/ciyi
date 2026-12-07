package com.ciyi.app.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager

/**
 * v11 -> v12：语境底座建表 + 旧单义项／单例句回填。
 * 验证稳定身份、幂等、排期与旧表不动、空义项不回填、source 不伪造。
 */
class MigrationV12Test {

    private lateinit var conn: Connection

    @Before
    fun setUp() {
        Class.forName("org.sqlite.JDBC")
        conn = DriverManager.getConnection("jdbc:sqlite::memory:")
        conn.createStatement().use { st ->
            (MigrationV2.CREATE_V2 + MigrationV3.CREATE_V3 + MigrationV4.CREATE_V4 +
                MigrationV5.CREATE_V5 + MigrationV6.CREATE_V6 + MigrationV7.CREATE_V7 +
                MigrationV8.CREATE_V8 + MigrationV9.CREATE_V9 + MigrationV10.CREATE_V10 +
                MigrationV11.CREATE_V11).forEach { st.execute(it) }
        }
    }

    @After
    fun tearDown() { conn.close() }

    private fun migrate() = conn.createStatement().use { st ->
        MigrationV12.CREATE_V12.forEach { st.execute(it) }
    }

    private fun count(sql: String): Int = conn.createStatement().use { st ->
        st.executeQuery(sql).use { rs -> rs.next(); rs.getInt(1) }
    }

    private fun insertWord(id: Int, headword: String, pos: String, meaning: String, example: String, exampleZh: String) {
        conn.prepareStatement(
            "INSERT INTO lexicon(id,headword,pos,meaning,example,example_zh) VALUES(?,?,?,?,?,?)"
        ).use { ps ->
            ps.setInt(1, id); ps.setString(2, headword); ps.setString(3, pos)
            ps.setString(4, meaning); ps.setString(5, example); ps.setString(6, exampleZh)
            ps.executeUpdate()
        }
    }

    @Test fun createsThreeTables() {
        migrate()
        listOf("word_senses", "sense_examples", "sense_tags").forEach { table ->
            assertEquals("$table should exist", 1, count("SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name='$table'"))
        }
    }

    @Test fun backfillsStableSenseAndExampleIdentities() {
        insertWord(10, "abandon", "v.", "放弃", "They abandoned the plan.", "他们放弃了计划。")
        insertWord(11, "bank", "n.", "银行", "", "")
        migrate()
        assertEquals(2, count("SELECT COUNT(*) FROM word_senses"))
        // 只有 abandon 有 example，所以例句仅 1 条。
        assertEquals(1, count("SELECT COUNT(*) FROM sense_examples"))
        // 义项 id 为 36 位、由 lexicon_id 派生（version 段 4000）。
        conn.createStatement().use { st ->
            st.executeQuery("SELECT id, lexicon_id, definition, pos, source FROM word_senses WHERE lexicon_id=10").use { rs ->
                assertTrue(rs.next())
                assertEquals(36, rs.getString("id").length)
                assertEquals("放弃", rs.getString("definition"))
                assertEquals("v.", rs.getString("pos"))
                assertEquals("", rs.getString("source"))
            }
        }
        // 同一词的例句引用其义项 id。
        assertEquals(1, count(
            "SELECT COUNT(*) FROM sense_examples e JOIN word_senses s ON e.sense_id=s.id WHERE s.lexicon_id=10"
        ))
    }

    @Test fun emptyMeaningGetsNoSense() {
        insertWord(20, "blank", "", "", "", "")
        migrate()
        assertEquals(0, count("SELECT COUNT(*) FROM word_senses WHERE lexicon_id=20"))
    }

    @Test fun whitespaceOnlyMeaningGetsNoSense() {
        insertWord(21, "spacey", "n.", "   ", "   ", "   ")
        migrate()
        assertEquals(0, count("SELECT COUNT(*) FROM word_senses WHERE lexicon_id=21"))
    }

    @Test fun migrationIsIdempotent() {
        insertWord(30, "carry", "v.", "搬运", "carry the box", "搬箱子")
        migrate()
        val senses = count("SELECT COUNT(*) FROM word_senses")
        val examples = count("SELECT COUNT(*) FROM sense_examples")
        migrate()
        migrate()
        assertEquals(senses, count("SELECT COUNT(*) FROM word_senses"))
        assertEquals(examples, count("SELECT COUNT(*) FROM sense_examples"))
    }

    @Test fun keepsOriginalLexiconRowsUntouched() {
        insertWord(40, "delta", "n.", "差额", "a delta of 5", "5的差额")
        val before = count("SELECT COUNT(*) FROM lexicon")
        val beforeMeaning = conn.createStatement().use { st ->
            st.executeQuery("SELECT meaning FROM lexicon WHERE id=40").use { rs -> rs.next(); rs.getString(1) }
        }
        migrate()
        assertEquals(before, count("SELECT COUNT(*) FROM lexicon"))
        assertEquals(beforeMeaning, conn.createStatement().use { st ->
            st.executeQuery("SELECT meaning FROM lexicon WHERE id=40").use { rs -> rs.next(); rs.getString(1) }
        })
    }

    @Test fun rejectsDuplicateSenseIdentity() {
        migrate()
        conn.prepareStatement(
            "INSERT INTO word_senses(id,lexicon_id,position,definition) VALUES(?,?,0,'x')"
        ).use { ps -> ps.setString(1, "aaaaaaaa-0000-4000-8000-000000000001"); ps.setInt(2, 1); ps.executeUpdate() }
        try {
            conn.prepareStatement(
                "INSERT INTO word_senses(id,lexicon_id,position,definition) VALUES(?,?,1,'y')"
            ).use { ps -> ps.setString(1, "aaaaaaaa-0000-4000-8000-000000000001"); ps.setInt(2, 2); ps.executeUpdate() }
            fail("duplicate sense id must be rejected")
        } catch (expected: java.sql.SQLException) { /* PRIMARY KEY 冲突 */ }
    }

    @Test fun rejectsNonUuidSenseIdentity() {
        migrate()
        try {
            conn.prepareStatement("INSERT INTO word_senses(id,lexicon_id,position) VALUES('short',1,0)")
                .use { it.executeUpdate() }
            fail("36-char CHECK must reject a short id")
        } catch (expected: java.sql.SQLException) { /* CHECK 约束 */ }
    }

    @Test fun rejectsEmptyTag() {
        migrate()
        conn.prepareStatement("INSERT INTO word_senses(id,lexicon_id,position) VALUES(?,?,0)")
            .use { ps -> ps.setString(1, "bbbbbbbb-0000-4000-8000-000000000002"); ps.setInt(2, 5); ps.executeUpdate() }
        try {
            conn.prepareStatement("INSERT INTO sense_tags(sense_id,tag) VALUES(?,'  ')")
                .use { ps -> ps.setString(1, "bbbbbbbb-0000-4000-8000-000000000002"); ps.executeUpdate() }
            fail("blank tag must be rejected by CHECK")
        } catch (expected: java.sql.SQLException) { /* trim 长度 CHECK */ }
    }
}
