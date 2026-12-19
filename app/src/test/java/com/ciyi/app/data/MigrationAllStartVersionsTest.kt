package com.ciyi.app.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.sql.Connection
import java.sql.DriverManager

/**
 * T-02 全版本起点覆盖：起点 v2..v14 各建全量 schema 并插入该版本可用的代表性行，
 * 逐级升级到 v15 后断言 user_version=15、schema == 全新装、行数与关键字段保留且版本语义正确
 * （V4/V9/V14 前起点的新列取默认或 NULL、V5 复制 bookmarks 仅在旧起点发生、V12 回填仅旧起点发生）。
 */
@RunWith(Parameterized::class)
class MigrationAllStartVersionsTest(private val startVersion: Int) {

    private lateinit var conn: Connection

    @Before fun setUp() {
        conn = DriverManager.getConnection("jdbc:sqlite::memory:")
        MigrationChainFixtures.installUpTo(conn, startVersion)
        seedRepresentativeRows(conn, startVersion)
    }

    @After fun tearDown() { conn.close() }

    @Test fun upgradeFromStartMatchesFreshInstallSchemaAndUserVersion() {
        assertEquals("起点 user_version", startVersion, MigrationChainFixtures.userVersion(conn))
        MigrationChainFixtures.upgrade(conn, startVersion)
        assertEquals(15, MigrationChainFixtures.userVersion(conn))
        assertEquals(listOf("ok"), queryStrings("PRAGMA integrity_check"))
        assertEquals(emptyList<String>(), queryStrings("PRAGMA foreign_key_check"))

        val fresh = DriverManager.getConnection("jdbc:sqlite::memory:")
        try {
            MigrationChainFixtures.freshInstall(fresh)
            val expected = MigrationChainFixtures.schemaFingerprint(fresh)
            val actual = MigrationChainFixtures.schemaFingerprint(conn)
            assertEquals("v$startVersion→v15 table set", expected.keys, actual.keys)
            expected.keys.forEach { t ->
                assertEquals("v$startVersion→v15 table $t", expected.getValue(t), actual.getValue(t))
            }
            assertEquals(
                "v$startVersion→v15 ordered columns",
                MigrationChainFixtures.orderedColumns(fresh),
                MigrationChainFixtures.orderedColumns(conn),
            )
        } finally {
            fresh.close()
        }
    }

