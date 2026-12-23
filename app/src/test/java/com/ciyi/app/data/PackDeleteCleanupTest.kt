package com.ciyi.app.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.sql.Connection
import java.sql.DriverManager

/** WS5/B3：删除清理 seam（真实 SQLite + 文件缓存 + prefs 键白名单；残留扫描=0，共享数据保留）。 */
class PackDeleteCleanupTest {
    private lateinit var conn: Connection
    private lateinit var db: JdbcJournalDatabase
    private lateinit var store: PackDeleteStore

    @Before fun setUp() {
        conn = DriverManager.getConnection("jdbc:sqlite::memory:")
        db = JdbcJournalDatabase(conn)
        db.schema()
        store = PackDeleteStore(db)
    }

    @After fun tearDown() { conn.close() }

    private fun seed() {
        // banks：builtin cet4(id=1)、自定义 custom(id=2)；两库共享词 lexicon id=10/11
        db.execute("INSERT INTO banks(id,code,name,builtin,version,created_at) VALUES(1,'cet4','四级',1,3,1000)")
        db.execute("INSERT INTO banks(id,code,name,builtin,version,created_at) VALUES(2,'custom','我的词本',0,1,1000)")
        db.execute("INSERT INTO lexicon(id,headword,phonetic,pos,meaning,example,example_zh,mnemonic,tier) VALUES(10,'alpha','/a/','n.','释义a','Ex a.','例a','',1)")
        db.execute("INSERT INTO lexicon(id,headword,phonetic,pos,meaning,example,example_zh,mnemonic,tier) VALUES(11,'beta','/b/','n.','释义b','Ex b.','例b','',2)")
        db.execute("INSERT INTO bank_words(bank_id,lexicon_id,ord) VALUES(1,10,1)")
        db.execute("INSERT INTO bank_words(bank_id,lexicon_id,ord) VALUES(1,11,2)")
        db.execute("INSERT INTO bank_words(bank_id,lexicon_id,ord) VALUES(2,10,1)")
        db.execute("INSERT INTO progress(lexicon_id,state,ease,interval_days,reps,lapses,due_at) VALUES(10,2,2.5,4,3,0,9000)")
        db.execute("INSERT INTO progress(lexicon_id,state,ease,interval_days,reps,lapses,due_at) VALUES(11,1,2.5,1,1,0,5000)")
        db.execute("INSERT INTO review_log(id,lexicon_id,bank_id,grade,prev_state,prev_interval,new_interval,ease,at) VALUES(1,10,1,3,0,0,4,2.5,1000)")
        db.execute("INSERT INTO review_log(id,lexicon_id,bank_id,grade,prev_state,prev_interval,new_interval,ease,at) VALUES(2,10,2,3,0,0,4,2.5,1100)")
        db.execute("INSERT INTO learning_events(event_key,lexicon_id,bank_id,kind,grade,at,use_fsrs,log_id,before_json,after_json) VALUES('ev1',10,1,'REVIEW',3,1000,0,1,'null','null')")
        db.execute("INSERT INTO learning_events(event_key,lexicon_id,bank_id,kind,grade,at,use_fsrs,log_id,before_json,after_json) VALUES('ev2',10,2,'REVIEW',3,1100,0,2,'null','null')")
        db.execute("INSERT INTO spell_log(attempt_key,lexicon_id,bank_id,correct,revealed,elapsed_ms,at) VALUES('sp1',10,1,1,0,100,1000)")
        db.execute("INSERT INTO spell_log(attempt_key,lexicon_id,bank_id,correct,revealed,elapsed_ms,at) VALUES('sp2',10,2,1,0,100,1100)")
        db.execute("INSERT INTO word_tags(lexicon_id,tag) VALUES(10,'高频')")
        db.execute("INSERT INTO personal_word_content(lexicon_id,note,updated_at) VALUES(10,'笔记',500)")
        val folderId = db.query("SELECT id FROM card_folders ORDER BY id LIMIT 1").single()["id"] as Number
        db.execute("INSERT INTO folder_items(folder_id,lexicon_id,created_at) VALUES(?,?,500)", listOf(folderId, 10))
        db.execute("INSERT INTO achievement_unlocks(badge_id,unlocked_at,source) VALUES('B1',100,'LEARNING_HISTORY')")
        db.execute("INSERT INTO study_resume(scope,state) VALUES('1/-1/false/false/false/default/true','{}')")
        db.execute("INSERT INTO undo_stack(lexicon_id,bank_id,log_id,at,headword,event_key,before_json) VALUES(10,1,1,1000,'alpha','ev1','null')")
        db.execute("INSERT INTO learning_meta(key,value) VALUES('last_batch_undo','{}')")
    }

