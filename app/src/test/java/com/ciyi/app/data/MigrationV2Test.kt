package com.ciyi.app.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager

/**
 * 用真实 SQLite（JDBC）构造 v1 fixture，执行与 App 相同的迁移 SQL，
 * 校验跨库同词合并、进度合并与 review_log 保留。
 */
class MigrationV2Test {

    private lateinit var conn: Connection

    @Before
    fun setUp() {
        Class.forName("org.sqlite.JDBC")
        conn = DriverManager.getConnection("jdbc:sqlite::memory:")
        conn.createStatement().use { st ->
            V1_SCHEMA.forEach { st.execute(it) }
        }
    }

    @After
    fun tearDown() {
        conn.close()
    }

    @Test
    fun migratesSharedWordsAndMergesProgress() {
        seedV1()
        conn.createStatement().use { st ->
            MigrationV2.FROM_V1.forEach { st.execute(it) }
        }

        assertEquals(3, count("SELECT COUNT(*) FROM lexicon"))
        assertEquals(6, count("SELECT COUNT(*) FROM bank_words"))
        assertEquals(3, count("SELECT COUNT(*) FROM progress"))
        assertEquals(3, count("SELECT COUNT(*) FROM review_log"))

        // 同词只保留一条，且取字段更完整的词条
        assertEquals(1, count("SELECT COUNT(*) FROM lexicon WHERE headword='abandon' COLLATE NOCASE"))
        queryRow("SELECT phonetic, example, mnemonic FROM lexicon WHERE headword='abandon' COLLATE NOCASE") { c ->
            assertEquals("/əˈbændən/", c.getString(1))
            assertTrue(c.getString(2).startsWith("They had to abandon"))
            assertEquals("a+band+on", c.getString(3))
        }

        // 跨库进度合并：reps 大者胜出
        queryRow(
            """SELECT p.reps, p.due_at, p.state FROM progress p
               JOIN lexicon l ON l.id=p.lexicon_id
               WHERE l.headword='abandon' COLLATE NOCASE"""
        ) { c ->
            assertEquals(5, c.getInt(1))
            assertEquals(100L, c.getLong(2))
            assertEquals(2, c.getInt(3))
        }

        // 词库 B 里的同词已有全局进度，不能再作为新词出现
        assertEquals(
            0,
            count(
                """SELECT COUNT(*) FROM bank_words bw
                   LEFT JOIN progress p ON p.lexicon_id=bw.lexicon_id
                   WHERE bw.bank_id=2 AND (p.lexicon_id IS NULL OR p.state=0)"""
            )
        )

        // 旧表保留为备份，未 drop
        assertEquals(1, count("SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name='words_v1_backup'"))
        assertEquals(1, count("SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name='progress_v1_backup'"))
        assertEquals(1, count("SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name='review_log_v1_backup'"))
        assertEquals(6, count("SELECT COUNT(*) FROM words_v1_backup"))

        // banks 增加 version 列
        assertEquals(1, count("SELECT COUNT(*) FROM pragma_table_info('banks') WHERE name='version'"))
        assertEquals(6, count("SELECT COUNT(*) FROM pragma_table_info('progress') WHERE name IN ('lexicon_id','state','ease','interval_days','reps','lapses')"))
    }

    private fun seedV1() {
        conn.createStatement().use { st ->
            st.execute("INSERT INTO banks(id,code,name,builtin,created_at) VALUES(1,'cet4','四级',1,1)")
            st.execute("INSERT INTO banks(id,code,name,builtin,created_at) VALUES(2,'cet6','六级',1,1)")
        }
        insertWord(
            1, 1, "abandon", "放弃；抛弃", "They had to abandon the plan.",
            "他们放弃了计划。", "a+band+on", 1, phonetic = "/əˈbændən/"
        )
        insertWord(2, 2, "Abandon", "", "", "", "", 1)
        insertWord(3, 1, "ability", "能力", "She has the ability to lead.", "她有领导能力。", "able+-ity", 2)
        insertWord(4, 2, "ability", "能力", "She has the ability to lead.", "她有领导能力。", "able+-ity", 2)
        insertWord(5, 1, "absorb", "吸收", "Plants absorb water.", "植物吸收水分。", "ab+sorb", 3)
        insertWord(6, 2, "absorb", "吸收", "Plants absorb water.", "植物吸收水分。", "ab+sorb", 3)

        insertProgress(1, 1, 2, 200)
        insertProgress(2, 2, 5, 100)
        insertProgress(3, 1, 1, 300)
        insertProgress(5, 1, 4, 400)
        insertLog(1, 1, 1, 10)
        insertLog(2, 2, 3, 20)
        insertLog(3, 1, 5, 30)
    }

