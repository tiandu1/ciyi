package com.ciyi.app.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager

/**
 * v3 -> v4 只给 progress 增加 FSRS 状态列与 SM-2 镜像列。
 * 用真实 SQLite（JDBC）执行同一份 DDL，校验旧行原样保留、新列默认值正确。
 */
class MigrationV4Test {

    private lateinit var conn: Connection

    @Before
    fun setUp() {
        Class.forName("org.sqlite.JDBC")
        conn = DriverManager.getConnection("jdbc:sqlite::memory:")
        conn.createStatement().use { st ->
            MigrationV2.CREATE_V2.forEach { st.execute(it) }
            MigrationV3.CREATE_V3.forEach { st.execute(it) }
            st.execute(
                "INSERT INTO banks(id,code,name,builtin,version,created_at) VALUES(1,'cet4','四级',1,1,0)"
            )
            st.execute(
                "INSERT INTO lexicon(id,headword,phonetic,pos,meaning,example,example_zh,mnemonic,tier) " +
                    "VALUES(10,'abandon','/əˈbændən/','v.','放弃','','','',1)"
            )
            st.execute("INSERT INTO bank_words(bank_id,lexicon_id,ord) VALUES(1,10,1)")
            st.execute(
                "INSERT INTO progress(lexicon_id,state,ease,interval_days,reps,lapses," +
                    "due_at,last_review_at,last_grade) VALUES(10,2,2.5,6,2,0,1000,900,5)"
            )
        }
    }

    @After
    fun tearDown() {
        conn.close()
    }

    private fun count(sql: String): Int = conn.createStatement().use { st ->
        st.executeQuery(sql).use { rs -> if (rs.next()) rs.getInt(1) else 0 }
    }

    @Test
    fun addsColumnsWithDefaultsAndKeepsRows() {
        conn.createStatement().use { st -> MigrationV4.CREATE_V4.forEach { st.execute(it) } }

        assertEquals(1, count("SELECT COUNT(*) FROM progress"))
        conn.createStatement().use { st ->
            st.executeQuery(
                "SELECT state,ease,interval_days,reps,due_at,fsrs_state,fsrs_stability," +
                    "fsrs_difficulty,fsrs_interval_days,fsrs_last_review_at,sm2_state,sm2_interval_days " +
                    "FROM progress WHERE lexicon_id=10"
            ).use { rs ->
                rs.next()
                assertEquals(2, rs.getInt(1))
                assertEquals(2.5, rs.getDouble(2), 0.0)
                assertEquals(6, rs.getInt(3))
                assertEquals(2, rs.getInt(4))
                assertEquals(1000L, rs.getLong(5))
                assertEquals(0, rs.getInt(6))
                assertEquals(0.0, rs.getDouble(7), 0.0)
                assertEquals(0.0, rs.getDouble(8), 0.0)
                assertEquals(0, rs.getInt(9))
                assertEquals(0L, rs.getLong(10))
                assertEquals(0, rs.getInt(11))
                assertEquals(0, rs.getInt(12))
            }
        }
    }

    @Test
    fun mirrorsCanBeWrittenAndReadBack() {
        conn.createStatement().use { st ->
            MigrationV4.CREATE_V4.forEach { st.execute(it) }
            st.execute(
                "UPDATE progress SET fsrs_state=2, fsrs_stability=10.5, fsrs_difficulty=5.0, " +
                    "fsrs_interval_days=10, fsrs_last_review_at=900, sm2_state=2, sm2_interval_days=6 " +
                    "WHERE lexicon_id=10"
            )
            st.executeQuery(
                "SELECT fsrs_stability,fsrs_interval_days,sm2_interval_days FROM progress"
            ).use { rs ->
                rs.next()
                assertEquals(10.5, rs.getDouble(1), 0.0)
                assertEquals(10, rs.getInt(2))
                assertEquals(6, rs.getInt(3))
            }
        }
    }

    @Test
    fun otherTablesUntouched() {
        conn.createStatement().use { st -> MigrationV4.CREATE_V4.forEach { st.execute(it) } }
        assertEquals(1, count("SELECT COUNT(*) FROM lexicon"))
        assertEquals(1, count("SELECT COUNT(*) FROM bank_words"))
        assertEquals(1, count("SELECT COUNT(*) FROM banks"))
        assertEquals(0, count("SELECT COUNT(*) FROM bookmarks"))
    }
}