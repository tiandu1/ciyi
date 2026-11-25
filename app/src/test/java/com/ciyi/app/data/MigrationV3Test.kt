package com.ciyi.app.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager

/**
 * v2 -> v3 只新增 bookmarks 表与索引。用真实 SQLite（JDBC）执行同一份 DDL，
 * 校验 v2 数据原样保留、收藏可增删、外键式引用仍指向 lexicon。
 */
class MigrationV3Test {

    private lateinit var conn: Connection

    @Before
    fun setUp() {
        Class.forName("org.sqlite.JDBC")
        conn = DriverManager.getConnection("jdbc:sqlite::memory:")
        conn.createStatement().use { st ->
            MigrationV2.CREATE_V2.forEach { st.execute(it) }
            st.execute(
                "INSERT INTO banks(id,code,name,builtin,version,created_at) " +
                    "VALUES(1,'cet4','四级',1,1,0)"
            )
            st.execute(
                "INSERT INTO lexicon(id,headword,phonetic,pos,meaning,example,example_zh,mnemonic,tier) " +
                    "VALUES(10,'abandon','/əˈbændən/','v.','放弃','','','',1)"
            )
            st.execute("INSERT INTO bank_words(bank_id,lexicon_id,ord) VALUES(1,10,1)")
            st.execute(
                "INSERT INTO progress(lexicon_id,state,ease,interval_days,reps,lapses," +
                    "due_at,last_review_at,last_grade) VALUES(10,2,2.5,6,2,0,0,0,5)"
            )
            st.execute(
                "INSERT INTO review_log(lexicon_id,bank_id,grade,prev_state,prev_interval," +
                    "new_interval,ease,at) VALUES(10,1,5,0,0,1,2.5,0)"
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
    fun addsBookmarksWithoutTouchingExistingRows() {
        conn.createStatement().use { st -> MigrationV3.CREATE_V3.forEach { st.execute(it) } }

        assertEquals(
            1,
            count("SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name='bookmarks'")
        )
        assertEquals(
            1,
            count("SELECT COUNT(*) FROM sqlite_master WHERE type='index' AND name='idx_bookmarks_created'")
        )
        // v2 数据不动
        assertEquals(1, count("SELECT COUNT(*) FROM lexicon"))
        assertEquals(1, count("SELECT COUNT(*) FROM bank_words"))
        assertEquals(1, count("SELECT COUNT(*) FROM progress"))
        assertEquals(1, count("SELECT COUNT(*) FROM review_log"))
        assertEquals(0, count("SELECT COUNT(*) FROM bookmarks"))
    }

    @Test
    fun bookmarksAreUniquePerLexicon() {
        conn.createStatement().use { st -> MigrationV3.CREATE_V3.forEach { st.execute(it) } }

        conn.createStatement().use { st ->
            st.execute("INSERT INTO bookmarks(lexicon_id,created_at) VALUES(10,100)")
            st.execute("INSERT OR IGNORE INTO bookmarks(lexicon_id,created_at) VALUES(10,200)")
        }
        assertEquals(1, count("SELECT COUNT(*) FROM bookmarks"))
        conn.createStatement().use { st ->
            assertEquals(100L, st.executeQuery("SELECT created_at FROM bookmarks").use { rs ->
                rs.next(); rs.getLong(1)
            })
            st.execute("DELETE FROM bookmarks WHERE lexicon_id=10")
        }
        assertEquals(0, count("SELECT COUNT(*) FROM bookmarks"))
    }

    @Test
    fun ddlIsIdempotent() {
        conn.createStatement().use { st ->
            MigrationV3.CREATE_V3.forEach { st.execute(it) }
            MigrationV3.CREATE_V3.forEach { st.execute(it) }
        }
        assertTrue(count("SELECT COUNT(*) FROM sqlite_master WHERE name='bookmarks'") >= 1)
    }
}
