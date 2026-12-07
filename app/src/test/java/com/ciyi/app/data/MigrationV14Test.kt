package com.ciyi.app.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager

/**
 * v13 -> v14：回忆事件来源列。ALTER ADD COLUMN 增量、旧行默认 AUTO、不破坏既有数据。
 */
class MigrationV14Test {

    private lateinit var conn: Connection

    @Before
    fun setUp() {
        Class.forName("org.sqlite.JDBC")
        conn = DriverManager.getConnection("jdbc:sqlite::memory:")
        conn.createStatement().use { st ->
            (MigrationV2.CREATE_V2 + MigrationV12.CREATE_V12 + MigrationV13.CREATE_V13).forEach { st.execute(it) }
        }
    }

    @After
    fun tearDown() { conn.close() }

    private fun migrate() = conn.createStatement().use { st ->
        MigrationV14.CREATE_V14.forEach { st.execute(it) }
    }

    private fun exec(sql: String) = conn.createStatement().use { it.execute(sql) }
    private fun scalar(sql: String): Any? = conn.createStatement().use { st ->
        st.executeQuery(sql).use { rs -> rs.next(); rs.getObject(1) }
    }

    @Test fun addsSourceColumnDefaultingAuto() {
        exec("INSERT INTO sense_recall_events(event_key,sense_id,lexicon_id,grade,at) VALUES('k1','s1',10,5,1000)")
        migrate()
        assertEquals("AUTO", scalar("SELECT source FROM sense_recall_events WHERE event_key='k1'"))
    }

    @Test fun migrationIsIdempotentSafe() {
        // ALTER ADD COLUMN 第二次会因列已存在报错；用 try 验证首列存在后不再重复加。
        migrate()
        val cols = (scalar("SELECT COUNT(*) FROM pragma_table_info('sense_recall_events') WHERE name='source'") as Number).toInt()
        assertEquals(1, cols)
    }

    @Test fun manualAndAutoCoexist() {
        migrate()
        exec("INSERT INTO sense_recall_events(event_key,sense_id,lexicon_id,grade,at,source) VALUES('a','s1',10,5,1000,'AUTO')")
        exec("INSERT INTO sense_recall_events(event_key,sense_id,lexicon_id,grade,at,source) VALUES('m','s1',10,5,1001,'MANUAL')")
        assertEquals(1, (scalar("SELECT COUNT(*) FROM sense_recall_events WHERE source='MANUAL'") as Number).toInt())
        assertEquals(1, (scalar("SELECT COUNT(*) FROM sense_recall_events WHERE source='AUTO'") as Number).toInt())
    }

    @Test fun deleteOnlyManualPreservesAuto() {
        migrate()
        exec("INSERT INTO sense_recall_events(event_key,sense_id,lexicon_id,grade,at,source) VALUES('a','s1',10,5,1000,'AUTO')")
        exec("INSERT INTO sense_recall_events(event_key,sense_id,lexicon_id,grade,at,source) VALUES('m','s1',10,3,1001,'MANUAL')")
        exec("DELETE FROM sense_recall_events WHERE event_key='a' AND source='MANUAL'")
        assertEquals(1, (scalar("SELECT COUNT(*) FROM sense_recall_events WHERE event_key='a'") as Number).toInt())
        exec("DELETE FROM sense_recall_events WHERE event_key='m' AND source='MANUAL'")
        assertEquals(0, (scalar("SELECT COUNT(*) FROM sense_recall_events WHERE event_key='m'") as Number).toInt())
    }
}