    private fun count(table: String, where: String = "1=1", args: List<Any?> = emptyList()): Int =
        (db.query("SELECT COUNT(*) AS n FROM $table WHERE $where", args).single()["n"] as Number).toInt()

    @Test fun builtinBankDeletionRelinksLogsClearsResumeUndoAndKeepsSharedData() {
        seed()
        val outcome = db.tx { store.delete(bankId = 1) }
        assertTrue(outcome.deleted)
        assertEquals(1, outcome.relinkedReviewLogs)
        assertEquals(1, outcome.relinkedLearningEvents)
        assertEquals(1, outcome.relinkedSpellLogs)
        // banks/bank_words：被删库消失，另一库不动
        assertEquals(0, count("banks", "id=1"))
        assertEquals(1, count("banks", "id=2"))
        assertEquals(0, count("bank_words", "bank_id=1"))
        assertEquals(1, count("bank_words", "bank_id=2"))
        // 历史记录不丢：原 bank_id 改为 -1，另一库记录保持
        assertEquals(0, count("review_log", "bank_id=1") + count("learning_events", "bank_id=1") + count("spell_log", "bank_id=1"))
        assertEquals(1, count("review_log", "id=1 AND bank_id=-1"))
        assertEquals(1, count("learning_events", "event_key='ev1' AND bank_id=-1"))
        assertEquals(1, count("spell_log", "attempt_key='sp1' AND bank_id=-1"))
        assertEquals(1, count("review_log", "id=2 AND bank_id=2"))
        assertEquals(1, count("learning_events", "event_key='ev2' AND bank_id=2"))
        // study_resume/undo 清空
        assertEquals(0, count("study_resume"))
        assertEquals(0, count("undo_stack"))
        val slot = db.query("SELECT value FROM learning_meta WHERE key='last_batch_undo'").firstOrNull()
        assertTrue(slot == null || slot["value"].toString().isBlank())
        // 共享白名单保留（lexicon/progress/word_tags/folder_items/personal/achievement）
        assertEquals(2, count("lexicon"))
        assertEquals(2, count("progress"))
        assertEquals(1, count("word_tags"))
        assertEquals(1, count("folder_items"))
        assertEquals(1, count("personal_word_content"))
        assertEquals(1, count("achievement_unlocks"))
    }

    @Test fun deletingCustomBankKeepsBuiltinAndClearsItsLinks() {
        seed()
        db.tx { store.delete(bankId = 2) }
        assertEquals(1, count("banks", "id=1"))
        assertEquals(0, count("banks", "id=2"))
        assertEquals(2, count("bank_words", "bank_id=1"))
        assertEquals(0, count("bank_words", "bank_id=2"))
        assertEquals(1, count("review_log", "id=2 AND bank_id=-1"))
        assertEquals(1, count("learning_events", "event_key='ev2' AND bank_id=-1"))
        assertEquals(1, count("spell_log", "attempt_key='sp2' AND bank_id=-1"))
    }

    @Test fun deletingMissingBankFailsWithoutSideEffects() {
        seed()
        try {
            db.tx { store.delete(bankId = 999) }
            fail("不存在词库应拒绝")
        } catch (e: IllegalStateException) {
            assertTrue(e.message!!.contains("不存在"))
        }
        assertEquals(2, count("banks"))
        assertEquals(3, count("bank_words"))
        assertEquals(1, count("study_resume"))
        assertEquals(1, count("undo_stack"))
    }

