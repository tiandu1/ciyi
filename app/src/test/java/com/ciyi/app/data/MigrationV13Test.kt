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
 * v12 -> v13：语境独立回忆事件子表。与整词排期解耦，event_key 幂等，约束与索引生效。
 */
class MigrationV13Test {

    private lateinit var conn: Connection

    @Before
    fun setUp() {
        Class.forName("org.sqlite.JDBC")
        conn = DriverManager.getConnection("jdbc:sqlite::memory:")
        conn.createStatement().use { st ->
            (MigrationV2.CREATE_V2 + MigrationV3.CREATE_V3 + MigrationV4.CREATE_V4 +
                MigrationV5.CREATE_V5 + MigrationV6.CREATE_V6 + MigrationV7.CREATE_V7 +
                MigrationV8.CREATE_V8 + MigrationV9.CREATE_V9 + MigrationV10.CREATE_V10 +
                MigrationV11.CREATE_V11 + MigrationV12.CREATE_V12).forEach { st.execute(it) }
        }
    }

    @After
    fun tearDown() { conn.close() }

    private fun migrate() = conn.createStatement().use { st ->
        MigrationV13.CREATE_V13.forEach { st.execute(it) }
    }

    private fun count(sql: String): Int = conn.createStatement().use { st ->
        st.executeQuery(sql).use { rs -> rs.next(); rs.getInt(1) }
    }

    private fun insertRecall(key: String, senseId: String, grade: Int, duration: Long = 0, revoked: Int = 0) {
        conn.prepareStatement(
            "INSERT INTO sense_recall_events(event_key,sense_id,lexicon_id,grade,at,duration_ms,revoked) VALUES(?,?,?,?,?,?,?)"
        ).use { ps ->
            ps.setString(1, key); ps.setString(2, senseId); ps.setLong(3, 10); ps.setInt(4, grade)
            ps.setLong(5, 1000L); ps.setLong(6, duration); ps.setInt(7, revoked); ps.executeUpdate()
        }
    }

    @Test fun createsTableAndIndexes() {
        migrate()
        assertEquals(1, count("SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name='sense_recall_events'"))
        assertEquals(2, count(
            "SELECT COUNT(*) FROM sqlite_master WHERE type='index' AND tbl_name='sense_recall_events' AND name LIKE 'idx_sense_recall%'"
        ))
    }

    @Test fun eventKeyIsUniqueForIdempotency() {
        migrate()
        insertRecall("k1", "sense-aaaaaaaa-0000-4000-8000-000000000001", 5)
        try {
            insertRecall("k1", "sense-bbbbbbbb-0000-4000-8000-000000000002", 3)
            fail("duplicate event_key must be rejected")
        } catch (expected: java.sql.SQLException) { /* UNIQUE */ }
        assertEquals(1, count("SELECT COUNT(*) FROM sense_recall_events"))
    }

    @Test fun rejectsNegativeDuration() {
        migrate()
        try {
            insertRecall("k1", "sense-x", 5, duration = -1)
            fail("negative duration_ms must be rejected")
        } catch (expected: java.sql.SQLException) { /* CHECK */ }
    }

    @Test fun rejectsInvalidRevoked() {
        migrate()
        try {
            insertRecall("k1", "sense-x", 5, revoked = 2)
            fail("revoked must be 0 or 1")
        } catch (expected: java.sql.SQLException) { /* CHECK */ }
    }

    @Test fun revokeMarksWithoutDeleting() {
        migrate()
        insertRecall("k1", "sense-x", 5)
        conn.prepareStatement("UPDATE sense_recall_events SET revoked=1 WHERE event_key='k1'")
            .use { it.executeUpdate() }
        assertEquals(1, count("SELECT COUNT(*) FROM sense_recall_events"))
        assertEquals(1, count("SELECT COUNT(*) FROM sense_recall_events WHERE revoked=1"))
    }

    @Test fun upgradeIsAdditiveKeepsSensesTables() {
        conn.createStatement().use { it.execute(
            "INSERT INTO lexicon(id,headword,pos,meaning,example) VALUES(10,'abandon','v.','放弃','x')"
        ) }
        val sensesBefore = count("SELECT COUNT(*) FROM word_senses")
        migrate()
        // V13 只增子表，不动 word_senses/sense_examples/sense_tags。
        assertEquals(sensesBefore, count("SELECT COUNT(*) FROM word_senses"))
        assertEquals(1, count("SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name='sense_tags'"))
    }

    @Test fun migrationIsIdempotent() {
        migrate()
        migrate()
        assertEquals(1, count("SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name='sense_recall_events'"))
    }

    @Test fun independentFromProgressAndLearningEvents() {
        migrate()
        insertRecall("k1", "sense-x", 5)
        // 义项回忆不改整词排期：progress 与 learning_events 保持空。
        assertEquals(0, count("SELECT COUNT(*) FROM progress"))
        assertEquals(0, count("SELECT COUNT(*) FROM learning_events"))
        assertTrue(count("SELECT COUNT(*) FROM sense_recall_events") == 1)
    }
}