    @Test fun upgradeFromStartPreservesRepresentativeRowsAndDefaults() {
        assertEquals("起点 user_version", startVersion, MigrationChainFixtures.userVersion(conn))
        MigrationChainFixtures.upgrade(conn, startVersion)
        assertEquals(15, MigrationChainFixtures.userVersion(conn))
        assertEquals(listOf("ok"), queryStrings("PRAGMA integrity_check"))
        assertEquals(emptyList<String>(), queryStrings("PRAGMA foreign_key_check"))

        // banks / lexicon / bank_words
        assertEquals(2, count("banks"))
        assertEquals("cet4", str("SELECT code FROM banks WHERE id=1"))
        assertEquals(2, queryInt("SELECT version FROM banks WHERE id=2"))
        assertEquals(2_000L, queryLong("SELECT created_at FROM banks WHERE id=2"))
        assertEquals(3, count("lexicon"))
        assertEquals("abandon", str("SELECT headword FROM lexicon WHERE id=10"))
        assertEquals("放弃", str("SELECT meaning FROM lexicon WHERE id=10"))
        assertEquals("", str("SELECT meaning FROM lexicon WHERE id=12"))
        assertEquals(3, count("bank_words"))
        assertEquals(2, queryInt("SELECT ord FROM bank_words WHERE bank_id=1 AND lexicon_id=11"))

        // progress：base 列保留；V4 前起点新列取默认，V4+ 起点非默认 fsrs/sm2 值保留
        assertEquals(1, count("progress"))
        assertEquals(2, queryInt("SELECT state FROM progress WHERE lexicon_id=10"))
        assertEquals(2.36, queryDouble("SELECT ease FROM progress WHERE lexicon_id=10"), 1e-9)
        assertEquals(6, queryInt("SELECT interval_days FROM progress WHERE lexicon_id=10"))
        assertEquals(5, queryInt("SELECT reps FROM progress WHERE lexicon_id=10"))
        assertEquals(1, queryInt("SELECT lapses FROM progress WHERE lexicon_id=10"))
        assertEquals(1700000000000L, queryLong("SELECT due_at FROM progress WHERE lexicon_id=10"))
        assertEquals(1699999999000L, queryLong("SELECT last_review_at FROM progress WHERE lexicon_id=10"))
        assertEquals(4, queryInt("SELECT last_grade FROM progress WHERE lexicon_id=10"))
        if (startVersion >= 4) {
            assertEquals(2, queryInt("SELECT fsrs_state FROM progress WHERE lexicon_id=10"))
            assertEquals(3.5, queryDouble("SELECT fsrs_stability FROM progress WHERE lexicon_id=10"), 1e-9)
            assertEquals(6.25, queryDouble("SELECT fsrs_difficulty FROM progress WHERE lexicon_id=10"), 1e-9)
            assertEquals(9, queryInt("SELECT fsrs_interval_days FROM progress WHERE lexicon_id=10"))
            assertEquals(1699999998000L, queryLong("SELECT fsrs_last_review_at FROM progress WHERE lexicon_id=10"))
            assertEquals(1, queryInt("SELECT sm2_state FROM progress WHERE lexicon_id=10"))
            assertEquals(8, queryInt("SELECT sm2_interval_days FROM progress WHERE lexicon_id=10"))
        } else {
            assertEquals(0, queryInt("SELECT fsrs_state FROM progress WHERE lexicon_id=10"))
            assertEquals(0.0, queryDouble("SELECT fsrs_stability FROM progress WHERE lexicon_id=10"), 1e-9)
            assertEquals(0.0, queryDouble("SELECT fsrs_difficulty FROM progress WHERE lexicon_id=10"), 1e-9)
            assertEquals(0, queryInt("SELECT fsrs_interval_days FROM progress WHERE lexicon_id=10"))
            assertEquals(0L, queryLong("SELECT fsrs_last_review_at FROM progress WHERE lexicon_id=10"))
            assertEquals(0, queryInt("SELECT sm2_state FROM progress WHERE lexicon_id=10"))
            assertEquals(0, queryInt("SELECT sm2_interval_days FROM progress WHERE lexicon_id=10"))
        }

        // review_log
        assertEquals(2, count("review_log"))
        assertEquals(10, queryInt("SELECT lexicon_id FROM review_log WHERE id=1"))
        assertEquals(4, queryInt("SELECT grade FROM review_log WHERE id=1"))
        assertEquals(2.36, queryDouble("SELECT ease FROM review_log WHERE id=1"), 1e-9)
        assertEquals(11, queryInt("SELECT lexicon_id FROM review_log WHERE id=2"))
        assertEquals(3, queryInt("SELECT grade FROM review_log WHERE id=2"))
        assertEquals(1700000000100L, queryLong("SELECT at FROM review_log WHERE id=2"))

        // bookmarks / card_folders / folder_items：V5 只在旧起点把 bookmarks 复制入默认夹
        assertEquals(if (startVersion >= 3) 2 else 0, count("bookmarks"))
        if (startVersion >= 3) {
            assertEquals(
                listOf("10:1111", "11:2222"),
                queryStrings("SELECT lexicon_id||':'||created_at FROM bookmarks ORDER BY lexicon_id"),
            )
        }
        when {
            startVersion == 2 -> {
                assertEquals(0, count("folder_items"))
                assertEquals(1, count("card_folders"))
                assertEquals(MigrationV5.DEFAULT_FOLDER_NAME, str("SELECT name FROM card_folders WHERE is_default=1"))
            }
            startVersion <= 4 -> {
                assertEquals(1, count("card_folders"))
                val defaultId = queryLong("SELECT id FROM card_folders WHERE is_default=1")
                assertEquals(MigrationV5.DEFAULT_FOLDER_NAME, str("SELECT name FROM card_folders WHERE id=$defaultId"))
                assertEquals(
                    listOf("$defaultId:10:1111", "$defaultId:11:2222"),
                    queryStrings("SELECT folder_id||':'||lexicon_id||':'||created_at FROM folder_items ORDER BY lexicon_id"),
                )
            }
            else -> {
                assertEquals(2, count("card_folders"))
                assertEquals(1, queryInt("SELECT COUNT(*) FROM card_folders WHERE is_default=1"))
                assertEquals(1L, queryLong("SELECT id FROM card_folders WHERE is_default=1"))
                assertEquals("我的夹", str("SELECT name FROM card_folders WHERE id=2"))
                assertEquals(3000L, queryLong("SELECT created_at FROM card_folders WHERE id=2"))
                assertEquals(
                    listOf("2:10:3333"),
                    queryStrings("SELECT folder_id||':'||lexicon_id||':'||created_at FROM folder_items ORDER BY lexicon_id"),
                )
            }
        }

        // learning_events / learning_meta / spell_log / study_resume
        if (startVersion >= 6) {
            assertEquals(1, count("learning_events"))
            assertEquals("REVIEW", str("SELECT kind FROM learning_events WHERE event_key='evt-1'"))
            assertEquals(4, queryInt("SELECT grade FROM learning_events WHERE event_key='evt-1'"))
            assertEquals(1, queryInt("SELECT log_id FROM learning_events WHERE event_key='evt-1'"))
            assertEquals("{\"reps\":5}", str("SELECT after_json FROM learning_events WHERE event_key='evt-1'"))
            assertEquals(2, count("learning_meta"))
            assertEquals("SM2", str("SELECT value FROM learning_meta WHERE key='algorithm'"))
            assertEquals("1", str("SELECT value FROM learning_meta WHERE key='current_bank'"))
            assertEquals(1, count("spell_log"))
            assertEquals(1200, queryInt("SELECT elapsed_ms FROM spell_log WHERE attempt_key='att-1'"))
            assertEquals(1, queryInt("SELECT correct FROM spell_log WHERE attempt_key='att-1'"))
            assertEquals(1, count("study_resume"))
            assertEquals("{\"bankId\":1}", str("SELECT state FROM study_resume WHERE scope='current'"))
        } else {
            assertEquals(0, count("learning_events"))
            assertEquals(0, count("learning_meta"))
            assertEquals(0, count("spell_log"))
        }
        // V9：旧事件 duration_ms 保持 NULL（不填 0），新区间起点保留显式值
        if (startVersion in 6..8) {
            assertNull("V9 前事件 duration_ms 应为 NULL", queryScalar("SELECT duration_ms FROM learning_events WHERE event_key='evt-1'"))
        } else if (startVersion >= 9) {
            assertEquals(4321, queryInt("SELECT duration_ms FROM learning_events WHERE event_key='evt-1'"))
        }

        // undo_stack
        if (startVersion >= 7) {
            assertEquals(1, count("undo_stack"))
            assertEquals("abandon", str("SELECT headword FROM undo_stack WHERE seq=1"))
            assertEquals("evt-1", str("SELECT event_key FROM undo_stack WHERE seq=1"))
            assertEquals("{\"reps\":4}", str("SELECT before_json FROM undo_stack WHERE seq=1"))
            assertEquals(1L, queryLong("SELECT log_id FROM undo_stack WHERE seq=1"))
        } else {
            assertEquals(0, count("undo_stack"))
        }

        // streak_makeups
        if (startVersion >= 8) {
            assertEquals(1, count("streak_makeups"))
            assertEquals(1700000000400L, queryLong("SELECT created_at FROM streak_makeups WHERE day=20261219"))
        } else {
            assertEquals(0, count("streak_makeups"))
        }

        // personal_word_content
        if (startVersion >= 10) {
            assertEquals(1, count("personal_word_content"))
            assertEquals("私藏义", str("SELECT meaning FROM personal_word_content WHERE lexicon_id=10"))
            assertEquals("注", str("SELECT note FROM personal_word_content WHERE lexicon_id=10"))
            assertEquals(1700000000500L, queryLong("SELECT updated_at FROM personal_word_content WHERE lexicon_id=10"))
        } else {
            assertEquals(0, count("personal_word_content"))
        }

        // achievement_unlocks
        if (startVersion >= 11) {
            assertEquals(1, count("achievement_unlocks"))
            assertEquals(1700000000600L, queryLong("SELECT unlocked_at FROM achievement_unlocks WHERE badge_id='FIRST_STEP'"))
            assertEquals("LEARNING_HISTORY", str("SELECT source FROM achievement_unlocks WHERE badge_id='FIRST_STEP'"))
        } else {
            assertEquals(0, count("achievement_unlocks"))
        }

        // word_senses / sense_examples / sense_tags：V12 回填只在旧起点发生
        if (startVersion >= 12) {
            assertEquals(1, count("word_senses"))
            assertEquals("存储库", str("SELECT definition FROM word_senses WHERE id='$CUSTOM_SENSE_ID'"))
            assertEquals("USER", str("SELECT source FROM word_senses WHERE id='$CUSTOM_SENSE_ID'"))
            assertEquals(1, count("sense_examples"))
            assertEquals("A blood bank.", str("SELECT text FROM sense_examples WHERE id='$CUSTOM_EXAMPLE_ID'"))
            assertEquals(1, count("sense_tags"))
            assertEquals("金融", str("SELECT tag FROM sense_tags WHERE sense_id='$CUSTOM_SENSE_ID'"))
        } else {
            assertEquals(2, count("word_senses"))
            assertEquals(
                listOf("0000000a-0000-4000-8000-00000000000a", "0000000b-0000-4000-8000-00000000000b"),
                queryStrings("SELECT id FROM word_senses ORDER BY lexicon_id"),
            )
            assertEquals("放弃", str("SELECT definition FROM word_senses WHERE lexicon_id=10 AND position=0"))
            assertEquals("银行", str("SELECT definition FROM word_senses WHERE lexicon_id=11 AND position=0"))
            assertEquals(2, count("sense_examples"))
            assertEquals(
                listOf("0000000a-0000-4001-8000-00000000000a", "0000000b-0000-4001-8000-00000000000b"),
                queryStrings("SELECT id FROM sense_examples ORDER BY id"),
            )
            assertEquals("他们放弃了。", str("SELECT translation FROM sense_examples WHERE id='0000000a-0000-4001-8000-00000000000a'"))
            assertEquals(0, count("sense_tags"))
        }

        // sense_recall_events：V14 前起点旧行 source 回填 'AUTO'，V14 起点保留 'MANUAL'
        if (startVersion >= 13) {
            assertEquals(1, count("sense_recall_events"))
            assertEquals(5, queryInt("SELECT grade FROM sense_recall_events WHERE event_key='rec-1'"))
            assertEquals(800, queryInt("SELECT duration_ms FROM sense_recall_events WHERE event_key='rec-1'"))
            assertEquals(
                if (startVersion >= 14) "MANUAL" else "AUTO",
                str("SELECT source FROM sense_recall_events WHERE event_key='rec-1'"),
            )
        } else {
            assertEquals(0, count("sense_recall_events"))
        }

        // word_tags：v15 新建，所有起点升级后存在且为空
        assertEquals(0, count("word_tags"))
    }