    @Test fun prefsCleanupWhitelistRemovesOnlyTargetBankSessionAndWidgetKeys() {
        val prefs = linkedMapOf<String, Any?>(
            "resume_1" to "{}",
            "last_ord_1" to 5,
            "last_word_1" to "alpha",
            "resume_2" to "{}",
            "widget_bank_7" to 1L,
            "widget_bank_8" to 2L,
            "widget_bank_9" to null,
            "widget_core_7" to true,
            "current_bank" to 1L,
            "ciyi_packs" to "asset_seed_cet4=3",
            "asset_seed_cet4" to 3,
            "theme" to "dark",
        )
        val keys = PackDeleteCleanup.prefsKeysToClear(prefs, bankId = 1)
        assertEquals(setOf("resume_1", "last_ord_1", "last_word_1", "widget_bank_7"), keys)
        val remaining = prefs.keys - keys
        // 白名单保留：asset_seed_cet4/ciyi_packs/共享设置/其他库会话/其他 widget 绑定/widget_core/current_bank
        for (keep in listOf("resume_2", "widget_bank_8", "widget_bank_9", "widget_core_7", "current_bank",
            "ciyi_packs", "asset_seed_cet4", "theme")) assertTrue("$keep 不应清理", keep in remaining)
    }

    @Test fun packCacheCleanupOnlyTargetPackAndEmptyDir() {
        val cache = Files.createTempDirectory("ciyi-del-cache").toFile()
        try {
            val dir = File(cache, "packs").apply { mkdirs() }
            val files = listOf(
                File(dir, "cet4-v3.zip"),
                File(dir, "cet4-v3.zip.part"),
                File(dir, "cet4-v12.zip"),
                File(dir, "cet6-v3.zip"),
                File(dir, "notes.txt"),
            )
            files.forEach { it.writeText(it.name) }
            assertEquals(3, PackDeleteCleanup.cleanupPackFiles(dir, "cet4"))
            assertFalse(File(dir, "cet4-v3.zip").exists())
            assertFalse(File(dir, "cet4-v3.zip.part").exists())
            assertFalse(File(dir, "cet4-v12.zip").exists())
            assertTrue(File(dir, "cet6-v3.zip").exists())
            assertTrue(File(dir, "notes.txt").exists())
            assertTrue(dir.exists())
            // activeFiles 保护活跃下载
            assertEquals(0, PackDeleteCleanup.cleanupPackFiles(dir, "cet6", activeFiles = setOf("cet6-v3.zip")))
            assertTrue(File(dir, "cet6-v3.zip").exists())
            // 删除最后托管文件与 notes 后清空目录
            File(dir, "cet6-v3.zip").delete()
            File(dir, "notes.txt").delete()
            PackDeleteCleanup.cleanupPackFiles(dir, "cet6")
            assertFalse("空目录应删除", dir.exists())
            // 幂等/目录不存在安全
            assertEquals(0, PackDeleteCleanup.cleanupPackFiles(dir, "cet4"))
        } finally { cache.deleteRecursively() }
    }

    @Test fun endToEndDeleteLeavesZeroResidueForBankAndCache() {
        seed()
        val cache = Files.createTempDirectory("ciyi-del-e2e").toFile()
        try {
            val dir = File(cache, "packs").apply { mkdirs() }
            File(dir, "cet4-v3.zip").writeText("zip")
            File(dir, "cet4-v3.zip.part").writeText("part")
            val prefs = mutableMapOf<String, Any?>(
                "resume_1" to "{}", "last_ord_1" to 1, "last_word_1" to "alpha",
                "widget_bank_7" to 1L, "widget_bank_8" to 2L, "asset_seed_cet4" to 3,
            )
            db.tx { store.delete(1) }
            val toClear = PackDeleteCleanup.prefsKeysToClear(prefs, 1)
            toClear.forEach { prefs.remove(it) }
            assertEquals(2, PackDeleteCleanup.cleanupPackFiles(dir, "cet4"))
            // 残留扫描：banks/bank_words 无该库、logs 无 bank_id、cacheDir/packs 无该包文件、prefs 无会话/绑定
            assertEquals(0, count("banks", "id=1"))
            assertEquals(0, count("bank_words", "bank_id=1"))
            assertEquals(0, count("review_log", "bank_id=1") + count("learning_events", "bank_id=1") + count("spell_log", "bank_id=1"))
            assertEquals(0, count("study_resume"))
            assertEquals(0, dir.listFiles()?.count { it.name.startsWith("cet4-") } ?: 0)
            assertEquals(setOf("widget_bank_8", "asset_seed_cet4"), prefs.keys)
            assertFalse("无托管文件后 packs 目录应清理", dir.exists())
        } finally { cache.deleteRecursively() }
    }
}