    private fun insertWord(
        id: Long, bankId: Long, word: String, meaning: String,
        example: String, exampleZh: String, mnemonic: String, ord: Int,
        phonetic: String = "/x/"
    ) {
        conn.prepareStatement(
            """INSERT INTO words(id,bank_id,headword,phonetic,pos,meaning,example,example_zh,mnemonic,ord)
               VALUES(?,?,?,?,?,?,?,?,?,?)"""
        ).use { ps ->
            ps.setLong(1, id)
            ps.setLong(2, bankId)
            ps.setString(3, word)
            ps.setString(4, if (meaning.isEmpty()) "" else phonetic)
            ps.setString(5, if (meaning.isEmpty()) "" else "n.")
            ps.setString(6, meaning)
            ps.setString(7, example)
            ps.setString(8, exampleZh)
            ps.setString(9, mnemonic)
            ps.setInt(10, ord)
            ps.executeUpdate()
        }
    }

    private fun insertProgress(wordId: Long, bankId: Long, reps: Int, dueAt: Long) {
        conn.prepareStatement(
            """INSERT INTO progress(word_id,bank_id,state,ease,interval_days,reps,lapses,due_at,last_review_at,last_grade)
               VALUES(?,?,2,2.5,6,?,0,?,0,5)"""
        ).use { ps ->
            ps.setLong(1, wordId)
            ps.setLong(2, bankId)
            ps.setInt(3, reps)
            ps.setLong(4, dueAt)
            ps.executeUpdate()
        }
    }

    private fun insertLog(wordId: Long, bankId: Long, grade: Int, at: Long) {
        conn.prepareStatement(
            """INSERT INTO review_log(word_id,bank_id,grade,prev_state,prev_interval,new_interval,ease,at)
               VALUES(?,?,?,0,0,1,2.5,?)"""
        ).use { ps ->
            ps.setLong(1, wordId)
            ps.setLong(2, bankId)
            ps.setInt(3, grade)
            ps.setLong(4, at)
            ps.executeUpdate()
        }
    }

    private fun count(sql: String): Int =
        conn.createStatement().use { st ->
            st.executeQuery(sql).use { rs -> if (rs.next()) rs.getInt(1) else 0 }
        }

    private fun queryRow(sql: String, block: (java.sql.ResultSet) -> Unit) {
        conn.createStatement().use { st ->
            st.executeQuery(sql).use { rs ->
                assertTrue(rs.next())
                block(rs)
            }
        }
    }

    companion object {
        private val V1_SCHEMA = listOf(
            """CREATE TABLE banks(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                code TEXT NOT NULL UNIQUE,
                name TEXT NOT NULL,
                builtin INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL
            )""",
            """CREATE TABLE words(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                bank_id INTEGER NOT NULL,
                headword TEXT NOT NULL,
                phonetic TEXT NOT NULL DEFAULT '',
                pos TEXT NOT NULL DEFAULT '',
                meaning TEXT NOT NULL DEFAULT '',
                example TEXT NOT NULL DEFAULT '',
                example_zh TEXT NOT NULL DEFAULT '',
                mnemonic TEXT NOT NULL DEFAULT '',
                ord INTEGER NOT NULL DEFAULT 0
            )""",
            "CREATE UNIQUE INDEX idx_words_bank_head ON words(bank_id,headword)",
            "CREATE INDEX idx_words_bank_ord ON words(bank_id,ord)",
            """CREATE TABLE progress(
                word_id INTEGER PRIMARY KEY,
                bank_id INTEGER NOT NULL,
                state INTEGER NOT NULL DEFAULT 0,
                ease REAL NOT NULL DEFAULT 2.5,
                interval_days INTEGER NOT NULL DEFAULT 0,
                reps INTEGER NOT NULL DEFAULT 0,
                lapses INTEGER NOT NULL DEFAULT 0,
                due_at INTEGER NOT NULL DEFAULT 0,
                last_review_at INTEGER NOT NULL DEFAULT 0,
                last_grade INTEGER NOT NULL DEFAULT -1
            )""",
            "CREATE INDEX idx_progress_bank_due ON progress(bank_id,due_at)",
            """CREATE TABLE review_log(
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                word_id INTEGER NOT NULL,
                bank_id INTEGER NOT NULL,
                grade INTEGER NOT NULL,
                prev_state INTEGER NOT NULL DEFAULT 0,
                prev_interval INTEGER NOT NULL DEFAULT 0,
                new_interval INTEGER NOT NULL DEFAULT 0,
                ease REAL NOT NULL DEFAULT 2.5,
                at INTEGER NOT NULL
            )""",
            "CREATE INDEX idx_log_bank_at ON review_log(bank_id,at)"
        )
    }
}