    private fun seedRepresentativeRows(conn: Connection, start: Int) {
        MigrationChainFixtures.exec(
            conn,
            "INSERT INTO banks(id,code,name,builtin,version,created_at) VALUES" +
                "(1,'cet4','四级',1,1,1000),(2,'cet6','六级',0,2,2000)",
        )
        MigrationChainFixtures.exec(
            conn,
            """INSERT INTO lexicon(id,headword,phonetic,pos,meaning,example,example_zh,mnemonic,tier) VALUES
               (10,'abandon','/əˈbændən/','v.','放弃','They abandon it.','他们放弃了。','a+band+on',1),
               (11,'bank','/bæŋk/','n.','银行','A bank.','一家银行。','b+ank',1),
               (12,'empty','','','','','','',2)""",
        )
        MigrationChainFixtures.exec(conn, "INSERT INTO bank_words(bank_id,lexicon_id,ord) VALUES(1,10,1),(1,11,2),(2,11,1)")
        if (start >= 4) {
            MigrationChainFixtures.exec(
                conn,
                """INSERT INTO progress(lexicon_id,state,ease,interval_days,reps,lapses,due_at,last_review_at,last_grade,
                       fsrs_state,fsrs_stability,fsrs_difficulty,fsrs_interval_days,fsrs_last_review_at,sm2_state,sm2_interval_days)
                   VALUES(10,2,2.36,6,5,1,1700000000000,1699999999000,4,
                       2,3.5,6.25,9,1699999998000,1,8)""",
            )
        } else {
            MigrationChainFixtures.exec(
                conn,
                """INSERT INTO progress(lexicon_id,state,ease,interval_days,reps,lapses,due_at,last_review_at,last_grade)
                   VALUES(10,2,2.36,6,5,1,1700000000000,1699999999000,4)""",
            )
        }
        MigrationChainFixtures.exec(
            conn,
            """INSERT INTO review_log(lexicon_id,bank_id,grade,prev_state,prev_interval,new_interval,ease,at)
               VALUES(10,1,4,2,1,6,2.36,1700000000000),(11,1,3,0,0,1,2.5,1700000000100)""",
        )
        if (start >= 3) {
            MigrationChainFixtures.exec(conn, "INSERT INTO bookmarks(lexicon_id,created_at) VALUES(10,1111),(11,2222)")
        }
        if (start >= 5) {
            MigrationChainFixtures.exec(conn, "INSERT INTO card_folders(id,name,is_default,created_at,sort) VALUES(2,'我的夹',0,3000,1)")
            MigrationChainFixtures.exec(conn, "INSERT INTO folder_items(folder_id,lexicon_id,created_at) VALUES(2,10,3333)")
        }
        if (start >= 6) {
            MigrationChainFixtures.exec(conn, "INSERT INTO learning_meta(key,value) VALUES('algorithm','SM2'),('current_bank','1')")
            if (start >= 9) {
                MigrationChainFixtures.exec(
                    conn,
                    """INSERT INTO learning_events(event_key,lexicon_id,bank_id,kind,grade,at,use_fsrs,log_id,before_json,after_json,audit,revoked,duration_ms)
                       VALUES('evt-1',10,1,'REVIEW',4,1700000000100,0,1,'{"reps":4}','{"reps":5}','[]',0,4321)""",
                )
            } else {
                MigrationChainFixtures.exec(
                    conn,
                    """INSERT INTO learning_events(event_key,lexicon_id,bank_id,kind,grade,at,use_fsrs,log_id,before_json,after_json,audit,revoked)
                       VALUES('evt-1',10,1,'REVIEW',4,1700000000100,0,1,'{"reps":4}','{"reps":5}','[]',0)""",
                )
            }
            MigrationChainFixtures.exec(
                conn,
                "INSERT INTO spell_log(attempt_key,lexicon_id,bank_id,correct,revealed,elapsed_ms,at) VALUES('att-1',10,1,1,0,1200,1700000000200)",
            )
            MigrationChainFixtures.exec(conn, "INSERT INTO study_resume(scope,state) VALUES('current','{\"bankId\":1}')")
        }
        if (start >= 7) {
            MigrationChainFixtures.exec(
                conn,
                "INSERT INTO undo_stack(lexicon_id,bank_id,log_id,at,headword,event_key,before_json) VALUES(10,1,1,1700000000300,'abandon','evt-1','{\"reps\":4}')",
            )
        }
        if (start >= 8) {
            MigrationChainFixtures.exec(conn, "INSERT INTO streak_makeups(day,created_at) VALUES(20261219,1700000000400)")
        }
        if (start >= 10) {
            MigrationChainFixtures.exec(
                conn,
                "INSERT INTO personal_word_content(lexicon_id,meaning,example,example_zh,mnemonic,note,updated_at) VALUES(10,'私藏义','例','例句','记','注',1700000000500)",
            )
        }
        if (start >= 11) {
            MigrationChainFixtures.exec(
                conn,
                "INSERT INTO achievement_unlocks(badge_id,unlocked_at,source) VALUES('FIRST_STEP',1700000000600,'LEARNING_HISTORY')",
            )
        }
        if (start >= 12) {
            MigrationChainFixtures.exec(
                conn,
                "INSERT INTO word_senses(id,lexicon_id,position,pos,definition,source,created_at) VALUES('$CUSTOM_SENSE_ID',10,1,'n.','存储库','USER',777)",
            )
            MigrationChainFixtures.exec(
                conn,
                "INSERT INTO sense_examples(id,sense_id,position,text,translation,source) VALUES('$CUSTOM_EXAMPLE_ID','$CUSTOM_SENSE_ID',0,'A blood bank.','血库。','USER')",
            )
            MigrationChainFixtures.exec(conn, "INSERT INTO sense_tags(sense_id,tag) VALUES('$CUSTOM_SENSE_ID','金融')")
        }
        if (start >= 13) {
            if (start >= 14) {
                MigrationChainFixtures.exec(
                    conn,
                    "INSERT INTO sense_recall_events(event_key,sense_id,lexicon_id,grade,at,duration_ms,revoked,source) VALUES('rec-1','$CUSTOM_SENSE_ID',10,5,1700000000700,800,0,'MANUAL')",
                )
            } else {
                MigrationChainFixtures.exec(
                    conn,
                    "INSERT INTO sense_recall_events(event_key,sense_id,lexicon_id,grade,at,duration_ms,revoked) VALUES('rec-1','$CUSTOM_SENSE_ID',10,5,1700000000700,800,0)",
                )
            }
        }
    }

    private fun count(table: String): Int = MigrationChainFixtures.count(conn, table)
    private fun queryInt(sql: String): Int = MigrationChainFixtures.queryInt(conn, sql)
    private fun queryLong(sql: String): Long = MigrationChainFixtures.queryLong(conn, sql)
    private fun queryDouble(sql: String): Double = MigrationChainFixtures.queryDouble(conn, sql)
    private fun str(sql: String): String? = MigrationChainFixtures.queryString(conn, sql)
    private fun queryScalar(sql: String): Any? = MigrationChainFixtures.queryScalar(conn, sql)
    private fun queryStrings(sql: String): List<String> = MigrationChainFixtures.queryStrings(conn, sql)

    companion object {
        private const val CUSTOM_SENSE_ID = "0000000a-0001-4000-8000-000000000001"
        private const val CUSTOM_EXAMPLE_ID = "0000000a-0001-4001-8000-000000000001"

        @JvmStatic
        @Parameterized.Parameters(name = "startV{0}")
        fun startVersions(): List<Array<Any>> = (2..14).map { arrayOf<Any>(it) }
    }
}
