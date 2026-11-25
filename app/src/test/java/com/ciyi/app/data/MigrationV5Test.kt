package com.ciyi.app.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager

/**
 * v4 -> v5：建卡片夹表、创建默认夹、旧 bookmarks 全部迁入默认夹，旧表保留。
 */
class MigrationV5Test {

    private lateinit var conn: Connection

    @Before
    fun setUp() {
        Class.forName("org.sqlite.JDBC")
        conn = DriverManager.getConnection("jdbc:sqlite::memory:")
        conn.createStatement().use { st ->
            MigrationV2.CREATE_V2.forEach { st.execute(it) }
            MigrationV3.CREATE_V3.forEach { st.execute(it) }
            MigrationV4.CREATE_V4.forEach { st.execute(it) }
            st.execute(
                "INSERT INTO lexicon(id,headword,phonetic,pos,meaning,example,example_zh,mnemonic,tier) " +
                    "VALUES(10,'abandon','','v.','放弃','','','',1),(11,'bank','','n.','银行','','','',1)"
            )
            st.execute("INSERT INTO bookmarks(lexicon_id,created_at) VALUES(10,1000),(11,2000)")
        }
    }

    @After
    fun tearDown() {
        conn.close()
    }

    private fun migrate() = conn.createStatement().use { st ->
        MigrationV5.CREATE_V5.forEach { st.execute(it) }
    }

    private fun count(sql: String): Int = conn.createStatement().use { st ->
        st.executeQuery(sql).use { rs -> rs.next(); rs.getInt(1) }
    }

    @Test
    fun createsExactlyOneDefaultFolder() {
        migrate()
        assertEquals(1, count("SELECT COUNT(*) FROM card_folders"))
        assertEquals(1, count("SELECT COUNT(*) FROM card_folders WHERE is_default=1"))
        conn.createStatement().use { st ->
            st.executeQuery("SELECT name,created_at FROM card_folders").use { rs ->
                rs.next()
                assertEquals(MigrationV5.DEFAULT_FOLDER_NAME, rs.getString(1))
                assertTrue(rs.getLong(2) > 1_600_000_000_000L)
            }
        }
    }

    @Test
    fun movesBookmarksIntoDefaultFolderAndKeepsOldTable() {
        migrate()
        assertEquals(2, count("SELECT COUNT(*) FROM folder_items"))
        assertEquals(
            2,
            count("SELECT COUNT(*) FROM folder_items fi JOIN card_folders f ON f.id=fi.folder_id WHERE f.is_default=1")
        )
        assertEquals(1000, count("SELECT created_at FROM folder_items WHERE lexicon_id=10"))
        assertEquals(2, count("SELECT COUNT(*) FROM bookmarks"))
    }

    @Test
    fun migrationIsIdempotent() {
        migrate()
        conn.createStatement().use { st ->
            st.execute("INSERT INTO card_folders(name,is_default,created_at,sort) VALUES('难词',0,3000,1)")
            st.execute("UPDATE bookmarks SET created_at=9999 WHERE lexicon_id=10")
        }
        migrate()
        assertEquals(2, count("SELECT COUNT(*) FROM card_folders"))
        assertEquals(1, count("SELECT COUNT(*) FROM card_folders WHERE is_default=1"))
        assertEquals(2, count("SELECT COUNT(*) FROM folder_items"))
        assertEquals(1000, count("SELECT created_at FROM folder_items WHERE lexicon_id=10"))
    }

    @Test
    fun emptyBookmarksStillGetsDefaultFolder() {
        conn.createStatement().use { it.execute("DELETE FROM bookmarks") }
        migrate()
        assertEquals(1, count("SELECT COUNT(*) FROM card_folders WHERE is_default=1"))
        assertEquals(0, count("SELECT COUNT(*) FROM folder_items"))
    }
}
